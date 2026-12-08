package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

/** Last reported lock state and original timestamp; no credentials or inferred command state. */
final class LastLockStore {
    private final SharedPreferences prefs;
    LastLockStore(Context context){prefs=context.getSharedPreferences("last_locks",Context.MODE_PRIVATE);}
    JSONObject read(String vehicle){try{return new JSONObject(prefs.getString(vehicle,""));}catch(Exception ignored){return null;}}
    void save(String vehicle,VehicleSnapshot snapshot){
        if(snapshot==null||snapshot.locks.isEmpty()||snapshot.lockStateAt<=0)return;
        try{String value=new JSONObject().put("state",snapshot.locks).put("observedAt",snapshot.lockStateAt).toString();
            if(!value.equals(prefs.getString(vehicle,"")))prefs.edit().putString(vehicle,value).apply();
        }catch(Exception ignored){}
    }
}
