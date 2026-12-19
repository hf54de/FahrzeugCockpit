package de.stellantisapp;

import org.junit.*;
import org.json.*;
import java.time.Instant;
import static org.junit.Assert.*;

public class ChargeStopConfirmationTest {
    private static final long NOW=Instant.parse("2026-12-19T13:00:00Z").toEpochMilli();
    @After public void german(){AppText.language("de");}
    private ChargeActivity.Observation sample(int minute,Double level,Boolean plugged,Boolean running){return new ChargeActivity.Observation(NOW+minute*60000L,NOW+minute*60000L,level,plugged,running,true,false,running==null?"":running?"InProgress":"Stopped");}
    private ChargeActivity started()throws Exception{ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,39.0,true,false));a.observe(sample(1,39.0,true,true));a.observe(sample(180,89.0,true,true));return a;}
    @Test public void singleStopAndQuickResumeKeepOriginal39PercentStartAcrossRestart()throws Exception{
        ChargeActivity a=started();String id=a.state.getJSONObject("session").getString("id");
        assertTrue(a.observe(sample(181,89.0,true,false)).isEmpty());assertTrue(a.state.getJSONObject("session").has("pending_stop_at"));
        assertTrue(ChargeActivityReport.format(a.state.getJSONObject("session")).contains("Ladeende: wird geprüft"));
        a=new ChargeActivity(a.state.toString());assertTrue(a.observe(sample(182,89.0,true,true)).isEmpty());
        assertEquals(id,a.state.getJSONObject("session").getString("id"));assertFalse(a.state.getJSONObject("session").has("pending_stop_at"));
        a.observe(sample(200,91.0,true,false));a.observe(sample(201,91.0,true,false));
        assertTrue(a.summary().contains("Letzte Ladung: 39 % → 91 % · +52 Prozentpunkte"));assertEquals(NOW+200*60000L,a.state.getJSONObject("session").getLong("end_at"));
    }
    @Test public void secondFreshStopConfirmsEndAndFollowingChargeIsSeparate()throws Exception{
        ChargeActivity a=started();String id=a.state.getJSONObject("session").getString("id");a.observe(sample(181,89.0,true,false));
        assertEquals(1,a.observe(sample(182,89.0,true,false)).size());assertFalse(a.state.getJSONObject("session").optBoolean("active"));
        a.observe(sample(183,89.0,true,true));assertNotEquals(id,a.state.getJSONObject("session").getString("id"));assertTrue(a.summary().contains("89 % → 89 %"));
    }
    @Test public void duplicateMissingOrOlderResponsesCannotConfirmOrClearPendingStop()throws Exception{
        ChargeActivity a=started();a.observe(sample(181,89.0,true,false));
        a.observe(sample(181,89.0,true,false));a.observe(sample(180,89.0,true,false));a.observe(sample(182,null,null,null));
        assertTrue(a.state.getJSONObject("session").has("pending_stop_at"));assertTrue(a.state.getJSONObject("session").optBoolean("active"));
        a.observe(sample(183,90.0,true,true));assertTrue(a.summary().contains("39 % → 90 %"));
    }
    @Test public void unpluggingConfirmsImmediatelyAndRepluggingNeverMerges()throws Exception{
        ChargeActivity a=started();String id=a.state.getJSONObject("session").getString("id");a.observe(sample(181,89.0,true,false));
        assertEquals(2,a.observe(sample(182,89.0,false,false)).size());assertFalse(a.state.getJSONObject("session").optBoolean("active"));
        a.observe(sample(183,89.0,true,true));assertNotEquals(id,a.state.getJSONObject("session").getString("id"));
    }
    @Test public void finishedChargeLimitConfirmsWithoutWaitingForAnotherPoll()throws Exception{
        ChargeActivity a=started();a.observe(new ChargeActivity.Observation(NOW+181*60000L,NOW+181*60000L,90.0,true,false,true,true,"Finished"));
        assertFalse(a.state.getJSONObject("session").optBoolean("active"));assertFalse(a.state.getJSONObject("session").has("pending_stop_at"));assertTrue(a.summary().contains("39 % → 90 %"));
    }
    @Test public void expiredResumeWindowFinalizesOldBlockAndStartsAnother()throws Exception{
        ChargeActivity a=started();String id=a.state.getJSONObject("session").getString("id");a.observe(sample(181,89.0,true,false));a.observe(sample(187,90.0,true,true));
        assertNotEquals(id,a.state.getJSONObject("session").getString("id"));assertEquals(1,a.completedSessions.size());
        assertFalse(a.completedSessions.get(0).optBoolean("active"));assertEquals(39,a.completedSessions.get(0).getDouble("start_level"),0);assertEquals(89,a.completedSessions.get(0).getDouble("last_level"),0);
    }
    @Test public void absentCableConfirmationDoesNotMergeAmbiguousCharges()throws Exception{
        ChargeActivity a=started();String id=a.state.getJSONObject("session").getString("id");a.observe(sample(181,89.0,true,false));a.observe(sample(182,89.0,null,true));
        assertNotEquals(id,a.state.getJSONObject("session").getString("id"));assertEquals(1,a.completedSessions.size());
    }
    @Test public void laterHigherLevelUsesItsOwnTimestampAtConfirmedEnd()throws Exception{
        ChargeActivity a=started();a.observe(sample(181,89.0,true,false));a.observe(sample(182,91.0,true,false));
        assertEquals(NOW+182*60000L,a.state.getJSONObject("session").getLong("end_at"));assertTrue(a.summary().contains("39 % → 91 %"));
    }
    @Test public void mixedLiveAndRestSourcesProduceOnePersistentFullChargeBlock()throws Exception{
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(memory.prefs);
        store.record("A",sample(0,39.0,true,false));store.record("A",sample(1,39.0,true,true));store.record("A",sample(180,89.0,true,true));
        JSONObject live=new JSONObject().put("date",Instant.ofEpochMilli(NOW+181*60000L).toString()).put("charging_state",new JSONObject().put("hmi_state",3).put("cable_detected",0));
        store.record("A",ChargeActivity.Observation.live(live,NOW+181*60000L));store=new ChargeActivityStore(memory.prefs);store.record("A",sample(182,89.0,true,true));
        store.record("A",sample(200,91.0,true,false));store.record("A",sample(201,91.0,true,false));
        JSONArray events=store.events(NOW+202*60000L);assertEquals(1,events.length());String text=events.getJSONObject(0).getString("text");
        assertTrue(text.contains("39 %"));assertTrue(text.contains("91 %"));assertTrue(text.contains("Geladen: +52 Prozentpunkte"));assertFalse(text.contains("wird geprüft"));assertFalse(memory.disk.containsKey("command_counts"));
    }
    @Test public void expiredPendingBlockIsFinalizedInStoreBeforeNewBlockIsAdded()throws Exception{
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(memory.prefs);
        store.record("A",sample(0,39.0,true,false));store.record("A",sample(1,39.0,true,true));store.record("A",sample(180,89.0,true,true));store.record("A",sample(181,89.0,true,false));store.record("A",sample(187,90.0,true,true));
        JSONArray events=store.events(NOW+188*60000L);assertEquals(2,events.length());assertFalse(events.getJSONObject(0).getString("text").contains("wird geprüft"));assertFalse(events.getJSONObject(0).getJSONObject("charge_session").optBoolean("active"));
    }
}
