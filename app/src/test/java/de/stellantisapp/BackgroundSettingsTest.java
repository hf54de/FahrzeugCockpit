package de.stellantisapp;

import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class BackgroundSettingsTest {
    /** Real preference-interface contract, with a durable map shared across simulated app instances. */
    static final class Memory {
        final Map<String,Object> disk=new HashMap<>();boolean writable=true;
        final SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},(proxy,method,args)->{
            switch(method.getName()){
                case "getAll":return new HashMap<>(disk);
                case "contains":return disk.containsKey(args[0]);
                case "getBoolean":case "getInt":case "getLong":case "getString":return disk.containsKey(args[0])?disk.get(args[0]):args[1];
                case "edit":return editor();
                default:throw new AssertionError(method.getName());
            }
        });
        SharedPreferences.Editor editor(){
            Map<String,Object> changes=new HashMap<>();Set<String> removed=new HashSet<>();
            return (SharedPreferences.Editor)Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class<?>[]{SharedPreferences.Editor.class},(proxy,method,args)->{
                String name=method.getName();
                if(name.startsWith("put")){changes.put((String)args[0],args[1]);return proxy;}
                if(name.equals("remove")){removed.add((String)args[0]);return proxy;}
                if(name.equals("commit")||name.equals("apply")){
                    if(writable){for(String key:removed)disk.remove(key);disk.putAll(changes);}
                    return name.equals("commit")?writable:null;
                }
                throw new AssertionError(name);
            });
        }
        BackgroundSettings settings(){return new BackgroundSettings(prefs);}
    }
    @Test public void updateAndNewAppInstanceKeepEnabledIntervalAndAutomation(){
        Memory m=new Memory();assertTrue(m.settings().saveSelection(true,30));
        m.disk.put("auto_car",true);m.disk.put("limit_car",85);m.disk.put("attempt_count_car",2);m.disk.put("monitor_paused",true);
        assertTrue(m.settings().persistForUpdate());
        BackgroundSettings after=m.settings();assertTrue(after.enabled());assertEquals(30,after.minutes());assertTrue(after.automatic("car"));assertEquals(85,after.limit("car"));assertEquals(2,after.prefs.getInt("attempt_count_car",0));assertTrue(after.prefs.getBoolean("monitor_paused",false));
    }
    @Test public void schedulingFailureCannotDisableUserChoiceOrDeleteAutomation(){
        Memory m=new Memory();m.settings().saveSelection(true,60);m.disk.put("auto_car",true);m.disk.put("limit_car",80);
        assertFalse(BackgroundJobs.restore(m.settings(),()->{throw new IllegalStateException("synthetic scheduler failure");},text->{}));
        assertTrue(m.settings().enabled());assertEquals(60,m.settings().minutes());assertTrue(m.settings().automatic("car"));assertEquals(80,m.settings().limit("car"));
        int[] schedules={0};assertTrue(BackgroundJobs.restore(m.settings(),()->schedules[0]++,text->{}));assertEquals(1,schedules[0]);assertTrue(m.settings().enabled());
    }
    @Test public void explicitlyDisabledRecordingRemainsOffAfterUpdate(){
        Memory m=new Memory();m.settings().saveSelection(true,30);m.disk.put("auto_car",true);assertTrue(m.settings().saveSelection(false,30));assertTrue(m.settings().persistForUpdate());
        assertFalse(m.settings().enabled());assertFalse(m.settings().automatic("car"));assertEquals(30,m.settings().minutes());
        BackgroundJobs.restore(m.settings(),()->{throw new IllegalStateException();},text->{});assertFalse(m.settings().enabled());
    }
    @Test public void firstInstallIsNeverEnabledByAnUpdatePreparation(){Memory m=new Memory();assertFalse(m.settings().enabled());assertTrue(m.settings().persistForUpdate());assertFalse(m.settings().enabled());}
    @Test public void savingUnchangedEnabledSettingDoesNotRearmPausedMonitor(){Memory m=new Memory();m.settings().saveSelection(true,15);m.disk.put("monitor_paused",true);m.settings().saveSelection(true,30);assertTrue(m.settings().prefs.getBoolean("monitor_paused",false));}
    @Test public void explicitReactivationCanResumeMonitor(){Memory m=new Memory();m.settings().saveSelection(false,15);m.settings().saveSelection(true,15);assertFalse(m.settings().prefs.getBoolean("monitor_paused",true));}
    @Test public void failedDurableWritePreventsUpdatePreparation(){Memory m=new Memory();m.settings().saveSelection(true,30);m.writable=false;assertFalse(m.settings().persistForUpdate());assertTrue(m.settings().enabled());assertEquals(30,m.settings().minutes());}
    @Test public void selectedVehicleSurvivesProcessRestartWithPicture(){
        Memory m=new Memory();m.settings().remember(new StellantisClient.Vehicle("car","TESTVIN","https://example.invalid/image.png"));
        StellantisClient.Vehicle restored=m.settings().selected();assertNotNull(restored);assertEquals("car",restored.id);assertEquals("TESTVIN",restored.vin);assertEquals("https://example.invalid/image.png",restored.pictureUrl);
    }
    @Test public void legacySelectionWithoutPictureStillRestores(){
        Memory m=new Memory();m.disk.put("selected","{\"id\":\"car\",\"vin\":\"TESTVIN\"}");
        assertEquals("car",m.settings().selected().id);assertEquals("",m.settings().selected().pictureUrl);
    }
    @Test public void incompleteSelectedVehicleDoesNotEnableFallback(){
        Memory m=new Memory();m.disk.put("selected","{\"id\":\"\",\"vin\":\"TESTVIN\"}");assertNull(m.settings().selected());
    }

}
