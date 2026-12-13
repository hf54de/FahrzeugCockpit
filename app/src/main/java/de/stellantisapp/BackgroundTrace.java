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
        try{
            android.content.SharedPreferences prefs=new BackgroundSettings(context).prefs;
            JSONArray entries;try{entries=new JSONArray(prefs.getString("trace","[]"));}catch(Exception bad){entries=new JSONArray();}
            JSONArray kept=new JSONArray();for(int i=Math.max(0,entries.length()-99);i<entries.length();i++)kept.put(entries.get(i));
            kept.put(new JSONObject().put("time",System.currentTimeMillis()).put("text",text));prefs.edit().putString("trace",kept.toString()).apply();
        }catch(Exception ignored){}
    }
    static synchronized boolean clear(Context context){return clear(new BackgroundSettings(context).prefs);}
    static synchronized boolean clear(SharedPreferences prefs){return prefs.edit().remove("trace").commit();}
    static String deviceState(Context context){
        PowerManager power=context.getSystemService(PowerManager.class);
        return power==null?AppText.text("Energiestatus unbekannt"):AppText.text("Bildschirm ")+(power.isInteractive()?AppText.text("aktiv"):AppText.text("aus"))+AppText.text(", Ruhemodus ")+(power.isDeviceIdleMode()?AppText.text("aktiv"):AppText.text("aus"));
    }
    private static String date(long time){return java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));}
    static synchronized String report(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);
        StringBuilder text=new StringBuilder(DiagnosticData.text("FahrzeugCockpit – Betriebsprotokoll\nApp-Version: ","FahrzeugCockpit – Operating log\nApp-Version: ")+AppVersion.name(context)+AppText.text("\nErstellt: ")+date(System.currentTimeMillis())+AppText.text("\nAufzeichnung: ")+(settings.enabled()?AppText.text("ein"):AppText.text("aus"))+AppText.text("\nIntervall: ")+settings.minutes()+AppText.text(" Minuten\n")+BackgroundPower.status(context)+"\n"+deviceState(context)+"\n");
        text.append("\n").append(DiagnosticData.text("ZUSAMMENFASSUNG\n","SUMMARY\n")).append(Diagnostics.overview(context))
            .append("\n\n========================================\n").append(DiagnosticData.text("TECHNISCHER EREIGNISVERLAUF – NEUESTE ZUERST\n","TECHNICAL EVENT HISTORY – NEWEST FIRST\n"));
        long success=settings.prefs.getLong("last_poll",0);if(success>0)text.append(AppText.text("Letzte Speicherung im Hintergrund: ")).append(date(success)).append("\n");
        try{JSONArray entries=new JSONArray(settings.prefs.getString("trace","[]"));if(entries.length()==0)text.append(DiagnosticData.text("\nKeine Protokolleinträge gespeichert.\n","\nNo log entries saved.\n"));
            for(int i=entries.length()-1;i>=0;i--){JSONObject item=entries.getJSONObject(i);text.append("\n").append(date(item.getLong("time"))).append("\n").append(item.getString("text")).append("\n");}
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
                    .setMessage(DiagnosticData.text("Nur die gespeicherte Ereignisliste wird gelöscht. Die aktuelle Zustandsübersicht, Fahrzeugdaten, Batterieverlauf und Einstellungen bleiben erhalten. Neue Ereignisse werden weiterhin aufgezeichnet.","Only the saved event list will be cleared. The current status overview, vehicle data, battery history and settings are retained. New events will continue to be recorded."))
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
