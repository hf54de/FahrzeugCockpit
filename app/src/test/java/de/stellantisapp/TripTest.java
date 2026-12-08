package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class TripTest {
    @Test public void lastTripUsesTheLastListEntryAndRealDistance() throws Exception {
        JSONObject trip=StellantisClient.parseLastTrip(new JSONObject("{\"_embedded\":{\"trips\":[{\"distance\":2},{\"distance\":7.3}]}}"));
        assertEquals(7.3,VehicleSnapshot.parse(new JSONObject(),42).withTrip(trip).trip,0);assertEquals(42,VehicleSnapshot.parse(new JSONObject(),42).withTrip(trip).receivedAt);
    }
    @Test public void missingOrInvalidLastTripDoesNotInventZeroOrReuseAnOlderEntry() throws Exception {
        for(String value:new String[]{"{}","{\"_embedded\":{\"trips\":[]}}","{\"_embedded\":{\"trips\":[{\"distance\":3},{}]}}","{\"_embedded\":{\"trips\":[{\"distance\":-2}]}}"})assertNull(StellantisClient.parseLastTrip(new JSONObject(value)));
    }
    @Test public void pagesAreFetchedOnTheKnownApiHostUsingOnlyThePageToken() throws Exception {
        RemoteAuthorizationTest.Store store=new RemoteAuthorizationTest.Store();store.write(new JSONObject().put("access_token","fake").put("refresh_token","fake-r").put("country","DE").put("expires_at",System.currentTimeMillis()+3600000));
        java.util.List<String> urls=new java.util.ArrayList<>();
        StellantisClient client=new StellantisClient(new JSONObject("{\"realm\":\"fixture\",\"configs\":{\"DE\":{\"client_id\":\"fixture\",\"locale\":\"de-DE\"}}}"),(method,url,headers)->{
            urls.add(url);return urls.size()==1?new JSONObject("{\"_links\":{\"last\":{\"href\":\"https://foreign.invalid/trips?pageToken=last%2Bpage\"}}}"):new JSONObject("{\"_embedded\":{\"trips\":[{\"distance\":7.3}]}}");
        },store);
        assertEquals(7.3,client.lastTrip(new StellantisClient.Vehicle("fixture","fixture-vin")).getDouble("distance"),0);assertEquals(2,urls.size());assertTrue(urls.get(1).startsWith("https://api.groupe-psa.com/connectedcar/v4/user/vehicles/fixture/trips?"));assertTrue(urls.get(1).contains("pageToken=last%2Bpage"));
        assertFalse(urls.get(0).contains("timestamps="));
    }
    @Test public void failedTripReportsHttpStatusAndSafeServiceCode() {
        String message=new StellantisClient.ApiException(400,false,"40001").getMessage();assertTrue(message.contains("HTTP 400"));assertTrue(message.contains("40001"));assertFalse(new StellantisClient.ApiException(500,false,"secret-token").getMessage().contains("secret-token"));
    }
}
