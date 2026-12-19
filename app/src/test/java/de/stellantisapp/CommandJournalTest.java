package de.stellantisapp;

import org.junit.Test;
import org.junit.After;
import java.time.*;
import java.io.*;
import org.json.*;
import static org.junit.Assert.*;

public class CommandJournalTest {
    private static final long NOW=Instant.parse("2026-12-18T12:00:00Z").toEpochMilli();
    @After public void german(){AppText.language("de");}
    private CommandJournal journal(BackgroundSettingsTest.Memory m,long[] now){return new CommandJournal(m.prefs,()->now[0],ZoneId.of("Europe/Berlin"));}
    @Test public void routineEventsAreHiddenRegardlessOfDisplayLanguage(){
        for(String language:new String[]{"de","en"}){AppText.language(language);for(String text:new String[]{"Android-Hintergrundauftrag gestartet; Bildschirm aus","Android background job started; screen off","Hintergrundauftrag: Fahrzeugwerte gespeichert.","Background job: vehicle readings saved.","Minutenabruf: Fahrzeugwerte gespeichert.","Minute request: vehicle readings saved.","Serverantwort: HTTP 200 (GET).","Server response: HTTP 200 (GET)."})assertTrue(text,BackgroundTrace.routine(text));}
        assertFalse(BackgroundTrace.routine("Herstellerantwort: HTTP 503."));
    }
    @Test public void actualTransmissionsAndRetriesCountAcrossRestartButEventsDoNot(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};CommandJournal j=journal(m,now);
        j.initialize();j.event("Manueller Fernbefehl – Vorbereitung");assertEquals(0,j.today());
        assertTrue(j.transmitted(RemoteCommand.LOCK,1,false));assertTrue(j.transmitted(RemoteCommand.LOCK,2,false));assertTrue(j.transmitted(RemoteCommand.CHARGE_STOP,1,true));
        assertEquals(3,journal(m,now).today());assertTrue(j.summary().contains("3"));
    }
    @Test public void localMidnightStartsNewCounterAndKeepsPreviousDay(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={Instant.parse("2026-12-18T22:59:59Z").toEpochMilli()};CommandJournal j=journal(m,now);
        j.transmitted(RemoteCommand.CLIMATE_START,1,false);now[0]+=2000;assertEquals(0,j.today());
        j.transmitted(RemoteCommand.CHARGE_STOP,1,true);assertEquals(1,j.today());assertTrue(j.summary().contains("2026-12-18: 1"));
    }
    @Test public void clearRemovesBothEventListsButNeverCountsOrSettings()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};CommandJournal j=journal(m,now);
        m.disk.put("enabled",true);j.transmitted(RemoteCommand.LOCK,1,false);m.disk.put("trace","[{\"time\":1,\"text\":\"other\"}]");
        assertTrue(BackgroundTrace.clear(m.prefs));assertEquals(0,j.events().length());assertEquals(1,j.today());assertEquals(true,m.disk.get("enabled"));assertEquals(NOW,m.prefs.getLong("command_count_since",0));
    }
    @Test public void generalEventsCannotDisplaceCommandsAndOldCommandsExpire(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};CommandJournal j=journal(m,now);j.transmitted(RemoteCommand.LOCK,1,false);
        for(int i=0;i<200;i++)BackgroundTrace.failure(m.prefs,"fetch",Integer.toString(i),"test error");assertEquals(1,j.events().length());
        now[0]+=6L*24*60*60*1000;assertEquals(1,j.events().length());now[0]+=24*60*60*1000+1;assertEquals(0,j.events().length());
    }
    @Test public void legacyEventsMigrateOnceWithoutInventingCounts()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};m.disk.put("trace",new JSONArray().put(new JSONObject().put("time",NOW).put("text","Manueller Fernbefehl – Schließen: bestätigt.")).toString());
        CommandJournal j=journal(m,now);assertEquals(1,j.events().length());assertEquals(0,j.today());assertEquals(1,journal(m,now).events().length());
        BackgroundTrace.clear(m.prefs);assertEquals(0,journal(m,now).events().length());
    }
    @Test public void failedPersistenceIsReportedWithoutChangingCount(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();CommandJournal j=journal(m,new long[]{NOW});j.initialize();m.writable=false;
        assertFalse(j.transmitted(RemoteCommand.LOCK,1,false));assertEquals(0,j.today());
    }
    @Test public void counterRunsOnlyAfterCompleteMqttWriteAndFlush()throws Exception{
        int[] count={0};RemoteMqtt mqtt=new RemoteMqtt(command->count[0]++);
        mqtt.publishCommand(new ByteArrayOutputStream(),new byte[]{1,2},RemoteCommand.LOCK);assertEquals(1,count[0]);
        OutputStream failWrite=new OutputStream(){public void write(int value)throws IOException{throw new IOException("offline test");}};
        try{mqtt.publishCommand(failWrite,new byte[]{1},RemoteCommand.LOCK);fail();}catch(IOException expected){}assertEquals(1,count[0]);
        ByteArrayOutputStream failFlush=new ByteArrayOutputStream(){public void flush()throws IOException{throw new IOException("offline test");}};
        try{mqtt.publishCommand(failFlush,new byte[]{1},RemoteCommand.LOCK);fail();}catch(IOException expected){}assertEquals(1,count[0]);
    }
    @Test public void repeatedFailuresStayCompactUntilRecovery()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();BackgroundTrace.failure(m.prefs,"fetch","503","HTTP 503");BackgroundTrace.failure(m.prefs,"fetch","503","HTTP 503");
        assertEquals(1,new JSONArray(m.prefs.getString("trace","[]")).length());BackgroundTrace.recovered(m.prefs);BackgroundTrace.recovered(m.prefs);
        assertEquals(2,new JSONArray(m.prefs.getString("trace","[]")).length());BackgroundTrace.failure(m.prefs,"fetch","503","HTTP 503");assertEquals(3,new JSONArray(m.prefs.getString("trace","[]")).length());
    }
    @Test public void warningStartsAtFifteenAndAlwaysShowsActualDailyCount(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};CommandJournal j=journal(m,now);
        j.event("Status fetched");assertEquals("",CommandJournal.dailyWarning(j.today()));
        for(int i=1;i<=14;i++)assertTrue(j.transmitted(RemoteCommand.LOCK,i,false));assertEquals("",CommandJournal.dailyWarning(j.today()));
        assertTrue(j.transmitted(RemoteCommand.LOCK,15,false));assertEquals("15 Fahrzeugbefehle heute",CommandJournal.dailyWarning(j.today()));
        assertTrue(j.transmitted(RemoteCommand.CHARGE_STOP,1,true));assertEquals("16 Fahrzeugbefehle heute",CommandJournal.dailyWarning(j.today()));
        AppText.language("en");assertEquals("16 vehicle commands today",CommandJournal.dailyWarning(j.today()));
    }
    @Test public void warningSurvivesLogClearingAndDisappearsAtLocalMidnight(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={Instant.parse("2026-12-18T22:59:59Z").toEpochMilli()};CommandJournal j=journal(m,now);
        for(int i=0;i<15;i++)j.transmitted(RemoteCommand.CLIMATE_START,1,false);
        assertTrue(BackgroundTrace.clear(m.prefs));assertEquals("15 Fahrzeugbefehle heute",CommandJournal.dailyWarning(j.today()));
        now[0]+=2000;assertEquals(0,j.today());assertEquals("",CommandJournal.dailyWarning(j.today()));
        j.transmitted(RemoteCommand.CHARGE_STOP,1,true);assertEquals("",CommandJournal.dailyWarning(j.today()));
    }

}
