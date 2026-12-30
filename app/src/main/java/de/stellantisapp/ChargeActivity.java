package de.stellantisapp;

import org.json.JSONObject;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Observed charging sessions only; never infers unseen sessions or sends commands. */
final class ChargeActivity {
    static final long CLOSE=5L*60000;
    static final class Observation {
        final long at,observedAt;final Double level;final Boolean plugged,running;final boolean dated,limit80;final String status;
        Observation(long at,long observedAt,Double level,Boolean plugged,Boolean running,boolean dated,boolean limit80,String status){this.at=at;this.observedAt=observedAt;this.level=level;this.plugged=plugged;this.running=running;this.dated=dated;this.limit80=limit80;this.status=status;}
        static Observation rest(VehicleSnapshot sample){
            if(sample==null||sample.raw.optBoolean("_appCached")||sample.receivedAt<=0)return null;
            long at=time(sample.updatedAt);boolean dated=at>0;if(!dated)at=sample.receivedAt;
            Boolean running="InProgress".equals(sample.charging)?Boolean.TRUE:ended(sample.charging)||Boolean.FALSE.equals(sample.plugged)?Boolean.FALSE:null;
            if(Boolean.FALSE.equals(sample.plugged))running=false;
            return new Observation(at,sample.receivedAt,sample.level,sample.plugged,running,dated,Boolean.TRUE.equals(sample.chargeLimit80),sample.charging);
        }
        static Observation live(JSONObject event,long now){
            JSONObject charge=event.optJSONObject("charging_state");long at=time(event.optString("date"));if(charge==null||at<=0)return null;
            int status=integer(charge,"hmi_state"),cable=integer(charge,"cable_detected");
            Boolean plugged=cable==0?Boolean.TRUE:cable==1?Boolean.FALSE:null;
            Boolean running=status==1?Boolean.TRUE:status==0||status==3?Boolean.FALSE:null;
            if(Boolean.FALSE.equals(plugged))running=false;
            // Live charge levels are deliberately excluded: they can lag behind REST values.
            return new Observation(at,now,null,plugged,running,true,false,status==3?"Stopped":status==0?"Disconnected":status==1?"InProgress":"");
        }
        private static int integer(JSONObject object,String key){Object value=object.opt(key);return value instanceof Number?((Number)value).intValue():-1;}
    }
    final JSONObject state;
    final List<JSONObject> completedSessions=new ArrayList<>();
    ChargeActivity(String saved){JSONObject parsed;try{parsed=new JSONObject(saved);}catch(Exception bad){parsed=new JSONObject();}state=parsed;}
    List<String> observe(Observation o)throws Exception{
        completedSessions.clear();List<String> events=new ArrayList<>();if(o==null||o.at<=0||o.at>o.observedAt+CLOSE)return events;
        long previousSeen=state.optLong("seen_at");state.put("seen_at",Math.max(previousSeen,o.observedAt));
        boolean plugNew=o.plugged!=null&&(!state.has("plugged")||o.at>state.optLong("plug_at"));
        boolean runNew=o.running!=null&&(!state.has("running")||o.at>state.optLong("run_at"));
        boolean levelNew=o.level!=null&&(!state.has("level")||o.at>state.optLong("level_at"));
        Boolean oldPlug=state.has("plugged")?state.getBoolean("plugged"):null;
        Boolean oldRun=state.has("running")?state.getBoolean("running"):null;
        long previousRunAt=state.optLong("run_at");
        if(plugNew){if(oldPlug!=null&&!oldPlug.equals(o.plugged))events.add(t(o.plugged?"Ladekabel eingesteckt – vom Fahrzeug gemeldet.":"Ladekabel abgezogen – vom Fahrzeug gemeldet.",o.plugged?"Charging cable connected – reported by the vehicle.":"Charging cable disconnected – reported by the vehicle."));state.put("plugged",o.plugged).put("plug_at",o.at);}
        JSONObject session=state.optJSONObject("session");
        boolean starting=runNew&&Boolean.TRUE.equals(o.running)&&!Boolean.TRUE.equals(oldRun);
        boolean ending=runNew&&Boolean.FALSE.equals(o.running)&&Boolean.TRUE.equals(oldRun);
        boolean stopSample=ending,resuming=false;
        long endAt=o.at;
        boolean unplugged=plugNew&&Boolean.FALSE.equals(o.plugged);
        boolean definiteEnd=unplugged||runNew&&"Finished".equals(o.status);
        long pending=session==null?0:session.optLong("pending_stop_at");
        if(session!=null&&session.optBoolean("active")&&pending>0){
            if(unplugged||runNew&&Boolean.FALSE.equals(o.running)){
                ending=true;
                // Keep the first observed stop time unless a later level proves more charging.
                endAt=levelNew&&session.has("last_level")&&o.level>session.optDouble("last_level")?o.at:pending;
            }else if(starting){
                resuming=o.at-pending<=CLOSE&&Boolean.TRUE.equals(oldPlug)&&Boolean.TRUE.equals(o.plugged)
                    &&(!levelNew||!session.has("last_level")||o.level>=session.optDouble("last_level"));
                if(resuming){starting=false;session.remove("pending_stop_at");}
                else{
                    finish(session,pending,o,events);
                    completedSessions.add(new JSONObject(session.toString()));
                }
            }
        }else if(session!=null&&ending&&!definiteEnd){
            // A single Stopped/Disconnected status may be transient. No extra server request.
            session.put("pending_stop_at",o.at);ending=false;
        }
        if(starting){
            boolean partial=oldRun==null||previousRunAt<=0||o.at-previousRunAt>CLOSE||!o.dated||o.observedAt-o.at>CLOSE||o.level==null;
            session=new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("start_known",Boolean.FALSE.equals(oldRun)&&o.dated).put("active",true).put("start_at",o.at).put("first_charge_at",o.at).put("cable_uncertain",previousSeen>0&&o.observedAt-previousSeen>2L*60*60*1000).put("partial",partial);
            if(o.level!=null)session.put("start_level",o.level).put("last_level",o.level);
            else if(state.has("level")&&Math.abs(o.at-state.optLong("level_at"))<=CLOSE)session.put("start_level",state.getDouble("level")).put("last_level",state.getDouble("level"));
            state.put("session",session);
            events.add(oldRun==null?t("Laden bereits aktiv – Erfassung begonnen.","Charging already active – recording started."):t("Laden begonnen – vom Fahrzeug gemeldet.","Charging started – reported by the vehicle."));
        }
        if(session!=null&&session.optBoolean("active")){
            if(runNew&&previousRunAt>0&&o.at-previousRunAt>CLOSE)session.put("partial",true);
            if(!o.dated)session.put("partial",true);
            if(levelNew&&o.at>=session.optLong("start_at")){
                boolean afterEndSignal=state.has("running")&&!state.optBoolean("running")&&!starting;
                if(!afterEndSignal||resuming||ending){
                    if(!session.has("start_level")){session.put("start_level",o.level);session.put("partial",true);}
                    if((stopSample||ending)&&session.has("last_level")&&o.level<session.optDouble("last_level"))session.put("partial",true);
                    else session.put("last_level",o.level).put("last_at",o.at);
                }
            }
            if(ending){
                if(!levelNew||o.level==null)session.put("partial",true);
                finish(session,endAt,o,events);
            }
        }
        if(runNew)state.put("running",o.running).put("run_at",o.at);
        if(levelNew)state.put("level",o.level).put("level_at",o.at);
        return events;
    }
    private static void finish(JSONObject session,long at,Observation o,List<String> events)throws Exception{
        session.remove("pending_stop_at");session.put("active",false).put("end_at",at);
        String reason=Boolean.FALSE.equals(o.plugged)?t("Laden beendet; Ladekabel ist abgezogen.","Charging ended; cable is disconnected."):"Finished".equals(o.status)&&o.limit80&&o.level!=null&&o.level>=80?t("Laden abgeschlossen; 80-%-Ladegrenze war aktiviert.","Charging completed; the 80% charge limit was enabled."):t("Laden beendet – vom Fahrzeug gemeldet.","Charging ended – reported by the vehicle.");
        events.add(reason+" "+values(session)+(session.optBoolean("partial")?t(" Erfassung unvollständig."," Recording incomplete."):""));
    }
    String summary(){return summary(state.optJSONObject("session"));}
    static String summary(JSONObject session){if(session==null)return "";
        return (session.optBoolean("active")?t("Aktuelle Ladung: ","Current charge: "):t("Letzte Ladung: ","Last charge: "))+values(session);
    }
    private static String values(JSONObject session){
        String from=session.has("start_level")?number(session.optDouble("start_level"))+" %":"—";
        String to=session.has("last_level")?number(session.optDouble("last_level"))+" %":"—";
        String delta=t("Zuwachs nicht bestimmbar","Increase unavailable");
        if(session.has("start_level")&&session.has("last_level")){
            double change=session.optDouble("last_level")-session.optDouble("start_level");
            if(change>=0)delta="+"+number(change)+t(" Prozentpunkte"," percentage points");
        }
        return from+" → "+to+" · "+delta;
    }
    private static String number(double value){return String.format(AppText.english()?Locale.UK:Locale.GERMANY,Math.abs(value-Math.rint(value))<0.0001?"%.0f":"%.1f",value);}
    private static String t(String de,String en){return DiagnosticData.text(de,en);}
    private static long time(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception ignored){return 0;}}
    private static boolean ended(String status){return "Stopped".equals(status)||"Finished".equals(status)||"Disconnected".equals(status);}
}
