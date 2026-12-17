package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class CommandRetryPolicyTest {
    @Test public void rejectsClearDenialsButNotMissingAcknowledgements()throws Exception{
        for(String code:new String[]{"400","113"})assertFalse(new RemoteMqtt.Result(false,"",new JSONObject().put("return_code",code)).retryable);
        for(String code:new String[]{"300","500",""})assertTrue(new RemoteMqtt.Result(false,"",new JSONObject().put("return_code",code)).retryable);
    }
    @Test public void authenticationRateLimitAndInvalidInputsNeverRetry(){
        for(int code:new int[]{400,401,403,429})assertFalse(CommandRetryPolicy.retryable(new StellantisClient.ApiException(code,false)));
        assertFalse(CommandRetryPolicy.retryable(new IllegalArgumentException()));assertFalse(CommandRetryPolicy.retryable(new RemoteMqtt.ConnectionException("denied",true)));
        assertTrue(CommandRetryPolicy.retryable(new java.io.IOException()));
    }
    @Test public void statusMustBeANewNonCachedObservation()throws Exception{
        assertFalse(CommandRetryPolicy.usable(RemoteCommand.LOCK,null,1000,2000));
        assertFalse(CommandRetryPolicy.usable(RemoteCommand.LOCK,VehicleSnapshot.parse(new JSONObject(),999),1000,2000));
        assertFalse(CommandRetryPolicy.usable(RemoteCommand.LOCK,VehicleSnapshot.parse(new JSONObject().put("_appCached",true),1500),1000,2000));
        assertTrue(CommandRetryPolicy.usable(RemoteCommand.LOCK,VehicleSnapshot.parse(new JSONObject().put("doorsState",new JSONObject().put("updatedAt",java.time.Instant.ofEpochMilli(1500).toString())),1500),1000,2000));
    }
    @Test public void freshlyFetchedButOldVehicleStateCannotAuthorizeRetry()throws Exception{
        VehicleSnapshot state=VehicleSnapshot.parse(new JSONObject().put("doorsState",new JSONObject().put("updatedAt",java.time.Instant.ofEpochMilli(900).toString())),1500);
        assertFalse(CommandRetryPolicy.usable(RemoteCommand.LOCK,state,1000,2000));
    }

    @Test public void rejectedBrokerLoginNeverTriggersCommandRetry()throws Exception{
        for(int code=1;code<=5;code++){
            try{RemoteMqtt.requireAccepted(new RemoteMqtt.Frame(0x20,new byte[]{0,(byte)code}));fail();}
            catch(RemoteMqtt.ConnectionException rejected){assertFalse(CommandRetryPolicy.retryable(rejected));}
        }
    }

}
