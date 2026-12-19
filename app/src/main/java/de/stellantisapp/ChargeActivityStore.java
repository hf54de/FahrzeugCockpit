package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;

/** Persistent per-vehicle summaries and seven-day charge events; no command counts. */
final class ChargeActivityStore {
    static final String PREFERENCES="charge_activity";
    private static final Object LOCK=new Object();
    private static final long WEEK=7L*24*60*60*1000;
    private final SharedPreferences prefs;
    ChargeActivityStore(Context context){this(context.getSharedPreferences(PREFERENCES,Context.MODE_PRIVATE));}
    ChargeActivityStore(SharedPreferences prefs){this.prefs=prefs;}
    static void record(Context context,String vehicle,VehicleSnapshot sample){try{new ChargeActivityStore(context).record(vehicle,ChargeActivity.Observation.rest(sample));}catch(RuntimeException ignored){/* Never invalidate a successful vehicle response. */}}
    void record(String vehicle,ChargeActivity.Observation observation){
        if(vehicle==null||vehicle.isEmpty()||observation==null)return;
        synchronized(LOCK){try{
            String key="vehicle:"+vehicle,old=prefs.getString(key,"{}");ChargeActivity activity=new ChargeActivity(old);
            List<String> changes=activity.observe(observation);String saved=activity.state.toString();if(saved.equals(old)&&changes.isEmpty())return;
            JSONArray events=events(observation.observedAt);for(String text:changes)events.put(new JSONObject().put("time",observation.observedAt).put("text",DiagnosticData.text("Ladeereignis: ","Charging event: ")+text));
            prefs.edit().putString(key,saved).putString("events",events.toString()).apply();
        }catch(Exception ignored){/* Recording must never invalidate a successful vehicle response. */}}
    }
    String summary(String vehicle){synchronized(LOCK){return new ChargeActivity(prefs.getString("vehicle:"+vehicle,"{}")).summary();}}
    JSONArray events(long now){synchronized(LOCK){JSONArray kept=new JSONArray();try{JSONArray saved=new JSONArray(prefs.getString("events","[]"));for(int i=0;i<saved.length();i++){JSONObject item=saved.optJSONObject(i);if(item!=null&&item.optLong("time")>=now-WEEK)kept.put(item);}}catch(Exception ignored){}return kept;}}
    boolean clearEvents(){synchronized(LOCK){return prefs.edit().remove("events").commit();}}
}
