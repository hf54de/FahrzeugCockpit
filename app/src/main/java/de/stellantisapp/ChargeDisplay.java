package de.stellantisapp;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Display policy only. Never changes stored measurements, command logs or charge control. */
final class ChargeDisplay {
    static final double TOP_UP_POINTS=2.0;
    static boolean topUp(JSONObject main,JSONObject part,List<Long> disconnects){
        if(!ChargeHistory.credible(main)||part==null||part.optBoolean("cable_uncertain")||!part.has("start_level")||!part.has("last_level"))return false;
        if(!main.optString("id").isEmpty()&&main.optString("id").equals(part.optString("id")))return false;
        double from=part.optDouble("start_level"),to=part.optDouble("last_level"),gain=to-from;
        long begin=part.optLong("first_charge_at",part.optLong("start_at",ChargeHistory.at(part))),end=ChargeHistory.at(main);
        if(!Double.isFinite(from)||!Double.isFinite(to)||from<0||to>100||gain<0||gain>TOP_UP_POINTS||from<main.optDouble("last_level")-TOP_UP_POINTS||begin<end||begin<=main.optLong("start_at")||begin-end>7L*24*60*60*1000)return false;
        // Energy timestamps and local receipt times can differ within one stored minute.
        for(long unplug:disconnects)if(unplug>=end-60000&&unplug<=begin)return false;
        return true;
    }
    static JSONObject prefer(JSONObject prior,JSONObject next,List<Long> disconnects){return topUp(prior,next,disconnects)?prior:ChargeHistory.prefer(prior,next);}
    static List<JSONObject> visible(List<JSONObject> sessions,List<Long> disconnects){
        List<JSONObject> result=new ArrayList<>();JSONObject main=null;
        for(JSONObject session:sessions){if(topUp(main,session,disconnects))continue;result.add(session);main=session;}
        return result;
    }
    static boolean hidden(List<JSONObject> mains,JSONObject part,List<Long> disconnects){for(JSONObject main:mains)if(topUp(main,part,disconnects))return true;return false;}
}
