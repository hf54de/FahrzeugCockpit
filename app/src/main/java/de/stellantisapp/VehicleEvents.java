package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Instant;

/** Live door/charging/climate states; never substitutes MQTT's lagging battery level. */
final class VehicleEvents {
    private JSONObject latest;
    private String lastLock="";
    private long lastLockAt=-1;
    void clear(){latest=null;lastLock="";lastLockAt=-1;}
    boolean hasKnownLock(){return !lastLock.isEmpty();}
    void restore(JSONObject stored){
        if(stored==null)return;String lock=VehicleSnapshot.normalizeLocks(stored.opt("state"));long at=stored.optLong("observedAt",0);
        if(!lock.isEmpty()&&at>0&&at>lastLockAt){lastLock=lock;lastLockAt=at;}
    }
    boolean accept(JSONObject event,String vin) {
        if(!vin.equalsIgnoreCase(event.optString("vin")))return false;
        long time=time(event.optString("date"));if(time<0)return false;
        if(latest!=null){long previous=time(latest.optString("date"));if(time<previous||time==previous&&event.optLong("obj_counter",0)<latest.optLong("obj_counter",0))return false;}
        latest=event;
        JSONObject doors=event.optJSONObject("doors_state");int code=doors==null?-1:doors.optInt("doors_locking_state",-1);
        if((code==1||code==3)&&time>=lastLockAt){lastLock=code==1?"Locked":"Unlocked";lastLockAt=time;}
        return true;
    }
    VehicleSnapshot apply(VehicleSnapshot snapshot) throws Exception {
        if(snapshot==null)return null;
        JSONObject event=latest==null?new JSONObject():latest;
        JSONObject raw=new JSONObject(snapshot.raw.toString());long eventTime=time(event.optString("date"));
        JSONObject doorEvent=event.optJSONObject("doors_state");
        JSONObject doors=raw.optJSONObject("doorsState");
        String restLock=doors==null?"":VehicleSnapshot.normalizeLocks(doors.opt("lockedStates"));
        if(!restLock.isEmpty()&&!raw.has("_appLockAt")){
            long restTime=time(doors.optString("updatedAt",doors.optString("createdAt","")));
            if(restTime<0)restTime=time(raw.optString("updatedAt",""));
            if(lastLock.isEmpty()||restTime>=lastLockAt){lastLock=restLock;lastLockAt=restTime>=0?restTime:snapshot.receivedAt;}
        }
        if(doorEvent!=null&&(doors==null||newer(eventTime,doors,raw))){
            if(doors==null){doors=new JSONObject();raw.put("doorsState",doors);}
            // Lock state has independent freshness: missing or transient values never clear it.
            JSONArray open=doorEvent.optJSONArray("doors_opening_state");
            if(open!=null){JSONArray opening=doors.optJSONArray("opening");if(opening==null){opening=new JSONArray();doors.put("opening",opening);}
                String[] names={"Driver","Passenger","RearLeft","RearRight","Trunk"};
                for(int i=0;i<Math.min(5,open.length());i++){
                    Object value=open.opt(i);if(!(value instanceof Boolean)&&!(value instanceof Number))continue;
                    boolean isOpen=value instanceof Boolean?(Boolean)value:((Number)value).intValue()!=0;JSONObject target=null;
                    for(int j=0;j<opening.length();j++){JSONObject entry=opening.optJSONObject(j);if(entry!=null&&names[i].equals(entry.optString("identifier")))target=entry;}
                    if(target==null){target=new JSONObject().put("identifier",names[i]);opening.put(target);}target.put("state",isOpen?"Open":"Closed");
                }
            }
        }
        if(!lastLock.isEmpty()){child(raw,"doorsState").put("lockedStates",new JSONArray().put(lastLock));raw.put("_appLockAt",lastLockAt);}
        JSONObject chargeEvent=event.optJSONObject("charging_state");JSONArray energies=raw.optJSONArray("energies");
        if(chargeEvent!=null&&energies!=null)for(int i=0;i<energies.length();i++){
            JSONObject energy=energies.optJSONObject(i);if(energy==null||!"Electric".equalsIgnoreCase(energy.optString("type"))||!newer(eventTime,energy,raw))continue;
            JSONObject charging=child(child(energy,"extension"),"electric");charging=child(charging,"charging");
            int hmi=chargeEvent.optInt("hmi_state",-1);String status=hmi==0?"Disconnected":hmi==1?"InProgress":hmi==3?"Stopped":"";
            if(!status.isEmpty())charging.put("status",status);
            if(chargeEvent.has("cable_detected")){int plugged=chargeEvent.optInt("cable_detected",-1);if(plugged==0||plugged==1)charging.put("plugged",plugged==0);}
            JSONObject program=chargeEvent.optJSONObject("program");if(program!=null){int hour=program.optInt("hour",-1),minute=program.optInt("minute",-1);if(hour>=0&&hour<24&&minute>=0&&minute<60)charging.put("nextDelayedTime","PT"+hour+"H"+minute+"M");}
        }
        JSONObject climateEvent=event.optJSONObject("precond_state");
        if(climateEvent!=null){JSONObject pre=raw.optJSONObject("preconditioning");if(pre==null)pre=raw.optJSONObject("preconditionning");
            JSONObject air=pre==null?null:pre.optJSONObject("airConditioning");
            if(newer(eventTime,air,raw)){int code=climateEvent.optInt("status",-1);String status=code==0?"Disabled":code==1?"Enabled":code==2?"Finished":"";
                if(!status.isEmpty())child(child(raw,"preconditioning"),"airConditioning").put("status",status);
            }
        }
        return VehicleSnapshot.parse(raw,snapshot.receivedAt);
    }
    private static JSONObject child(JSONObject object,String key) throws Exception {JSONObject child=object.optJSONObject(key);if(child==null){child=new JSONObject();object.put(key,child);}return child;}
    private static boolean newer(long event,JSONObject section,JSONObject root){long reference=section==null?-1:time(section.optString("createdAt",section.optString("updatedAt","")));if(reference<0)reference=time(root.optString("updatedAt",""));return reference<0||event>=reference;}
    private static long time(String value){try{return Instant.parse(value).toEpochMilli();}catch(Exception ignored){return -1;}}
}
