package de.stellantisapp;

import org.junit.Test;
import org.junit.After;
import org.json.*;
import java.time.Instant;
import static org.junit.Assert.*;

public class ChargeActivityTest {
    private static final long NOW=Instant.parse("2026-12-19T12:00:00Z").toEpochMilli();
    @After public void german(){AppText.language("de");}
    private ChargeActivity.Observation sample(int minute,Double level,Boolean plug,Boolean running){return new ChargeActivity.Observation(NOW+minute*60000L,NOW+minute*60000L,level,plug,running,true,false,running==null?"":running?"InProgress":"Stopped");}
    @Test public void cableAndVehicleInitiatedChargeProduceEventsAndPercentagePointSummary()throws Exception{
        AppText.language("de");ChargeActivity a=new ChargeActivity("{}");assertTrue(a.observe(sample(0,54.0,false,false)).isEmpty());
        assertEquals(2,a.observe(sample(1,54.0,true,true)).size());assertTrue(a.summary().contains("Aktuelle Ladung: 54 % → 54 % · +0 Prozentpunkte"));
        assertTrue(a.observe(sample(2,72.0,true,true)).isEmpty());assertTrue(a.summary().contains("+18 Prozentpunkte"));
        assertTrue(a.observe(sample(3,80.0,true,false)).isEmpty());assertTrue(a.summary().contains("Aktuelle Ladung: 54 % → 80 % · +26 Prozentpunkte"));assertFalse(a.summary().contains("unvollständig"));
        assertEquals(2,a.observe(sample(4,80.0,false,false)).size());assertTrue(a.summary().contains("Letzte Ladung:"));assertTrue(a.summary().contains("+26 Prozentpunkte"));
    }
    @Test public void firstObservationAlreadyChargingIsExplicitlyIncomplete()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");assertTrue(a.observe(sample(0,65.0,true,true)).get(0).contains("bereits aktiv"));
        assertTrue(a.state.getJSONObject("session").optBoolean("partial"));assertFalse(a.summary().contains("Erfassung unvollständig"));a.observe(sample(1,80.0,false,false));assertTrue(a.summary().contains("65 % → 80 %"));
    }
    @Test public void stateSurvivesRestartAndRepeatedResponsesDoNotDuplicateEvents()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,50.0,true,false));a.observe(sample(1,50.0,true,true));
        ChargeActivity restarted=new ChargeActivity(a.state.toString());assertTrue(restarted.observe(sample(1,50.0,true,true)).isEmpty());
        assertTrue(restarted.observe(sample(2,60.0,true,true)).isEmpty());assertTrue(restarted.summary().contains("+10 Prozentpunkte"));
    }
    @Test public void staleAndPartialDataCannotFabricateAnEndOrResetAReading()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(1,60.0,true,true));a.observe(sample(3,70.0,true,true));String before=a.summary();
        assertTrue(a.observe(sample(2,62.0,false,false)).isEmpty());assertEquals(before,a.summary());
        a.observe(sample(4,null,null,null));assertEquals(before,a.summary());
        a.observe(sample(5,75.0,true,null));assertTrue(a.summary().contains("Aktuelle Ladung"));assertTrue(a.summary().contains("75 %"));
    }
    @Test public void longCaptureGapMarksSessionIncomplete()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,50.0,true,false));a.observe(sample(1,50.0,true,true));assertFalse(a.summary().contains("unvollständig"));
        a.observe(sample(31,80.0,true,false));assertTrue(a.state.getJSONObject("session").optBoolean("partial"));assertFalse(a.summary().contains("unvollständig"));assertTrue(a.summary().contains("+30 Prozentpunkte"));
    }
    @Test public void nextSessionReplacesLastAndNoHiddenSessionIsInvented()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,50.0,false,false));a.observe(sample(1,50.0,true,true));a.observe(sample(2,80.0,true,false));a.observe(sample(3,78.0,false,false));
        assertTrue(a.summary().contains("50 % → 80 %"));a.observe(sample(4,78.0,true,true));assertTrue(a.summary().contains("Aktuelle Ladung: 78 %"));
        ChargeActivity b=new ChargeActivity("{}");b.observe(sample(0,50.0,false,false));b.observe(sample(30,80.0,false,false));assertEquals("",b.summary());
    }
    @Test public void missingLevelsAndFutureTimestampsDoNotBecomeZero()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,null,true,true));assertTrue(a.summary().contains("Zuwachs nicht bestimmbar"));assertFalse(a.summary().contains("0 %"));
        assertTrue(a.observe(new ChargeActivity.Observation(NOW+3600000,NOW,90.0,false,false,true,false,"Stopped")).isEmpty());assertTrue(a.summary().contains("Aktuelle Ladung"));
    }
    @Test public void unpluggingAndLaterDrivingDoNotReplaceLastChargeWithDrivingConsumption()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,50.0,true,true));a.observe(sample(1,80.0,true,true));
        assertEquals(2,a.observe(sample(30,70.0,false,false)).size());assertTrue(a.summary().contains("50 % → 80 %"));assertTrue(a.state.getJSONObject("session").optBoolean("partial"));assertFalse(a.summary().contains("unvollständig"));
        a.observe(sample(60,60.0,false,false));assertTrue(a.summary().contains("50 % → 80 %"));
    }
    @Test public void restUsesVehicleTimestampAndCachedReadingsAreNeverTransitions()throws Exception{
        JSONObject energy=new JSONObject().put("type","Electric").put("level",54).put("updatedAt",Instant.ofEpochMilli(NOW).toString()).put("extension",new JSONObject().put("electric",new JSONObject().put("charging",new JSONObject().put("status","InProgress").put("plugged",true))));
        JSONObject raw=new JSONObject().put("energies",new JSONArray().put(energy));VehicleSnapshot fresh=VehicleSnapshot.parse(raw,NOW+1000);
        assertEquals(NOW,ChargeActivity.Observation.rest(fresh).at);raw.put("_appCached",true);assertNull(ChargeActivity.Observation.rest(VehicleSnapshot.parse(raw,NOW+1000)));
    }
    @Test public void liveChargingEventsExcludeTheirBatteryLevelAndDeduplicateRestState()throws Exception{
        JSONObject event=new JSONObject().put("date",Instant.ofEpochMilli(NOW+60000).toString()).put("charging_state",new JSONObject().put("hmi_state",1).put("cable_detected",0).put("battery_level",12));
        ChargeActivity.Observation o=ChargeActivity.Observation.live(event,NOW+60000);assertNull(o.level);assertEquals(Boolean.TRUE,o.plugged);
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,54.0,false,false));assertEquals(2,a.observe(o).size());assertTrue(a.observe(sample(1,54.0,true,true)).isEmpty());
        a.observe(sample(2,60.0,true,true));assertTrue(a.summary().contains("54 % → 60 %"));
    }
    @Test public void chargeLimitContextIsNotReportedAsProvenStopCause()throws Exception{
        ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,70.0,true,true));
        String event=a.observe(new ChargeActivity.Observation(NOW+60000,NOW+60000,80.0,true,false,true,true,"Finished")).get(0);
        assertTrue(event.contains("80-%-Ladegrenze war aktiviert"));assertFalse(event.contains("durch"));
    }
    @Test public void englishUsesSameValuesWithoutGermanLabels()throws Exception{
        AppText.language("en");ChargeActivity a=new ChargeActivity("{}");a.observe(sample(0,50.5,true,true));a.observe(sample(1,60.0,true,true));
        assertTrue(a.summary().contains("Current charge: 50.5 % → 60 % · +9.5 percentage points"));assertTrue(a.state.getJSONObject("session").optBoolean("partial"));assertFalse(a.summary().contains("Incomplete recording"));
    }
    @Test public void storesArePerVehicleAndChargeEventsNeverIncrementCommandCounts()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);
        store.record("A",sample(0,54.0,true,true));store.record("A",sample(1,80.0,true,false));store.record("B",sample(1,65.0,true,true));
        assertTrue(store.summary("A").contains("54 % → 80 %"));assertTrue(store.summary("B").contains("65 % → 65 %"));assertFalse(m.disk.containsKey("command_counts"));
        assertEquals(1,store.events(NOW+120000).length());assertTrue(store.clearEvents());assertEquals(0,store.events(NOW+120000).length());assertTrue(store.summary("A").contains("54 % → 80 %"));
        assertEquals(0,store.events(NOW+8L*24*60*60*1000).length());
    }
}
