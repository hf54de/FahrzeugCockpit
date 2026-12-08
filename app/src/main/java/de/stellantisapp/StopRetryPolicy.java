package de.stellantisapp;

/** Timing/count rules use persisted state; fresh REST charging data is required for every send. */
final class StopRetryPolicy {
    static final int MAX_ATTEMPTS=3;
    static final long DELAY=60000L;
    static boolean ready(VehicleSnapshot fresh,int target,long now,int count,long due,long previousAttempt,long previousSource,boolean completed){
        if(completed||count<0||count>=MAX_ATTEMPTS||!ChargeLimitPolicy.shouldStop(fresh,target,now))return false;
        if(count==0)return true;
        if(now<due||fresh.receivedAt<=previousAttempt)return false;
        return java.time.Instant.parse(fresh.updatedAt).toEpochMilli()>=previousSource;
    }
}
