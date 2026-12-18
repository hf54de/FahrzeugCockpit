package de.stellantisapp;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.UUID;
import java.util.function.Consumer;
import javax.net.ssl.*;

/** MQTT 3.1.1, QoS 0 as used by Stellantis; finite command connection, no automatic resend. */
final class RemoteMqtt {
    private final java.util.function.Consumer<RemoteCommand> transmitted;
    RemoteMqtt(){this(command->{});}
    RemoteMqtt(java.util.function.Consumer<RemoteCommand> transmitted){this.transmitted=transmitted;}
    RemoteMqtt(android.content.Context context,int attempt,boolean automatic){
        android.content.Context app=context.getApplicationContext();
        transmitted=command->{try{if(!new CommandJournal(app).transmitted(command,attempt,automatic))BackgroundTrace.add(app,DiagnosticData.text("Befehlszähler konnte nicht gespeichert werden; Tageszahl möglicherweise unvollständig.","Command counter could not be saved; daily count may be incomplete."));}catch(RuntimeException ignored){/* Never resend an already transmitted command due to telemetry. */}};
    }
    static final class Result {
        final boolean completed,retryable;final String message;final JSONObject response;
        Result(boolean completed,String message,JSONObject response){this(completed,message,response,!CommandRetryPolicy.rejected(response));}
        Result(boolean completed,String message,JSONObject response,boolean retryable){this.completed=completed;this.message=message;this.response=response;this.retryable=retryable;}
    }
    Result send(JSONObject credentials,StellantisClient.Vehicle vehicle,RemoteCommand command,VehicleSnapshot snapshot,Consumer<String> progress) throws Exception {
        return send(credentials,vehicle,command,snapshot,progress,()->true);
    }
    Result send(JSONObject credentials,StellantisClient.Vehicle vehicle,RemoteCommand command,VehicleSnapshot snapshot,Consumer<String> progress,java.util.function.BooleanSupplier allowed) throws Exception {
        if(!allowed.getAsBoolean())throw new java.io.InterruptedIOException(AppText.text("Ladeüberwachung beendet."));
        JSONObject parameters=command.parameters(snapshot);String customer=credentials.getString("customer"),token=credentials.getString("access_token");
        String correlation=UUID.randomUUID().toString().replace("-","")+DateTimeFormatter.ofPattern("yyyyMMddHHmmssSSS").withZone(java.time.ZoneOffset.UTC).format(Instant.now());
        JSONObject body=new JSONObject().put("access_token",token).put("customer_id",customer).put("correlation_id",correlation)
                .put("req_date",DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(java.time.ZoneOffset.UTC).format(Instant.now()))
                .put("vin",vehicle.vin).put("req_parameters",parameters);
        String topic="psa/RemoteServices/from/cid/"+customer+command.service;
        progress.accept(AppText.text("Sichere Fernsteuerungsverbindung aufbauen …"));
        Socket tcp=new Socket();try{tcp.connect(new InetSocketAddress("mwa.mpsa.com",8885),15000);
        try(SSLSocket socket=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(tcp,"mwa.mpsa.com",8885,true)){
            SSLParameters ssl=socket.getSSLParameters();ssl.setEndpointIdentificationAlgorithm("HTTPS");socket.setSSLParameters(ssl);socket.setSoTimeout(15000);socket.startHandshake();
            InputStream input=socket.getInputStream();OutputStream output=socket.getOutputStream();
            packet(output,0x10,connectBody(token));
            requireAccepted(read(input));
            progress.accept(command.label()+AppText.text(": Verbindung hergestellt – Rückkanal anmelden …"));
            ByteArrayOutputStream subscribe=new ByteArrayOutputStream();subscribe.write(0);subscribe.write(1);utf(subscribe,"psa/RemoteServices/to/cid/"+customer+"/#");subscribe.write(0);packet(output,0x82,subscribe.toByteArray());
            Frame sub=read(input);long subscribeDeadline=System.currentTimeMillis()+15000;
            while(sub!=null&&sub.type==3&&System.currentTimeMillis()<subscribeDeadline)sub=read(input);
            if(sub==null||sub.type!=9||sub.payload.length<3||(sub.payload[2]&255)==128)throw new ConnectionException(AppText.text("Fernsteuerung: Der Rückkanal wurde nicht freigegeben."),sub!=null&&sub.type==9&&sub.payload.length>=3&&(sub.payload[2]&255)==128);
            if(!allowed.getAsBoolean())throw new java.io.InterruptedIOException(AppText.text("Ladeüberwachung beendet."));
            ByteArrayOutputStream publish=new ByteArrayOutputStream();utf(publish,topic);publish.write(body.toString().getBytes(StandardCharsets.UTF_8));publishCommand(output,publish.toByteArray(),command);
            progress.accept(command.label()+AppText.text(": gesendet – Bestätigung abwarten …"));socket.setSoTimeout(1500);
            long deadline=System.currentTimeMillis()+60000,lastPing=System.currentTimeMillis();
            while(System.currentTimeMillis()<deadline){
                if(!allowed.getAsBoolean())throw new java.io.InterruptedIOException(AppText.text("Fernbefehl beendet."));
                Frame frame=read(input);
                if(frame==null){if(System.currentTimeMillis()-lastPing>20000){packet(output,0xc0,new byte[0]);lastPing=System.currentTimeMillis();}continue;}
                if(frame.type!=3)continue;
                JSONObject response=published(frame);
                if(response==null||!correlation.equals(response.optString("correlation_id")))continue;
                String code=response.optString("return_code",response.optString("process_code",""));
                if(code.equals("900")||code.equals("901")||code.equals("903")){progress.accept(command.label()+": "+(code.equals("900")?AppText.text("vom Fahrzeughersteller akzeptiert"):code.equals("903")?AppText.text("an das Fahrzeug weitergeleitet"):AppText.text("Fahrzeug wird aufgeweckt"))+" …");continue;}
                if(code.equals("0")||code.equals("1"))return new Result(true,command.label()+AppText.text(": bestätigt"),response);
                if(!code.isEmpty())return new Result(false,command.label()+": "+("400".equals(code)&&"[authorization.denied.cvs.response.no.matching.service.key]".equals(response.optString("reason"))?AppText.text("Dieser Fahrzeugdienst ist für die Freigabe nicht verfügbar"):failure(code)),response);
            }
            return new Result(false,command.label()+AppText.text(": gesendet, aber noch nicht abschließend bestätigt"),new JSONObject());
        }}finally{tcp.close();}
    }
    void publishCommand(OutputStream output,byte[] payload,RemoteCommand command)throws IOException{
        packet(output,0x30,payload);transmitted.accept(command);
    }
    static byte[] connectBody(String token) throws IOException {
        // Match Paho's MQTT 3.1.1 default used by the HA integration: broker-assigned ID, clean session.
        String id="";
        ByteArrayOutputStream connect=new ByteArrayOutputStream();utf(connect,"MQTT");connect.write(4);connect.write(0xc2);connect.write(0);connect.write(120);
        utf(connect,id);utf(connect,"IMA_OAUTH_ACCESS_TOKEN");utf(connect,token);return connect.toByteArray();
    }
    static final class ConnectionException extends IOException {final boolean rejected;ConnectionException(String message){this(message,false);}ConnectionException(String message,boolean rejected){super(message);this.rejected=rejected;}}
    static void requireAccepted(Frame ack) throws ConnectionException {
        if(ack==null)throw new ConnectionException(AppText.text("Live-/Fernsteuerungsverbindung: keine Antwort auf die Anmeldung (Zeitüberschreitung)."));
        if(ack.type!=2||ack.flags!=0||ack.payload.length!=2)throw new ConnectionException(AppText.text("Live-/Fernsteuerungsverbindung: ungültige Anmeldeantwort."));
        int code=ack.payload[1]&255;
        switch(code){case 0:return;
            case 1:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsanmeldung abgelehnt: Protokollversion nicht unterstützt (MQTT 1)."),true);
            case 2:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsanmeldung abgelehnt: Gerätekennung nicht akzeptiert (MQTT 2)."),true);
            case 3:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsanmeldung abgelehnt: Dienst nicht verfügbar (MQTT 3)."),true);
            case 4:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsanmeldung abgelehnt: Verbindungs-Zugangsdaten nicht akzeptiert (MQTT 4)."),true);
            case 5:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsanmeldung abgelehnt: Zugriff nicht berechtigt (MQTT 5)."),true);
            default:throw new ConnectionException(AppText.text("Live-/Fernsteuerungsverbindung: unbekannte Anmeldeantwort."),true);
        }
    }
    private static String failure(String code){
        switch(code){case "300":return AppText.text("Fahrzeug antwortet nicht");case "400":return AppText.text("Berechtigung oder Fahrzeugdienst wurde abgelehnt");case "500":return AppText.text("Der Fahrzeughersteller meldet einen Fehler");case "113":return AppText.text("Fahrzeugzuordnung wurde abgelehnt");default:return AppText.text("vom Fahrzeughersteller nicht ausgeführt (Status ")+code+")";}
    }
    static JSONObject published(Frame frame) throws Exception {
        if(frame.type!=3||frame.payload.length<2)return null;
        int topicLength=((frame.payload[0]&255)<<8)|(frame.payload[1]&255),offset=2+topicLength,qos=(frame.flags>>1)&3;
        if(qos>0)offset+=2;if(offset>=frame.payload.length)return null;
        return new JSONObject(new String(frame.payload,offset,frame.payload.length-offset,StandardCharsets.UTF_8));
    }
    static void utf(OutputStream output,String value) throws IOException {
        byte[] bytes=value.getBytes(StandardCharsets.UTF_8);if(bytes.length>65535)throw new IOException(AppText.text("MQTT-Feld zu lang."));output.write(bytes.length>>8);output.write(bytes.length&255);output.write(bytes);
    }
    static void packet(OutputStream output,int header,byte[] bytes) throws IOException {
        output.write(header);int remaining=bytes.length;do{int digit=remaining%128;remaining/=128;if(remaining>0)digit|=128;output.write(digit);}while(remaining>0);output.write(bytes);output.flush();
    }
    static final class Frame {final int type,flags;final byte[] payload;Frame(int header,byte[] payload){type=header>>4;flags=header&15;this.payload=payload;}}
    static Frame read(InputStream input) throws IOException {
        int header;try{header=input.read();}catch(SocketTimeoutException timeout){return null;}
        if(header<0)throw new EOFException(AppText.text("MQTT-Verbindung beendet."));
        int length=0,multiplier=1;for(int i=0;i<4;i++){
            int digit=input.read();if(digit<0)throw new EOFException();length+=(digit&127)*multiplier;
            if((digit&128)==0){if(length>1024*1024)throw new IOException(AppText.text("MQTT-Antwort zu groß."));byte[] body=new byte[length];new DataInputStream(input).readFully(body);return new Frame(header,body);}multiplier*=128;
        }throw new IOException(AppText.text("Ungültige MQTT-Antwort."));
    }
}
