package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.time.Instant;
import static org.junit.Assert.*;

public class StopRetryPolicyTest {
    private static final long NOW=Instant.parse("2026-12-06T12:00:00Z").toEpochMilli();
    private VehicleSnapshot state(double level,String status,Boolean plugged,long source,long received,boolean cached)throws Exception{
        JSONObject charge=new JSONObject().put("status",status);if(plugged!=null)charge.put("plugged",plugged);
        JSONObject energy=new JSONObject().put("type","Electric").put("level",level).put("updatedAt",Instant.ofEpochMilli(source).toString()).put("extension",new JSONObject().put("electric",new JSONObject().put("charging",charge)));
        return VehicleSnapshot.parse(new JSONObject().put("energies",new JSONArray().put(energy)).put("_appCached",cached),received);
    }
    private VehicleSnapshot charging(double level)throws Exception{return state(level,"InProgress",true,NOW,NOW,false);}
    private boolean retry(VehicleSnapshot state,int target,int count,long due,long previous,long source,boolean done){return StopRetryPolicy.ready(state,target,NOW,count,due,previous,source,done);}
    @Test public void initialAndRepeatUseTheChosenLimitIncludingEighty()throws Exception{
        assertTrue(retry(charging(80),80,0,0,0,0,false));assertTrue(retry(charging(80),80,1,NOW,NOW-60000,NOW-60000,false));assertTrue(retry(charging(96),95,2,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(charging(79),80,1,NOW,NOW-60000,NOW-60000,false));
    }
    @Test public void firstSecondAndThirdAreAllowedButNeverAFourth()throws Exception{
        for(int count=0;count<3;count++)assertTrue(retry(charging(85),80,count,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(charging(85),80,3,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(charging(85),80,10,NOW,NOW-60000,NOW-60000,false));
    }
    @Test public void retryWaitsUntilPersistedDeadline()throws Exception{
        assertFalse(retry(charging(85),80,1,NOW+1,NOW-60000,NOW-60000,false));assertTrue(retry(charging(85),80,1,NOW,NOW-60000,NOW-60000,false));assertEquals(60000L,StopRetryPolicy.DELAY);
    }
    @Test public void confirmationPreventsFurtherCommands()throws Exception{assertFalse(retry(charging(85),80,1,NOW,NOW-60000,NOW-60000,true));}
    @Test public void stoppedUnpluggedAndUnknownStateCannotBeRetried()throws Exception{
        assertFalse(retry(state(85,"Stopped",true,NOW,NOW,false),80,1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(state(85,"InProgress",false,NOW,NOW,false),80,1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(state(85,"",null,NOW,NOW,false),80,1,NOW,NOW-60000,NOW-60000,false));
    }
    @Test public void everyRetryRequiresANewFetchAfterTheAttempt()throws Exception{
        assertFalse(retry(state(85,"InProgress",true,NOW,NOW-60000,false),80,1,NOW,NOW-60000,NOW-60000,false));assertTrue(retry(charging(85),80,1,NOW,NOW-60000,NOW-60000,false));
    }
    @Test public void cachedStaleAndRegressedManufacturerDataNeverRetry()throws Exception{
        assertFalse(retry(state(85,"InProgress",true,NOW,NOW,true),80,1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(state(85,"InProgress",true,NOW-31*60000,NOW,false),80,1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(state(85,"InProgress",true,NOW-120000,NOW,false),80,1,NOW,NOW-60000,NOW-60000,false));
    }
    @Test public void invalidCountsTargetsAndMissingDataCannotSend()throws Exception{
        assertFalse(retry(charging(85),80,-1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(charging(85),0,1,NOW,NOW-60000,NOW-60000,false));assertFalse(retry(null,80,1,NOW,NOW-60000,NOW-60000,false));
    }
}
