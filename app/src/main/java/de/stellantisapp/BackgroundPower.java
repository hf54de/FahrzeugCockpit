package de.stellantisapp;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;

/** Reports platform restrictions without requesting an automatic exemption. */
final class BackgroundPower {
    static String status(Context context){
        ActivityManager activity=context.getSystemService(ActivityManager.class);
        if(Build.VERSION.SDK_INT>=28&&activity!=null&&activity.isBackgroundRestricted())return AppText.text("Android beschränkt die Hintergrundaktivität.");
        PowerManager power=context.getSystemService(PowerManager.class);
        if(power!=null&&!power.isIgnoringBatteryOptimizations(context.getPackageName()))return AppText.text("Akkuoptimierung aktiv: Abrufe bei gesperrtem Handy können später erfolgen.");
        return AppText.english()?"Android battery optimization is disabled for FahrzeugCockpit. Other power-saving features on your phone can still delay background fetches.":"Die Android-Akkuoptimierung ist für FahrzeugCockpit ausgeschaltet. Andere Energiesparfunktionen deines Handys können Hintergrundabrufe trotzdem verzögern.";
    }
    static void show(Activity activity){
        new AlertDialog.Builder(activity).setTitle(AppText.text("Hintergrund bei gesperrtem Handy"))
            .setMessage(status(activity)+AppText.text("\n\nWähle für FahrzeugCockpit in den Energieeinstellungen deines Geräts die Freigabe für Hintergrundaktivität bzw. eine Ausnahme von der Akkuoptimierung. Falls vorhanden, erlaube auch den Hintergrund-Autostart. Die Bezeichnungen unterscheiden sich je nach Hersteller.\n\nAuch danach garantiert Android kein festes Abrufintervall. Die App ändert diese Einstellungen nicht selbst."))
            .setPositiveButton(AppText.text("Akkuoptimierung"),(d,w)->open(activity,new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)))
            .setNeutralButton(AppText.text("App-Info"),(d,w)->open(activity,new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+activity.getPackageName()))))
            .setNegativeButton(AppText.text("Schließen"),null).show();
    }
    private static void open(Activity activity,Intent intent){
        try{activity.startActivity(intent);}catch(RuntimeException error){android.widget.Toast.makeText(activity,AppText.text("Bitte FahrzeugCockpit in den Android-App-Einstellungen öffnen."),android.widget.Toast.LENGTH_LONG).show();}
    }
}
