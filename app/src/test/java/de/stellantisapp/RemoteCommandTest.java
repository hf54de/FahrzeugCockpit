package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class RemoteCommandTest {
    @Test public void lockActionsAreExplicitRatherThanToggle() throws Exception {
        assertEquals("lock",RemoteCommand.LOCK.parameters(null).getString("action"));assertEquals("unlock",RemoteCommand.UNLOCK.parameters(null).getString("action"));
        assertEquals("/VehCharge/state",RemoteCommand.WAKE.service);assertEquals("state",RemoteCommand.WAKE.parameters(null).getString("action"));
    }
    @Test public void chargingPreservesExistingDelayedSchedule() throws Exception {
        VehicleSnapshot snapshot=VehicleSnapshot.parse(new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"extension\":{\"electric\":{\"charging\":{\"nextDelayedTime\":\"PT3H25M\"}}}}]}"),0);
        JSONObject stop=RemoteCommand.CHARGE_STOP.parameters(snapshot);assertEquals("delayed",stop.getString("type"));assertEquals(3,stop.getJSONObject("program").getInt("hour"));assertEquals(25,stop.getJSONObject("program").getInt("minute"));
        try{RemoteCommand.CHARGE_STOP.parameters(VehicleSnapshot.parse(new JSONObject(),0));fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void climatePreservesConfiguredPrograms() throws Exception {
        VehicleSnapshot snapshot=VehicleSnapshot.parse(new JSONObject("{\"preconditioning\":{\"airConditioning\":{\"programs\":[{\"slot\":2,\"enabled\":true,\"start\":\"PT7H30M\",\"occurence\":{\"day\":[\"Mon\",\"Fri\"]}}]}}}"),0);
        JSONObject command=RemoteCommand.CLIMATE_START.parameters(snapshot),program=command.getJSONObject("programs").getJSONObject("program2");
        assertEquals("activate",command.getString("asap"));assertEquals(7,program.getInt("hour"));assertEquals(30,program.getInt("minute"));assertEquals(1,program.getInt("on"));assertEquals(1,program.getJSONArray("day").getInt(4));assertEquals(0,program.getJSONArray("day").getInt(5));
    }
    @Test public void mqttFramingHandlesLongPacketsAndRejectsMalformedLengths() throws Exception {
        byte[] payload=new byte[300];payload[299]=42;ByteArrayOutputStream bytes=new ByteArrayOutputStream();RemoteMqtt.packet(bytes,0x30,payload);
        RemoteMqtt.Frame frame=RemoteMqtt.read(new ByteArrayInputStream(bytes.toByteArray()));assertEquals(3,frame.type);assertArrayEquals(payload,frame.payload);
        try{RemoteMqtt.read(new ByteArrayInputStream(new byte[]{0x30,(byte)0xff,(byte)0xff,(byte)0xff,(byte)0xff,0}));fail();}catch(IOException expected){}
    }
}
