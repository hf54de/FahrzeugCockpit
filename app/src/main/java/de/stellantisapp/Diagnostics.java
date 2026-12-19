package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.util.Iterator;

/** One overwritten diagnostic state per vehicle. No new history entry on missing data. */
final class Diagnostics {
    private interface Edit {void apply(JSONObject state)throws Exception;}
    private static SharedPreferences prefs(Context context){return context.getSharedPreferences("diagnostic_state",Context.MODE_PRIVATE);}
    private static JSONObject read(Context context,String vehicle){try{return new JSONObject(prefs(context).getString(vehicle,"{}"));}catch(Exception ignored){return new JSONObject();}}
    private static synchronized void update(Context context,String vehicle,Edit edit){
        if(vehicle==null||vehicle.isEmpty())return;
        try{JSONObject state=read(context,vehicle);edit.apply(state);prefs(context).edit().putString(vehicle,state.toString()).apply();}catch(Exception ignored){}
    }
    static VehicleSnapshot fetch(Context context,StellantisClient client,StellantisClient.Vehicle vehicle,String source)throws Exception{
        long started=android.os.SystemClock.elapsedRealtime();
        update(context,vehicle.id,state->{state.put("poll_state","running").put("poll_at",System.currentTimeMillis()).put("poll_source",source);state.remove("http");state.remove("failure");state.remove("auth_error");});
        VehicleSnapshot sample;
        try{sample=client.snapshot(vehicle);}catch(Exception error){
            update(context,vehicle.id,state->{
                state.put("poll_state","failed").put("duration_ms",Math.max(0,android.os.SystemClock.elapsedRealtime()-started));
                String category=error instanceof java.io.IOException?"network":error instanceof org.json.JSONException?"format":"other";
                if(error instanceof StellantisClient.ApiException){StellantisClient.ApiException api=(StellantisClient.ApiException)error;state.put("http",api.status).put("auth_error",api.rejectedGrant||api.status==401);category=api.rejectedGrant||api.status==401?"authentication":"http";}
                state.put("failure",category);
            });
            BackgroundTrace.fetchFailed(context,error);
            throw error;
        }
        // Diagnostic failures must never turn a successful vehicle request into a failure.
        update(context,vehicle.id,state->{
            DiagnosticData.replaceBattery(state,sample);
            state.put("poll_state","success").put("duration_ms",Math.max(0,android.os.SystemClock.elapsedRealtime()-started));
        });
        try{new RequestBackoff(context).vehicleSucceeded();BackgroundTrace.recovered(context);}catch(RuntimeException ignored){/* Diagnostics must not invalidate successfully fetched data. */}
        ChargeActivityStore.record(context,vehicle.id,sample);
        return sample;
    }

