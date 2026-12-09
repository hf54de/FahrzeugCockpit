package de.stellantisapp;

final class AuthenticationRequiredException extends Exception {
    static final String MESSAGE="Neue MyOpel-Anmeldung erforderlich. Bitte FahrzeugCockpit öffnen und erneut anmelden.";
    static String message(){return AppText.text(MESSAGE);}
    AuthenticationRequiredException(){super(message());}
}
