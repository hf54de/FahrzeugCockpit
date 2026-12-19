package de.stellantisapp;

final class RequestTiming {
    static String category(String url){
        if(url.contains("/remoteaccess/token"))return DiagnosticData.text("Fernsteuerungstoken","Remote-control token");
        if(url.contains("/trips"))return DiagnosticData.text("Letzte Fahrt","Last trip");
        if(url.contains("/status"))return DiagnosticData.text("Fahrzeugdaten","Vehicle data");
        if(url.contains("/user/vehicles"))return DiagnosticData.text("Fahrzeugliste","Vehicle list");
        if(url.contains("/token"))return DiagnosticData.text("Anmeldung erneuern","Renew sign-in");
        return DiagnosticData.text("Herstelleranfrage","Manufacturer request");
    }
    static String slow(String url,long millis){return DiagnosticData.text("Langsame Serveranfrage: ","Slow server request: ")+category(url)+" · "+Math.max(0,millis/1000)+DiagnosticData.text(" Sekunden."," seconds.");}
}
