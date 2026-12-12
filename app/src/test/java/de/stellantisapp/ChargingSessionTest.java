package de.stellantisapp;

import org.junit.Test;
import static org.junit.Assert.*;

public class ChargingSessionTest {
    private static final long NOW=1800000000000L;
    private BackgroundSettingsTest.Memory memory(){
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.settings().saveSelection(true,30);
        m.disk.put("selected","{\"id\":\"car\",\"vin\":\"fixture\"}");return m;
    }
    @Test public void updateKeepsOriginalRuntimeTargetAndAttempts(){
        BackgroundSettingsTest.Memory m=memory();m.disk.put("auto_car",true);m.disk.put("limit_car",85);m.disk.put("attempt_count_car",2);m.disk.put("attempt_due_car",NOW+60000);m.disk.put("attempt_source_car",NOW-60000);
        ChargingSession session=new ChargingSession(m.prefs);assertTrue(session.begin("car",NOW-4*3600000));assertTrue(m.settings().persistForUpdate());
        ChargingSession after=new ChargingSession(m.prefs);assertTrue(after.resumable(m.settings(),NOW));assertEquals(NOW-4*3600000,after.started());assertEquals(85,m.settings().limit("car"));assertTrue(m.settings().automatic("car"));assertEquals(2,m.prefs.getInt("attempt_count_car",0));assertEquals(NOW+60000,m.prefs.getLong("attempt_due_car",0));assertEquals(NOW-60000,m.prefs.getLong("attempt_source_car",0));
        assertFalse(after.resumable(m.settings(),NOW+3600000));assertTrue(after.expired(NOW+3600000));
    }
    @Test public void ordinaryBackgroundOptInDoesNotResumeAnUnrecordedMonitor(){BackgroundSettingsTest.Memory m=memory();assertFalse(new ChargingSession(m.prefs).resumable(m.settings(),NOW));}
    @Test public void explicitlyEndedMonitorStaysEndedAfterUpdate(){BackgroundSettingsTest.Memory m=memory();ChargingSession session=new ChargingSession(m.prefs);session.begin("car",NOW);session.finish();m.settings().persistForUpdate();assertFalse(new ChargingSession(m.prefs).resumable(m.settings(),NOW+60000));}
    @Test public void pausedFailedAndDisabledSessionsNeverResume(){
        for(int mode=0;mode<3;mode++){
            BackgroundSettingsTest.Memory m=memory();new ChargingSession(m.prefs).begin("car",NOW);
            if(mode==0)m.disk.put("monitor_paused",true);if(mode==1)m.disk.put("attempt_failed_car",true);if(mode==2)m.settings().saveSelection(false,30);
            assertFalse(new ChargingSession(m.prefs).resumable(m.settings(),NOW+1));
        }
    }
    @Test public void differentVehicleCannotInheritSavedMonitoring(){BackgroundSettingsTest.Memory m=memory();new ChargingSession(m.prefs).begin("other",NOW);assertFalse(new ChargingSession(m.prefs).resumable(m.settings(),NOW));}
    @Test public void finishingOtherVehicleCannotEraseCurrentSession(){BackgroundSettingsTest.Memory m=memory();ChargingSession session=new ChargingSession(m.prefs);session.begin("car",NOW);session.finish("other");assertTrue(session.resumable(m.settings(),NOW));session.finish("car");assertFalse(session.recorded());}
    @Test public void invalidAndFutureStartsCannotExtendBudget(){BackgroundSettingsTest.Memory m=memory();ChargingSession session=new ChargingSession(m.prefs);session.begin("car",NOW+1);assertTrue(session.expired(NOW));assertFalse(session.resumable(m.settings(),NOW));session.begin("car",0);assertTrue(session.expired(NOW));}
    @Test public void readOnlyStorageDoesNotClaimSessionWasRecorded(){BackgroundSettingsTest.Memory m=memory();m.writable=false;assertFalse(new ChargingSession(m.prefs).begin("car",NOW));assertFalse(new ChargingSession(m.prefs).recorded());}
    @Test public void monitoringWithoutAutomaticStopAlsoResumes(){BackgroundSettingsTest.Memory m=memory();assertFalse(m.settings().automatic("car"));new ChargingSession(m.prefs).begin("car",NOW);assertTrue(new ChargingSession(m.prefs).resumable(m.settings(),NOW+1));}
}
