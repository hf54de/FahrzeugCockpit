package de.stellantisapp;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

/** User-initiated only. No account data, scheduled checks or silent installation. */
final class AppUpdater {
    private static final ExecutorService IO=Executors.newSingleThreadExecutor();
    private final Activity activity;private final Handler main=new Handler(Looper.getMainLooper());
    private volatile boolean closed,cancelled;private boolean working;private ProgressDialog progress;
    AppUpdater(Activity activity){this.activity=activity;}
    private boolean alive(){return !closed&&!activity.isFinishing()&&!activity.isDestroyed();}
    private SharedPreferences prefs(){return activity.getSharedPreferences("app_update",0);}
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
                            +(info.notes(AppText.english()).isEmpty()?"":"\n\n"+(AppText.english()?"Changes in this version:":"Änderungen in dieser Version:")+"\n"+info.notes(AppText.english())))
                        .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Herunterladen und installieren"),(d,w)->download(info,manifest)).show();});
            }catch(Exception error){ui(()->{done();if(!cancelled)message(AppText.text("Die Updateprüfung ist fehlgeschlagen. Bitte die Internetverbindung prüfen und später erneut versuchen."));});}
            finally{if(connection!=null)connection.disconnect();}
        });
    }
    private void download(UpdateInfo info,String manifest){
        if(working)return;start(AppText.text("Update wird heruntergeladen …"));
        IO.execute(()->{
            HttpsURLConnection connection=null;File temporary=null;
            try{
                File target=UpdateFileProvider.apk(activity),directory=target.getParentFile();if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Update directory");
                temporary=File.createTempFile("download-",".part",directory);
                connection=connect(UpdateInfo.APK_URL+"?sha="+info.sha256);
                if(connection.getResponseCode()!=200||connection.getContentLengthLong()>UpdateInfo.MAX_APK)throw new IOException("Update download");
                String hash;try(InputStream input=connection.getInputStream();OutputStream output=new FileOutputStream(temporary)){hash=UpdateInfo.transfer(input,output,UpdateInfo.MAX_APK,()->!closed&&!cancelled);}
                if(!info.sha256.equals(hash))throw new IOException("Update checksum");
                validate(temporary,info);
                if(closed||cancelled){ui(this::done);return;}
                if(!temporary.renameTo(target))throw new IOException("Update file replacement");
                ui(()->{done();if(!cancelled)beginInstall(manifest);});
            }catch(Exception error){ui(()->{done();if(!cancelled)message(AppText.text("Das Update konnte nicht heruntergeladen oder geprüft werden. Bitte erneut nach Updates suchen."));});}
            finally{if(connection!=null)connection.disconnect();if(temporary!=null&&temporary.exists())temporary.delete();}
        });
    }
    private void validate(File file,UpdateInfo info)throws Exception {
        PackageManager manager=activity.getPackageManager();int flags=Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
        PackageInfo archive=manager.getPackageArchiveInfo(file.getAbsolutePath(),flags),installed=manager.getPackageInfo(activity.getPackageName(),flags);
        if(archive==null||!activity.getPackageName().equals(archive.packageName)||version(archive)!=info.code||!info.name.equals(archive.versionName)||!info.newerThan(version(installed))||!signers(archive).equals(signers(installed))||signers(installed).isEmpty())throw new IOException("APK identity or signature mismatch");
    }
    private static long version(PackageInfo info){return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;}
    private static Set<String> signers(PackageInfo info){
        Signature[] values=Build.VERSION.SDK_INT>=28?(info.signingInfo==null?null:info.signingInfo.getApkContentsSigners()):info.signatures;
        Set<String> result=new HashSet<>();if(values!=null)for(Signature signature:values)result.add(signature.toCharsString());return result;
    }
    private void beginInstall(String manifest){
        if(!alive())return;
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(activity).setTitle(AppText.text("Installation erlauben"))
                .setMessage(AppText.text("Android benötigt einmalig die Erlaubnis, Updates aus FahrzeugCockpit zu installieren. Aktiviere auf der nächsten Seite die Installation aus dieser Quelle und kehre anschließend zur App zurück. Jede Installation muss weiterhin bestätigt werden."))
                .setNegativeButton(AppText.text("Abbrechen"),null).setPositiveButton(AppText.text("Weiter"),(d,w)->{
                    if(!prefs().edit().putString("pending_install",manifest).commit()){message(AppText.text("Die Updateinstallation konnte nicht vorbereitet werden."));return;}
                    try{activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));}
                    catch(RuntimeException error){prefs().edit().remove("pending_install").apply();message(AppText.text("Die Android-Installation konnte nicht geöffnet werden."));}
                }).show();return;
        }
        install(manifest);
    }
    void resume(){
        if(working)return;String manifest=prefs().getString("pending_install","");if(manifest.isEmpty())return;
        prefs().edit().remove("pending_install").apply();
        if(!activity.getPackageManager().canRequestPackageInstalls()){message(AppText.text("Installation nicht freigegeben. Du kannst später erneut nach Updates suchen."));return;}
        install(manifest);
    }
    private void install(String manifest){
        if(working)return;start(AppText.text("Update wird geprüft …"));
        IO.execute(()->{
            try{
                UpdateInfo info=UpdateInfo.parse(manifest);File file=UpdateFileProvider.apk(activity);
                String hash;try(InputStream input=new FileInputStream(file)){hash=UpdateInfo.transfer(input,new OutputStream(){@Override public void write(int value){} @Override public void write(byte[] bytes,int offset,int count){}},UpdateInfo.MAX_APK,()->!closed&&!cancelled);}
                if(!hash.equals(info.sha256))throw new IOException("Update checksum");validate(file,info);
                ui(()->{done();if(cancelled)return;try{
                    if(!new BackgroundSettings(activity).persistForUpdate()){
                        message(AppText.text("Die Hintergrund-Einstellung konnte nicht gespeichert werden. Bitte erneut versuchen."));return;
                    }
                    Uri uri=UpdateFileProvider.uri(activity);
                    Intent install=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,UpdateFileProvider.MIME).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    install.setClipData(ClipData.newRawUri("FahrzeugCockpit.apk",uri));activity.startActivity(install);
                }catch(RuntimeException error){message(AppText.text("Die Android-Installation konnte nicht geöffnet werden."));}});
            }catch(Exception error){ui(()->{done();if(!cancelled)message(AppText.text("Das Update konnte nicht heruntergeladen oder geprüft werden. Bitte erneut nach Updates suchen."));});}
        });
    }
    void close(){closed=true;cancelled=true;done();}
}
