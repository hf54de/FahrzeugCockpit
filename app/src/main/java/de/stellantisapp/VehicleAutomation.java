package de.stellantisapp;

import android.content.Context;
import java.util.function.BooleanSupplier;

final class VehicleAutomation {
    static void evaluate(Context context,RemoteAuthorization remote,StellantisClient.Vehicle vehicle,VehicleSnapshot fresh,BooleanSupplier allowed){
        BackgroundSettings settings=new BackgroundSettings(context);long now=System.currentTimeMillis();String id=vehicle.id;
        if(!settings.automatic(id)||!settings.selected(id)||!allowed.getAsBoolean())return;
        boolean attempted=settings.prefs.getBoolean("attempt_"+id,false);
        long previousSource=attempted?settings.prefs.getLong("attempt_source_"+id,Long.MIN_VALUE):Long.MIN_VALUE;
        if(ChargeLimitPolicy.endedAfter(fresh,now,previousSource)){
            if(attempted){settings.resetAttempts(id);settings.status(id,AppText.text("Ladeende bestätigt. Weitere Stoppversuche sind nicht nötig."));BackgroundTrace.add(context,AppText.text("Ladeautomatik: aktuelles Ladeende bestätigt; Wiederholungen beendet."));}
            return;
        }
        if(settings.stopFailed(id))return;
        if(!ChargeLimitPolicy.fresh(fresh,now)){settings.status(id,AppText.text("Warte auf aktuelle, datierte Ladewerte."));return;}
        int target=settings.limit(id);
        // A legacy attempt cannot safely be classified as failed; rearm on a new session or explicit activation.
        int count=attempted?settings.prefs.getInt("attempt_count_"+id,StopRetryPolicy.MAX_ATTEMPTS):0;
        if(!StopRetryPolicy.ready(fresh,target,now,count,settings.prefs.getLong("attempt_due_"+id,0),settings.prefs.getLong("attempt_at_"+id,0),previousSource,settings.prefs.getBoolean("attempt_done_"+id,false)))return;
        long generation=settings.prefs.getLong("attempt_generation_"+id,0);
        BooleanSupplier permitted=()->allowed.getAsBoolean()&&generation==settings.prefs.getLong("attempt_generation_"+id,0)&&settings.automatic(id)&&settings.selected(id)&&settings.limit(id)==target;
        if(!permitted.getAsBoolean())return;
        int attempt=count+1;
        // Commit before any credentials/network operation so restarts cannot reset the maximum.
        if(!settings.prefs.edit().putBoolean("attempt_"+id,true).putInt("attempt_count_"+id,attempt).putLong("attempt_at_"+id,now).putLong("attempt_due_"+id,now+StopRetryPolicy.DELAY).putLong("attempt_source_"+id,java.time.Instant.parse(fresh.updatedAt).toEpochMilli()).putBoolean("attempt_done_"+id,false).commit()){
            settings.status(id,AppText.text("Ladestopp nicht gesendet: Versuchszähler konnte nicht gespeichert werden."));ChargingMonitor.automationNotice(context,AppText.text("Ladestopp konnte nicht vorbereitet werden. Bitte Fahrzeugstatus prüfen."));return;
        }
        String prefix=AppText.text("Automatischer Ladestopp · Versuch ")+attempt+"/"+StopRetryPolicy.MAX_ATTEMPTS+": ";
        settings.status(id,prefix+AppText.text("wird gesendet …"));BackgroundTrace.add(context,AppText.text("Automatischer Ladestopp: Versuch ")+attempt+"/"+StopRetryPolicy.MAX_ATTEMPTS+AppText.text(", Ziel ")+target+" %.");
        String failure;
        try{
            if(!remote.enrolled())throw new IllegalStateException();
            RemoteCommand.CHARGE_STOP.parameters(fresh);
            org.json.JSONObject credentials=remote.credentials();
            if(!permitted.getAsBoolean())return;
            if(!ChargeLimitPolicy.shouldStop(fresh,target,System.currentTimeMillis())){retry(context,settings,id,attempt,prefix,AppText.text("Ladewerte inzwischen zu alt; vor dem nächsten Versuch neu abrufen"),permitted);return;}
            RemoteMqtt.Result result=new RemoteMqtt().send(credentials,vehicle,RemoteCommand.CHARGE_STOP,fresh,text->{if(permitted.getAsBoolean()){settings.status(id,prefix+text);if(text.contains(AppText.text(": gesendet – Bestätigung abwarten …")))BackgroundTrace.add(context,AppText.english()?"Automatic charge stop: command transmitted; awaiting confirmation.":"Automatischer Ladestopp: Befehl gesendet; Bestätigung ausstehend.");}},permitted);
            if(!permitted.getAsBoolean())return;
            if(result.completed){
                settings.prefs.edit().putBoolean("attempt_done_"+id,true).apply();settings.status(id,prefix+AppText.text("bestätigt."));BackgroundTrace.add(context,AppText.text("Automatischer Ladestopp: Versuch ")+attempt+AppText.text(" bestätigt."));return;
            }
            failure=result.message;
            if(!result.retryable){halt(context,settings,id,prefix+failure,permitted);return;}
            String code=result.response.optString("return_code",result.response.optString("process_code",""));
            BackgroundTrace.add(context,AppText.text("Automatischer Ladestopp: Versuch ")+attempt+AppText.text(" nicht bestätigt")+(code.matches("[A-Za-z0-9._-]{1,20}")?AppText.text("; Dienststatus ")+code:"")+".");
        }catch(Exception error){
            if(!permitted.getAsBoolean())return;
            failure=AppText.text("Senden oder Bestätigung fehlgeschlagen");
            if(!CommandRetryPolicy.retryable(error)){halt(context,settings,id,prefix+failure,permitted);return;}
            BackgroundTrace.add(context,AppText.text("Automatischer Ladestopp: Versuch ")+attempt+AppText.text(" fehlgeschlagen (")+error.getClass().getSimpleName()+").");
        }
        retry(context,settings,id,attempt,prefix,failure,permitted);
    }
    private static void halt(Context context,BackgroundSettings settings,String id,String message,BooleanSupplier permitted){
        if(!permitted.getAsBoolean())return;
        String text=message+(AppText.english()?". No further attempts; minute monitoring stopped. Check charging manually.":". Keine weiteren Versuche; Minutenüberwachung beendet. Bitte Laden manuell prüfen.");
        settings.pauseAfterFailedStop(id,text);ChargingMonitor.pauseAfterFailedStop(context,id);BackgroundTrace.add(context,text);ChargingMonitor.automationNotice(context,text);
    }
    private static void retry(Context context,BackgroundSettings settings,String id,int attempt,String prefix,String failure,BooleanSupplier permitted){
        if(!permitted.getAsBoolean())return;
        if(attempt>=StopRetryPolicy.MAX_ATTEMPTS){
            settings.pauseAfterFailedStop(id,prefix+failure+AppText.text(". Keine weiteren Versuche; Minutenüberwachung beendet. Bitte manuell prüfen."));
            ChargingMonitor.pauseAfterFailedStop(context,id);
            BackgroundTrace.add(context,AppText.text("Minutenüberwachung nach drei erfolglosen oder unbestätigten Ladestoppversuchen beendet. Hintergrundaufzeichnung bleibt aktiviert."));
            ChargingMonitor.automationNotice(context,AppText.text("Automatischer Ladestopp nach drei Versuchen nicht bestätigt. Bitte prüfen und gegebenenfalls manuell stoppen. Die Minutenüberwachung wurde beendet."));return;
        }
        long due=System.currentTimeMillis()+StopRetryPolicy.DELAY;
        settings.prefs.edit().putLong("attempt_due_"+id,due).apply();
        settings.status(id,prefix+failure+AppText.text(". Nächste Prüfung in etwa einer Minute."));
        BackgroundTrace.add(context,AppText.text("Automatischer Ladestopp: erneute Prüfung mit frischen Ladewerten in etwa einer Minute vorgesehen."));
        ChargingMonitor.retryAt(context,id,due);
    }
}
