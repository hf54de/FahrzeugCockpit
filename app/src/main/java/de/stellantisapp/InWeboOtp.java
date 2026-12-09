package de.stellantisapp;

import org.json.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** State is saved only through the encrypted remote-session store. No secret is logged. */
final class InWeboOtp {
    interface Exchange {JSONObject request(Map<String,String> parameters,boolean setup) throws Exception;}
    private static final String MAC="bb8e981582b0f31353108fb020bead1c";
    private final JSONObject state;
    private final Exchange exchange;
    InWeboOtp(JSONObject state,Exchange exchange){this.state=state;this.exchange=exchange;}
    static JSONObject initial(String device,String pin) throws Exception {
        if(!pin.matches("[0-9]{4,8}"))throw new IllegalArgumentException(AppText.text("Bitte die bestehende 4- bis 8-stellige PIN für die Fernsteuerung eingeben."));
        return new JSONObject().put("device",device).put("alea",OtpCrypto.hex(OtpCrypto.random(16))).put("pin",pin)
                .put("id","").put("sync","0").put("k0","").put("k1","").put("challenge","").put("action","");
    }
    JSONObject state(){return state;}
    private String s(String key){return state.optString(key,"");}
    private String serial(){return s("device")+"/_/"+s("alea");}
    private String kma() throws Exception {return OtpCrypto.hash(s("pin")+";"+serial()).substring(0,32);}
    private Map<String,String> base(String action,String mode){Map<String,String> map=new LinkedHashMap<>();map.put("action",action);map.put("mode",mode);map.put("id",s("id"));map.put("lastsync",s("sync"));map.put("version","Generator-1.0/0.2.11");map.put("macid",MAC);return map;}
    private void challengeResponse(Map<String,String> map) throws Exception {
        String prefix=s("challenge")+";"+s("k0")+";";
        map.put("R0",OtpCrypto.hash(prefix+serial()));map.put("R1",OtpCrypto.hash(prefix+s("k1")));
        map.put("R2",OtpCrypto.hash(prefix+("synchro".equals(s("action"))?s("pin"):"")));
    }
    private void check(JSONObject reply,String step,String sms) throws Exception {
        String error=reply.optString("err","");
        if(!"OK".equals(error)){
            String code=error.matches("[A-Z_]{2,40}(:[A-Z_]{2,40})?")&&!error.equals(sms)&&!error.contains(s("pin"))?error:AppText.text("UNBEKANNT");
            String message=error.contains("MAXNBTOOLS")?AppText.text("Der Fahrzeughersteller meldet zu viele registrierte Geräte oder SMS-Anforderungen. Bitte nicht mehrfach neu versuchen.")
                    :error.contains("BLOCKED")?AppText.text("Die Fernsteuerungsfreigabe wurde gesperrt. Bitte die PIN in MyOpel prüfen.")
                    :AppText.text("Der Fahrzeughersteller hat den Schritt „")+step+AppText.text("“ abgelehnt.");
            throw new IllegalArgumentException(message+AppText.text("\nSchritt: ")+step+AppText.text("\nDienstcode: ")+code);
        }
    }
    private void sync(JSONObject reply) throws Exception {
        for(String key:new String[]{"id","K","J"})if(!reply.optString(key,"").isEmpty())state.put(key.equals("id")?"id":key.toLowerCase(java.util.Locale.ROOT),reply.getString(key));
        byte[] key=OtpCrypto.unhex(kma());
        for(String name:new String[]{"K0","K1"})if(!reply.optString(name,"").isEmpty())state.put(name.toLowerCase(java.util.Locale.ROOT),OtpCrypto.hex(OtpCrypto.aes(key,OtpCrypto.unhex(reply.getString(name)),false)));
        if(!reply.optString("dK1","").isEmpty())state.put("k1",OtpCrypto.hash(s("k1")+";"+reply.getString("dK1")).substring(0,32));
        if(reply.has("s_n")){
            if(reply.has("Tsync"))state.put("sync",reply.optString("Tsync","0"));
            if(reply.has("s_id"))state.put("service",scalar(reply.opt("s_id")));
        }
    }
    private String scalar(Object value){if(value instanceof org.json.JSONArray)return ((org.json.JSONArray)value).optString(0,"");return value==null?"":value.toString();}
    void activate(String sms) throws Exception {
        if(!sms.matches("[A-Za-z0-9-]{4,32}"))throw new IllegalArgumentException(AppText.text("Bitte den SMS-Code eingeben."));
        Map<String,String> setup=base("ActionSetup","activate");setup.put("code",sms);JSONObject first=exchange.request(setup,true);check(first,AppText.text("SMS-Code prüfen (1/3)"),sms);
        state.put("kfact",first.getString("Kfact"));state.put("kiw",OtpCrypto.publicUnwrap(first.getString("Kiw"),s("kfact")));
        Map<String,String> finish=base("ActionFinalize","activate");finish.put("lang","fr");finish.put("ack","");finish.put("serial",serial());finish.put("code",sms);
        finish.put("Kma",OtpCrypto.encrypt(OtpCrypto.unhex(kma()),s("kiw")));finish.put("pin",OtpCrypto.encrypt(s("pin").getBytes(StandardCharsets.UTF_8),s("kiw")));
        finish.put("name","FahrzeugCockpit Android");challengeResponse(finish);JSONObject second=exchange.request(finish,false);check(second,AppText.text("Gerät und PIN registrieren (2/3)"),sms);sync(second);
        int count=second.optInt("ms_n",0);
        if(count>1)throw new IllegalArgumentException(AppText.text("Diese Fernsteuerungsregistrierung benötigt einen noch nicht unterstützten Mehrfachschlüssel."));
        if(count==1){
            state.put("challenge",second.getString("challenge"));state.put("action","synchro");
            String modulus=OtpCrypto.publicUnwrap(second.getString("ms_key"),s("kfact"));byte[] random=OtpCrypto.random(16);
            state.put("secret",OtpCrypto.hex(OtpCrypto.aes(OtpCrypto.unhex(kma()),random,true)));state.put("service",scalar(second.opt("s_id")));
            Map<String,String> ms=base("ActionFinalize","ms");ms.remove("version");ms.put("ms_id0",second.getString("ms_id"));ms.put("ms_val0",OtpCrypto.encrypt(random,modulus));ms.put("ms_n","1");challengeResponse(ms);
            JSONObject result=exchange.request(ms,false);check(result,AppText.text("Geräteschlüssel bestätigen (3/3)"),sms);sync(result);
        }
        if(s("secret").isEmpty()||s("service").isEmpty())throw new IllegalArgumentException(AppText.text("Der Fahrzeughersteller hat keine vollständige Fernsteuerungsfreigabe geliefert."));
        state.put("activated",true);
    }
    String nextCode() throws Exception {
        if(!state.optBoolean("activated"))throw new IllegalArgumentException(AppText.text("Fernsteuerung bitte zuerst aktivieren."));
        for(int attempt=0;attempt<2;attempt++){
            Map<String,String> setup=base("ActionSetup","otp");setup.put("sid",s("service"));JSONObject first=exchange.request(setup,true);check(first,AppText.text("Fernsteuerungscode vorbereiten"),null);state.put("challenge",first.getString("challenge"));
            Map<String,String> finish=base("ActionFinalize","otp");finish.put("lang","fr");finish.put("ack","");finish.put("keytype","0");finish.put("sid",s("service"));challengeResponse(finish);
            JSONObject result=exchange.request(finish,false);check(result,AppText.text("Fernsteuerungscode bestätigen"),null);sync(result);
            if(!result.has("defi"))throw new IllegalArgumentException(AppText.text("Der Fahrzeughersteller hat keinen Fernsteuerungs-Code geliefert."));
            state.put("defi",result.optString("defi"));
            if(!result.has("J"))return OtpCrypto.code(s("k1"),s("defi"),s("secret"));
        }
        throw new IllegalArgumentException(AppText.text("Die Fernsteuerung konnte nicht synchronisiert werden. Bitte später erneut versuchen."));
    }
}
