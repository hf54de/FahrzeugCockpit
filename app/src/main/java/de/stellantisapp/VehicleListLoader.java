package de.stellantisapp;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A transient catalog failure must not invalidate an already known vehicle. */
final class VehicleListLoader {
    interface Fetch {List<StellantisClient.Vehicle> get() throws Exception;}
    static final class Result {
        final List<StellantisClient.Vehicle> vehicles;
        final Exception failure;
        Result(List<StellantisClient.Vehicle> vehicles,Exception failure){this.vehicles=Collections.unmodifiableList(new ArrayList<>(vehicles));this.failure=failure;}
        boolean cached(){return failure!=null;}
        boolean refreshAllowed(){return !(failure instanceof StellantisClient.ApiException&&((StellantisClient.ApiException)failure).status==429);}
    }
    static Result load(Fetch fetch,StellantisClient.Vehicle known)throws Exception{
        try{return new Result(fetch.get(),null);}
        catch(Exception failure){
            boolean temporary=failure instanceof IOException;
            if(failure instanceof StellantisClient.ApiException){
                StellantisClient.ApiException api=(StellantisClient.ApiException)failure;
                temporary=!api.rejectedGrant&&(api.status==429||api.status>=500&&api.status<=599);
            }
            if(!temporary||known==null||known.id.isEmpty()||known.vin.isEmpty())throw failure;
            return new Result(Collections.singletonList(known),failure);
        }
    }
}
