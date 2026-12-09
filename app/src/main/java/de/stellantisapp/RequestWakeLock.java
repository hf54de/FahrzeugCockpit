package de.stellantisapp;

import android.content.Context;
import android.os.PowerManager;

/** Only a running foreground-service request is protected; never held between polls. */
final class RequestWakeLock implements AutoCloseable {
    private PowerManager.WakeLock lock;
    static RequestWakeLock acquire(Context context){
        RequestWakeLock result=new RequestWakeLock();
        try{PowerManager power=context.getSystemService(PowerManager.class);if(power!=null){result.lock=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"FahrzeugCockpit:minute_request");result.lock.setReferenceCounted(false);result.lock.acquire(90000L);}}
        catch(RuntimeException error){result.close();BackgroundTrace.add(context,AppText.text("Minutenabruf: kurzzeitiger CPU-Wachschutz nicht verfügbar."));}
        return result;
    }
    @Override public synchronized void close(){if(lock!=null){try{if(lock.isHeld())lock.release();}catch(RuntimeException ignored){}lock=null;}}
}
