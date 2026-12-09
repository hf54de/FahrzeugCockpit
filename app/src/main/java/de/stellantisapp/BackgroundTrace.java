package de.stellantisapp;

import android.app.AlertDialog;
import android.content.Context;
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
    static String deviceState(Context context){
        PowerManager power=context.getSystemService(PowerManager.class);
        return power==null?AppText.text("Energiestatus unbekannt"):AppText.text("Bildschirm ")+(power.isInteractive()?AppText.text("aktiv"):AppText.text("aus"))+AppText.text(", Ruhemodus ")+(power.isDeviceIdleMode()?AppText.text("aktiv"):AppText.text("aus"));
    }
    private static String date(long time){return java.time.Instant.ofEpochMilli(time).atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss"));}
    static synchronized String report(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);
        StringBuilder text=new StringBuilder(AppText.text("FahrzeugCockpit – Hintergrundprotokoll\nApp-Version: ")+AppVersion.name(context)+AppText.text("\nErstellt: ")+date(System.currentTimeMillis())+AppText.text("\nAufzeichnung: ")+(settings.enabled()?AppText.text("ein"):AppText.text("aus"))+AppText.text("\nIntervall: ")+settings.minutes()+AppText.text(" Minuten\n")+BackgroundPower.status(context)+"\n"+deviceState(context)+"\n");
        long success=settings.prefs.getLong("last_poll",0);if(success>0)text.append(AppText.text("Letzte Speicherung im Hintergrund: ")).append(date(success)).append("\n");
        try{JSONArray entries=new JSONArray(settings.prefs.getString("trace","[]"));if(entries.length()==0)text.append(AppText.text("\nNoch keine Ereignisse seit diesem Update.\n"));
            for(int i=entries.length()-1;i>=0;i--){JSONObject item=entries.getJSONObject(i);text.append("\n").append(date(item.getLong("time"))).append("\n").append(item.getString("text")).append("\n");}
        }catch(Exception ignored){text.append(AppText.text("\nProtokoll konnte nicht gelesen werden.\n"));}
        return text.toString();
    }
    static void show(Context context){
        String report=report(context);TextView text=new TextView(context);text.setText(report);text.setTextSize(13);text.setTextIsSelectable(true);int pad=Math.round(16*context.getResources().getDisplayMetrics().density);text.setPadding(pad,pad,pad,pad);
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);scroll.addView(text);
        new AlertDialog.Builder(context).setTitle(AppText.text("Hintergrundprotokoll")).setView(scroll).setPositiveButton(AppText.text("Schließen"),null).setNeutralButton(AppText.text("Teilen"),(d,w)->ReportExport.share(context,report)).setNegativeButton(AppText.text("Speichern"),(d,w)->ReportExport.save(context,report)).show();
    }
}
