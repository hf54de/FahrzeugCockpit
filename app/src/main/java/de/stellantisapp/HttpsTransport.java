package de.stellantisapp;

import org.json.JSONObject;
import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.util.Map;
import javax.net.ssl.HttpsURLConnection;

final class HttpsTransport implements StellantisClient.Transport {
    private final Context app;
    private final RequestBackoff backoff;
    HttpsTransport(Context context){app=context.getApplicationContext();backoff=new RequestBackoff(app);}
    @Override public JSONObject request(String method, String url, Map<String, String> headers) throws Exception {
        Object reply=value(method,url,headers,null);
        if(!(reply instanceof JSONObject))throw new Exception(AppText.text("Unerwartete Herstellerantwort."));
        return (JSONObject)reply;
    }
    @Override public Object value(String method,String url,Map<String,String> headers,JSONObject body) throws Exception {
        backoff.check();
        long started=android.os.SystemClock.elapsedRealtime();
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(20000);
            connection.setReadTimeout(30000);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod(method);
            connection.setRequestProperty("User-Agent", "okhttp/4.8.0");
            for (Map.Entry<String, String> header : headers.entrySet()) connection.setRequestProperty(header.getKey(), header.getValue());
            if ("POST".equals(method)) {
                byte[] bytes=body==null?new byte[0]:body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(bytes.length);
                try(java.io.OutputStream output=connection.getOutputStream()){output.write(bytes);}
            }
            int status = connection.getResponseCode();
            backoff.response(status,connection.getHeaderField("Retry-After"));
            if(status==429||status>=500&&status<=599){
                android.content.SharedPreferences state=app.getSharedPreferences("manufacturer_requests",Context.MODE_PRIVATE);
                long until=state.getLong("until",0);long minutes=Math.max(0,Math.round((until-System.currentTimeMillis())/60000.0));
                if(minutes>0)BackgroundTrace.failure(app,"backoff",Long.toString(minutes),DiagnosticData.text("Abrufpause: etwa ","Request cooldown: about ")+minutes+DiagnosticData.text(" Minuten; Hintergrundaufzeichnung bleibt eingeschaltet."," minutes; background recording stays enabled."));
            }
            if(status<200||status>=300)BackgroundTrace.failure(app,"http",Integer.toString(status),DiagnosticData.text("Herstellerantwort: HTTP ","Manufacturer response: HTTP ")+status+".");
            InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
            Object response;
            try {
                String text = readLimited(stream);
                response = text.trim().isEmpty()?new JSONObject():new org.json.JSONTokener(text).nextValue();
            } catch (Exception e) {
                if (status < 200 || status >= 300) throw new StellantisClient.ApiException(status, false);
                if(e instanceof java.io.IOException)throw e;
                throw new Exception(AppText.text("Der Fahrzeughersteller hat eine unlesbare Antwort geliefert."));
            }
            if (status < 200 || status >= 300) {
                String error = response instanceof JSONObject ? ((JSONObject)response).optString("error") : "";
                String serviceCode=response instanceof JSONObject?((JSONObject)response).optString("code",""):"";
                throw new StellantisClient.ApiException(status, "invalid_grant".equals(error),serviceCode);
            }
            return response;
        } catch(Exception error){try{backoff.failed(error);}catch(RuntimeException ignored){}throw error;
        } finally { connection.disconnect();long elapsed=android.os.SystemClock.elapsedRealtime()-started;if(elapsed>=10000)try{BackgroundTrace.add(app,RequestTiming.slow(url,elapsed));}catch(RuntimeException ignored){/* Diagnostics must not change the request result. */} }
    }
    private static String readLimited(InputStream stream) throws Exception {
        if (stream == null) return "";
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) {
                if (output.size() + length > 2 * 1024 * 1024) throw new Exception(AppText.text("Antwort zu groß."));
                output.write(buffer, 0, length);
            }
            return output.toString("UTF-8");
        }
    }
}
