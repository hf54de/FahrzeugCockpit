package de.stellantisapp;

import android.app.AlertDialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.Gravity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.Toast;
import android.os.PowerManager;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Local bounded technical events only; callers pass fixed text, never credentials or identifiers. */
final class BackgroundTrace {
    static synchronized void add(Context context,String text){
        if(routine(text))return;
        if(text.equals(AppText.text("Hintergrundauftrag ohne neue Fahrzeugwerte beendet."))||text.equals(AppText.text("Minutenabruf ohne neue Fahrzeugwerte beendet."))){failure(context,"fetch","no_data",DiagnosticData.text("Keine neuen Fahrzeugwerte: Sitzung und Fahrzeugauswahl prüfen.","No new vehicle readings: check session and selected vehicle."));return;}
        if(CommandJournal.commandEvent(text)){if(!CommandJournal.routineCommand(text))new CommandJournal(context).event(text);return;}
        append(new BackgroundSettings(context).prefs,text);
    }
    private static void append(SharedPreferences prefs,String text){
        try{JSONArray entries;try{entries=new JSONArray(prefs.getString("trace","[]"));}catch(Exception bad){entries=new JSONArray();}JSONArray kept=new JSONArray();
            for(int i=Math.max(0,entries.length()-99);i<entries.length();i++)kept.put(entries.get(i));
            kept.put(new JSONObject().put("time",System.currentTimeMillis()).put("text",text));prefs.edit().putString("trace",kept.toString()).apply();
        }catch(Exception ignored){}
    }
    static boolean routine(String text){
        for(String prefix:new String[]{"Android-Hintergrundauftrag gestartet; ","Android background job started; ","Minutenabruf gestartet; ","Minute request started; ","Serveranfrage gestartet:","Server request started:","Hintergrundabruf fehlgeschlagen (","Background request failed (","Minutenabruf fehlgeschlagen (","Minute request failed ("})if(text.startsWith(prefix))return true;
        return text.equals("Hintergrundauftrag: Fahrzeugwerte gespeichert.")||text.equals("Background job: vehicle readings saved.")||text.equals("Minutenabruf: Fahrzeugwerte gespeichert.")||text.equals("Minute request: vehicle readings saved.")||text.matches("Server(?:antwort| response): HTTP 2[0-9][0-9].*");
    }
    static void fetchFailed(Context context,Exception error){
        if(error instanceof RequestBackoff.PausedException)return;
        try{String code=error instanceof StellantisClient.ApiException?"HTTP "+((StellantisClient.ApiException)error).status:error.getClass().getSimpleName();
            failure(context,"fetch",code,DiagnosticData.text("Fahrzeugabruf fehlgeschlagen: ","Vehicle fetch failed: ")+code+".");
        }catch(RuntimeException ignored){}
    }
    static synchronized void failure(Context context,String category,String code,String text){failure(new BackgroundSettings(context).prefs,category,code,text);}
    static synchronized void failure(SharedPreferences prefs,String category,String code,String text){
        String key="trace_failure_"+category;if(code.equals(prefs.getString(key,"")))return;
        prefs.edit().putString(key,code).apply();append(prefs,text);
    }
    static synchronized void recovered(Context context){recovered(new BackgroundSettings(context).prefs);}
    static synchronized void recovered(SharedPreferences prefs){
        if(!prefs.getString("trace_failure_http","").isEmpty()||!prefs.getString("trace_failure_fetch","").isEmpty())append(prefs,DiagnosticData.text("Fahrzeugdatenabruf wieder erfolgreich.","Vehicle data fetch succeeded again."));
        prefs.edit().remove("trace_failure_http").remove("trace_failure_fetch").remove("trace_failure_backoff").apply();
    }
    static synchronized boolean clear(Context context){new CommandJournal(context).initialize();boolean charge=new ChargeActivityStore(context).clearEvents();return clear(new BackgroundSettings(context).prefs)&&charge;}
    static synchronized boolean clear(SharedPreferences prefs){return prefs.edit().remove("trace").remove("command_trace").remove("trace_failure_http").remove("trace_failure_fetch").remove("trace_failure_backoff").commit();}
    static String deviceState(Context context){
        PowerManager power=context.getSystemService(PowerManager.class);
        return power==null?AppText.text("Energiestatus unbekannt"):AppText.text("Bildschirm ")+(power.isInteractive()?AppText.text("aktiv"):AppText.text("aus"))+AppText.text(", Ruhemodus ")+(power.isDeviceIdleMode()?AppText.text("aktiv"):AppText.text("aus"));
    }
    private static String date(long time){return java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));}
    static synchronized String report(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);
        CommandJournal journal=new CommandJournal(context);
        StringBuilder text=new StringBuilder(DiagnosticData.text("FahrzeugCockpit – Betriebsprotokoll\nApp-Version: ","FahrzeugCockpit – Operating log\nApp-Version: ")+AppVersion.name(context)+"\n");
        text.append(journal.summary()).append("\n\n");
        text.append(AppText.text("Aufzeichnung: ")).append(settings.enabled()?AppText.text("ein"):AppText.text("aus")).append(" · ").append(settings.minutes()).append(AppText.text(" Minuten"));
        long success=settings.prefs.getLong("last_poll",0);if(success>0)text.append("\n").append(AppText.text("Letzte Speicherung im Hintergrund: ")).append(date(success));
        if(new RequestBackoff(context).warning())text.append("\n").append(DiagnosticData.text("Herstellerzugang gestört; eine Begrenzung ist möglich.","Manufacturer access failed; a restriction is possible."));
        text.append("\n\n").append(DiagnosticData.text("EREIGNISSE – NEUESTE ZUERST (BEFEHLE: 7 TAGE)\n","EVENTS – NEWEST FIRST (COMMANDS: 7 DAYS)\n"));
        try{
            java.util.List<JSONObject> events=new java.util.ArrayList<>();
            JSONArray ordinary=new JSONArray(settings.prefs.getString("trace","[]"));
            for(int i=0;i<ordinary.length();i++){JSONObject item=ordinary.getJSONObject(i);String line=item.optString("text");if(!CommandJournal.commandEvent(line)&&!routine(line))events.add(item);}
            JSONArray commands=journal.events();for(int i=0;i<commands.length();i++){JSONObject item=commands.getJSONObject(i);if(!CommandJournal.routineCommand(item.optString("text")))events.add(item);}
            JSONArray charging=new ChargeActivityStore(context).events(System.currentTimeMillis());for(int i=0;i<charging.length();i++)events.add(charging.getJSONObject(i));
            events.sort((a,b)->Long.compare(b.optLong("time"),a.optLong("time")));
            if(events.isEmpty())text.append(DiagnosticData.text("Keine Protokolleinträge gespeichert.\n","No log entries saved.\n"));
            for(JSONObject item:events)text.append("\n").append(date(item.optLong("time"))).append("\n").append(item.optString("text")).append("\n");
        }catch(Exception ignored){text.append(AppText.text("\nProtokoll konnte nicht gelesen werden.\n"));}
        return text.toString();
    }
    static void show(Context context){
        final String[] current={report(context)};
        TextView text=new TextView(context);text.setText(ReportText.format(current[0]));text.setTextSize(13);text.setTextIsSelectable(true);
        int pad=Math.round(16*context.getResources().getDisplayMetrics().density);text.setPadding(pad,pad,pad,pad);
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);scroll.addView(text);
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(pad,pad/2,pad/2,0);
        TextView title=new TextView(context);title.setText(AppText.text("Betriebsprotokoll"));title.setTextSize(20);title.setTextColor(Color.WHITE);title.setTypeface(null,Typeface.BOLD);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        TextView overflow=new TextView(context);overflow.setText("⋮");overflow.setTextSize(26);overflow.setTextColor(Color.WHITE);overflow.setGravity(Gravity.CENTER);
        int touch=Math.round(48*context.getResources().getDisplayMetrics().density);
        header.addView(overflow,new LinearLayout.LayoutParams(touch,touch));
        overflow.setContentDescription(DiagnosticData.text("Protokollaktionen","Log actions"));TouchFeedback.apply(overflow);
        overflow.setOnClickListener(v->{
            PopupMenu menu=new PopupMenu(context,overflow);
            menu.getMenu().add(0,1,0,AppText.text("Teilen"));
            menu.getMenu().add(0,2,1,DiagnosticData.text("Als Datei speichern","Save as file"));
            menu.getMenu().add(0,3,2,DiagnosticData.text("Protokoll löschen","Clear log"));
            menu.setOnMenuItemClickListener(item->{
                if(item.getItemId()==1)ReportExport.share(context,current[0]);
                else if(item.getItemId()==2)ReportExport.save(context,current[0]);
                else if(item.getItemId()==3)new AlertDialog.Builder(context)
                    .setTitle(DiagnosticData.text("Protokoll löschen?","Clear log?"))
                    .setMessage(DiagnosticData.text("Nur die gespeicherte Ereignisliste wird gelöscht. Tageszähler, aktuelle und letzte Ladung, Fahrzeugdaten, Batterieverlauf und Einstellungen bleiben erhalten. Neue Ereignisse werden weiterhin aufgezeichnet.","Only the saved event list will be cleared. Daily counters, current and last charge, vehicle data, battery history and settings are retained. New events will continue to be recorded."))
                    .setNegativeButton(AppText.text("Abbrechen"),null)
                    .setPositiveButton(AppText.text("Löschen"),(dialog,which)->{
                        if(clear(context)){
                            current[0]=report(context);text.setText(ReportText.format(current[0]));scroll.scrollTo(0,0);
                            Toast.makeText(context,DiagnosticData.text("Protokolleinträge gelöscht. Neue Ereignisse werden weiter aufgezeichnet.","Log entries cleared. New events will continue to be recorded."),Toast.LENGTH_LONG).show();
                        }else Toast.makeText(context,DiagnosticData.text("Protokoll konnte nicht gelöscht werden.","The log could not be cleared."),Toast.LENGTH_LONG).show();
                    }).show();
                else return false;
                return true;
            });menu.show();
        });
        new AlertDialog.Builder(context).setCustomTitle(header).setView(scroll).setPositiveButton(AppText.text("Schließen"),null).show();
    }
}
