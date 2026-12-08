package de.stellantisapp;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/** One account-expiry warning until a successful login or authenticated vehicle fetch. */
final class AuthNotifications {
    private static final int ID=21405;
    private static final String CHANNEL="account_access";
    static final String EXTRA="show_login_required";
    private static SharedPreferences prefs(Context context){return context.getSharedPreferences("account_notice",Context.MODE_PRIVATE);}
    static boolean required(Context context){return prefs(context).getBoolean("required",false);}
    static synchronized void requireLogin(Context context){
        SharedPreferences state=prefs(context);boolean wasRequired=state.getBoolean("required",false);
        state.edit().putBoolean("required",true).apply();
        if(!wasRequired)BackgroundTrace.add(context,"MyOpel-Anmeldung muss erneuert werden.");
        if(state.getBoolean("posted",false)||!ChargingMonitor.notificationsAllowed(context))return;
        try{
            NotificationManager manager=context.getSystemService(NotificationManager.class);
            manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Anmeldung erforderlich",NotificationManager.IMPORTANCE_DEFAULT));
            if(!manager.areNotificationsEnabled())return;
            NotificationChannel channel=manager.getNotificationChannel(CHANNEL);if(channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return;
            Intent intent=new Intent(context,MainActivity.class).setAction("de.stellantisapp.REAUTHENTICATE").putExtra(EXTRA,true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
            PendingIntent open=PendingIntent.getActivity(context,ID,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            manager.notify(ID,new Notification.Builder(context,CHANNEL).setSmallIcon(android.R.drawable.stat_notify_error).setContentTitle("FahrzeugCockpit – Anmeldung erforderlich").setContentText("Anmeldung abgelaufen. Antippen und erneut bei MyOpel anmelden.").setStyle(new Notification.BigTextStyle().bigText(AuthenticationRequiredException.MESSAGE)).setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).build());
            state.edit().putBoolean("posted",true).apply();
        }catch(RuntimeException error){BackgroundTrace.add(context,"Anmeldehinweis konnte nicht als Android-Benachrichtigung angezeigt werden.");}
    }
    static synchronized void resolved(Context context){
        SharedPreferences state=prefs(context);if(!state.getBoolean("required",false)&&!state.getBoolean("posted",false))return;
        state.edit().remove("required").remove("posted").apply();
        SharedPreferences background=new BackgroundSettings(context).prefs;SharedPreferences.Editor edit=background.edit();
        if(AuthenticationRequiredException.MESSAGE.equals(background.getString("poll_status","")))edit.remove("poll_status");
        if("Warte auf erneute MyOpel-Anmeldung.".equals(background.getString("job_status","")))edit.remove("job_status");
        for(java.util.Map.Entry<String,?> entry:background.getAll().entrySet())if(entry.getKey().startsWith("auto_status_")&&"Neue MyOpel-Anmeldung erforderlich. Automatischer Ladestopp bis dahin nicht möglich.".equals(entry.getValue()))edit.remove(entry.getKey());
        edit.apply();
        try{context.getSystemService(NotificationManager.class).cancel(ID);}catch(RuntimeException ignored){}
    }
}
