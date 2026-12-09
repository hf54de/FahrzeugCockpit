package de.stellantisapp;

import android.content.Context;

final class AppVersion {
    static String name(Context context){
        try{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}
        catch(Exception ignored){return AppText.text("unbekannt");}
    }
}
