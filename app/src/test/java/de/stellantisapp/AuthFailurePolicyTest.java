package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class AuthFailurePolicyTest {
    private StellantisClient client(boolean saved,boolean unreadable){
        StellantisClient.SessionStore store=new StellantisClient.SessionStore(){
            public JSONObject read()throws Exception{if(unreadable)throw new java.security.GeneralSecurityException();return saved?new JSONObject():null;}
            public void write(JSONObject state){}public void clear(){}
        };
        return new StellantisClient(new JSONObject(),(method,url,headers)->{throw new AssertionError("No network in classification");},store);
    }
    @Test public void explicitRejectionsAreRecognized(){assertTrue(AuthFailurePolicy.authenticationRejected(new StellantisClient.ApiException(401,false)));assertTrue(AuthFailurePolicy.authenticationRejected(new StellantisClient.ApiException(400,true)));}
    @Test public void forbiddenRateLimitAndServerErrorsDoNotMeanExpired(){for(int status:new int[]{400,403,429,500,502,503})assertFalse(AuthFailurePolicy.authenticationRejected(new StellantisClient.ApiException(status,false)));}
    @Test public void networkTimeoutAndMisleadingTextNeverTriggerReauthentication(){assertFalse(AuthFailurePolicy.authenticationRejected(new java.net.SocketTimeoutException()));assertFalse(AuthFailurePolicy.authenticationRejected(new java.io.IOException("401 invalid_grant")));assertFalse(AuthFailurePolicy.authenticationRejected(new IllegalArgumentException("Bitte neu anmelden")));}
    @Test public void missingSessionHasAnExplicitSignal(){assertTrue(AuthFailurePolicy.authenticationRejected(new AuthenticationRequiredException()));assertFalse(AuthFailurePolicy.authenticationRejected(null));}
    @Test public void wrappedAuthenticationFailureIsRecognized(){assertTrue(AuthFailurePolicy.authenticationRejected(new Exception("wrapper",new StellantisClient.ApiException(401,false))));}
    @Test public void validMainSessionDoesNotGetReplacedByARemoteServiceRejection(){assertFalse(AuthFailurePolicy.expiredSession(client(true,false),new StellantisClient.ApiException(401,false)));}
    @Test public void rejectedAndClearedSessionRequiresLogin(){assertTrue(AuthFailurePolicy.expiredSession(client(false,false),new StellantisClient.ApiException(401,false)));assertTrue(AuthFailurePolicy.expiredSession(client(false,false),new StellantisClient.ApiException(400,true)));}
    @Test public void storageFailureAndNetworkFailureDoNotForceALogin(){assertFalse(AuthFailurePolicy.expiredSession(client(false,true),new StellantisClient.ApiException(401,false)));assertFalse(AuthFailurePolicy.expiredSession(client(false,false),new java.io.IOException()));}
}
