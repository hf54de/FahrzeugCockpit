package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class VehicleEventsTest {
    private VehicleSnapshot snapshot(String extra) throws Exception {return VehicleSnapshot.parse(new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":91,\"autonomy\":302}]"+extra+"}"),123);}
    @Test public void settledLockAndDoorEventsFillMissingRestFields() throws Exception {
        VehicleEvents events=new VehicleEvents();assertTrue(events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"doors_state\":{\"doors_locking_state\":1,\"doors_opening_state\":[0,1,0,0,0]}}"),"fixture"));
        VehicleSnapshot result=events.apply(snapshot(""));assertEquals("Locked",result.locks);assertEquals("Closed",result.driver);assertEquals("Open",result.passenger);assertEquals(91,result.level,0);
    }
    @Test public void olderOrForeignEventsCannotReplaceCurrentState() throws Exception {
        VehicleEvents events=new VehicleEvents();assertTrue(events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"obj_counter\":5}"),"fixture"));
        assertFalse(events.accept(new JSONObject("{\"vin\":\"foreign\",\"date\":\"2026-11-29T11:00:00Z\"}"),"fixture"));
        assertFalse(events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T09:00:00Z\"}"),"fixture"));
        assertFalse(events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"obj_counter\":4}"),"fixture"));
    }
    @Test public void newerRestStateAndRealSocWinOverLaggingMqtt() throws Exception {
        VehicleEvents events=new VehicleEvents();events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"doors_state\":{\"doors_locking_state\":1},\"charging_state\":{\"soc_batt\":5,\"autonomy_zev\":10}}"),"fixture");
        VehicleSnapshot result=events.apply(snapshot(",\"doorsState\":{\"createdAt\":\"2026-11-29T11:00:00Z\",\"lockedStates\":[\"Unlocked\"]}"));
        assertEquals("Unlocked",result.locks);assertEquals(91,result.level,0);assertEquals(302,result.range,0);
    }
    @Test public void transientLockCodesNeverPretendVehicleIsSecure() throws Exception {
        VehicleEvents events=new VehicleEvents();events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"doors_state\":{\"doors_locking_state\":7}}"),"fixture");
        assertEquals("",events.apply(snapshot("")).locks);
    }
    @Test public void batteryTimestampDoesNotDiscardTheOnlyAvailableDoorState() throws Exception {
        VehicleEvents events=new VehicleEvents();events.accept(new JSONObject("{\"vin\":\"fixture\",\"date\":\"2026-11-29T10:00:00Z\",\"doors_state\":{\"doors_locking_state\":1}}"),"fixture");
        assertEquals("Locked",events.apply(snapshot(",\"updatedAt\":\"2026-11-29T11:00:00Z\"")).locks);
    }
}
