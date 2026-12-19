package de.stellantisapp;

import android.app.*;
import android.content.*;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** User-initiated metadata check only; APK downloads are delegated to the browser. */
final class AppUpdater {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity activity;private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed,cancelled;private boolean working;private ProgressDialog progress;
    AppUpdater(Activity activity){this.activity=activity;}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private void ui(Runnable action){main.post(()->{if(alive())action.run();});}
    private void message(String text){if(alive())new AlertDialog.Builder(activity).setTitle(AppText.text("App-Update")).setMessage(text).setPositiveButton("OK",null).show();}
    private void start(String label){working=true;cancelled=false;progress=new ProgressDialog(activity);progress.setMessage(label);progress.setIndeterminate(true);progress.setCancelable(true);progress.setOnCancelListener(d->cancelled=true);progress.show();}
    private void done(){working=false;if(progress!=null){progress.dismiss();progress=null;}}
    private HttpsURLConnection connect(String address)throws Exception {
        HttpsURLConnection connection=(HttpsURLConnection)new URL(address).openConnection();
        connection.setConnectTimeout(15000);connection.setReadTimeout(20000);connection.setUseCaches(false);connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Cache-Control","no-cache");connection.setRequestProperty("User-Agent","FahrzeugCockpit-Update");
        return connection;
    }
    void check(){
        if(working)return;
        start(AppText.text("Suche nach Updates …"));
        IO.execute(()->{
            HttpsURLConnection connection=null;
            try{
                connection=connect(UpdateInfo.MANIFEST_URL+"?t="+System.currentTimeMillis());
                int status=connection.getResponseCode();if(status==404){ui(()->{done();if(!cancelled)message(AppText.text("Noch keine Versionsinformation auf GitHub verfügbar. Bitte später erneut versuchen."));});return;}
                if(status!=200)throw new IOException("Update HTTP status");
                ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(InputStream input=connection.getInputStream()){UpdateInfo.transfer(input,bytes,16384,()->!closed&&!cancelled);}
                String manifest=bytes.toString(StandardCharsets.UTF_8.name());UpdateInfo info=UpdateInfo.parse(manifest);
                long installed=version(activity.getPackageManager().getPackageInfo(activity.getPackageName(),0));
                ui(()->{done();if(cancelled)return;if(!info.newerThan(installed)){message(AppText.text("Die App ist aktuell.")+"\nVersion "+AppVersion.name(activity));return;}
                    new AlertDialog.Builder(activity).setTitle(AppText.text("Update verfügbar"))
                        .setMessage(AppText.text("Neue Version: ")+info.name+"\n"+AppText.text("Installierte Version: ")+AppVersion.name(activity)
                            +(info.notes(installed,AppText.english()).isEmpty()?"":"\n\n"+(AppText.english()?"Changes since your version:":"Änderungen seit deiner Version:")+"\n"+info.notes(installed,AppText.english()))
                            +"\n\n"+AppText.text("Der Download öffnet sich im Browser. Öffne anschließend die heruntergeladene APK und installiere sie über die vorhandene App, ohne vorher zu deinstallieren."))
                        .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Download im Browser"),(d,w)->openDownload(info)).show();});
            }catch(Exception error){ui(()->{done();if(!cancelled)message(AppText.text("Die Updateprüfung ist fehlgeschlagen. Bitte die Internetverbindung prüfen und später erneut versuchen."));});}
            finally{if(connection!=null)connection.disconnect();}
        });
    }
    private static long version(PackageInfo info){return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}
    static Intent browserIntent(UpdateInfo info){
        return new Intent(Intent.ACTION_VIEW,Uri.parse(info.downloadUrl())).addCategory(Intent.CATEGORY_BROWSABLE);
    }
    private void openDownload(UpdateInfo info){
        if(!alive())return;
        if(!new BackgroundSettings(activity).persistForUpdate()){
            message(AppText.text("Die Hintergrund-Einstellung konnte nicht gespeichert werden. Bitte erneut versuchen."));return;
        }
        try{activity.startActivity(browserIntent(info));}
        catch(ActivityNotFoundException error){message(AppText.text("Kein Browser gefunden. Bitte einen Browser installieren."));}
        catch(RuntimeException error){message(AppText.text("Der Download konnte nicht im Browser geöffnet werden. Bitte später erneut versuchen."));}
    }
    void close(){closed=true;cancelled=true;done();}
}
