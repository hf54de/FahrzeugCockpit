package de.stellantisapp;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.*;
import java.util.List;

/** Exception types and code locations only: no exception messages, credentials or vehicle data. */
final class CrashReporter {
    private static boolean installed;
    static synchronized void install(Context context){
        if(installed)return;installed=true;Context app=context.getApplicationContext();String version=AppVersion.name(app);
        Thread.UncaughtExceptionHandler previous=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            try{
                StringBuilder report=new StringBuilder(AppText.text("FahrzeugCockpit – Fehlerbericht\nApp-Version: ")+version+"\nZeit: ");
                report.append(java.time.ZonedDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss.SSS"))).append("\nThread: ").append("main".equals(thread.getName())?AppText.text("Oberfläche"):AppText.text("Hintergrund"));
                Throwable cause=error;
                for(int depth=0;cause!=null&&depth<8;depth++){
                    report.append("\n\n").append(cause.getClass().getName());StackTraceElement[] frames=cause.getStackTrace();
                    for(int i=0;i<Math.min(128,frames.length);i++)report.append("\n  ").append(frames[i].toString());
                    if(frames.length>128)report.append(AppText.text("\n  … weitere ")).append(frames.length-128).append(AppText.text(" Codepositionen ausgelassen."));
                    Throwable next=cause.getCause();if(next==cause)break;cause=next;
                    if(depth==7&&cause!=null)report.append(AppText.text("\nWeitere Ursachen wegen Größenbegrenzung ausgelassen."));
                }
                save(app,report.toString());
            }catch(Throwable ignored){}
            if(previous!=null)previous.uncaughtException(thread,error);else android.os.Process.killProcess(android.os.Process.myPid());
        });
    }
    private static synchronized void save(Context context,String report){
        SharedPreferences prefs=context.getSharedPreferences("crash_report",0);
        String encoded=CrashReportHistory.append(prefs.getString("history",""),prefs.getString("last",""),report);
        prefs.edit().putString("history",encoded).putString("last",report).commit();
    }
    static String latest(Context context){
        SharedPreferences prefs=context.getSharedPreferences("crash_report",0);List<String> reports=CrashReportHistory.read(prefs.getString("history",""),prefs.getString("last",""));
        return reports.isEmpty()?"":exportText(context,reports.get(0));
    }
    private static String exportText(Context context,String report){
        if(CrashReportHistory.line(report,"App-Version:").isEmpty())return AppText.text("Aktuell installierte App-Version: ")+AppVersion.name(context)+AppText.text("\nVersion beim Fehler: nicht gespeichert (älterer Bericht).\n\n")+report;
        return report;
    }
    private static int dp(Context context,int value){return Math.round(value*context.getResources().getDisplayMetrics().density);}
    private static TextView label(Context context,String text,int size,boolean bold){
        TextView view=new TextView(context);view.setText(text);view.setTextSize(size);view.setTextColor(Color.WHITE);if(bold)view.setTypeface(null,Typeface.BOLD);return view;
    }
    private static LinearLayout column(Context context){LinearLayout view=new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);return view;}
    private static void divider(Context context,LinearLayout parent){View line=new View(context);line.setBackgroundColor(0xff65676b);LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,dp(context,1));params.topMargin=dp(context,8);params.bottomMargin=dp(context,8);parent.addView(line,params);}
    private static TextView action(Context context,String caption,Runnable task){
        TextView view=label(context,caption,14,false);view.setTextColor(0xff80cbc4);view.setMinHeight(dp(context,48));view.setGravity(Gravity.CENTER);view.setPadding(dp(context,4),dp(context,8),dp(context,4),dp(context,8));view.setOnClickListener(v->task.run());TouchFeedback.apply(view);return view;
    }
    private static Dialog dialog(Context context,LinearLayout content){
        Dialog dialog=new Dialog(context);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setContentView(content);
        Window window=dialog.getWindow();if(window!=null)window.setBackgroundDrawable(new ColorDrawable(0xff303234));return dialog;
    }
    private static void showSized(Context context,Dialog dialog){
        dialog.show();android.util.DisplayMetrics metrics=context.getResources().getDisplayMetrics();int available=metrics.heightPixels;
        if(context instanceof Activity){Rect rect=new Rect();((Activity)context).getWindow().getDecorView().getWindowVisibleDisplayFrame(rect);if(rect.height()>0)available=Math.min(available,rect.height());}
        Window window=dialog.getWindow();if(window!=null)window.setLayout(Math.min(metrics.widthPixels-dp(context,24),dp(context,620)),Math.round(available*.88f));
    }
    static void show(Context context){
        SharedPreferences prefs=context.getSharedPreferences("crash_report",0);List<String> reports=CrashReportHistory.read(prefs.getString("history",""),prefs.getString("last",""));
        LinearLayout panel=column(context);panel.setPadding(dp(context,16),dp(context,12),dp(context,16),dp(context,4));
        panel.addView(label(context,AppText.text("Diagnosebericht"),20,true));
        panel.addView(action(context,DiagnosticData.text("Aktuellen Diagnosebericht öffnen","Open current diagnostic report"),()->showReport(context,Diagnostics.report(context))));
        TextView explanation=label(context,DiagnosticData.text("Gespeicherte Fehlerereignisse: neueste zuerst, bis zu zehn Berichte.","Saved error events: newest first, up to ten reports."),12,false);explanation.setPadding(0,dp(context,8),0,dp(context,12));panel.addView(explanation);
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);LinearLayout items=column(context);scroll.addView(items);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(reports.isEmpty())items.addView(label(context,DiagnosticData.text("Keine gespeicherten Fehlerereignisse. Den aktuellen Diagnosebericht kannst du trotzdem oben öffnen.","No saved error events. You can still open the current diagnostic report above."),15,false));
        for(String report:reports){
            LinearLayout item=column(context);item.setPadding(dp(context,8),dp(context,12),dp(context,8),dp(context,12));
            String time=CrashReportHistory.line(report,"Zeit:");String version=CrashReportHistory.line(report,"App-Version:");
            item.addView(label(context,time.isEmpty()?AppText.text("Zeitpunkt nicht gespeichert"):time,17,true));
            TextView subtitle=label(context,version.isEmpty()?AppText.text("App-Version beim Fehler: nicht gespeichert"):AppText.text("App-Version: ")+version,13,false);subtitle.setPadding(0,dp(context,6),0,dp(context,4));item.addView(subtitle);
            items.addView(item,new LinearLayout.LayoutParams(-1,-2));item.setOnClickListener(v->showReport(context,report));TouchFeedback.apply(item);divider(context,items);
        }
        divider(context,panel);Dialog dialog=dialog(context,panel);panel.addView(action(context,AppText.text("Schließen"),dialog::dismiss),new LinearLayout.LayoutParams(-1,-2));showSized(context,dialog);
    }
    private static void showReport(Context context,String raw){
        boolean current=raw.startsWith("FahrzeugCockpit – Diagnosebericht")||raw.startsWith("FahrzeugCockpit – Diagnostic report");
        String report=current?raw:DiagnosticData.text("ZUSAMMENFASSUNG\nDie App hat zu diesem Zeitpunkt einen unbehandelten Fehler aufgezeichnet. Die genaue Ursache ist aus dem Fehlercode allein nicht sicher erkennbar. Dieser gespeicherte Bericht beschreibt das damalige Ereignis, nicht den aktuellen Zustand.\n\nTECHNISCHE DETAILS ZUR FEHLERANALYSE\n========================================\n","SUMMARY\nThe app recorded an unhandled error at this time. The exact cause cannot be established from the error code alone. This saved report describes that past event, not the current state.\n\nTECHNICAL DETAILS FOR ANALYSIS\n========================================\n")+exportText(context,raw);
        String time=CrashReportHistory.line(raw,"Zeit:"),version=CrashReportHistory.line(raw,"App-Version:");
        LinearLayout panel=column(context);panel.setPadding(dp(context,16),dp(context,12),dp(context,16),dp(context,4));
        panel.addView(label(context,time.isEmpty()?AppText.text("Diagnosebericht"):time,18,true));
        TextView subtitle=label(context,version.isEmpty()?AppText.text("App-Version beim Fehler: nicht gespeichert"):AppText.text("App-Version: ")+version,13,false);subtitle.setPadding(0,dp(context,6),0,dp(context,8));panel.addView(subtitle);divider(context,panel);
        ScrollView scroll=new ScrollView(context);scroll.setVerticalScrollBarEnabled(false);TextView text=label(context,report,13,false);text.setText(ReportText.format(report));text.setTextIsSelectable(true);text.setPadding(0,0,0,dp(context,12));scroll.addView(text);panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        divider(context,panel);LinearLayout actions=new LinearLayout(context);
        TextView copy=action(context,AppText.text("Kopieren"),()->{context.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText(AppText.text("Diagnosebericht"),report));Toast.makeText(context,AppText.text("Bericht kopiert."),Toast.LENGTH_SHORT).show();});
        TextView share=action(context,AppText.text("Teilen"),()->ReportExport.share(context,report));TextView save=action(context,AppText.text("Speichern"),()->ReportExport.save(context,report));save.setContentDescription(AppText.text("Ausgewählten Bericht in Downloads speichern"));
        actions.addView(copy,new LinearLayout.LayoutParams(0,-2,1));actions.addView(share,new LinearLayout.LayoutParams(0,-2,1));actions.addView(save,new LinearLayout.LayoutParams(0,-2,1));panel.addView(actions);
        Dialog dialog=dialog(context,panel);panel.addView(action(context,AppText.text("Zurück zur Liste"),dialog::dismiss),new LinearLayout.LayoutParams(-1,-2));showSized(context,dialog);
    }
}
