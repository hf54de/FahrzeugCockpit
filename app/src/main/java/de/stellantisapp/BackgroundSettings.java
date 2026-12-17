package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

final class BackgroundSettings {
    final SharedPreferences prefs;
    BackgroundSettings(Context context){this(context.getSharedPreferences("background_recording",Context.MODE_PRIVATE));}
    BackgroundSettings(SharedPreferences prefs){this.prefs=prefs;}
    boolean enabled(){return prefs.getBoolean("enabled",false);}
    /** Persist user intent independently of whether Android can schedule a job right now. */
    boolean saveSelection(boolean enabled,int minutes){
        SharedPreferences.Editor edit=prefs.edit().putBoolean("enabled",enabled).putInt("minutes",minutes==30||minutes==60?minutes:15);
        if(enabled){if(!enabled())edit.putBoolean("monitor_paused",false);}
        else{edit.putBoolean("monitor_paused",true);for(String key:prefs.getAll().keySet())if(key.startsWith("auto_"))edit.remove(key);}
        return edit.commit();
    }
    boolean persistForUpdate(){return prefs.edit().putBoolean("enabled",enabled()).putInt("minutes",minutes()).commit();}
    int minutes(){int value=prefs.getInt("minutes",15);return value==30||value==60?value:15;}
    int limit(String id){return Math.max(1,Math.min(100,prefs.getInt("limit_"+id,90)));}
    boolean automatic(String id){return enabled()&&prefs.getBoolean("auto_"+id,false);}
    void remember(StellantisClient.Vehicle vehicle){try{prefs.edit().putString("selected",new JSONObject().put("id",vehicle.id).put("vin",vehicle.vin).put("picture",vehicle.pictureUrl).toString()).apply();}catch(Exception ignored){}}
    StellantisClient.Vehicle selected(){try{JSONObject value=new JSONObject(prefs.getString("selected",""));String id=value.getString("id"),vin=value.getString("vin");if(id.isEmpty()||vin.isEmpty())return null;return new StellantisClient.Vehicle(id,vin,value.optString("picture",""));}catch(Exception ignored){return null;}}
    boolean selected(String id){StellantisClient.Vehicle value=selected();return value!=null&&value.id.equals(id);}
    void limit(String id,int value){if(limit(id)==Math.max(1,Math.min(100,value)))return;clearAttempts(prefs.edit().putInt("limit_"+id,Math.max(1,Math.min(100,value))),id).remove("auto_status_"+id).apply();}
    void automatic(String id,boolean value){clearAttempts(prefs.edit().putBoolean("auto_"+id,value),id).remove("auto_status_"+id).apply();}
    boolean stopFailed(String id){return prefs.getBoolean("attempt_failed_"+id,false);}
    void pauseAfterFailedStop(String id,String text){
        // Keep background recording, the selected limit and all attempt counters intact.
        prefs.edit().putBoolean("attempt_failed_"+id,true).putBoolean("monitor_paused",true)
            .putString("auto_status_"+id,text).putLong("auto_time_"+id,System.currentTimeMillis()).apply();
    }
    void resetAttempts(String id){clearAttempts(prefs.edit(),id).apply();}
    private SharedPreferences.Editor clearAttempts(SharedPreferences.Editor edit,String id){return edit.putLong("attempt_generation_"+id,prefs.getLong("attempt_generation_"+id,0)+1).putBoolean("attempt_"+id,false).remove("attempt_failed_"+id).remove("attempt_count_"+id).remove("attempt_at_"+id).remove("attempt_due_"+id).remove("attempt_done_"+id).remove("attempt_source_"+id);}
    String status(String id){return AppText.savedStatus(prefs.getString("auto_status_"+id,""));}
    void status(String id,String text){prefs.edit().putString("auto_status_"+id,text).putLong("auto_time_"+id,System.currentTimeMillis()).apply();}
    void disable(){SharedPreferences.Editor edit=prefs.edit().putBoolean("enabled",false).putBoolean("monitor_paused",true);for(String key:prefs.getAll().keySet())if(key.startsWith("auto_"))edit.remove(key);edit.apply();}
}
