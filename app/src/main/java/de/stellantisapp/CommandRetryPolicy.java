package de.stellantisapp;

import org.json.JSONObject;

final class CommandRetryPolicy {
    static boolean rejected(JSONObject response){String code=response.optString("return_code",response.optString("process_code",""));return "400".equals(code)||"113".equals(code);}
    static boolean retryable(Exception error){
        if(error instanceof RequestBackoff.PausedException||error instanceof AuthenticationRequiredException||error instanceof IllegalArgumentException||error instanceof javax.net.ssl.SSLHandshakeException||error instanceof javax.net.ssl.SSLPeerUnverifiedException)return false;
        if(error instanceof RemoteMqtt.ConnectionException&&((RemoteMqtt.ConnectionException)error).rejected)return false;
        if(error instanceof StellantisClient.ApiException){StellantisClient.ApiException api=(StellantisClient.ApiException)error;return !api.rejectedGrant&&!(api.status>=400&&api.status<500);}
        return true;
    }
    static boolean usable(RemoteCommand command,VehicleSnapshot state,long started,long now){return state!=null&&!state.raw.optBoolean("_appCached")&&state.receivedAt>=started&&state.receivedAt<=now+300000&&now-state.receivedAt<=120000&&RemoteCommandState.observedAfter(command,state,started,now);}
}
