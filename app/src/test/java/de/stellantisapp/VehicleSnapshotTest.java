package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class VehicleSnapshotTest {
    private VehicleSnapshot parse(String json) throws Exception {return VehicleSnapshot.parse(new JSONObject(json),12345);}
    @Test public void missingFieldsStayUnknown() throws Exception {
        VehicleSnapshot snapshot=parse("{}");
        assertNull(snapshot.level);assertNull(snapshot.moving);assertNull(snapshot.plugged);assertNull(snapshot.latitude);
        assertEquals("",snapshot.driver);assertEquals("",snapshot.locks);assertEquals(12345,snapshot.receivedAt);
    }
    @Test public void electricBatteryAndChargingDataAreMapped() throws Exception {
        VehicleSnapshot snapshot=parse("{\"energies\":[{\"type\":\"Fuel\",\"level\":12},{\"type\":\"Electric\",\"level\":91,\"autonomy\":302,\"extension\":{\"electric\":{\"battery\":{\"health\":{\"capacity\":99}},\"charging\":{\"plugged\":true,\"status\":\"Stopped\",\"chargingRate\":0,\"chargingMode\":\"Slow\"}}}}],\"energy\":[{\"type\":\"Electric\",\"updatedAt\":\"2026-11-29T10:00:00Z\"}]}" );
        assertEquals(91,snapshot.level,0);assertEquals(302,snapshot.range,0);assertEquals(99,snapshot.soh,0);
        assertEquals(Boolean.TRUE,snapshot.plugged);assertEquals(0,snapshot.chargingRate,0);assertEquals("Slow",snapshot.chargingMode);
        assertEquals("2026-11-29T10:00:00Z",snapshot.updatedAt);
    }
    @Test public void geoJsonUsesLongitudeBeforeLatitudeAndValidatesBounds() throws Exception {
        VehicleSnapshot snapshot=parse("{\"lastPosition\":{\"geometry\":{\"coordinates\":[7.12,51.34]},\"properties\":{\"createdAt\":\"2026-11-29T10:00:00Z\"}}}" );
        assertEquals(51.34,snapshot.latitude,0);assertEquals(7.12,snapshot.longitude,0);assertFalse(snapshot.positionAt.isEmpty());
        assertNull(parse("{\"lastPosition\":{\"geometry\":{\"coordinates\":[7,200]}}}").latitude);
        assertNull(parse("{\"lastPosition\":{\"geometry\":{\"coordinates\":[7]}}}").latitude);
    }
    @Test public void doorsAreMatchedByIdentifierNotArrayOrder() throws Exception {
        VehicleSnapshot snapshot=parse("{\"doorsState\":{\"lockedStates\":[\"Locked\"],\"opening\":[{\"identifier\":\"Passenger\",\"state\":\"Open\"},{\"identifier\":\"Driver\",\"state\":\"Closed\"}]}}" );
        assertEquals("Locked",snapshot.locks);assertEquals("Closed",snapshot.driver);assertEquals("Open",snapshot.passenger);assertEquals("",snapshot.trunk);
        assertEquals("Unlocked",parse("{\"doorsState\":{\"lockedStates\":[\"Locked\",\"Unlocked\"]}}").locks);
    }
    @Test public void invalidPercentagesNeverBecomeRealZeroOrAState() throws Exception {
        assertNull(parse("{\"energies\":[{\"type\":\"Electric\",\"level\":101}]}").level);
        assertEquals(0,parse("{\"energies\":[{\"type\":\"Electric\",\"level\":0}]}").level,0);
        assertNull(parse("{\"kinetic\":{\"moving\":\"false\"}}").moving);
    }
    @Test public void temperatureAndOdometerAreMappedWithoutSyntheticTrip() throws Exception {
        VehicleSnapshot snapshot=parse("{\"environment\":{\"air\":{\"temp\":1}},\"odometer\":{\"mileage\":1164.7},\"battery\":{\"voltage\":63}}" );
        assertEquals(1,snapshot.temperature,0);assertEquals(1164.7,snapshot.mileage,0);assertEquals(63,snapshot.serviceBattery,0);assertNull(snapshot.trip);
    }
}
