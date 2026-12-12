package de.stellantisapp;

import org.json.JSONObject;
import org.json.JSONArray;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Strict allowlist: never retain raw responses, exception messages, identifiers or credentials. */
final class DiagnosticData {
    static String text(String de,String en){return AppText.english()?en:de;}
    private static JSONObject object(JSONObject parent,String key){JSONObject value=parent.optJSONObject(key);return value==null?new JSONObject():value;}
    static long timestamp(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception ignored){return 0;}}
    static JSONObject battery(VehicleSnapshot sample)throws Exception{
        JSONObject out=new JSONObject();JSONObject energy=new JSONObject();
        JSONArray energies=sample.raw.optJSONArray("energies");
        if(energies!=null)for(int i=0;i<energies.length();i++){JSONObject item=energies.optJSONObject(i);if(item!=null&&"Electric".equalsIgnoreCase(item.optString("type"))){energy=item;break;}}
        JSONObject electric=object(object(energy,"extension"),"electric"),battery=object(electric,"battery");
        JSONObject health=object(battery,"health");
        out.put("electric_energy",energy.length()>0);
        out.put("health_structure",!battery.has("health")?"missing":battery.isNull("health")?"null":battery.optJSONObject("health")==null?"invalid":"present");
        field(out,"soh_capacity",health,"capacity");field(out,"soh_resistance",health,"resistance");
        out.put("soh_read",sample.soh==null?JSONObject.NULL:sample.soh);
        out.put("sample_at",sample.receivedAt).put("vehicle_at",timestamp(sample.updatedAt));
        out.put("cached",sample.raw.optBoolean("_appCached",false));
        out.put("has_temperature",sample.temperature!=null).put("has_range",sample.range!=null).put("has_mileage",sample.mileage!=null).put("has_locks",!sample.locks.isEmpty());
        out.put("has_charging",!sample.charging.isEmpty());
        return out;
    }
    static void replaceBattery(JSONObject state,VehicleSnapshot sample)throws Exception{
        JSONObject battery=battery(sample);
        state.remove("soh_capacity_value");state.remove("soh_resistance_value");
        for(java.util.Iterator<String> keys=battery.keys();keys.hasNext();){String key=keys.next();state.put(key,battery.get(key));}
    }
    private static void field(JSONObject out,String name,JSONObject parent,String key)throws Exception{
        String status;Object value=parent.opt(key);Double numeric=null;
        if(!parent.has(key))status="missing";
        else if(value==null||value==JSONObject.NULL)status="null";
        else{
            try{if(!(value instanceof Number)&&!(value instanceof String))throw new NumberFormatException();numeric=Double.valueOf(value.toString());}catch(Exception ignored){}
            status=numeric==null||!Double.isFinite(numeric)?"invalid":numeric<0||numeric>100?"out_of_range":"valid";
        }
        out.put(name+"_status",status);
        // Bounded numeric values only, never the original value or a string representation.
        if(numeric!=null&&Double.isFinite(numeric)&&Math.abs(numeric)<=1000000)out.put(name+"_value",numeric);
    }
    static String code(JSONObject response){
        String value=response.optString("return_code",response.optString("process_code",""));
        return value.matches("[0-9]{1,6}")?value:"";
    }
    static String date(long at){return at>0?Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(AppText.datePattern()+" HH:mm:ss",AppText.locale())):text("nicht erfasst","not recorded");}
    private static String option(JSONObject data,String key,String... accepted){String value=data.optString(key);for(String candidate:accepted)if(candidate.equals(value))return value;return "unknown";}
    private static void line(StringBuilder out,String name,Object value){out.append(name).append(": ").append(value).append("\n");}
    private static String yes(boolean value){return value?text("ja","yes"):text("nein","no");}
    static String sohSummary(JSONObject data){
        if(!data.has("sample_at"))return text("Noch keine Batteriediagnose vorhanden. Bitte einmal aktualisieren und den Bericht erneut öffnen.","No battery diagnosis yet. Refresh once, then reopen this report.");
        boolean cached=data.optBoolean("cached");
        String prefix=cached?text("Nur ein gespeicherter Stand liegt vor. ","Only cached data is available. "):text("Letzte erfolgreiche Fahrzeugantwort: ","Last successful vehicle response: ");
        switch(option(data,"soh_capacity_status","valid","missing","null","invalid","out_of_range")){
            case "valid":return prefix+text("SOH wurde geliefert und von der App gelesen: ","SOH was supplied and read by the app: ")+data.optDouble("soh_capacity_value")+" %.";
            case "missing":case "null":return prefix+text("Kein auswertbarer SOH-Wert enthalten. Daraus lässt sich die Batteriegesundheit nicht beurteilen.","No usable SOH value was included. Battery health cannot be assessed from this.");
            case "out_of_range":return prefix+text("Der SOH liegt außerhalb von 0 bis 100 % und wird deshalb nicht angezeigt.","SOH is outside 0 to 100% and is therefore not displayed.");
            default:return prefix+text("Das SOH-Feld hat ein nicht auswertbares Format. Die genaue Ursache ist noch unklar.","The SOH field has an unreadable format. The exact cause is still unclear.");
        }
    }
    static String summary(JSONObject data){
        StringBuilder out=new StringBuilder();
        switch(option(data,"poll_state","running","success","failed")){
            case "success":out.append(text("Der letzte Fahrzeugabruf war erfolgreich. Neue Fahrzeugmessungen sind dadurch nicht garantiert.","The last vehicle fetch succeeded. This does not guarantee new vehicle measurements."));break;
            case "running":out.append(text("Ein Fahrzeugabruf wurde gestartet; ein abschließendes Ergebnis liegt noch nicht vor.","A vehicle fetch was started; no final result has been recorded yet."));break;
            case "failed":out.append(text("Der letzte Fahrzeugabruf ist fehlgeschlagen. Die Ursache ist nicht vollständig geklärt.","The last vehicle fetch failed. The cause has not been fully established."));break;
            default:out.append(text("Seit dieser Aktualisierung wurde noch kein Fahrzeugabruf diagnostiziert.","No vehicle fetch has been diagnosed since this update."));
        }
        int http=data.optInt("http",0);
        if(http==401||data.optBoolean("auth_error"))out.append(text(" Die Anmeldung muss geprüft beziehungsweise erneuert werden."," Check or renew the sign-in."));
        else if(http==429)out.append(text(" Der Hersteller begrenzt die Anfragen. Bitte später erneut versuchen."," The manufacturer is limiting requests. Please try again later."));
        out.append("\n\n").append(text("Batteriezustand (SOH)\n","Battery health (SOH)\n")).append(sohSummary(data));
        if(data.has("sample_at"))out.append("\n").append(text("Diagnosestand vom Abruf: ","Diagnostic sample fetched at: ")).append(date(data.optLong("sample_at")));
        out.append("\n\n").append(text("Live-Verbindung\nZuletzt erfasster Zustand: ","Live connection\nLast recorded state: "));
        switch(option(data,"live_state","connecting","waiting","received","unusable","paused","failed")){
            case "connecting":out.append(text("Verbindung wird aufgebaut.","Connecting."));break;
            case "waiting":out.append(text("Verbunden, aber noch keine Fahrzeugmeldung empfangen.","Connected, but no vehicle event received yet."));break;
            case "received":out.append(text("Eine Fahrzeugmeldung wurde übernommen.","A vehicle event was accepted."));break;
            case "unusable":out.append(text("Eine Fahrzeugmeldung konnte nicht als neuer Status übernommen werden.","A vehicle event could not be accepted as a new state."));break;
            case "paused":out.append(text("Verbindung beim Verlassen der Ansicht beendet.","Connection stopped when leaving the view."));break;
            case "failed":out.append(text("Verbindung unterbrochen oder nicht freigegeben. Ursache noch unklar.","Connection interrupted or not authorized. The cause is still unclear."));break;
            default:out.append(text("noch nicht erfasst.","not recorded yet."));
        }
        out.append("\n").append(date(data.optLong("live_at")));
        out.append("\n\n").append(text("Letzter manueller Fernbefehl\n","Last manual remote command\n"));
        String command=option(data,"command","WAKE","LOCK","UNLOCK","CHARGE_START","CHARGE_STOP","CLIMATE_START","CLIMATE_STOP","LIMIT80_ON","LIMIT80_OFF","HORN","LIGHTS");
        if("unknown".equals(command))out.append(text("Noch kein Befehl diagnostiziert.","No command diagnosed yet."));
        else{
            out.append(RemoteCommand.valueOf(command).label()).append(": ");
            switch(option(data,"command_state","pending","confirmed","unconfirmed","failed","interrupted")){
                case "confirmed":out.append(text("bestätigt.","confirmed."));break;
                case "pending":out.append(text("noch nicht abschließend bestätigt.","not finally confirmed yet."));break;
                case "interrupted":out.append(text("Vorgang durch Schließen der App unterbrochen. Fahrzeugstatus prüfen.","Operation interrupted by closing the app. Check vehicle state."));break;
                case "failed":out.append(text("Senden oder Rückmeldung fehlgeschlagen. Fahrzeugstatus prüfen.","Sending or receiving the reply failed. Check vehicle state."));break;
                default:out.append(text("Keine abschließende Bestätigung. Das bedeutet nicht sicher, dass der Befehl nicht ausgeführt wurde.","No final confirmation. This does not prove that the command was not executed."));
            }
            out.append("\n").append(text("Sendeversuche: ","Send attempts: ")).append(Math.max(0,Math.min(3,data.optInt("command_attempts")))).append(" · ").append(date(data.optLong("command_at")));
        }
        return out.toString();
    }
    static String technical(JSONObject data){
        StringBuilder out=new StringBuilder();
        line(out,"poll.state",option(data,"poll_state","running","success","failed"));
        line(out,"poll.source",option(data,"poll_source","foreground","background","command_check"));
        line(out,"poll.attempt",date(data.optLong("poll_at")));line(out,"poll.success",date(data.optLong("sample_at")));
        line(out,"poll.duration_ms",Math.max(0,data.optLong("duration_ms")));int http=data.optInt("http");if(http>=100&&http<=599)line(out,"poll.http",http);
        line(out,"poll.failure",option(data,"failure","authentication","network","format","http","other"));
        line(out,"sample.cached",yes(data.optBoolean("cached")));line(out,"sample.vehicle_timestamp",date(data.optLong("vehicle_at")));
        line(out,"battery.electric_energy",yes(data.optBoolean("electric_energy")));
        line(out,"battery.health.structure",option(data,"health_structure","missing","null","invalid","present"));
        for(String name:new String[]{"soh_capacity","soh_resistance"}){
            line(out,"battery."+name+".status",option(data,name+"_status","valid","missing","null","invalid","out_of_range"));
            double number=data.optDouble(name+"_value",Double.NaN);if(Double.isFinite(number)&&Math.abs(number)<=1000000)line(out,"battery."+name+".value",number);
        }
        double read=data.optDouble("soh_read",Double.NaN);line(out,"battery.soh.app_value",Double.isFinite(read)&&read>=0&&read<=100?read:"unavailable");
        for(String key:new String[]{"temperature","range","mileage","locks","charging"})line(out,"sample."+key+".available",yes(data.optBoolean("has_"+key)));
        line(out,"live.state",option(data,"live_state","connecting","waiting","received","unusable","paused","failed"));line(out,"live.time",date(data.optLong("live_at")));
        line(out,"command.state",option(data,"command_state","pending","confirmed","unconfirmed","failed","interrupted"));
        String code=data.optString("command_code");if(code.matches("[0-9]{1,6}"))line(out,"command.service_code",code);
        return out.toString();
    }
}
