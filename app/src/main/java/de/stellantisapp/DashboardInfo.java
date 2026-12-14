package de.stellantisapp;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Compact display text only. Stored values and diagnostic exports are unchanged. */
final class DashboardInfo {
    private static String t(String de,String en){return AppText.english()?en:de;}
    static String date(long at){return at>0?Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(AppText.english()?"dd/MM HH:mm":"dd.MM. HH:mm",AppText.locale())):t("nicht verfügbar","not available");}
    static String date(String at){try{return date(Instant.parse(at).toEpochMilli());}catch(Exception ignored){return t("nicht verfügbar","not available");}}
    static String location(String at,double lat,double lon){
        String time;try{time=Instant.parse(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(AppText.english()?"dd/MM/yy HH:mm":"dd.MM.yy HH:mm",AppText.locale()));}catch(Exception ignored){time=t("Zeit unbekannt","time unknown");}
        return t("Standort: ","Location: ")+time+" · "+String.format(AppText.locale(),"%.5f / %.5f",lat,lon);
    }
    private static String live(String state){
        if(state.isEmpty())return t("noch nicht bestätigt","not confirmed yet");
        if(AppText.matches(state,"Verbunden; warte auf neue Fahrzeugmeldung."))return t("verbunden · wartet auf Fahrzeugmeldung","connected · waiting for vehicle data");
        if(AppText.matches(state,"Live-Verbindung wird aufgebaut."))return t("Verbindung wird aufgebaut","connecting");
        if(AppText.matches(state,"Verbunden; Fahrzeugstatus empfangen.")||AppText.matches(state,"Verbunden; Verriegelungsmeldung empfangen."))return t("verbunden","connected");
        if(AppText.matches(state,"Verbunden; Fahrzeugmeldung ohne eindeutigen Verriegelungswert empfangen."))return t("verbunden · Verriegelung unklar","connected · lock state unclear");
        if(AppText.matches(state,"Verbunden; Fahrzeugmeldung konnte nicht als neuer Status übernommen werden."))return t("verbunden · Meldung nicht übernommen","connected · event not accepted");
        return state;
    }
    static String text(VehicleSnapshot data,boolean remoteReady,String liveState,String transientInfo){
        List<String> lines=new ArrayList<>();
        lines.add(remoteReady?"Live: "+live(liveState):t("Fernsteuerung: nicht eingerichtet","Remote control: not set up"));
        String lock=data==null?"":data.locks;
        String state="Locked".equals(lock)||"SuperLocked".equals(lock)?t("verriegelt","locked"):"Unlocked".equals(lock)?t("entriegelt","unlocked"):t("unbekannt","unknown");
        lines.add(t("Verriegelung: ","Lock state: ")+state+(data!=null&&data.lockStateAt>0?" · "+date(data.lockStateAt):""));
        if(data!=null){
            lines.add(t("Fahrzeugdaten: ","Vehicle data: ")+date(data.updatedAt));
            if(data.receivedAt>0)lines.add(t("Letzter Abruf: ","Last fetch: ")+date(data.receivedAt)+(data.raw.optBoolean("_appCached")?t(" (gespeichert)"," (cached)"):""));
        }
        // Drop only duplicated standard fetch lines; retain failures, command feedback and warnings.
        for(String line:transientInfo.split("\n")){
            if(line.startsWith("Fahrzeugdaten:")||line.startsWith("Vehicle data:")||line.startsWith("Serverabfrage:")||line.startsWith("Server request:"))continue;
            if(!line.trim().isEmpty())lines.add(line);
        }
        return String.join("\n",lines);
    }
}
