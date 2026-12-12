package de.stellantisapp;

import android.content.Context;
import java.util.function.BooleanSupplier;

/** Called only on AppRuntime.IO, including background commands and token renewal. */
final class PollEngine {
    static VehicleSnapshot refresh(Context context,BooleanSupplier allowed,boolean promptFastMonitor)throws Exception{
        BackgroundSettings settings=new BackgroundSettings(context);StellantisClient.Vehicle vehicle=settings.selected();
        if(vehicle==null||!allowed.getAsBoolean())return null;
        StellantisClient client=AppRuntime.client(context);
        if(!client.hasSession()){if(allowed.getAsBoolean()&&settings.enabled())AuthNotifications.requireLogin(context);throw new AuthenticationRequiredException();}
        VehicleSnapshot fresh;
        try{fresh=Diagnostics.fetch(context,client,vehicle,"background");}catch(Exception error){
            if(AuthFailurePolicy.expiredSession(client,error)){
                if(allowed.getAsBoolean()&&settings.enabled())AuthNotifications.requireLogin(context);
                throw new AuthenticationRequiredException();
            }
            throw error;
        }
        AuthNotifications.resolved(context);
        if(!allowed.getAsBoolean()||!settings.selected(vehicle.id))return null;
        LastVehicleStore cache=new LastVehicleStore(context);VehicleEvents events=new VehicleEvents();
        events.restore(new LastLockStore(context).read(vehicle.id));
        VehicleSnapshot withTrip=fresh.withTrip(new LastTripStore(context).read(vehicle.id));
        VehicleSnapshot merged=LastVehicleStore.merge(cache.read(vehicle.id),events.apply(withTrip));cache.save(vehicle.id,merged);new LastLockStore(context).save(vehicle.id,merged);
        try(BatteryHistory history=new BatteryHistory(context)){history.record(vehicle.id,fresh);}
        settings.prefs.edit().putLong("last_poll",System.currentTimeMillis()).putString("poll_status",AppText.text("Fahrzeugwerte gespeichert.")).apply();
        VehicleAutomation.evaluate(context,AppRuntime.remote(context,client),vehicle,fresh,allowed);
        if(promptFastMonitor&&!settings.stopFailed(vehicle.id)&&settings.enabled()&&!settings.prefs.getBoolean("monitor_paused",false)&&"InProgress".equals(fresh.charging)&&!ChargingMonitor.active)ChargingMonitor.offer(context);
        return fresh;
    }
}
