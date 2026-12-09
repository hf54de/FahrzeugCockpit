package de.stellantisapp;

import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.UUID;
import java.util.function.Consumer;
import javax.net.ssl.*;

/** Foreground-only subscription to confirmed vehicle state; sends no vehicle command. */
final class RemoteEventConnection implements AutoCloseable {
    final String vehicle,token;
    private static final java.util.concurrent.ExecutorService CLOSER=java.util.concurrent.Executors.newSingleThreadExecutor(task->{Thread closer=new Thread(task,"Vehicle-live-close");closer.setDaemon(true);return closer;});
    private volatile boolean closed;
    private volatile Socket socket;
    private final Thread thread;
    RemoteEventConnection(String vin,String accessToken,Consumer<JSONObject> event,Consumer<String> status){
        vehicle=vin;token=accessToken;
        thread=new Thread(()->run(event,status),"Vehicle-live-status");thread.setDaemon(true);thread.start();
    }
    boolean active(){return !closed&&thread.isAlive();}
    private void run(Consumer<JSONObject> event,Consumer<String> status){
        status.accept(AppText.text("Live-Verbindung wird aufgebaut."));
        try(Socket tcp=new Socket()){
            socket=tcp;if(closed)return;tcp.connect(new InetSocketAddress("mwa.mpsa.com",8885),15000);
            try(SSLSocket tls=(SSLSocket)((SSLSocketFactory)SSLSocketFactory.getDefault()).createSocket(tcp,"mwa.mpsa.com",8885,true)){
                socket=tls;if(closed)return;SSLParameters settings=tls.getSSLParameters();settings.setEndpointIdentificationAlgorithm("HTTPS");tls.setSSLParameters(settings);tls.setSoTimeout(15000);tls.startHandshake();
                InputStream input=tls.getInputStream();OutputStream output=tls.getOutputStream();
                RemoteMqtt.packet(output,0x10,RemoteMqtt.connectBody(token));
                RemoteMqtt.requireAccepted(RemoteMqtt.read(input));
                ByteArrayOutputStream subscription=new ByteArrayOutputStream();subscription.write(0);subscription.write(1);RemoteMqtt.utf(subscription,"psa/RemoteServices/events/MPHRTServices/"+vehicle);subscription.write(0);RemoteMqtt.packet(output,0x82,subscription.toByteArray());
                tls.setSoTimeout(1500);long lastPing=System.currentTimeMillis();boolean receivedState=false;
                while(!closed){
                    RemoteMqtt.Frame frame=RemoteMqtt.read(input);
                    if(frame!=null&&frame.type==9){if(frame.payload.length<3||(frame.payload[2]&255)==128){status.accept(AppText.text("Live-Status wurde vom Fahrzeughersteller nicht freigegeben."));return;}status.accept(receivedState?AppText.text("Verbunden; Fahrzeugstatus empfangen."):AppText.text("Verbunden; warte auf neue Fahrzeugmeldung."));}
                    if(frame!=null&&frame.type==3){JSONObject payload=RemoteMqtt.published(frame);if(payload!=null&&vehicle.equalsIgnoreCase(payload.optString("vin"))){receivedState=true;event.accept(payload);}}
                    if(System.currentTimeMillis()-lastPing>30000){RemoteMqtt.packet(output,0xc0,new byte[0]);lastPing=System.currentTimeMillis();}
                }
            }
        }catch(Exception error){if(!closed)status.accept(AppText.text("Live-Status: ")+ConnectionFailure.describe(error));}finally{socket=null;}
    }
    static void closeOffThread(Socket current){
        if(current!=null)CLOSER.execute(()->{try{current.close();}catch(Exception ignored){}});
    }
    @Override public synchronized void close(){
        if(closed)return;
        closed=true;thread.interrupt();closeOffThread(socket);
    }
}
