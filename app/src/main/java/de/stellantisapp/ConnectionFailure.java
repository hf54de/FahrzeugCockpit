package de.stellantisapp;

/** User-facing network diagnostics; never displays a raw exception, URL or token. */
final class ConnectionFailure {
    static String describe(Exception error){
        if(error instanceof RequestBackoff.PausedException)return error.getMessage();
        if(error instanceof RemoteMqtt.ConnectionException)return error.getMessage();
        if(error instanceof javax.net.ssl.SSLHandshakeException||error instanceof javax.net.ssl.SSLPeerUnverifiedException)return AppText.text("Die sichere Verbindung konnte nicht verifiziert werden (TLS). Deine Anmeldung bleibt gespeichert.");
        if(error instanceof javax.net.ssl.SSLException)return AppText.text("Die sichere Verbindung wurde unterbrochen (TLS). Deine Anmeldung bleibt gespeichert.");
        if(error instanceof java.net.UnknownHostException)return AppText.text("Der Stellantis-Server konnte nicht aufgelöst werden (DNS). Deine Anmeldung bleibt gespeichert.");
        if(error instanceof java.net.SocketTimeoutException)return AppText.text("Der Stellantis-Server hat nicht rechtzeitig geantwortet (Zeitüberschreitung). Deine Anmeldung bleibt gespeichert.");
        if(error instanceof java.net.ConnectException)return AppText.text("Die Verbindung zum Stellantis-Server konnte nicht aufgebaut werden. Deine Anmeldung bleibt gespeichert.");
        return AppText.text("Die Verbindung zum Stellantis-Server wurde unterbrochen. Deine Anmeldung bleibt gespeichert.");
    }
}
