package de.stellantisapp;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** Fixed, local event text only. Never log raw replies, progress strings or credentials. */
final class ManualCommandLog {
    private final RemoteCommand command;
    private final Consumer<String> record;
    private final Set<String> phases=new HashSet<>();
    private int attempts;
    private boolean ended,confirmed;
    ManualCommandLog(RemoteCommand command,Consumer<String> record){this.command=command;this.record=record;}
    private void event(String de,String en){if(!ended)record.accept((AppText.english()?"Manual remote command – ":"Manueller Fernbefehl – ")+command.label()+": "+(AppText.english()?en:de));}
    synchronized int attempt(){return attempts;}
    synchronized void start(){event("Vom Benutzer bestätigt; wird vorbereitet.","Confirmed by the user; preparing.");}
    synchronized void sending(){attempts++;phases.clear();event("Sendeversuch "+attempts+": Vorbereitung begonnen; noch kein Befehl gesendet.","Send attempt "+attempts+": preparation started; no command sent yet.");}
    synchronized void progress(String text){
        String phase="";
        if(text.contains(AppText.text(": gesendet – Bestätigung abwarten …")))phase="sent";
        else if(text.contains(AppText.text("vom Fahrzeughersteller akzeptiert")))phase="accepted";
        else if(text.contains(AppText.text("an das Fahrzeug weitergeleitet")))phase="forwarded";
        else if(text.contains(AppText.text("Fahrzeug wird aufgeweckt")))phase="waking";
        if(phase.isEmpty()||!phases.add(phase))return;
        switch(phase){
            case "sent":event("Befehl gesendet; Bestätigung ausstehend.","Command sent; awaiting confirmation.");break;
            case "accepted":event("Vom Fahrzeughersteller akzeptiert.","Accepted by the vehicle manufacturer.");break;
            case "forwarded":event("An das Fahrzeug weitergeleitet.","Forwarded to the vehicle.");break;
            case "waking":event("Fahrzeug wird aufgeweckt.","Vehicle is waking up.");break;
        }
    }
    synchronized void reply(RemoteMqtt.Result result){
        if(result.completed){confirmed=true;event("Befehlsausführung bestätigt.","Command execution confirmed.");}
        else{
            if(!result.retryable){event("Keine automatische Wiederholung nach Ablehnung oder fehlgeschlagener Vorbereitung.","No automatic retry after rejection or failed preparation.");}
            String code=DiagnosticData.code(result.response);
            event("Versuch "+attempts+": nicht abschließend bestätigt."+(code.isEmpty()?"":" Dienstcode "+code+"."),"Attempt "+attempts+": not finally confirmed."+(code.isEmpty()?"":" Service code "+code+"."));
        }
    }
    synchronized void error(){event("Versuch "+attempts+": Senden oder Rückmeldung fehlgeschlagen.","Attempt "+attempts+": sending or receiving the reply failed.");}
    synchronized void finish(boolean completed){
        if(completed&&!confirmed)event("Gewünschter Zustand anhand aktueller Fahrzeugdaten bestätigt.","Desired state confirmed by current vehicle data.");
        else if(!completed)event("Vorgang ohne abschließende Bestätigung beendet. Bitte Fahrzeugstatus prüfen.","Operation ended without final confirmation. Check vehicle state.");
        ended=true;
    }
    synchronized void cancel(){event("Vorgang durch Schließen der App unterbrochen. Fahrzeugstatus prüfen.","Operation interrupted by closing the app. Check vehicle state.");ended=true;}
}
