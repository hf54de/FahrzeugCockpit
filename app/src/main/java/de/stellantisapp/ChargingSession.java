package de.stellantisapp;

import android.content.SharedPreferences;

/** Durable record of an actually started foreground monitor, separate from background opt-in. */
final class ChargingSession {
    static final long MAX_DURATION=5L*60*60*1000;
    private final SharedPreferences prefs;
    ChargingSession(SharedPreferences prefs){this.prefs=prefs;}
    boolean recorded(){return prefs.getBoolean("monitor_session_active",false);}
    String vehicle(){return prefs.getString("monitor_session_vehicle","");}
    long started(){return prefs.getLong("monitor_session_started",0);}
    boolean expired(long now){return recorded()&&(started()<=0||started()>now||now-started()>=MAX_DURATION);}
    boolean resumable(BackgroundSettings settings,long now){
        return recorded()&&!expired(now)&&settings.enabled()&&!prefs.getBoolean("monitor_paused",false)
            &&settings.selected(vehicle())&&!settings.stopFailed(vehicle());
    }
    boolean begin(String vehicle,long started){
        return prefs.edit().putBoolean("monitor_session_active",true).putString("monitor_session_vehicle",vehicle).putLong("monitor_session_started",started).commit();
    }
    void finish(){prefs.edit().remove("monitor_session_active").remove("monitor_session_vehicle").remove("monitor_session_started").commit();}
    void finish(String vehicle){if(vehicle.equals(vehicle()))finish();}
}
