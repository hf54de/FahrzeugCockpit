package de.stellantisapp;

import org.junit.Test;
import java.time.Instant;
import static org.junit.Assert.*;

public class RequestBackoffTest {
    private static final long NOW=Instant.parse("2026-12-17T12:00:00Z").toEpochMilli();
    @Test public void isolatedFailureDoesNotBlockIndependentStatusFallback()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);guard.response(500,null);guard.check();
    }
    @Test public void repeatedFailuresEscalateWithoutBusyRetrying()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};RequestBackoff guard=new RequestBackoff(m.prefs,()->now[0]);
        guard.response(500,null);guard.response(503,null);
        for(int minutes:new int[]{5,15,30,60,60}){
            long until=m.prefs.getLong("until",0);assertEquals(minutes*60000L,until-now[0]);
            try{guard.check();fail();}catch(RequestBackoff.PausedException expected){assertEquals(until,expected.until);}
            now[0]=until;guard.check();guard.response(503,null);
        }
    }
    @Test public void retryAfterSupportsSecondsAndHttpDates(){
        assertEquals(NOW+120000,RequestBackoff.retryAt("120",NOW));
        assertEquals(NOW+600000,RequestBackoff.retryAt("Thu, 17 Dec 2026 12:10:00 GMT",NOW));
        assertEquals(0,RequestBackoff.retryAt("invalid",NOW));assertEquals(0,RequestBackoff.retryAt(null,NOW));
    }
    @Test public void rateLimitHonorsLongerServerDelayAndSurvivesRestart()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();new RequestBackoff(m.prefs,()->NOW).response(429,"7200");
        assertEquals(NOW+7200000,m.prefs.getLong("until",0));
        try{new RequestBackoff(m.prefs,()->NOW+60000).check();fail();}catch(RequestBackoff.PausedException expected){}
    }
    @Test public void successfulResponseResetsOnlyBackoffNotRecording()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.settings().saveSelection(true,15);
        RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);guard.response(503,null);guard.response(503,null);guard.response(200,null);guard.check();
        assertEquals(0,m.prefs.getInt("failures",0));assertTrue(m.settings().enabled());assertEquals(15,m.settings().minutes());
    }
    @Test public void warningSurvivesRestartCooldownExpiryAndUnrelatedSuccess()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();long[] now={NOW};RequestBackoff guard=new RequestBackoff(m.prefs,()->now[0]);
        guard.response(500,null);assertTrue(guard.warning());guard.response(200,null);assertTrue(guard.warning());
        now[0]+=24*60*60*1000L;RequestBackoff restarted=new RequestBackoff(m.prefs,()->now[0]);restarted.check();assertTrue(restarted.warning());
        restarted.vehicleSucceeded();assertFalse(new RequestBackoff(m.prefs,()->now[0]).warning());
    }
    @Test public void onlyRelevantHttpFailuresCreatePersistentWarning(){
        for(int status:new int[]{429,500,503}){BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);guard.response(status,null);assertTrue(guard.warning());assertEquals(status,guard.warningStatus());}
        for(int status:new int[]{200,400,401,403,404}){BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);guard.response(status,null);assertFalse(guard.warning());}
    }
    @Test public void timeoutWarningSurvivesRestartAndOnlyVehicleSuccessClearsIt()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.settings().saveSelection(true,30);RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);
        guard.failed(new java.net.SocketTimeoutException("not logged"));assertEquals(RequestBackoff.TIMEOUT,guard.warningStatus());assertTrue(guard.warning());guard.response(200,null);assertTrue(guard.warning());guard.check();
        RequestBackoff restored=new RequestBackoff(m.prefs,()->NOW+86400000);assertTrue(restored.warning());assertTrue(m.settings().enabled());assertEquals(30,m.settings().minutes());assertFalse(restored.warningText().contains("gesperrt"));restored.vehicleSucceeded();assertFalse(restored.warning());
    }
    @Test public void wrappedTimeoutIsRecognizedButUnrelatedErrorsAreNot(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();RequestBackoff guard=new RequestBackoff(m.prefs,()->NOW);guard.failed(new java.io.IOException("outer",new java.net.SocketTimeoutException()));assertEquals(RequestBackoff.TIMEOUT,guard.warningStatus());guard.vehicleSucceeded();guard.failed(new java.net.UnknownHostException());assertFalse(guard.warning());guard.failed(new java.io.IOException());assertFalse(guard.warning());
    }
}
