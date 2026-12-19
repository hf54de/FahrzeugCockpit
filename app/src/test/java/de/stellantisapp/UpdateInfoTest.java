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
    @Test public void legacyManifestsWithoutNotesStillWork()throws Exception{
        UpdateInfo info=UpdateInfo.parse(manifest().toString());assertEquals("",info.notes(false));assertEquals("",info.notes(true));
    }
    @Test public void notesFollowSelectedLanguageAndPreserveGermanCharacters()throws Exception{
        JSONObject notes=new JSONObject().put("de",new org.json.JSONArray().put("Kurven verbessert.").put("Änderungen anzeigen.")).put("en",new org.json.JSONArray().put("Improved charts."));
        UpdateInfo info=UpdateInfo.parse(manifest().put("notes",notes).toString());
        assertEquals("• Kurven verbessert.\n• Änderungen anzeigen.",info.notes(false));assertEquals("• Improved charts.",info.notes(true));
    }
    @Test public void notesFallBackToTheAvailableLanguage()throws Exception{
        UpdateInfo info=UpdateInfo.parse(manifest().put("notes",new JSONObject().put("en",new org.json.JSONArray().put("Improved charts."))).toString());assertEquals("• Improved charts.",info.notes(false));
    }
    @Test public void malformedOptionalNotesDoNotBlockValidUpdates()throws Exception{
        UpdateInfo info=UpdateInfo.parse(manifest().put("notes",new JSONObject().put("de",new org.json.JSONArray().put(99).put("x".repeat(301)).put("Valid note."))).toString());
        assertEquals("• Valid note.",info.notes(false));
        assertEquals("",UpdateInfo.parse(manifest().put("notes","wrong format").toString()).notes(false));
    }
    @Test public void notesAreBoundedAndCannotInjectAdditionalLines()throws Exception{
        org.json.JSONArray lines=new org.json.JSONArray();for(int i=0;i<20;i++)lines.put("Line "+i+"\ncontinued");
        String note=UpdateInfo.parse(manifest().put("notes",new JSONObject().put("de",lines)).toString()).notes(false);
        assertEquals(5,note.split("\n").length);assertTrue(note.startsWith("• Line 0 continued"));assertFalse(note.contains("Line 5"));
    }
    @Test public void browserDownloadUsesOnlyTheFixedApkAddress()throws Exception{
        UpdateInfo info=UpdateInfo.parse(manifest().toString());
        assertEquals(UpdateInfo.APK_URL+"?sha="+HASH,info.downloadUrl());
        assertTrue(info.downloadUrl().startsWith("https://raw.githubusercontent.com/hf54de/FahrzeugCockpit/main/APK/FahrzeugCockpit.apk?sha="));
    }

    private JSONObject entry(long version,String topic,String key,String de,String en)throws Exception{return new JSONObject().put("versionCode",version).put("topic",topic).put("key",key).put("de",de).put("en",en);}
    @Test public void skippedVersionsAreGroupedAndRepeatedKeysUseLatestDescription()throws Exception{
        org.json.JSONArray history=new org.json.JSONArray().put(entry(30,"charging","curve","Alte Kurve","Old curve")).put(entry(31,"log","charge","Ladevorgänge","Charging sessions")).put(entry(32,"charging","curve","Neue Kurve","New curve")).put(entry(33,"charging","summary","Ladezuwachs","Charge increase")).put(entry(34,"controls","future","Zukunft","Future"));
        UpdateInfo info=UpdateInfo.parse(manifest().put("history",history).toString());
        assertEquals("• Laden und Verlauf: Neue Kurve; Ladezuwachs\n• Protokoll: Ladevorgänge",info.notes(29,false));
        assertEquals("• Charging and history: New curve; Charge increase",info.notes(31,true));
        assertEquals("• Laden und Verlauf: Ladezuwachs",info.notes(32,false));assertFalse(info.notes(29,false).contains("Zukunft"));
    }
    @Test public void invalidOptionalHistoryFallsBackToReviewedNotes()throws Exception{
        JSONObject input=manifest().put("notes",new JSONObject().put("de",new org.json.JSONArray().put("Übersicht")));
        assertEquals("• Übersicht",UpdateInfo.parse(input.put("history","wrong").toString()).notes(20,false));
        org.json.JSONArray bad=new org.json.JSONArray().put(entry(33,"log","bad","Bad\nInjected","Bad\nInjected")).put(entry(33,"unknown","topic","Text","Text"));
        assertEquals("• Übersicht",UpdateInfo.parse(input.put("history",bad).toString()).notes(20,false));
    }
    @Test public void historyTranslationFallbackAndInstalledBoundary()throws Exception{
        JSONObject input=manifest().put("history",new org.json.JSONArray().put(entry(33,"log","charge","","Charging sessions")));
        UpdateInfo info=UpdateInfo.parse(input.toString());assertEquals("• Protokoll: Charging sessions",info.notes(32,false));assertEquals("",info.notes(33,true));
    }

    @Test public void manySkippedChangesUseShortTopicSummary()throws Exception{
        org.json.JSONArray history=new org.json.JSONArray();for(int i=0;i<8;i++)history.put(entry(30+i%4,"connection","key-"+i,"Eine ausführliche Änderung am Verbindungsaufbau "+i,"A detailed connection change "+i));
        JSONObject input=manifest().put("history",history).put("summaries",new JSONObject().put("connection",new JSONObject().put("de","Stabilere Verbindung und klare Warnungen").put("en","More reliable connection and clearer warnings")));
        assertEquals("• Verbindung: Stabilere Verbindung und klare Warnungen",UpdateInfo.parse(input.toString()).notes(29,false));
        String recent=UpdateInfo.parse(input.toString()).notes(32,false);assertTrue(recent.contains("key-")==false);assertTrue(recent.contains("Änderung"));assertFalse(recent.contains("Stabilere"));
    }

}
