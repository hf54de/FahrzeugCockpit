package de.stellantisapp;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Reconstructs observed increases from raw local readings, never chart anchors or server calls. */
final class ChargeHistory {
    static final long PAUSE=5L*60000;
    static boolean credible(JSONObject s){return s!=null&&s.has("start_level")&&s.has("last_level")&&Double.isFinite(s.optDouble("start_level"))&&Double.isFinite(s.optDouble("last_level"))&&s.optDouble("start_level")>=0&&s.optDouble("last_level")<=100&&s.optDouble("last_level")>s.optDouble("start_level");}
    static long at(JSONObject s){return s==null?0:s.optLong("end_at",s.optLong("last_at",s.optLong("start_at")));}
    static JSONObject prefer(JSONObject prior,JSONObject next){
        if(!credible(next))return prior;if(!credible(prior))return next;
        if(prior.optString("id").equals(next.optString("id"))&&!prior.optString("id").isEmpty()){
            if(!prior.optBoolean("active")&&next.optBoolean("active")&&next.optDouble("last_level")<=prior.optDouble("last_level"))return prior;
            return at(next)>=at(prior)?next:prior;
        }
        if(prior.optBoolean("history_recovered")&&next.optBoolean("history_recovered")
            &&(next.optLong("start_at")>at(prior)||prior.optLong("start_at")>at(next)))return at(next)>=at(prior)?next:prior;
        if(prior.optBoolean("history_recovered")&&covers(prior,next)){
            if(prior.optBoolean("active")&&!next.optBoolean("active"))try{JSONObject ended=new JSONObject(prior.toString());ended.put("active",false).put("end_at",next.optLong("end_at"));ended.remove("pending_stop_at");return ended;}catch(Exception ignored){}
            return prior;
        }
        if(next.optBoolean("history_recovered")&&covers(next,prior))return next;
        return at(next)>=at(prior)?next:prior;
    }
    static boolean covers(JSONObject full,JSONObject part){
        return credible(full)&&part!=null&&part.optLong("start_at",at(part))>=full.optLong("start_at")-60000
            &&at(part)<=at(full)+PAUSE&&at(part)>=full.optLong("start_at")
            &&part.has("start_level")&&part.has("last_level")&&part.optDouble("start_level")>=full.optDouble("start_level")&&part.optDouble("last_level")<=full.optDouble("last_level");
    }
    static List<JSONObject> sessions(List<BatteryHistory.Point> points,List<Long> disconnects,long gap)throws Exception{
        List<JSONObject> result=new ArrayList<>();JSONObject session=null;BatteryHistory.Point previous=null,stop=null;
        for(BatteryHistory.Point p:points){
            if(p.time<=0||p.time!=p.observedAt||!Double.isFinite(p.level)||p.level<0||p.level>100||previous!=null&&p.time<=previous.time)continue;
            boolean boundary=previous!=null&&(p.breakBefore||p.time-previous.time>gap||disconnected(disconnects,previous.time,p.time));
            if(session!=null&&p.charging==null&&p.time-session.optLong("last_at")>gap)boundary=true;
            if(session!=null&&boundary){if(previous!=null&&p.time-previous.time<=gap&&Boolean.FALSE.equals(p.charging)){stop=p;if(p.level>=session.optDouble("last_level"))session.put("last_level",p.level);}close(session,stop);if(credible(session))result.add(session);session=null;stop=null;}
            if(Boolean.TRUE.equals(p.charging)){
                if(session!=null&&stop!=null&&p.time-stop.time>PAUSE){close(session,stop);if(credible(session))result.add(session);session=null;stop=null;}
                if(session==null){
                    BatteryHistory.Point first=p;
                    if(!boundary&&previous!=null&&!Boolean.TRUE.equals(previous.charging)&&p.level>previous.level)first=previous;
                    boolean known=first==p&&previous!=null&&Boolean.FALSE.equals(previous.charging)&&!boundary;
                    session=new JSONObject().put("id","history-"+first.time).put("history_recovered",true).put("active",true).put("start_at",first.time).put("first_charge_at",p.time).put("cable_uncertain",boundary).put("start_known",known).put("start_level",first.level).put("last_level",p.level).put("last_at",p.time);
                }else{session.put("last_level",p.level).put("last_at",p.time);stop=null;session.remove("pending_stop_at");}
            }else if(session!=null&&Boolean.FALSE.equals(p.charging)){
                if(stop==null){stop=p;session.put("pending_stop_at",p.time);if(p.level>=session.optDouble("last_level"))session.put("last_level",p.level).put("last_at",p.time);}
                if(p.time-stop.time>=PAUSE){close(session,stop);if(credible(session))result.add(session);session=null;stop=null;}
            }
            previous=p;
        }
        if(session!=null&&credible(session))result.add(session);
        return result;
    }
    private static void close(JSONObject session,BatteryHistory.Point stop)throws Exception{
        session.remove("pending_stop_at");session.put("active",false).put("end_known",stop!=null).put("end_at",stop==null?session.optLong("last_at"):stop.time);
    }
    private static boolean disconnected(List<Long> boundaries,long from,long to){for(long at:boundaries)if(at>from&&at<=to)return true;return false;}
}
