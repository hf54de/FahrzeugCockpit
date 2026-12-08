package de.stellantisapp;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public final class BackgroundBootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context,Intent intent){try{BackgroundJobs.configure(context);}catch(Exception ignored){}}
}
