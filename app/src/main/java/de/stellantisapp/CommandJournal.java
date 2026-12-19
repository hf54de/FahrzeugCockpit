package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.time.*;
import java.util.function.LongSupplier;

/** Counts successful MQTT writes, not preparations, status reads or acknowledgements. */
final class CommandJournal {
    private static final Object LOCK=new Object();
    private static final long WEEK=7L*24*60*60*1000;
    private final SharedPreferences prefs;
    private final LongSupplier clock;
    private final ZoneId zone;
    CommandJournal(Context context){this(new BackgroundSettings(context).prefs,System::currentTimeMillis,ZoneId.systemDefault());}
    CommandJournal(SharedPreferences prefs,LongSupplier clock,ZoneId zone){this.prefs=prefs;this.clock=clock;this.zone=zone;}
    private static JSONArray array(String value){try{return new JSONArray(value);}catch(Exception bad){return new JSONArray();}}
    private JSONObject counts(){try{return new JSONObject(prefs.getString("command_counts","{}"));}catch(Exception bad){return new JSONObject();}}
    private LocalDate day(long time){return Instant.ofEpochMilli(time).atZone(zone).toLocalDate();}
    private JSONArray kept(JSONArray entries){JSONArray result=new JSONArray();long cutoff=clock.getAsLong()-WEEK;for(int i=0;i<entries.length();i++){JSONObject item=entries.optJSONObject(i);if(item!=null&&item.optLong("time")>=cutoff)result.put(item);}return result;}
    private JSONArray entries(){
        JSONArray result=kept(array(prefs.getString("command_trace","[]")));
        if(!prefs.getBoolean("command_journal_initialized",false)){
            JSONArray legacy=array(prefs.getString("trace","[]"));
            for(int i=0;i<legacy.length();i++){JSONObject item=legacy.optJSONObject(i);if(item!=null&&commandEvent(item.optString("text")))result.put(item);}
            result=kept(result);
        }
        return result;
    }
    private SharedPreferences.Editor initialized(){return prefs.edit().putBoolean("command_journal_initialized",true).putLong("command_count_since",prefs.getLong("command_count_since",clock.getAsLong()));}
    void initialize(){synchronized(LOCK){try{if(!prefs.getBoolean("command_journal_initialized",false))initialized().putString("command_trace",entries().toString()).commit();}catch(RuntimeException ignored){/* A log storage failure must not prevent starting the app. */}}}
    boolean event(String text){synchronized(LOCK){try{JSONArray events=entries();events.put(new JSONObject().put("time",clock.getAsLong()).put("text",text));return initialized().putString("command_trace",events.toString()).commit();}catch(Exception bad){return false;}}}
    boolean transmitted(RemoteCommand command,int attempt,boolean automatic){synchronized(LOCK){try{
        long now=clock.getAsLong();JSONObject counts=counts();String today=day(now).toString();
        counts.put(today,counts.optInt(today)+1);
        java.util.List<String> old=new java.util.ArrayList<>();java.util.Iterator<String> keys=counts.keys();
        while(keys.hasNext()){String key=keys.next();try{if(LocalDate.parse(key).isBefore(day(now).minusDays(6)))old.add(key);}catch(Exception bad){old.add(key);}}
        for(String key:old)counts.remove(key);
        String text=(automatic?DiagnosticData.text("Automatischer Ladestopp – ","Automatic charge stop – "):DiagnosticData.text("Manueller Fernbefehl – ","Manual remote command – "))+command.label()+DiagnosticData.text(": Befehl gesendet; Versuch ",": command transmitted; attempt ")+attempt+DiagnosticData.text("; Bestätigung ausstehend.","; awaiting confirmation.");
        JSONArray events=entries();events.put(new JSONObject().put("time",now).put("text",text));
        return initialized().putString("command_counts",counts.toString()).putString("command_trace",events.toString()).commit();
    }catch(Exception bad){return false;}}}
    JSONArray events(){synchronized(LOCK){initialize();JSONArray events=entries();prefs.edit().putString("command_trace",events.toString()).apply();return events;}}
    int today(){synchronized(LOCK){return counts().optInt(day(clock.getAsLong()).toString());}}
    static String dailyWarning(int count){return count>=15?count+DiagnosticData.text(" Fahrzeugbefehle heute"," vehicle commands today"):"";}
    String summary(){synchronized(LOCK){initialize();StringBuilder text=new StringBuilder(DiagnosticData.text("Heute gesendete Fahrzeugbefehle: ","Vehicle commands transmitted today: ")+today());
        text.append("\n").append(DiagnosticData.text("Zählung seit: ","Counting since: ")).append(DiagnosticData.date(prefs.getLong("command_count_since",clock.getAsLong())));
        text.append(DiagnosticData.text(" (nur diese App; Wiederholungen zählen mit)."," (this app only; retries are included)."));
        JSONObject counts=counts();for(int i=1;i<7;i++){String key=day(clock.getAsLong()).minusDays(i).toString();if(counts.has(key))text.append("\n").append(key).append(": ").append(counts.optInt(key));}
        return text.toString();}}
    static boolean commandEvent(String text){return text.startsWith("Manueller Fernbefehl")||text.startsWith("Manual remote command")||text.startsWith("Automatischer Ladestopp")||text.startsWith("Automatic charge stop")||text.startsWith("Ladeautomatik:");}
    static boolean routineCommand(String text){return text.contains("Vom Benutzer bestätigt; wird vorbereitet.")||text.contains("Confirmed by the user; preparing.")||text.contains("Vorbereitung begonnen; noch kein Befehl gesendet.")||text.contains("preparation started; no command sent yet.")||text.contains("Vom Fahrzeughersteller akzeptiert.")||text.contains("Accepted by the vehicle manufacturer.")||text.contains("An das Fahrzeug weitergeleitet.")||text.contains("Forwarded to the vehicle.")||text.contains("Fahrzeug wird aufgeweckt.")||text.contains("Vehicle is waking up.")||text.contains("Befehl gesendet; Bestätigung ausstehend.")||text.contains("Command sent; awaiting confirmation.");}
}
