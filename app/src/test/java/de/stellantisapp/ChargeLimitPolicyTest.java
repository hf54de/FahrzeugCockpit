package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import static org.junit.Assert.*;

public class ChargeLimitPolicyTest {
    private static final long NOW=Instant.parse("2026-12-02T12:00:00Z").toEpochMilli();
    private VehicleSnapshot state(double level,String status,Boolean plugged,long sourceTime,boolean cached)throws Exception{
        JSONObject charging=new JSONObject().put("status",status);if(plugged!=null)charging.put("plugged",plugged);
        JSONObject energy=new JSONObject().put("type","Electric").put("level",level).put("updatedAt",Instant.ofEpochMilli(sourceTime).toString())
            .put("extension",new JSONObject().put("electric",new JSONObject().put("charging",charging)));
        return VehicleSnapshot.parse(new JSONObject().put("energies",new JSONArray().put(energy)).put("_appCached",cached),NOW);
    }
    @Test public void stopsAtExactThresholdAndAbove()throws Exception{
        assertTrue(ChargeLimitPolicy.shouldStop(state(90,"InProgress",true,NOW,false),90,NOW));
        assertTrue(ChargeLimitPolicy.shouldStop(state(91,"InProgress",true,NOW,false),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(89,"InProgress",true,NOW,false),90,NOW));
    }
    @Test public void cachedThresholdNeverSendsAStop()throws Exception{
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",true,NOW,true),90,NOW));
    }
    @Test public void staleAndUndatedManufacturerValuesNeverSendAStop()throws Exception{
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",true,NOW-31*60000,false),90,NOW));
        VehicleSnapshot value=state(95,"InProgress",true,NOW,false);
        value.raw.getJSONArray("energies").getJSONObject(0).remove("updatedAt");
        assertFalse(ChargeLimitPolicy.shouldStop(VehicleSnapshot.parse(value.raw,NOW),90,NOW));
    }
    @Test public void mustBePluggedAndActuallyCharging()throws Exception{
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",false,NOW,false),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",null,NOW,false),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"Stopped",true,NOW,false),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"",true,NOW,false),90,NOW));
    }
    @Test public void unknownAndInvalidLevelNeverBecomeThreshold()throws Exception{
        assertFalse(ChargeLimitPolicy.shouldStop(state(101,"InProgress",true,NOW,false),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",true,NOW,false),0,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",true,NOW,false),101,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(null,90,NOW));
    }
    @Test public void oldFetchAndFutureTimestampsAreRejected()throws Exception{
        VehicleSnapshot value=state(95,"InProgress",true,NOW,false);
        assertFalse(ChargeLimitPolicy.shouldStop(VehicleSnapshot.parse(value.raw,NOW-121000),90,NOW));
        assertFalse(ChargeLimitPolicy.shouldStop(state(95,"InProgress",true,NOW+360000,false),90,NOW));
    }
    @Test public void oldStoppedReplyCannotRearmAnAlreadySentCommand()throws Exception{
        assertFalse(ChargeLimitPolicy.endedAfter(state(90,"Stopped",true,NOW-60000,false),NOW,NOW));
        assertFalse(ChargeLimitPolicy.endedAfter(state(90,"Stopped",true,NOW,false),NOW,NOW));
        assertTrue(ChargeLimitPolicy.endedAfter(state(90,"Stopped",true,NOW,false),NOW,NOW-60000));
    }
    @Test public void onlyFreshDefiniteEndAllowsNextChargingSession()throws Exception{
        assertTrue(ChargeLimitPolicy.ended(state(90,"Stopped",true,NOW,false),NOW));
        assertTrue(ChargeLimitPolicy.ended(state(90,"Disconnected",false,NOW,false),NOW));
        assertFalse(ChargeLimitPolicy.ended(state(90,"",null,NOW,false),NOW));
        assertFalse(ChargeLimitPolicy.ended(state(90,"Stopped",true,NOW,true),NOW));
        assertFalse(ChargeLimitPolicy.ended(state(90,"Stopped",true,NOW-31*60000,false),NOW));
    }
}
