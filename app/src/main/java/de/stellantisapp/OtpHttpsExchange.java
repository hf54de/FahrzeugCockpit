package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;
import java.io.StringReader;
import java.net.URL;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;

final class OtpHttpsExchange implements InWeboOtp.Exchange {
    @Override public JSONObject request(Map<String,String> parameters,boolean setup) throws Exception {
        StringBuilder url=new StringBuilder("https://otp.mpsa.com/iwws/MAC?");
        for(Map.Entry<String,String> entry:parameters.entrySet())url.append(StellantisClient.enc(entry.getKey())).append('=').append(StellantisClient.enc(entry.getValue())).append('&');
        HttpsURLConnection request=(HttpsURLConnection)new URL(url.toString()).openConnection();
        request.setConnectTimeout(15000);request.setReadTimeout(20000);request.setInstanceFollowRedirects(false);
        request.setRequestProperty("User-Agent","Dalvik/2.1.0 (Linux; U; Android 8.0.0; Android SDK built for x86_64 Build/OSR1.180418.004)");
        try{
            if(request.getResponseCode()!=200)throw new java.io.IOException(AppText.text("OTP-Dienst nicht erreichbar."));
            String xml=new String(VehicleMedia.read(request.getInputStream(),512*1024),java.nio.charset.StandardCharsets.UTF_8);
            return parse(xml,setup);
        }finally{request.disconnect();}
    }
    static JSONObject parse(String xml,boolean setup) throws Exception {
        if(xml.contains("<!DOCTYPE")||xml.contains("<!ENTITY"))throw new java.io.IOException(AppText.text("Ungültige OTP-Antwort."));
        XmlPullParser parser=XmlPullParserFactory.newInstance().newPullParser();parser.setInput(new StringReader(xml));
        JSONObject result=new JSONObject();String root=null,name=null;StringBuilder value=new StringBuilder();
        for(int event=parser.getEventType();event!=XmlPullParser.END_DOCUMENT;event=parser.next()){
            if(event==XmlPullParser.START_TAG){if(root==null)root=parser.getName();else{name=parser.getName();value.setLength(0);}}
            else if(event==XmlPullParser.TEXT&&name!=null)value.append(parser.getText());
            else if(event==XmlPullParser.END_TAG&&name!=null&&name.equals(parser.getName())){
                String text=value.toString().trim();Object previous=result.opt(name);
                if(previous==null)result.put(name,text);else if(previous instanceof JSONArray)((JSONArray)previous).put(text);else result.put(name,new JSONArray().put(previous).put(text));name=null;
            }
        }
        if(!(setup?"ActionSetup":"ActionFinalize").equals(root)||!result.has("err"))throw new java.io.IOException(AppText.text("Unvollständige OTP-Antwort."));
        return result;
    }
}
