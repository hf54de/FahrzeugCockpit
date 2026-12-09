package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;

/** Keeps remote authorization separate from the existing read-only OAuth session. */
final class RemoteAuthorization {
    private static final String TOKEN="/connectedcar/v4/virtualkey/remoteaccess/token";
    private final StellantisClient client;
    private final StellantisClient.SessionStore store;
    private final InWeboOtp.Exchange exchange;
    RemoteAuthorization(StellantisClient client,StellantisClient.SessionStore store,InWeboOtp.Exchange exchange){this.client=client;this.store=store;this.exchange=exchange;}
    boolean enrolled() throws Exception {JSONObject state=store.read();return state!=null&&!state.optString("customer","").isEmpty()&&state.optJSONObject("otp")!=null&&state.getJSONObject("otp").optBoolean("activated");}
    void clear() throws Exception {store.clear();}
    void requestSms() throws Exception {
        JSONObject previous=store.read();
        if(previous!=null&&System.currentTimeMillis()-previous.optLong("sms_attempt_at",previous.optLong("sms_at",0))<60000)throw new IllegalArgumentException(AppText.text("Bitte vor einer weiteren SMS-Anforderung mindestens eine Minute warten."));
        Object reply=client.remoteRequest("GET","/applications/cvs/v4/mauv/car-associations",null);
        if(!(reply instanceof JSONArray)||((JSONArray)reply).length()==0)throw new IllegalArgumentException(AppText.text("Keine Fahrzeug-Zuordnung für die Fernsteuerung gefunden."));
        JSONObject association=((JSONArray)reply).getJSONObject(0);String customer=association.optString("customer","");
        if(customer.isEmpty())throw new IllegalArgumentException(AppText.text("Die Fahrzeug-Kundenzuordnung fehlt."));
        // Record the attempt before sending: network failures must not cause SMS loops.
        JSONObject pending=previous==null?new JSONObject():previous;
        pending.put("pending_customer",customer).put("sms_attempt_at",System.currentTimeMillis());
        pending.remove("sms_sent_at");
        if(!pending.has("customer"))pending.put("customer",customer);
        store.write(pending);
        client.remoteRequest("POST","/applications/cvs/v4/mobile/smsCode",null);
        pending.put("sms_sent_at",System.currentTimeMillis());store.write(pending);
    }
    boolean hasPendingSms() throws Exception {JSONObject state=store.read();return state!=null&&state.has("sms_sent_at")&&!enrolled()&&System.currentTimeMillis()-state.optLong("sms_sent_at",0)<10*60000;}
    void activate(String sms,String pin) throws Exception {
        JSONObject state=store.read();if(state==null||state.optString("customer","").isEmpty())throw new IllegalArgumentException(AppText.text("Bitte zuerst den SMS-Code anfordern."));
        // An accepted activation may already have consumed its SMS before the token request failed.
        if(enrolled()&&!state.has("pending_customer")){credentials();return;}
        JSONObject material=InWeboOtp.initial(client.remoteDeviceId(),pin);InWeboOtp otp=new InWeboOtp(material,exchange);otp.activate(sms);
        state.put("customer",state.optString("pending_customer",state.getString("customer"))).put("otp",material);
        state.remove("pending_customer");state.remove("access_token");state.remove("refresh_token");state.remove("expires_at");store.write(state);issueToken(state);
    }
    private JSONObject object(Object value) throws Exception {if(!(value instanceof JSONObject))throw new java.io.IOException(AppText.text("Unvollständige Fernsteuerungs-Antwort."));return (JSONObject)value;}
    private void persist(JSONObject state,JSONObject tokens) throws Exception {
        String access=tokens.getString("access_token"),refresh=tokens.optString("refresh_token",state.optString("refresh_token",""));long seconds=tokens.getLong("expires_in");
        if(access.isEmpty()||refresh.isEmpty()||seconds<=0||seconds>31536000)throw new java.io.IOException(AppText.text("Unvollständige Fernsteuerungs-Tokens."));
        state.put("access_token",access).put("refresh_token",refresh).put("expires_at",System.currentTimeMillis()+seconds*1000);
        if(tokens.has("refresh_token"))state.put("renew_otp_at",System.currentTimeMillis()+3L*86400000);
        store.write(state);
    }
    private void issueToken(JSONObject state) throws Exception {
        JSONArray attempts=state.optJSONArray("otp_attempts");JSONArray recent=new JSONArray();long now=System.currentTimeMillis();
        if(attempts!=null)for(int i=0;i<attempts.length();i++)if(now-attempts.optLong(i)<86400000)recent.put(attempts.getLong(i));
        if(recent.length()>=6)throw new IllegalArgumentException(AppText.text("Die tägliche Grenze für die Fernsteuerungserneuerung ist erreicht. Bitte später erneut versuchen."));
        recent.put(now);state.put("otp_attempts",recent);store.write(state);
        InWeboOtp otp=new InWeboOtp(state.getJSONObject("otp"),exchange);
        String code;
        try{code=otp.nextCode();}finally{state.put("otp",otp.state());store.write(state);}
        JSONObject result=object(client.remoteRequest("POST",TOKEN,new JSONObject().put("grant_type","password").put("password",code)));
        persist(state,result);
    }
    JSONObject credentials() throws Exception {
        JSONObject state=store.read();if(!enrolled())throw new IllegalArgumentException(AppText.text("Fernsteuerung bitte zuerst aktivieren."));
        if(state.optLong("expires_at",0)>System.currentTimeMillis()+60000)return state;
        if(!state.optString("refresh_token","").isEmpty()&&state.optLong("renew_otp_at",0)>System.currentTimeMillis()){
            try{
                JSONObject response=object(client.remoteRequest("POST",TOKEN,new JSONObject().put("grant_type","refresh_token").put("refresh_token",state.getString("refresh_token"))));
                persist(state,response);return store.read();
            }catch(StellantisClient.ApiException error){if(error.status!=400&&error.status!=401)throw error;}
        }
        issueToken(state);return store.read();
    }
}
