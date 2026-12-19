package de.stellantisapp;

import org.junit.*;
import org.json.*;
import java.time.Instant;
import java.util.TimeZone;
import static org.junit.Assert.*;

public class ChargeActivityReportTest {
    private TimeZone original;
    private static long at(String time){return Instant.parse(time).toEpochMilli();}
    @Before public void setup(){original=TimeZone.getDefault();TimeZone.setDefault(TimeZone.getTimeZone("UTC"));AppText.language("de");}
    @After public void restore(){TimeZone.setDefault(original);AppText.language("de");}
    private JSONObject session()throws Exception{return new JSONObject().put("start_known",true).put("start_at",at("2026-12-19T13:15:00Z")).put("end_at",at("2026-12-19T17:00:00Z")).put("start_level",39).put("last_level",91);}
    @Test public void completedSessionHasStartEndAndGainWithoutRepeatedDate()throws Exception{
        assertEquals("Ladebeginn: 13:15 · 39 %\nLadeende: 17:00 · 91 %\nGeladen: +52 Prozentpunkte",ChargeActivityReport.format(session()));
    }
    @Test public void crossMidnightAddsStartDate()throws Exception{
        assertTrue(ChargeActivityReport.format(session().put("start_at",at("2026-12-18T23:15:00Z"))).startsWith("Ladebeginn: 18.12.26 23:15"));
    }
    @Test public void missingStartCannotBecomeAClaimedFullSession()throws Exception{
        String text=ChargeActivityReport.format(session().put("start_known",false));assertTrue(text.contains("Ladebeginn: nicht erfasst"));assertTrue(text.contains("Erfasst: 39 % → 91 % · +52"));assertFalse(text.contains("13:15"));
        JSONObject missing=session();missing.remove("last_level");assertTrue(ChargeActivityReport.format(missing).contains("Zuwachs nicht bestimmbar"));
    }
    @Test public void oldEntriesAreReadableWithoutInventingStartTime()throws Exception{
        String text=ChargeActivityReport.legacy("Ladeereignis: Laden beendet – vom Fahrzeug gemeldet. 89 % → 91 % · +2 Prozentpunkte Erfassung unvollständig.",at("2026-12-19T17:00:00Z"));
        assertTrue(text.contains("Ladebeginn: nicht erfasst"));assertTrue(text.contains("Ladeende: 17:00 · 91 %"));assertTrue(text.contains("Erfasst: 89 % → 91 %"));assertEquals("Other event",ChargeActivityReport.legacy("Other event",1));
    }
    @Test public void englishAndActiveSessionAreExplicit()throws Exception{
        AppText.language("en");String text=ChargeActivityReport.format(session().put("active",true));assertTrue(text.contains("Charge start: 13:15"));assertTrue(text.contains("Charge end: still charging"));assertTrue(text.contains("Charged: +52 percentage points"));
    }
    @Test public void onlyChargeLinesAreRed(){assertTrue(ChargeActivityReport.isChargeLine("Ladebeginn: 13:15"));assertTrue(ChargeActivityReport.isChargeLine("Charge end: 17:00"));assertFalse(ChargeActivityReport.isChargeLine("19.12.2026 17:00:15"));assertFalse(ChargeActivityReport.isChargeLine("Fahrzeug schließen: bestätigt."));}
    private ChargeActivity.Observation sample(int minute,double level,boolean running){long time=at("2026-12-19T13:00:00Z")+minute*60000L;return new ChargeActivity.Observation(time,time,level,true,running,true,false,running?"InProgress":"Stopped");}
    @Test public void persistentBlockKeepsStartAcrossRestartAndDoesNotMergeSeparateSessions()throws Exception{
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(memory.prefs);
        store.record("A",sample(0,39,false));store.record("A",sample(1,39,true));store=new ChargeActivityStore(memory.prefs);store.record("A",sample(2,70,true));store.record("A",sample(3,91,false));store.record("A",sample(4,91,false));
        JSONArray events=store.events(at("2026-12-19T14:00:00Z"));assertEquals(1,events.length());String text=events.getJSONObject(0).getString("text");assertTrue(text.contains("Ladebeginn: 13:01 · 39 %"));assertTrue(text.contains("Ladeende: 13:03 · 91 %"));assertTrue(text.contains("+52 Prozentpunkte"));
        store.record("A",sample(5,91,true));store.record("A",sample(6,95,false));store.record("A",sample(7,95,false));assertEquals(2,store.events(at("2026-12-19T14:00:00Z")).length());
        assertFalse(memory.disk.containsKey("command_counts"));store.clearEvents();assertEquals(0,store.events(at("2026-12-19T14:00:00Z")).length());assertTrue(store.summary("A").contains("91 % → 95 %"));
    }
}
