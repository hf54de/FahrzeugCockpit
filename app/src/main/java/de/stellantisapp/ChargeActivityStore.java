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
            JSONArray events=storedEvents(observation.observedAt);
            for(String text:changes)if(text.startsWith("Ladekabel ")||text.startsWith("Charging cable "))events.put(new JSONObject().put("time",observation.observedAt).put("text",DiagnosticData.text("Ladeereignis: ","Charging event: ")+text));
            for(JSONObject completed:activity.completedSessions)upsert(events,completed,observation.observedAt);
            JSONObject session=activity.state.optJSONObject("session");
            JSONObject previous=new ChargeActivity(old).state.optJSONObject("session");
            if(session!=null&&(previous==null||!session.toString().equals(previous.toString()))){
                if(!session.has("id"))session.put("id",java.util.UUID.randomUUID().toString());
                upsert(events,session,observation.observedAt);
            }
            saved=activity.state.toString();
            prefs.edit().putString(key,saved).putString("events",events.toString()).apply();
        }catch(Exception ignored){/* Recording must never invalidate a successful vehicle response. */}}
    }
    private static void upsert(JSONArray events,JSONObject session,long observedAt)throws Exception{
        if(!session.has("id"))session.put("id",java.util.UUID.randomUUID().toString());
        String id=session.getString("id");
        JSONObject item=new JSONObject().put("time",session.optLong(session.optBoolean("active")?"start_at":"end_at",observedAt)).put("recorded_at",observedAt).put("session_id",id).put("charge_session",new JSONObject(session.toString()));
        for(int i=0;i<events.length();i++)if(id.equals(events.getJSONObject(i).optString("session_id"))){events.put(i,item);return;}
        events.put(item);
    }
    String summary(String vehicle){synchronized(LOCK){return new ChargeActivity(prefs.getString("vehicle:"+vehicle,"{}")).summary();}}
    private JSONArray storedEvents(long now){JSONArray kept=new JSONArray();try{JSONArray saved=new JSONArray(prefs.getString("events","[]"));for(int i=0;i<saved.length();i++){JSONObject item=saved.optJSONObject(i);if(item!=null&&item.optLong("recorded_at",item.optLong("time"))>=now-WEEK)kept.put(item);}}catch(Exception ignored){}return kept;}
    JSONArray events(long now){synchronized(LOCK){JSONArray events=storedEvents(now);for(int i=0;i<events.length();i++){try{JSONObject item=events.getJSONObject(i),session=item.optJSONObject("charge_session");String text=session==null?ChargeActivityReport.legacy(item.optString("text"),item.optLong("time")):ChargeActivityReport.format(session);item.put("text",text);}catch(Exception ignored){}}return events;}}
    boolean clearEvents(){synchronized(LOCK){return prefs.edit().remove("events").commit();}}
}
