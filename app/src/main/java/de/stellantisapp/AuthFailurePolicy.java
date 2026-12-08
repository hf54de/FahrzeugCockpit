package de.stellantisapp;

/** Only explicit authentication failures count; never infer expiry from an error message. */
final class AuthFailurePolicy {
    static boolean expiredSession(StellantisClient client,Throwable error){
        if(!authenticationRejected(error))return false;
        try{return !client.hasSession();}catch(Exception unreadable){return false;}
    }
    static boolean authenticationRejected(Throwable error){
        for(int i=0;error!=null&&i<8;i++){
            if(error instanceof AuthenticationRequiredException)return true;
            if(error instanceof StellantisClient.ApiException){StellantisClient.ApiException api=(StellantisClient.ApiException)error;if(api.status==401||api.rejectedGrant)return true;}
            Throwable cause=error.getCause();if(cause==error)break;error=cause;
        }
        return false;
    }
}
