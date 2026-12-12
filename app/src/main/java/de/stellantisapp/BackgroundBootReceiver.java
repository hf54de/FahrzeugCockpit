package de.stellantisapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BackgroundBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){
        if(BackgroundJobs.restore(context)&&intent!=null&&Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction())&&new BackgroundSettings(context).enabled())
            BackgroundTrace.add(context,AppText.text("Hintergrundaufzeichnung nach App-Update wieder eingeplant."));
        if(intent!=null&&Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))ChargingMonitor.resumeSaved(context);
    }
}
