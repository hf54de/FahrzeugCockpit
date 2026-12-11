package de.stellantisapp;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** User-visible, one-minute monitoring only for a charging session; no hidden permanent service. */
public final class ChargingMonitor extends Service {
    private static final int ID=21402,OFFER=21403;
    private static final String CHANNEL="charging_monitor";
    static volatile boolean active;
    private static volatile ChargingMonitor running;
    private final Handler timer=new Handler(Looper.getMainLooper());
    private final AtomicBoolean inFlight=new AtomicBoolean(false);
    private volatile boolean stopped;
    private String vehicleId="";
    private long started;
    private volatile RequestWakeLock requestWake;
    static boolean notificationsAllowed(Context context){return Build.VERSION.SDK_INT<33||context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    static void startIfCharging(Context context){
        if(!new BackgroundSettings(context).prefs.getBoolean("monitor_paused",false))start(context);
    }
    static void start(Context context){
        BackgroundSettings settings=new BackgroundSettings(context);StellantisClient.Vehicle selected=settings.selected();
        if(selected==null||settings.stopFailed(selected.id)||active)return;
        if(!notificationsAllowed(context))return;
        new BackgroundSettings(context).prefs.edit().putBoolean("monitor_paused",false).apply();
        try{context.startForegroundService(new Intent(context,ChargingMonitor.class));}catch(RuntimeException error){offer(context);}
    }
    static void retryAt(Context context,String vehicleId,long due){
        BackgroundSettings settings=new BackgroundSettings(context);if(!settings.automatic(vehicleId)||!settings.selected(vehicleId)||settings.stopFailed(vehicleId))return;
        if(!notificationsAllowed(context)){BackgroundTrace.add(context,AppText.text("Stoppwiederholung: Minutenüberwachung ohne Benachrichtigungsfreigabe nicht gestartet; Prüfung beim nächsten zulässigen Abruf."));return;}
        try{context.startForegroundService(new Intent(context,ChargingMonitor.class).putExtra("retry_vehicle",vehicleId).putExtra("retry_at",due));}
        catch(RuntimeException error){BackgroundTrace.add(context,AppText.text("Stoppwiederholung: Android erlaubt gerade keinen Start der Minutenüberwachung; Prüfung beim nächsten zulässigen Abruf."));settings.status(vehicleId,AppText.text("Weiterer Stoppversuch vorgesehen. Android verhindert derzeit die Minutenüberwachung; bitte App öffnen."));automationNotice(context,AppText.text("Für den erneuten automatischen Ladestopp bitte FahrzeugCockpit öffnen. Android hat die Minutenüberwachung nicht gestartet."));}
    }
    static void pauseAfterFailedStop(Context context,String id){
        ChargingMonitor service=running;
        if(service!=null)service.timer.post(()->{
            if(id.equals(service.vehicleId)&&new BackgroundSettings(service).stopFailed(id)){
                service.stopped=true;service.timer.removeCallbacksAndMessages(null);service.stopSelf();
            }
        });
        try{if(new BackgroundSettings(context).selected(id))manager(context).cancel(OFFER);}catch(RuntimeException ignored){}
    }
    static void stop(Context context){context.stopService(new Intent(context,ChargingMonitor.class));}
    private static NotificationManager manager(Context context){
        NotificationManager value=context.getSystemService(NotificationManager.class);
        value.createNotificationChannel(new NotificationChannel(CHANNEL,AppText.text("Ladeüberwachung"),NotificationManager.IMPORTANCE_LOW));return value;
    }
    private static PendingIntent open(Context context){return PendingIntent.getActivity(context,ID,new Intent(context,MainActivity.class).putExtra("start_charge_monitor",true),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private static Notification.Builder notification(Context context,String text){
        manager(context);return new Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle("FahrzeugCockpit").setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open(context)).setOnlyAlertOnce(true);
    }
    static void automationNotice(Context context,String text){
        if(!notificationsAllowed(context))return;
        NotificationManager value=context.getSystemService(NotificationManager.class);value.createNotificationChannel(new NotificationChannel("charge_results",AppText.text("Ladeautomatik"),NotificationManager.IMPORTANCE_DEFAULT));
        value.notify(21404,new Notification.Builder(context,"charge_results").setSmallIcon(android.R.drawable.ic_menu_info_details).setContentTitle(AppText.text("FahrzeugCockpit – Ladeautomatik")).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text)).setContentIntent(open(context)).setOnlyAlertOnce(true).setAutoCancel(true).build());
    }
    static void offer(Context context){if(notificationsAllowed(context))manager(context).notify(OFFER,notification(context,AppText.text("Laden erkannt. Antippen, um die Minutenüberwachung zu starten.")).setAutoCancel(true).build());}
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        BackgroundSettings settings=new BackgroundSettings(this);
        if(intent!=null&&"stop".equals(intent.getAction())){
            StellantisClient.Vehicle selected=settings.selected();if(selected!=null)settings.automatic(selected.id,false);
            settings.prefs.edit().putBoolean("monitor_paused",true).apply();
            stopSelf();return START_NOT_STICKY;
        }
        StellantisClient.Vehicle selected=settings.selected();
        if(!settings.enabled()||selected==null||settings.stopFailed(selected.id)){stopSelf();return START_NOT_STICKY;}
        if(intent!=null&&intent.hasExtra("retry_vehicle")&&(!selected.id.equals(intent.getStringExtra("retry_vehicle"))||!settings.automatic(selected.id))){if(!active)stopSelf();return START_NOT_STICKY;}
        PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,ChargingMonitor.class).setAction("stop"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        running=this;
        startForeground(ID,notification(this,AppText.text("Ladeüberwachung aktiv: Abruf etwa jede Minute.")).setOngoing(true).addAction(new Notification.Action.Builder(null,AppText.text("Überwachung beenden"),stop).build()).build());
        manager(this).cancel(OFFER);
        if(!active){vehicleId=selected.id;started=System.currentTimeMillis();stopped=false;active=true;BackgroundTrace.add(this,AppText.text("Minutenüberwachung gestartet."));timer.post(tick);}
        if(intent!=null&&intent.hasExtra("retry_at")){timer.removeCallbacks(tick);timer.postDelayed(tick,Math.max(1000,intent.getLongExtra("retry_at",0)-System.currentTimeMillis()));}
        return START_NOT_STICKY;
    }
    private final Runnable tick=new Runnable(){public void run(){
        if(stopped)return;
        BackgroundSettings settings=new BackgroundSettings(ChargingMonitor.this);
        if(!settings.enabled()||!settings.selected(vehicleId)||settings.stopFailed(vehicleId)){stopSelf();return;}
        // Stay below the platform's data-sync time limit, including on earlier Android versions.
        if(System.currentTimeMillis()-started>=5L*60*60*1000){expired();return;}
        if(inFlight.compareAndSet(false,true)){
            RequestWakeLock wake=RequestWakeLock.acquire(ChargingMonitor.this);requestWake=wake;
            try{AppRuntime.IO.execute(()->{
            try{
                if(!stopped){BackgroundTrace.add(ChargingMonitor.this,AppText.text("Minutenabruf gestartet; ")+BackgroundTrace.deviceState(ChargingMonitor.this));VehicleSnapshot state=PollEngine.refresh(ChargingMonitor.this,()->!stopped&&new BackgroundSettings(ChargingMonitor.this).enabled()&&new BackgroundSettings(ChargingMonitor.this).selected(vehicleId),false);
                    if(!stopped)BackgroundTrace.add(ChargingMonitor.this,state==null?AppText.text("Minutenabruf ohne neue Fahrzeugwerte beendet."):AppText.text("Minutenabruf: Fahrzeugwerte gespeichert."));
                    if(ChargeLimitPolicy.ended(state,System.currentTimeMillis()))timer.post(()->{if(!stopped)stopSelf();});}
            }catch(Exception error){
                BackgroundTrace.add(ChargingMonitor.this,AppText.text("Minutenabruf fehlgeschlagen (")+error.getClass().getSimpleName()+").");BackgroundSettings failed=new BackgroundSettings(ChargingMonitor.this);
                if(error instanceof AuthenticationRequiredException){failed.prefs.edit().putString("poll_status",AuthenticationRequiredException.message()).apply();failed.status(vehicleId,AppText.text("Neue MyOpel-Anmeldung erforderlich. Automatischer Ladestopp bis dahin nicht möglich."));timer.post(()->{if(!stopped)stopSelf();});}
                else failed.prefs.edit().putString("poll_status",AppText.text("Minutenabruf fehlgeschlagen; nächster Versuch folgt.")).apply();
            }
            finally{wake.close();inFlight.set(false);}
        });}catch(RuntimeException error){wake.close();inFlight.set(false);BackgroundTrace.add(ChargingMonitor.this,AppText.text("Minutenabruf konnte nicht eingereiht werden."));}
        }
        timer.postDelayed(this,60000);
    }};
    private void expired(){
        BackgroundTrace.add(this,AppText.text("Minutenüberwachung: Laufzeitgrenze erreicht."));
        BackgroundSettings settings=new BackgroundSettings(this);settings.prefs.edit().putBoolean("monitor_paused",true).apply();settings.automatic(vehicleId,false);settings.status(vehicleId,AppText.text("Ladeautomatik pausiert: Android-Laufzeitgrenze. In der App erneut aktivieren."));
        stopSelf();if(notificationsAllowed(this))manager(this).notify(OFFER,notification(this,AppText.text("Ladeüberwachung beendet. App öffnen und Automatik bei Bedarf erneut aktivieren.")).setAutoCancel(true).build());
    }
    @Override public void onTimeout(int startId,int type){expired();}
    static void languageChanged(){ChargingMonitor service=running;if(service!=null&&active&&!service.stopped)service.updateLanguage();}
    private void updateLanguage(){
        PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,ChargingMonitor.class).setAction("stop"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        manager(this).notify(ID,notification(this,AppText.text("Ladeüberwachung aktiv: Abruf etwa jede Minute.")).setOngoing(true).addAction(new Notification.Action.Builder(null,AppText.text("Überwachung beenden"),stop).build()).build());
    }
    @Override public void onDestroy(){if(running==this)running=null;stopped=true;active=false;timer.removeCallbacksAndMessages(null);RequestWakeLock wake=requestWake;if(wake!=null)wake.close();BackgroundTrace.add(this,AppText.text("Minutenüberwachung beendet."));stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
