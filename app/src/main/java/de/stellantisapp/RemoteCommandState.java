package de.stellantisapp;

import java.time.Instant;
import org.json.JSONArray;
import org.json.JSONObject;

/** Only observations dated after this operation can replace a missing command acknowledgement. */
final class RemoteCommandState {
    static boolean repeatable(RemoteCommand command){return command!=RemoteCommand.HORN&&command!=RemoteCommand.LIGHTS;}
    static boolean reached(RemoteCommand command,VehicleSnapshot state,long started,long now){
        if(state==null||state.raw.optBoolean("_appCached"))return false;
        boolean lock=command==RemoteCommand.LOCK||command==RemoteCommand.UNLOCK;
        if(lock&&state.lockStateAt>=started&&state.lockStateAt<=now+300000)
            return (command==RemoteCommand.LOCK?"Locked":"Unlocked").equals(state.locks);
        if(state.receivedAt<started||state.receivedAt>now+300000||now-state.receivedAt>120000)return false;
        JSONObject section=null;
        switch(command){
            case LOCK:case UNLOCK:
                section=state.raw.optJSONObject("doorsState");
                return dated(section,state.raw,started,now)&&(command==RemoteCommand.LOCK?"Locked":"Unlocked").equals(state.locks);
            case CLIMATE_START:case CLIMATE_STOP:
                JSONObject pre=state.raw.optJSONObject("preconditioning");if(pre==null)pre=state.raw.optJSONObject("preconditionning");
                section=pre==null?null:pre.optJSONObject("airConditioning");
                return dated(section,pre,started,now)&&Boolean.valueOf(command==RemoteCommand.CLIMATE_START).equals(state.conditioning);
            case CHARGE_START:case CHARGE_STOP:case LIMIT80_ON:case LIMIT80_OFF:
                JSONArray energies=state.raw.optJSONArray("energies");
                if(energies!=null)for(int i=0;i<energies.length();i++){JSONObject energy=energies.optJSONObject(i);if(energy!=null&&"Electric".equalsIgnoreCase(energy.optString("type")))section=energy;}
                if(!dated(section,state.raw,started,now))return false;
                if(command==RemoteCommand.LIMIT80_ON||command==RemoteCommand.LIMIT80_OFF)return Boolean.valueOf(command==RemoteCommand.LIMIT80_ON).equals(state.chargeLimit80);
                if(command==RemoteCommand.CHARGE_START)return "InProgress".equals(state.charging);
                return "Stopped".equals(state.charging)||"Finished".equals(state.charging)||"Disconnected".equals(state.charging)||Boolean.FALSE.equals(state.plugged);
            default:return false;
        }
    }
    static boolean observedAfter(RemoteCommand command,VehicleSnapshot state,long started,long now){
        if(state==null||state.raw.optBoolean("_appCached"))return false;
        if(command==RemoteCommand.LOCK||command==RemoteCommand.UNLOCK){
            if(state.lockStateAt>=started&&state.lockStateAt<=now+300000)return true;
            return dated(state.raw.optJSONObject("doorsState"),state.raw,started,now);
        }
        if(command==RemoteCommand.CLIMATE_START||command==RemoteCommand.CLIMATE_STOP){
            JSONObject pre=state.raw.optJSONObject("preconditioning");if(pre==null)pre=state.raw.optJSONObject("preconditionning");
            return dated(pre==null?null:pre.optJSONObject("airConditioning"),pre,started,now);
        }
        if(command==RemoteCommand.CHARGE_START||command==RemoteCommand.CHARGE_STOP||command==RemoteCommand.LIMIT80_ON||command==RemoteCommand.LIMIT80_OFF){
            JSONArray energies=state.raw.optJSONArray("energies");
            if(energies!=null)for(int i=0;i<energies.length();i++){JSONObject energy=energies.optJSONObject(i);if(energy!=null&&"Electric".equalsIgnoreCase(energy.optString("type")))return dated(energy,state.raw,started,now);}
            return false;
        }
        return dated(state.raw,state.raw,started,now);
    }
    private static boolean dated(JSONObject section,JSONObject fallback,long started,long now){
        if(section==null)return false;
        String at=section.optString("updatedAt",section.optString("createdAt",""));
        if(at.isEmpty()&&fallback!=null)at=fallback.optString("updatedAt",fallback.optString("createdAt",""));
        try{long time=Instant.parse(at).toEpochMilli();return time>=started&&time<=now+300000;}catch(Exception ignored){return false;}
    }
}
