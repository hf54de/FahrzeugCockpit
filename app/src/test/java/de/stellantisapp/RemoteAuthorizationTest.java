package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.util.Map;
import static org.junit.Assert.*;

public class RemoteAuthorizationTest {
    static class Store implements StellantisClient.SessionStore {
        String data;public JSONObject read() throws Exception{return data==null?null:new JSONObject(data);}public void write(JSONObject value){data=value.toString();}public void clear(){data=null;}
    }
    static class Server implements StellantisClient.Transport {
        int sms,refresh,interactive;boolean failSms;
        public JSONObject request(String method,String url,Map<String,String> headers){throw new AssertionError("Unexpected OAuth login");}
        @Override public Object value(String method,String url,Map<String,String> headers,JSONObject body) throws Exception {
            assertEquals("Bearer fixture-access-token-123456789",headers.get("Authorization"));
            if(url.contains("car-associations")){assertEquals("1234",headers.get("x-transaction-id"));return new JSONArray().put(new JSONObject().put("customer","fixture-customer"));}
            if(url.contains("smsCode")){sms++;if(failSms)throw new StellantisClient.ApiException(403,false);return new JSONObject();}
            if(url.contains("remoteaccess/token")){
                if("refresh_token".equals(body.getString("grant_type")))refresh++;else {interactive++;assertFalse(body.getString("password").isEmpty());}
                return new JSONObject().put("access_token","fixture-remote-access").put("refresh_token","fixture-remote-refresh-"+refresh).put("expires_in",3600);
            }throw new AssertionError("Unexpected endpoint");
        }
    }
    private StellantisClient client(Server server,Store store) throws Exception {
        store.write(new JSONObject().put("access_token","fixture-access-token-123456789").put("refresh_token","reader-refresh").put("country","DE").put("expires_at",System.currentTimeMillis()+3600000));
        return new StellantisClient(new JSONObject("{\"realm\":\"fixture\",\"configs\":{\"DE\":{\"client_id\":\"fixture\",\"locale\":\"de-DE\"}}}"),server,store);
    }
    @Test public void smsIsRequestedOnceAndEnrollmentPersistsWithoutReaderLogout() throws Exception {
        Server server=new Server();Store reader=new Store(),state=new Store();OtpProtocolFixture otp=new OtpProtocolFixture();RemoteAuthorization auth=new RemoteAuthorization(client(server,reader),state,otp);
        auth.requestSms();assertEquals(1,server.sms);assertTrue(auth.hasPendingSms());
        try{auth.requestSms();fail();}catch(IllegalArgumentException expected){assertEquals(1,server.sms);}
        auth.activate("fixture-sms","1234");assertTrue(auth.enrolled());assertEquals(1,server.interactive);assertEquals("reader-refresh",reader.read().getString("refresh_token"));
        assertEquals("fixture-remote-access",auth.credentials().getString("access_token"));assertEquals(1,server.sms);assertEquals(1,otp.otpCalls);
    }
    @Test public void expiredRemoteAccessRotatesRefreshTokenWithoutSmsOrNewOtp() throws Exception {
        Server server=new Server();Store reader=new Store(),state=new Store();OtpProtocolFixture otp=new OtpProtocolFixture();RemoteAuthorization auth=new RemoteAuthorization(client(server,reader),state,otp);
        auth.requestSms();auth.activate("fixture-sms","1234");JSONObject expired=state.read();expired.put("expires_at",0);state.write(expired);
        assertEquals("fixture-remote-refresh-1",auth.credentials().getString("refresh_token"));assertEquals(1,server.refresh);assertEquals(1,server.sms);assertEquals(1,otp.otpCalls);
    }
    @Test public void pendingReenrollmentKeepsExistingAuthorizationUntilSuccess() throws Exception {
        Server server=new Server();Store reader=new Store(),state=new Store();RemoteAuthorization auth=new RemoteAuthorization(client(server,reader),state,new OtpProtocolFixture());
        auth.requestSms();auth.activate("fixture-sms","1234");JSONObject old=state.read();old.put("sms_attempt_at",0);state.write(old);auth.requestSms();
        assertTrue(auth.enrolled());assertEquals("fixture-remote-refresh-0",state.read().getString("refresh_token"));
        try{auth.activate("fixture-sms","9999");fail();}catch(IllegalArgumentException expected){assertTrue(auth.enrolled());assertEquals("fixture-remote-refresh-0",state.read().getString("refresh_token"));}
    }
    @Test public void failedSmsIsNotTreatedAsSentButStillHasCooldown() throws Exception {
        Server server=new Server();server.failSms=true;Store reader=new Store(),state=new Store();RemoteAuthorization auth=new RemoteAuthorization(client(server,reader),state,new OtpProtocolFixture());
        try{auth.requestSms();fail();}catch(StellantisClient.ApiException expected){assertEquals(403,expected.status);}
        assertFalse(auth.hasPendingSms());assertTrue(reader.read()!=null);
        try{auth.requestSms();fail();}catch(IllegalArgumentException expected){assertEquals(1,server.sms);}
    }
}
