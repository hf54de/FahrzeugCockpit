package de.stellantisapp;

import org.json.JSONObject;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** A bounded manifest for the one designated APK; never accept arbitrary download addresses. */
final class UpdateInfo {
    static final String APK_URL="https://raw.githubusercontent.com/hf54de/FahrzeugCockpit/main/APK/FahrzeugCockpit.apk";
    static final String MANIFEST_URL="https://raw.githubusercontent.com/hf54de/FahrzeugCockpit/main/APK/version.json";
    final long code;final String name,sha256;
    private final String germanNotes,englishNotes;
    UpdateInfo(long code,String name,String sha256){this(code,name,sha256,"","");}
    private UpdateInfo(long code,String name,String sha256,String germanNotes,String englishNotes){this.code=code;this.name=name;this.sha256=sha256;this.germanNotes=germanNotes;this.englishNotes=englishNotes;}
    String notes(boolean english){String primary=english?englishNotes:germanNotes;return primary.isEmpty()?(english?germanNotes:englishNotes):primary;}
    private static String notes(JSONObject json,String language){
        JSONObject translations=json.optJSONObject("notes");org.json.JSONArray lines=translations==null?null:translations.optJSONArray(language);
        if(lines==null)return "";
        StringBuilder text=new StringBuilder();
        for(int i=0;i<Math.min(5,lines.length());i++){
            Object value=lines.opt(i);if(!(value instanceof String))continue;
            String line=((String)value).replaceAll("[\\p{Cntrl}]"," ").trim();if(line.isEmpty()||line.length()>300)continue;
            if(text.length()>0)text.append("\n");text.append("• ").append(line);
        }
        return text.toString();
    }
    static UpdateInfo parse(String text)throws Exception {
        if(text==null||text.length()>16384)throw new IOException("Invalid update manifest");
        JSONObject json=new JSONObject(text);
        Object rawCode=json.get("versionCode");String name=json.getString("versionName"),hash=json.getString("sha256");
        if(!(rawCode instanceof Number))throw new IOException("Invalid version code");
        long code=((Number)rawCode).longValue();
        if(code<1||code>2100000000||((Number)rawCode).doubleValue()!=code||!name.matches("[A-Za-z0-9._-]{1,40}")||!hash.matches("[a-fA-F0-9]{64}")||!APK_URL.equals(json.getString("apkUrl")))throw new IOException("Invalid update manifest");
        return new UpdateInfo(code,name,hash.toLowerCase(Locale.ROOT),notes(json,"de"),notes(json,"en"));
    }
    boolean newerThan(long installed){return code>installed;}
    String downloadUrl(){return APK_URL+"?sha="+sha256;}
    static String transfer(InputStream input,OutputStream output,long maximum,BooleanSupplier allowed)throws Exception {
        MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] buffer=new byte[16384];long total=0;int count;
        while((count=input.read(buffer))!=-1){
            if(!allowed.getAsBoolean())throw new InterruptedIOException("Update cancelled");
            total+=count;if(total>maximum)throw new IOException("Update too large");
            output.write(buffer,0,count);hash.update(buffer,0,count);
        }
        if(!allowed.getAsBoolean())throw new InterruptedIOException("Update cancelled");
        StringBuilder result=new StringBuilder();for(byte b:hash.digest())result.append(String.format(Locale.ROOT,"%02x",b&255));return result.toString();
    }
}
