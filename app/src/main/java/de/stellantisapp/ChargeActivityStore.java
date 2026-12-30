package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Observed session state and independently retained, history-verified charge summaries. */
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
            JSONArray events=storedEvents(observation.observedAt);JSONObject verified=read("verified:"+vehicle);
            JSONArray boundaries=boundaries(vehicle,observation.observedAt);
            if(Boolean.FALSE.equals(observation.plugged)&&changes.stream().anyMatch(text->text.startsWith("Ladekabel ")||text.startsWith("Charging cable ")))boundaries.put(observation.at);
            List<Long> disconnects=times(boundaries);
            for(String text:changes)if(text.startsWith("Ladekabel ")||text.startsWith("Charging cable "))events.put(new JSONObject().put("time",observation.observedAt).put("vehicle_key",vehicle).put("cable",Boolean.FALSE.equals(observation.plugged)?"disconnected":"connected").put("text",DiagnosticData.text("Ladeereignis: ","Charging event: ")+text));
            for(JSONObject completed:activity.completedSessions){if(ChargeHistory.credible(completed)){verified=ChargeDisplay.prefer(verified,completed,disconnects);if(!ChargeDisplay.topUp(verified,completed,disconnects)&&!coveredByHistory(verified,completed))upsert(events,completed,observation.observedAt,vehicle);}}
            JSONObject session=activity.state.optJSONObject("session"),previous=new ChargeActivity(old).state.optJSONObject("session");
            if(session!=null&&(previous==null||!session.toString().equals(previous.toString()))&&ChargeHistory.credible(session)){
                verified=ChargeDisplay.prefer(verified,session,disconnects);
                if(!ChargeDisplay.topUp(verified,session,disconnects)&&!coveredByHistory(verified,session))upsert(events,session,observation.observedAt,vehicle);
            }
            SharedPreferences.Editor edit=prefs.edit().putString(key,activity.state.toString()).putString("events",events.toString()).putString("disconnects:"+vehicle,boundaries.toString());
            if(verified!=null)edit.putString("verified:"+vehicle,verified.toString());edit.apply();
        }catch(Exception ignored){/* Recording must never invalidate a successful vehicle response. */}}
    }
    private static boolean coveredByHistory(JSONObject verified,JSONObject session){return verified!=null&&verified.optBoolean("history_recovered")&&ChargeHistory.covers(verified,session);}
    private static void upsert(JSONArray events,JSONObject session,long observedAt,String vehicle)throws Exception{
        if(!session.has("id"))session.put("id",java.util.UUID.randomUUID().toString());
        String id=session.getString("id");
        JSONObject item=new JSONObject().put("time",session.optLong(session.optBoolean("active")?"start_at":"end_at",observedAt)).put("recorded_at",observedAt).put("vehicle_key",vehicle).put("session_id",id).put("charge_session",new JSONObject(session.toString()));
        for(int i=0;i<events.length();i++)if((!events.getJSONObject(i).has("vehicle_key")||vehicle.equals(events.getJSONObject(i).optString("vehicle_key")))&&id.equals(events.getJSONObject(i).optString("session_id"))){events.put(i,item);return;}
        events.put(item);
    }
    private JSONObject read(String key){try{return new JSONObject(prefs.getString(key,"{}"));}catch(Exception ignored){return new JSONObject();}}
    String summary(String vehicle){synchronized(LOCK){JSONObject current=new ChargeActivity(prefs.getString("vehicle:"+vehicle,"{}")).state.optJSONObject("session");JSONObject chosen=ChargeDisplay.prefer(read("verified:"+vehicle),current,times(savedBoundaries(vehicle)));return ChargeActivity.summary(ChargeHistory.credible(chosen)?chosen:current);}}
    void recover(String vehicle,List<BatteryHistory.Point> points,long now,long gap){
        if(vehicle==null||vehicle.isEmpty()||points.isEmpty())return;
        synchronized(LOCK){try{
            JSONArray old=storedEvents(now);List<Long> disconnects=new ArrayList<>();
            JSONArray boundaries=boundaries(vehicle,now);for(int i=0;i<boundaries.length();i++)if(!disconnects.contains(boundaries.optLong(i)))disconnects.add(boundaries.optLong(i));
            for(int i=0;i<old.length();i++){JSONObject item=old.getJSONObject(i);if(owns(item,vehicle)&&(item.optString("cable").equals("disconnected")||item.optString("text").startsWith("Ladeereignis: Ladekabel abgezogen")||item.optString("text").startsWith("Charging event: Charging cable disconnected"))&&!disconnects.contains(item.optLong("time")))disconnects.add(item.optLong("time"));}
            Boolean plugged=null;for(BatteryHistory.Point point:points)if(point.plugged!=null){if(Boolean.FALSE.equals(point.plugged)&&!Boolean.FALSE.equals(plugged)&&!disconnects.contains(point.time))disconnects.add(point.time);plugged=point.plugged;}
            List<JSONObject> observed=ChargeHistory.sessions(points,disconnects,gap),recovered=ChargeDisplay.visible(observed,disconnects);if(recovered.isEmpty())return;
            JSONObject verified=read("verified:"+vehicle);if(ChargeDisplay.hidden(recovered,verified,disconnects))verified=new JSONObject();
            for(JSONObject session:recovered)verified=ChargeDisplay.prefer(verified,session,disconnects);
            JSONArray kept=new JSONArray();
            for(int i=0;i<old.length();i++){
                JSONObject item=old.getJSONObject(i);boolean superseded=false;
                if(owns(item,vehicle)){
                    JSONObject existing=item.optJSONObject("charge_session");if(existing==null)existing=legacySession(item);
                    if(existing==null&&legacyStart(item.optString("text")))for(JSONObject part:observed)if(ChargeDisplay.hidden(recovered,part,disconnects)&&item.optLong("time")>=part.optLong("start_at")-60000&&item.optLong("time")<=ChargeHistory.at(part)+60000)superseded=true;
                    if(existing!=null){superseded=!ChargeHistory.credible(existing)||ChargeDisplay.hidden(recovered,existing,disconnects)||ChargeDisplay.topUp(verified,existing,disconnects);for(JSONObject session:recovered)if(ChargeHistory.covers(session,existing))superseded=true;}
                }
                if(!superseded)kept.put(item);
            }
            long cleared=prefs.getLong("events_cleared_at",0);
            for(JSONObject session:recovered)if(ChargeHistory.at(session)>cleared&&!ChargeDisplay.topUp(verified,session,disconnects))upsert(kept,session,ChargeHistory.at(session),vehicle);
            String events=kept.toString(),best=verified.toString();
            if(!events.equals(prefs.getString("events","[]"))||!best.equals(prefs.getString("verified:"+vehicle,"{}")))prefs.edit().putString("events",events).putString("verified:"+vehicle,best).putString("disconnects:"+vehicle,new JSONArray(disconnects).toString()).apply();
        }catch(Exception ignored){/* Raw readings remain intact if reconstruction is unavailable. */}}
    }
    private boolean owns(JSONObject event,String vehicle){
        if(event.has("vehicle_key"))return vehicle.equals(event.optString("vehicle_key"));
        int count=0;boolean selected=false;for(String key:prefs.getAll().keySet())if(key.startsWith("vehicle:")){count++;if(key.equals("vehicle:"+vehicle))selected=true;}
        if(count==1&&selected)return true;
        JSONObject state=read("vehicle:"+vehicle).optJSONObject("session");return state!=null&&!state.optString("id").isEmpty()&&state.optString("id").equals(event.optString("session_id"));
    }
    private static boolean legacyStart(String text){return text.startsWith("Ladeereignis: Laden begonnen")||text.startsWith("Ladeereignis: Laden bereits aktiv")||text.startsWith("Charging event: Charging started")||text.startsWith("Charging event: Charging already active");}
    private static JSONObject legacySession(JSONObject event){
        String text=event.optString("text");if(!(text.startsWith("Ladeereignis: Laden beendet")||text.startsWith("Ladeereignis: Laden abgeschlossen")||text.startsWith("Charging event: Charging ended")||text.startsWith("Charging event: Charging completed")))return null;
        java.util.regex.Matcher m=java.util.regex.Pattern.compile("([0-9]+(?:[.,][0-9]+)?) % → ([0-9]+(?:[.,][0-9]+)?) %").matcher(text);if(!m.find())return null;
        try{return new JSONObject().put("end_at",event.optLong("time")).put("start_level",Double.parseDouble(m.group(1).replace(',','.'))).put("last_level",Double.parseDouble(m.group(2).replace(',','.')));}catch(Exception ignored){return null;}
    }
    private JSONArray savedBoundaries(String vehicle){try{return new JSONArray(prefs.getString("disconnects:"+vehicle,"[]"));}catch(Exception ignored){return new JSONArray();}}
    private static List<Long> times(JSONArray values){List<Long> result=new ArrayList<>();for(int i=0;i<values.length();i++)result.add(values.optLong(i));return result;}
    private JSONArray boundaries(String vehicle,long now){JSONArray kept=new JSONArray();try{JSONArray saved=new JSONArray(prefs.getString("disconnects:"+vehicle,"[]"));for(int i=0;i<saved.length();i++){long at=saved.optLong(i);if(at>=now-WEEK&&at<=now+ChargeHistory.PAUSE)kept.put(at);}}catch(Exception ignored){}return kept;}
    private JSONArray storedEvents(long now){JSONArray kept=new JSONArray();try{JSONArray saved=new JSONArray(prefs.getString("events","[]"));for(int i=0;i<saved.length();i++){JSONObject item=saved.optJSONObject(i);if(item!=null&&item.optLong("recorded_at",item.optLong("time"))>=now-WEEK)kept.put(item);}}catch(Exception ignored){}return kept;}
    JSONArray events(long now){synchronized(LOCK){JSONArray events=storedEvents(now);for(int i=0;i<events.length();i++){try{JSONObject item=events.getJSONObject(i),session=item.optJSONObject("charge_session");String text=session==null?ChargeActivityReport.legacy(item.optString("text"),item.optLong("time")):ChargeActivityReport.format(session);item.put("text",text);}catch(Exception ignored){}}return events;}}
    boolean clearEvents(){synchronized(LOCK){return prefs.edit().remove("events").putLong("events_cleared_at",System.currentTimeMillis()).commit();}}
}
