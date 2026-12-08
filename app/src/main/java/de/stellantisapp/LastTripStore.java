package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

/** Last real cloud distance per vehicle, without account credentials or route coordinates. */
final class LastTripStore {
    private final SharedPreferences prefs;
    LastTripStore(Context context){prefs=context.getSharedPreferences("last_trips",Context.MODE_PRIVATE);}
    JSONObject read(String vehicle){
        try{JSONObject trip=new JSONObject(prefs.getString(vehicle,""));double distance=trip.optDouble("distance",Double.NaN);return Double.isFinite(distance)&&distance>=0?trip:null;}catch(Exception ignored){return null;}
    }
    void save(String vehicle,JSONObject trip) throws Exception {
        double distance=trip.optDouble("distance",Double.NaN);if(!Double.isFinite(distance)||distance<0)return;
        JSONObject stored=new JSONObject().put("distance",distance).put("id",trip.optString("id","")).put("savedAt",System.currentTimeMillis());
        prefs.edit().putString(vehicle,stored.toString()).apply();
    }
}
