package de.stellantisapp;

import org.junit.Test;
import org.json.JSONObject;
import java.io.IOException;
import java.util.Collections;
import static org.junit.Assert.*;

public class VehicleListLoaderTest {
    private final StellantisClient.Vehicle saved=new StellantisClient.Vehicle("saved-car","TESTVIN","https://example.invalid/car.png");
    @Test public void server500KeepsKnownVehicleAndAllowsIndependentFetch()throws Exception{
        VehicleListLoader.Result result=VehicleListLoader.load(()->{throw new StellantisClient.ApiException(500,false);},saved);
        assertTrue(result.cached());assertTrue(result.refreshAllowed());assertSame(saved,result.vehicles.get(0));assertEquals(500,((StellantisClient.ApiException)result.failure).status);
    }
    @Test public void networkFailureKeepsVehicleWithoutRetryLoop()throws Exception{
        int[] calls={0};VehicleListLoader.Result result=VehicleListLoader.load(()->{calls[0]++;throw new IOException("synthetic");},saved);
        assertEquals(1,calls[0]);assertSame(saved,result.vehicles.get(0));assertTrue(result.cached());
    }
    @Test public void rateLimitRetainsVehicleButPreventsImmediateExtraRequest()throws Exception{
        VehicleListLoader.Result result=VehicleListLoader.load(()->{throw new StellantisClient.ApiException(429,false);},saved);
        assertTrue(result.cached());assertFalse(result.refreshAllowed());
    }
    @Test public void authenticationAndPermissionErrorsAreNeverHidden()throws Exception{
        for(int code:new int[]{400,401,403}){
            Exception failure=new StellantisClient.ApiException(code,false);
            try{VehicleListLoader.load(()->{throw failure;},saved);fail();}catch(Exception caught){assertSame(failure,caught);}
        }
    }
    @Test public void noKnownVehicleCannotInventAFallback()throws Exception{
        Exception failure=new StellantisClient.ApiException(500,false);
        try{VehicleListLoader.load(()->{throw failure;},null);fail();}catch(Exception caught){assertSame(failure,caught);}
    }
    @Test public void successfulEmptyListIsAuthoritative()throws Exception{
        VehicleListLoader.Result result=VehicleListLoader.load(Collections::emptyList,saved);
        assertFalse(result.cached());assertTrue(result.vehicles.isEmpty());
    }
    @Test public void catalog500DoesNotPreventDirectStatusRequestOrClearSession()throws Exception{
        StellantisClientTest.Store store=new StellantisClientTest.Store();
        store.session=new JSONObject().put("access_token","fake-access").put("refresh_token","fake-refresh").put("country","DE").put("expires_at",System.currentTimeMillis()+3600000);
        StellantisClientTest.Http http=new StellantisClientTest.Http();
        http.replies.add(new StellantisClient.ApiException(500,false));
        http.replies.add(new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":75}]}"));
        JSONObject config=new JSONObject("{\"oauth_url\":\"https://example.invalid\",\"scheme\":\"mymopsdk\",\"realm\":\"test\",\"configs\":{\"DE\":{\"client_id\":\"fake\",\"client_secret\":\"fake\",\"locale\":\"de-DE\"}}}");
        StellantisClient client=new StellantisClient(config,http,store);
        VehicleListLoader.Result result=VehicleListLoader.load(client::vehicles,saved);
        VehicleSnapshot fresh=client.snapshot(result.vehicles.get(0));
        assertEquals(75,fresh.level,0);assertEquals(2,http.urls.size());assertTrue(http.urls.get(1).contains("/saved-car/status?"));assertNotNull(store.session);assertEquals(0,store.writes);
    }
}
