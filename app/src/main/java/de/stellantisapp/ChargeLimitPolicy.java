package de.stellantisapp;

import java.time.Instant;

/** A stop is decided only from a new REST observation, never from merged cached fields. */
final class ChargeLimitPolicy {
    static boolean fresh(VehicleSnapshot state,long now){
        if(state==null||state.raw.optBoolean("_appCached")||state.receivedAt<=0||now-state.receivedAt>120000||state.receivedAt>now+300000)return false;
        try{long at=Instant.parse(state.updatedAt).toEpochMilli();return at<=now+300000&&now-at<=30L*60000;}catch(Exception ignored){return false;}
    }
    static boolean shouldStop(VehicleSnapshot state,int limit,long now){
        return limit>=1&&limit<=100&&fresh(state,now)&&state.level!=null&&state.level>=limit&&Boolean.TRUE.equals(state.plugged)&&"InProgress".equals(state.charging);
    }
    static boolean endedAfter(VehicleSnapshot state,long now,long previousSource){
        return ended(state,now)&&Instant.parse(state.updatedAt).toEpochMilli()>previousSource;
    }
    static boolean ended(VehicleSnapshot state,long now){
        return fresh(state,now)&&(Boolean.FALSE.equals(state.plugged)||"Stopped".equals(state.charging)||"Finished".equals(state.charging)||"Disconnected".equals(state.charging));
    }
}
