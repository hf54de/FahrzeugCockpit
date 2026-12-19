package de.stellantisapp;

import org.junit.*;
import org.json.*;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

public class ChargeHistoryTest {
    private static final long NOW=Instant.parse("2026-12-19T13:00:00Z").toEpochMilli();
    @After public void german(){AppText.language("de");}
    private BatteryHistory.Point p(int minute,double level,Boolean charging){long at=NOW+minute*60000L;return new BatteryHistory.Point(at,level,false,at,charging);}
    private List<BatteryHistory.Point> full(){return Arrays.asList(p(0,39.0,false),p(1,39.0,true),p(20,44.0,true),p(40,50.0,true),p(60,56.0,true),p(80,63.0,true),p(100,70.0,true),p(120,76.0,true),p(140,82.0,true),p(160,88.0,true),p(180,89.0,true),p(181,89.0,false),p(182,89.0,true),p(200,91.0,false),p(215,91.0,false),p(245,91.0,true),p(246,91.0,false),p(260,91.0,false));}
    private List<JSONObject> sessions(List<BatteryHistory.Point> points)throws Exception{return ChargeHistory.sessions(points,Collections.emptyList(),30*60000L);}
    private ChargeActivity.Observation sample(int minute,double level,boolean running){long at=NOW+minute*60000L;return new ChargeActivity.Observation(at,at,level,true,running,true,false,running?"InProgress":"Finished");}
    @Test public void rawHistoryRestores39To91AndIgnoresLater91To91Pulse()throws Exception{
        List<JSONObject> sessions=sessions(full());assertEquals(1,sessions.size());JSONObject charge=sessions.get(0);assertEquals(39,charge.getDouble("start_level"),0);assertEquals(91,charge.getDouble("last_level"),0);assertFalse(charge.optBoolean("active"));assertEquals(NOW+200*60000L,charge.getLong("end_at"));assertTrue(ChargeActivity.summary(charge).contains("+52 Prozentpunkte"));
    }
    @Test public void noHardCodedPercentagesAndARealLaterChargeIsRetained()throws Exception{
        List<BatteryHistory.Point> points=new ArrayList<>(full());points.addAll(Arrays.asList(p(280,70.0,false),p(281,70.0,true),p(295,80.0,true),p(300,85.0,false),p(315,85.0,false)));
        List<JSONObject> sessions=sessions(points);assertEquals(2,sessions.size());assertEquals(70,sessions.get(1).getDouble("start_level"),0);assertEquals(85,sessions.get(1).getDouble("last_level"),0);
    }
    @Test public void increasesWithoutChargingEvidenceAreNotInventedSessions()throws Exception{assertTrue(sessions(Arrays.asList(p(0,39,null),p(1,60,null),p(2,91,null))).isEmpty());}
    @Test public void zeroIncreaseAndSingleStatusPulsesCannotConfirmCharge()throws Exception{assertTrue(sessions(Arrays.asList(p(0,91,false),p(1,91,true),p(2,91,false),p(10,91,false))).isEmpty());}
    @Test public void knownUnplugBoundarySplitsEvenAShortPause()throws Exception{
        List<BatteryHistory.Point> points=Arrays.asList(p(0,39,false),p(1,39,true),p(2,50,true),p(3,50,false),p(4,50,true),p(5,60,true),p(6,60,false),p(12,60,false));
        List<JSONObject> s=ChargeHistory.sessions(points,Arrays.asList(NOW+3*60000L),30*60000L);assertEquals(2,s.size());assertEquals(50,s.get(0).getDouble("last_level"),0);assertEquals(50,s.get(1).getDouble("start_level"),0);
    }
    @Test public void longRecordingGapsAndChartAnchorsCannotInventContinuity()throws Exception{
        List<BatteryHistory.Point> points=Arrays.asList(p(0,39,true),p(1,50,true),new BatteryHistory.Point(NOW+2*60000L,10,false,NOW,null),p(100,70,true),p(101,80,true));
        List<JSONObject> s=sessions(points);assertEquals(2,s.size());assertEquals(39,s.get(0).getDouble("start_level"),0);assertFalse(s.get(0).optBoolean("end_known",true));assertEquals(70,s.get(1).getDouble("start_level"),0);
    }
    @Test public void recordedBaselineCanRestoreStartValueWithoutClaimingExactStartTime()throws Exception{
        JSONObject s=sessions(Arrays.asList(p(0,39,false),p(15,41,true),p(30,60,true),p(45,91,false),p(60,91,false))).get(0);assertEquals(39,s.getDouble("start_level"),0);assertFalse(s.optBoolean("start_known"));assertTrue(ChargeActivityReport.format(s).contains("(erfasst)"));
    }
    @Test public void historyVerifiedSummarySurvivesRestartAndFalseNewStarts()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);
        store.record("A",sample(180,89,true));store.record("A",sample(200,91,false));store.record("A",sample(245,91,true));store.record("A",sample(246,91,false));
        store.recover("A",full(),NOW+260*60000L,30*60000L);assertTrue(store.summary("A").contains("39 % → 91 % · +52 Prozentpunkte"));
        store=new ChargeActivityStore(m.prefs);store.record("A",sample(261,91,true));assertTrue(store.summary("A").contains("Letzte Ladung: 39 % → 91 %"));store.record("A",sample(262,91,false));assertTrue(store.summary("A").contains("39 % → 91 %"));assertFalse(m.disk.containsKey("command_counts"));
        JSONArray events=store.events(NOW+263*60000L);assertEquals(1,events.length());assertTrue(events.getJSONObject(0).getString("text").contains("+52 Prozentpunkte"));
    }
    @Test public void realNewIncreaseReplacesLastChargeOnlyAfterEvidence()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",full(),NOW+260*60000L,30*60000L);
        store.record("A",sample(280,70,false));store.record("A",sample(281,70,true));assertTrue(store.summary("A").contains("39 % → 91 %"));store.record("A",sample(295,80,true));assertTrue(store.summary("A").contains("Aktuelle Ladung: 70 % → 80 %"));
    }
    @Test public void existingLegacyAndZeroBlocksAreReplacedWhenVehicleOwnershipIsKnown()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.disk.put("vehicle:A","{}");
        JSONArray old=new JSONArray().put(new JSONObject().put("time",NOW+200*60000L).put("text","Ladeereignis: Laden beendet – vom Fahrzeug gemeldet. 89 % → 91 % · +2 Prozentpunkte"))
            .put(new JSONObject().put("time",NOW+246*60000L).put("charge_session",new JSONObject().put("start_at",NOW+245*60000L).put("end_at",NOW+246*60000L).put("start_level",91).put("last_level",91)))
            .put(new JSONObject().put("time",NOW+199*60000L).put("text","Automatischer Ladestopp: bestätigt."));m.disk.put("events",old.toString());
        ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",full(),NOW+260*60000L,30*60000L);JSONArray events=store.events(NOW+260*60000L);assertEquals(2,events.length());assertEquals("Automatischer Ladestopp: bestätigt.",events.getJSONObject(0).getString("text"));assertTrue(events.getJSONObject(1).getString("text").contains("+52 Prozentpunkte"));
    }
    @Test public void recoveryDoesNotTouchAnotherVehicleOrAmbiguousLegacyBlocks()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.disk.put("vehicle:A","{}");m.disk.put("vehicle:B","{}");
        JSONArray old=new JSONArray().put(new JSONObject().put("time",NOW+200*60000L).put("text","Ladeereignis: Laden beendet – vom Fahrzeug gemeldet. 89 % → 91 % · +2 Prozentpunkte"));m.disk.put("events",old.toString());
        ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",full(),NOW+260*60000L,30*60000L);assertEquals(2,store.events(NOW+260*60000L).length());assertEquals("",store.summary("B"));
    }
    @Test public void repeatingRecoveryIsIdempotentAndClearedEventsDoNotReturn()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",full(),NOW+260*60000L,30*60000L);String saved=(String)m.disk.get("events");store.recover("A",full(),NOW+260*60000L,30*60000L);assertEquals(saved,m.disk.get("events"));
        m.disk.put("events_cleared_at",NOW+260*60000L);m.disk.remove("events");store.recover("A",full(),NOW+260*60000L,30*60000L);assertEquals(0,store.events(NOW+260*60000L).length());assertTrue(store.summary("A").contains("+52 Prozentpunkte"));
    }
    @Test public void confirmedHistoricalEndDoesNotReopenOnAPendingSnapshot()throws Exception{
        JSONObject complete=sessions(full()).get(0),pending=new JSONObject(complete.toString()).put("active",true).put("pending_stop_at",complete.getLong("end_at"));pending.remove("end_at");
        assertFalse(ChargeHistory.prefer(complete,pending).optBoolean("active"));
    }
    @Test public void cableBoundariesSurviveClearingPublicLog()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);
        store.record("A",sample(0,39,false));store.record("A",sample(1,39,true));store.record("A",sample(2,50,true));
        long unplug=NOW+3*60000L;store.record("A",new ChargeActivity.Observation(unplug,unplug,50.0,false,false,true,false,"Stopped"));store.clearEvents();
        assertTrue(m.disk.containsKey("disconnects:A"));assertEquals(unplug,new JSONArray((String)m.disk.get("disconnects:A")).getLong(0));
    }
    @Test public void unknownStatusesDoNotBridgeAHoursLongGap()throws Exception{
        List<JSONObject> s=sessions(Arrays.asList(p(0,39,true),p(1,50,true),p(20,50,null),p(40,70,null),p(60,70,true),p(61,80,true)));assertEquals(2,s.size());assertEquals(50,s.get(0).getDouble("last_level"),0);assertFalse(s.get(0).optBoolean("end_known",true));
    }

    @Test public void actualSeparateHistoricalChargeTakesPrecedenceEvenWithinFiveMinutes()throws Exception{
        JSONObject first=new JSONObject().put("id","history-first").put("history_recovered",true).put("start_at",NOW).put("end_at",NOW+20*60000L).put("start_level",39).put("last_level",91).put("active",false);
        JSONObject second=new JSONObject().put("id","history-second").put("history_recovered",true).put("start_at",NOW+21*60000L).put("end_at",NOW+23*60000L).put("start_level",89).put("last_level",90).put("active",false);
        assertEquals("history-second",ChargeHistory.prefer(first,second).getString("id"));
    }

}