    static void live(Context context,String vehicle,String status){update(context,vehicle,state->state.put("live_state",status).put("live_at",System.currentTimeMillis()));}
    static void commandStart(Context context,String vehicle,RemoteCommand command){update(context,vehicle,state->{state.put("command",command.name()).put("command_state","pending").put("command_attempts",0).put("command_at",System.currentTimeMillis());state.remove("command_code");});}
    static void commandSending(Context context,String vehicle){update(context,vehicle,state->state.put("command_state","pending").put("command_attempts",Math.min(3,state.optInt("command_attempts")+1)).put("command_at",System.currentTimeMillis()));}
    static void commandReply(Context context,String vehicle,RemoteMqtt.Result result){update(context,vehicle,state->{state.put("command_state",result.completed?"confirmed":"unconfirmed").put("command_at",System.currentTimeMillis());String code=DiagnosticData.code(result.response);state.remove("command_code");if(!code.isEmpty())state.put("command_code",code);});}
    static void commandError(Context context,String vehicle){update(context,vehicle,state->state.put("command_state","failed").put("command_at",System.currentTimeMillis()));}
    static void commandFinished(Context context,String vehicle,boolean completed){update(context,vehicle,state->{if(completed)state.put("command_state","confirmed");else if(!"failed".equals(state.optString("command_state")))state.put("command_state","unconfirmed");state.put("command_at",System.currentTimeMillis());});}
    static void commandInterrupted(Context context,String vehicle){update(context,vehicle,state->state.put("command_state","interrupted").put("command_at",System.currentTimeMillis()));}
    private static String t(String de,String en){return DiagnosticData.text(de,en);}
    static String overview(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);StellantisClient.Vehicle vehicle=settings.selected();
        JSONObject state=vehicle==null?new JSONObject():read(context,vehicle.id);
        StringBuilder text=new StringBuilder(DiagnosticData.summary(state));
        text.append("\n\n").append(t("Anmeldung und Fernsteuerung\n","Sign-in and remote control\n"));
        try{
            JSONObject account=new SecureSessionStore(context).read();
            text.append(AuthNotifications.required(context)?t("Neue MyOpel-Anmeldung erforderlich.","A new MyOpel sign-in is required."):account==null?t("Keine MyOpel-Anmeldung gespeichert.","No MyOpel sign-in is saved."):t("MyOpel-Anmeldung gespeichert. Dies garantiert keine aktuelle Serververbindung.","MyOpel sign-in is saved. This does not guarantee a current server connection."));
            JSONObject remote=new SecureSessionStore(context,"remote_session","stellantis_remote_v1").read();
            boolean enrolled=remote!=null&&!remote.optString("customer").isEmpty()&&remote.optJSONObject("otp")!=null&&remote.getJSONObject("otp").optBoolean("activated");
            text.append("\n").append(enrolled?t("Fernsteuerungsfreigabe eingerichtet; aktuelle Gültigkeit wird erst bei Nutzung geprüft.","Remote authorization is set up; its current validity is checked only when used."):t("Fernsteuerung nicht eingerichtet.","Remote control is not set up."));
        }catch(Exception ignored){text.append(t("Gespeicherte Freigaben konnten nicht geprüft werden. Keine sichere Aussage zur Anmeldung möglich.","Saved authorizations could not be checked. Sign-in state cannot be established."));}
        text.append("\n\n").append(t("Hintergrundaufzeichnung\n","Background recording\n"));
        text.append(settings.enabled()?t("Eingeschaltet, gewähltes Intervall: ","Enabled, selected interval: ")+settings.minutes()+t(" Minuten. Android kann Abrufe verzögern."," minutes. Android may delay fetches."):t("Ausgeschaltet. Abrufe bei geöffneter App sind davon unabhängig.","Disabled. Fetches while the app is open are independent of this."));
        text.append("\n").append(BackgroundPower.status(context));
        text.append("\n").append(t("Letzte Speicherung im Hintergrund: ","Last background save: ")).append(DiagnosticData.date(settings.prefs.getLong("last_poll",0)));
        text.append("\n\n").append(t("Ladeüberwachung\n","Charge monitoring\n"));
        ChargingSession session=new ChargingSession(settings.prefs);
        boolean active=vehicle!=null&&vehicle.id.equals(session.vehicle())&&ChargingMonitor.active;
        text.append(active?t("Minutenüberwachung läuft.","Minute monitoring is running."):t("Minutenüberwachung läuft derzeit nicht.","Minute monitoring is not running currently."));
        if(vehicle!=null){String id=vehicle.id;
            text.append("\n").append(t("Automatischer Ladestopp: ","Automatic charge stop: ")).append(settings.automatic(id)?t("ein","on"):t("aus","off")).append(t("; Ziel: ","; target: ")).append(settings.limit(id)).append(" %.");
            int attempts=settings.prefs.getInt("attempt_count_"+id,0);
            text.append("\n").append(t("Stoppversuche: ","Stop attempts: ")).append(Math.max(0,Math.min(3,attempts))).append("/3.");
            if(settings.stopFailed(id))text.append("\n").append(t("Der automatische Stopp wurde nicht bestätigt. Bitte Laden manuell prüfen; die Minutenüberwachung wurde beendet.","Automatic stopping was not confirmed. Check charging manually; minute monitoring was stopped."));
            else if(settings.prefs.getBoolean("attempt_done_"+id,false))text.append("\n").append(t("Der letzte automatische Ladestopp wurde bestätigt.","The last automatic charge stop was confirmed."));
        }
        return text.toString();
    }
    static String report(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);StellantisClient.Vehicle vehicle=settings.selected();
        JSONObject state=vehicle==null?new JSONObject():read(context,vehicle.id);
        return t("FahrzeugCockpit – Diagnosebericht","FahrzeugCockpit – Diagnostic report")+"\nApp-Version: "+AppVersion.name(context)+"\nAndroid: "+android.os.Build.VERSION.RELEASE+" (API "+android.os.Build.VERSION.SDK_INT+")\n"+t("Erstellt: ","Created: ")+DiagnosticData.date(System.currentTimeMillis())
            +"\n\n"+t("ZUSAMMENFASSUNG","SUMMARY")+"\n"+overview(context)
            +"\n\n========================================\n"+t("TECHNISCHE DETAILS ZUR FEHLERANALYSE","TECHNICAL DETAILS FOR ANALYSIS")+"\n========================================\n"+DiagnosticData.technical(state)
            +"\n"+BackgroundTrace.deviceState(context)+"\n\n"+t("Dieser Bericht wurde beim Öffnen erzeugt. Er enthält nur den letzten Diagnosestand, keine FIN, Standorte oder Zugangsdaten. Ein fehlender Wert erzeugt keinen neuen Fehlerbericht.","This report was generated when opened. It contains only the latest diagnostic state, with no VIN, locations or credentials. A missing value does not create another error report.");
    }
}
