package de.stellantisapp;

import org.junit.Test;
import org.json.JSONObject;
import java.io.*;
import static org.junit.Assert.*;

public class UpdateInfoTest {
    private static final String HASH="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private JSONObject manifest()throws Exception{return new JSONObject().put("versionCode",33).put("versionName","0.4.15").put("apkUrl",UpdateInfo.APK_URL).put("sha256",HASH);}
    private void invalid(JSONObject value)throws Exception {try{UpdateInfo.parse(value.toString());fail("Invalid manifest accepted");}catch(IOException expected){}}
    @Test public void comparesNumericVersionCodesAndNeverDowngrades()throws Exception {
        UpdateInfo info=UpdateInfo.parse(manifest().toString());assertTrue(info.newerThan(32));assertFalse(info.newerThan(33));assertFalse(info.newerThan(34));
        assertEquals("0.4.15",info.name);
    }
    @Test public void rejectsArbitraryDownloadLocations()throws Exception {
        for(String url:new String[]{"http://raw.githubusercontent.com/hf54de/FahrzeugCockpit/main/APK/FahrzeugCockpit.apk","https://example.com/update.apk",UpdateInfo.APK_URL+"?redirect=1","https://raw.githubusercontent.com/other/repo/main/app.apk"})invalid(manifest().put("apkUrl",url));
    }
    @Test public void rejectsInvalidCodes()throws Exception {for(Object value:new Object[]{0,-1,2100000001L,33.5,"33"})invalid(manifest().put("versionCode",value));}
    @Test public void rejectsInvalidVersionNameAndChecksum()throws Exception {
        invalid(manifest().put("versionName",""));invalid(manifest().put("versionName","<b>0.4.15</b>"));invalid(manifest().put("sha256","abc"));invalid(manifest().put("sha256","z".repeat(64)));
    }
    @Test public void acceptsUppercaseChecksumsAndNormalizesThem()throws Exception {assertEquals(HASH,UpdateInfo.parse(manifest().put("sha256",HASH.toUpperCase(java.util.Locale.ROOT)).toString()).sha256);}
    @Test public void downloadHashCoversExactlyTheWrittenBytes()throws Exception {
        ByteArrayOutputStream output=new ByteArrayOutputStream();String hash=UpdateInfo.transfer(new ByteArrayInputStream(new byte[]{97,98,99}),output,3,()->true);assertEquals(HASH,hash);assertArrayEquals(new byte[]{97,98,99},output.toByteArray());
    }
    @Test public void boundsDownloadsBeforeWritingOversizedData()throws Exception {
        ByteArrayOutputStream output=new ByteArrayOutputStream();try{UpdateInfo.transfer(new ByteArrayInputStream(new byte[4]),output,3,()->true);fail();}catch(IOException expected){assertEquals(0,output.size());}
    }
    @Test public void cancellationDoesNotReturnACompletedDownload()throws Exception {try{UpdateInfo.transfer(new ByteArrayInputStream(new byte[3]),new ByteArrayOutputStream(),3,()->false);fail();}catch(InterruptedIOException expected){}}
    @Test public void boundsManifestSize()throws Exception {try{UpdateInfo.parse(" ".repeat(16385));fail();}catch(IOException expected){}}
}
