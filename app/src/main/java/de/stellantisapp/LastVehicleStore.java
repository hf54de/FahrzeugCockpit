package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;

/** Latest reported vehicle values only, never connection state, credentials or commands. */
final class LastVehicleStore {
    private final SharedPreferences prefs;
    LastVehicleStore(Context context){prefs=context.getSharedPreferences("last_vehicle_values",Context.MODE_PRIVATE);}
    VehicleSnapshot read(String vehicle){
        try{
            JSONObject saved=new JSONObject(prefs.getString(vehicle,""));
            JSONObject raw=saved.getJSONObject("values");raw.put("_appCached",true);
            return VehicleSnapshot.parse(raw,saved.getLong("receivedAt"));
        }catch(Exception ignored){return null;}
    }
    void save(String vehicle,VehicleSnapshot snapshot){
        if(snapshot==null||snapshot.receivedAt<=0)return;
        try{
            JSONObject raw=new JSONObject(snapshot.raw.toString());raw.remove("_appCached");
            String value=new JSONObject().put("values",raw).put("receivedAt",snapshot.receivedAt).toString();
            if(!value.equals(prefs.getString(vehicle,"")))prefs.edit().putString(vehicle,value).apply();
        }catch(Exception ignored){}
    }
    static VehicleSnapshot merge(VehicleSnapshot previous,VehicleSnapshot incoming)throws Exception{
        if(incoming==null)return previous;
        JSONObject raw=previous==null?new JSONObject():new JSONObject(previous.raw.toString());
        mergeObject(raw,incoming.raw);
        raw.put("_appCached",false);
        return VehicleSnapshot.parse(raw,incoming.receivedAt);
    }
    private static void mergeObject(JSONObject target,JSONObject source)throws Exception{
        // The API uses both spellings. Keep one branch so a partial update cannot hide it.
        if(target.has("preconditionning")&&!target.has("preconditioning"))target.put("preconditioning",target.opt("preconditionning"));
        for(Iterator<String> keys=source.keys();keys.hasNext();){
            String original=keys.next(),key="preconditionning".equals(original)?"preconditioning":original;
            Object next=source.opt(original),old=target.opt(key);
            if(next==null||next==JSONObject.NULL)continue;
            if(next instanceof String){String text=((String)next).trim();if(text.isEmpty()||"Unknown".equalsIgnoreCase(text)||"Unavailable".equalsIgnoreCase(text))continue;}
            if("lockedStates".equals(key)&&VehicleSnapshot.normalizeLocks(next).isEmpty())continue;
            if(next instanceof JSONObject){JSONObject child=old instanceof JSONObject?(JSONObject)old:new JSONObject();mergeObject(child,(JSONObject)next);target.put(key,child);}
            else if(next instanceof JSONArray){
                JSONArray array=(JSONArray)next;if(array.length()==0)continue;
                target.put(key,mergeArray(old instanceof JSONArray?(JSONArray)old:new JSONArray(),array));
            }else target.put(key,next);
        }
    }
    private static JSONArray mergeArray(JSONArray target,JSONArray source)throws Exception{
        JSONObject first=source.optJSONObject(0);
        String identity=first!=null&&first.has("type")?"type":first!=null&&first.has("identifier")?"identifier":"";
        if(identity.isEmpty())return new JSONArray(source.toString());
        for(int i=0;i<source.length();i++){
            JSONObject item=source.optJSONObject(i);if(item==null)continue;
            JSONObject match=null;
            for(int j=0;j<target.length();j++){JSONObject candidate=target.optJSONObject(j);if(candidate!=null&&candidate.optString(identity).equalsIgnoreCase(item.optString(identity))){match=candidate;break;}}
            if(match==null){match=new JSONObject();target.put(match);}mergeObject(match,item);
        }
        return target;
    }
}
