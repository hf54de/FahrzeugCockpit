package de.stellantisapp;

import org.junit.Test;
import static org.junit.Assert.*;

public class BackgroundTraceTest {
    @Test public void clearDeletesOnlyEventsAndKeepsRecordingAndAutomationSettings(){
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();
        memory.disk.put("trace","[{\"time\":1,\"text\":\"event\"}]");
        memory.disk.put("enabled",true);memory.disk.put("minutes",30);memory.disk.put("auto_car",true);
        memory.disk.put("limit_car",85);memory.disk.put("attempt_count_car",2);memory.disk.put("last_poll",123L);memory.disk.put("selected","vehicle");
        assertTrue(BackgroundTrace.clear(memory.prefs));assertFalse(memory.disk.containsKey("trace"));
        assertEquals(true,memory.disk.get("enabled"));assertEquals(30,memory.disk.get("minutes"));assertEquals(true,memory.disk.get("auto_car"));
        assertEquals(85,memory.disk.get("limit_car"));assertEquals(2,memory.disk.get("attempt_count_car"));assertEquals(123L,memory.disk.get("last_poll"));assertEquals("vehicle",memory.disk.get("selected"));
    }
    @Test public void failureToPersistDoesNotClaimSuccessOrRemoveEvents(){
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();memory.disk.put("trace","saved events");memory.writable=false;
        assertFalse(BackgroundTrace.clear(memory.prefs));assertEquals("saved events",memory.disk.get("trace"));
    }
    @Test public void clearingAnEmptyEventListIsSafe(){
        BackgroundSettingsTest.Memory memory=new BackgroundSettingsTest.Memory();assertTrue(BackgroundTrace.clear(memory.prefs));assertTrue(memory.disk.isEmpty());
    }
}
