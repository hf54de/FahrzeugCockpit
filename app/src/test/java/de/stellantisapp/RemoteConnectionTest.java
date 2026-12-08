package de.stellantisapp;

import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class RemoteConnectionTest {
    @Test public void connectUsesABrokerCompatibleIdentifierAndSeparateRemoteCredentials() throws Exception {
        for(int i=0;i<2;i++){
            DataInputStream input=new DataInputStream(new ByteArrayInputStream(RemoteMqtt.connectBody("synthetic-remote-token")));
            assertEquals("MQTT",input.readUTF());assertEquals(4,input.readUnsignedByte());assertEquals(0xc2,input.readUnsignedByte());assertEquals(120,input.readUnsignedShort());
            assertEquals("",input.readUTF());
            assertEquals("IMA_OAUTH_ACCESS_TOKEN",input.readUTF());assertEquals("synthetic-remote-token",input.readUTF());assertEquals(-1,input.read());
        }
    }
    @Test public void rejectedIdentifierAndCredentialsProduceDifferentSafeErrors() throws Exception {
        String[] expected={"Gerätekennung","nicht verfügbar","Zugangsdaten","nicht berechtigt"};
        for(int code=2;code<=5;code++)try{RemoteMqtt.requireAccepted(new RemoteMqtt.Frame(0x20,new byte[]{0,(byte)code}));fail();}
            catch(RemoteMqtt.ConnectionException error){assertTrue(error.getMessage().contains(expected[code-2]));assertTrue(error.getMessage().contains("MQTT "+code));}
        RemoteMqtt.requireAccepted(new RemoteMqtt.Frame(0x20,new byte[]{0,0}));
    }
    @Test public void timeoutAndMalformedReplyAreNotReportedAsRejectedCredentials() throws Exception {
        try{RemoteMqtt.requireAccepted(null);fail();}catch(RemoteMqtt.ConnectionException error){assertTrue(error.getMessage().contains("Zeitüberschreitung"));assertFalse(error.getMessage().contains("abgelehnt"));}
        try{RemoteMqtt.requireAccepted(new RemoteMqtt.Frame(0x30,new byte[]{0,0}));fail();}catch(RemoteMqtt.ConnectionException error){assertTrue(error.getMessage().contains("ungültige"));}
    }
    @Test public void networkDiagnosticsNeverIncludeRawExceptionDetails() {
        for(Exception error:new Exception[]{new java.net.SocketTimeoutException("secret URL"),new java.net.UnknownHostException("secret URL"),new javax.net.ssl.SSLHandshakeException("secret URL"),new IOException("secret URL")}){
            String safe=ConnectionFailure.describe(error);assertFalse(safe.contains("secret"));assertTrue(safe.contains("gespeichert"));
        }
    }
}
