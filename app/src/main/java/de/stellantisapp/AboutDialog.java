package de.stellantisapp;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** Bundled attribution remains available offline in the installed APK. */
final class AboutDialog {
    static void show(Context context){
        String version=AppText.text("unbekannt");
        try{version=context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}catch(Exception ignored){}
        String license;
        try(InputStream input=context.getAssets().open("licenses/stellantis-integration-MIT.txt");ByteArrayOutputStream output=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];int length;while((length=input.read(buffer))!=-1)output.write(buffer,0,length);license=output.toString("UTF-8");
        }catch(Exception error){license=AppText.text("Der mitgelieferte Lizenztext konnte nicht geladen werden.");}
        String info="FahrzeugCockpit\nVersion: "+version+AppText.text("\nPrivates, unabhängiges Android-Projekt.\n\n")
                +AppText.text("Community-Grundlage\nTeile der Anmelde- und Fahrzeuganbindung basieren auf HomeAssistant – Stellantis Vehicles von andreadegiovine und Mitwirkenden.\n")
                +"https://github.com/andreadegiovine/homeassistant-stellantis-vehicles\n\n"
                +AppText.text("Lizenz der verwendeten Community-Grundlage\n")+license+"\n\n"
                +AppText.text("Kartenmaterial\n© OpenStreetMap contributors\nhttps://www.openstreetmap.org/copyright\n\n")
                +AppText.text("Fahrzeugdaten und Fahrzeugbild werden über die Stellantis-Dienste bezogen.");
        TextView text=new TextView(context);text.setText(info);text.setTextSize(14);text.setTextIsSelectable(true);
        int padding=(int)(16*context.getResources().getDisplayMetrics().density);text.setPadding(padding,padding,padding,padding);
        android.text.util.Linkify.addLinks(text,android.text.util.Linkify.WEB_URLS);
        ScrollView scroll=new ScrollView(context);scroll.addView(text);
        new AlertDialog.Builder(context).setTitle(AppText.text("Über die App & Lizenzen")).setView(scroll).setPositiveButton(AppText.text("Schließen"),null).show();
    }
}
