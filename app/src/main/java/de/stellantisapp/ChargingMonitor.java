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
    /** Called after package replacement, or when the app returns to the foreground. */
    static void resumeSaved(Context context){
        if(active)return;
        BackgroundSettings settings=new BackgroundSettings(context);ChargingSession session=new ChargingSession(settings.prefs);
        if(!session.recorded())return;
        if(session.expired(System.currentTimeMillis())){
            String id=session.vehicle();session.finish();settings.prefs.edit().putBoolean("monitor_paused",true).commit();
            if(!id.isEmpty())settings.automatic(id,false);
            BackgroundTrace.add(context,AppText.text("Gespeicherte Minutenüberwachung nicht fortgesetzt: Laufzeitgrenze erreicht."));return;
        }
        if(!session.resumable(settings,System.currentTimeMillis())){session.finish();return;}
        if(!notificationsAllowed(context)){BackgroundTrace.add(context,AppText.text("Ladeüberwachung wartet auf Benachrichtigungsfreigabe; gespeicherte Sitzung bleibt erhalten."));return;}
        try{context.startForegroundService(new Intent(context,ChargingMonitor.class).putExtra("resume_vehicle",session.vehicle()));}
        catch(RuntimeException error){
            BackgroundTrace.add(context,AppText.text("Android hat die Wiederaufnahme der Ladeüberwachung verhindert; App öffnen zum Fortsetzen."));
            try{manager(context).notify(OFFER,notification(context,AppText.text("Ladeüberwachung nach Update unterbrochen. Antippen zum Fortsetzen.")).setAutoCancel(true).build());}catch(RuntimeException ignored){}
        }
    }
    static void retryAt(Context context,String vehicleId,long due){
        BackgroundSettings settings=new BackgroundSettings(context);if(!settings.automatic(vehicleId)||!settings.selected(vehicleId)||settings.stopFailed(vehicleId))return;
        if(!notificationsAllowed(context)){BackgroundTrace.add(context,AppText.text("Stoppwiederholung: Minutenüberwachung ohne Benachrichtigungsfreigabe nicht gestartet; Prüfung beim nächsten zulässigen Abruf."));return;}
        try{context.startForegroundService(new Intent(context,ChargingMonitor.class).putExtra("retry_vehicle",vehicleId).putExtra("retry_at",due));}
        catch(RuntimeException error){BackgroundTrace.add(context,AppText.text("Stoppwiederholung: Android erlaubt gerade keinen Start der Minutenüberwachung; Prüfung beim nächsten zulässigen Abruf."));settings.status(vehicleId,AppText.text("Weiterer Stoppversuch vorgesehen. Android verhindert derzeit die Minutenüberwachung; bitte App öffnen."));automationNotice(context,AppText.text("Für den erneuten automatischen Ladestopp bitte FahrzeugCockpit öffnen. Android hat die Minutenüberwachung nicht gestartet."));}
    }
    static void pauseAfterFailedStop(Context context,String id){
        new ChargingSession(new BackgroundSettings(context).prefs).finish(id);
        ChargingMonitor service=running;
        if(service!=null)service.timer.post(()->{
            if(id.equals(service.vehicleId)&&new BackgroundSettings(service).stopFailed(id)){
                service.stopped=true;service.timer.removeCallbacksAndMessages(null);service.stopSelf();
            }
        });
        try{if(new BackgroundSettings(context).selected(id))manager(context).cancel(OFFER);}catch(RuntimeException ignored){}
    }
    static void stop(Context context){new ChargingSession(new BackgroundSettings(context).prefs).finish();context.stopService(new Intent(context,ChargingMonitor.class));}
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
            settings.prefs.edit().putBoolean("monitor_paused",true).commit();
            new ChargingSession(settings.prefs).finish();
            stopSelf();return START_NOT_STICKY;
        }
        StellantisClient.Vehicle selected=settings.selected();
        if(!settings.enabled()||selected==null||settings.stopFailed(selected.id)){new ChargingSession(settings.prefs).finish();stopSelf();return START_NOT_STICKY;}
        ChargingSession session=new ChargingSession(settings.prefs);
        if(intent!=null&&intent.hasExtra("resume_vehicle")&&(!selected.id.equals(intent.getStringExtra("resume_vehicle"))||!session.resumable(settings,System.currentTimeMillis()))){if(!active)stopSelf();return START_NOT_STICKY;}
        if(intent!=null&&intent.hasExtra("retry_vehicle")&&(!selected.id.equals(intent.getStringExtra("retry_vehicle"))||!settings.automatic(selected.id))){if(!active)stopSelf();return START_NOT_STICKY;}
        PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,ChargingMonitor.class).setAction("stop"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        running=this;
        try{startForeground(ID,notification(this,AppText.text("Ladeüberwachung aktiv: Abruf etwa jede Minute.")).setOngoing(true).addAction(new Notification.Action.Builder(null,AppText.text("Überwachung beenden"),stop).build()).build());}
        catch(RuntimeException error){
            BackgroundTrace.add(this,AppText.text("Android hat die Wiederaufnahme der Ladeüberwachung verhindert; App öffnen zum Fortsetzen."));
            try{manager(this).notify(OFFER,notification(this,AppText.text("Ladeüberwachung nach Update unterbrochen. Antippen zum Fortsetzen.")).setAutoCancel(true).build());}catch(RuntimeException ignored){}
            stopSelf();return START_NOT_STICKY;
        }
        manager(this).cancel(OFFER);
        if(!active){
            vehicleId=selected.id;boolean resumed=session.resumable(settings,System.currentTimeMillis());started=resumed?session.started():System.currentTimeMillis();
            if(!session.begin(vehicleId,started)){
                BackgroundTrace.add(this,AppText.text("Ladeüberwachung nicht gestartet: Sitzungszustand konnte nicht gespeichert werden."));
                stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return START_NOT_STICKY;
            }
            stopped=false;active=true;BackgroundTrace.add(this,resumed?AppText.text("Minutenüberwachung mit gespeicherter Startzeit fortgesetzt."):AppText.text("Minutenüberwachung gestartet."));timer.post(tick);
        }
        if(intent!=null&&intent.hasExtra("retry_at")){timer.removeCallbacks(tick);timer.postDelayed(tick,Math.max(1000,intent.getLongExtra("retry_at",0)-System.currentTimeMillis()));}
        return START_NOT_STICKY;
    }
    private final Runnable tick=new Runnable(){public void run(){
        if(stopped)return;
        BackgroundSettings settings=new BackgroundSettings(ChargingMonitor.this);
        if(!settings.enabled()||!settings.selected(vehicleId)||settings.stopFailed(vehicleId)){finishSession();return;}
        // Stay below the platform's data-sync time limit, including on earlier Android versions.
        if(System.currentTimeMillis()-started>=ChargingSession.MAX_DURATION){expired();return;}
        if(inFlight.compareAndSet(false,true)){
            RequestWakeLock wake=RequestWakeLock.acquire(ChargingMonitor.this);requestWake=wake;
            try{AppRuntime.IO.execute(()->{
            try{
                if(!stopped){BackgroundTrace.add(ChargingMonitor.this,AppText.text("Minutenabruf gestartet; ")+BackgroundTrace.deviceState(ChargingMonitor.this));VehicleSnapshot state=PollEngine.refresh(ChargingMonitor.this,()->!stopped&&new BackgroundSettings(ChargingMonitor.this).enabled()&&new BackgroundSettings(ChargingMonitor.this).selected(vehicleId),false);
                    if(!stopped)BackgroundTrace.add(ChargingMonitor.this,state==null?AppText.text("Minutenabruf ohne neue Fahrzeugwerte beendet."):AppText.text("Minutenabruf: Fahrzeugwerte gespeichert."));
                    if(ChargeLimitPolicy.ended(state,System.currentTimeMillis()))timer.post(()->{if(!stopped)finishSession();});}
            }catch(Exception error){
                BackgroundTrace.add(ChargingMonitor.this,AppText.text("Minutenabruf fehlgeschlagen (")+error.getClass().getSimpleName()+").");BackgroundSettings failed=new BackgroundSettings(ChargingMonitor.this);
                if(error instanceof AuthenticationRequiredException){failed.prefs.edit().putString("poll_status",AuthenticationRequiredException.message()).apply();failed.status(vehicleId,AppText.text("Neue MyOpel-Anmeldung erforderlich. Automatischer Ladestopp bis dahin nicht möglich."));timer.post(()->{if(!stopped)finishSession();});}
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
        finishSession();if(notificationsAllowed(this))manager(this).notify(OFFER,notification(this,AppText.text("Ladeüberwachung beendet. App öffnen und Automatik bei Bedarf erneut aktivieren.")).setAutoCancel(true).build());
    }
    private void finishSession(){stopped=true;new ChargingSession(new BackgroundSettings(this).prefs).finish(vehicleId);timer.removeCallbacksAndMessages(null);stopSelf();}
    @Override public void onTimeout(int startId,int type){expired();}
    static void languageChanged(){ChargingMonitor service=running;if(service!=null&&active&&!service.stopped)service.updateLanguage();}
    private void updateLanguage(){
        PendingIntent stop=PendingIntent.getService(this,ID,new Intent(this,ChargingMonitor.class).setAction("stop"),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        manager(this).notify(ID,notification(this,AppText.text("Ladeüberwachung aktiv: Abruf etwa jede Minute.")).setOngoing(true).addAction(new Notification.Action.Builder(null,AppText.text("Überwachung beenden"),stop).build()).build());
    }
    // Unexpected process/service shutdown (including package replacement) retains the durable session.
    // Explicit stops, charge completion, authentication failure and timeouts clear it before stopping.
    @Override public void onDestroy(){if(running==this)running=null;stopped=true;active=false;timer.removeCallbacksAndMessages(null);RequestWakeLock wake=requestWake;if(wake!=null)wake.close();BackgroundTrace.add(this,AppText.text("Minutenüberwachung beendet."));stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
