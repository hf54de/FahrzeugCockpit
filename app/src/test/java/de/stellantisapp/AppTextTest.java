package de.stellantisapp;

import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

public class AppTextTest {
    @After public void restoreGerman(){AppText.language("de");}
    @Test public void commandLabelsFollowEachLanguageChange(){
        AppText.language("en");assertEquals("Lock vehicle",RemoteCommand.LOCK.label());
        assertEquals("Really unlock the vehicle?",RemoteCommand.UNLOCK.confirmation());
        assertTrue(AuthenticationRequiredException.message().startsWith("A new MyOpel"));
        AppText.language("de");assertEquals("Fahrzeug schließen",RemoteCommand.LOCK.label());
        assertEquals(AuthenticationRequiredException.MESSAGE,AuthenticationRequiredException.message());
    }
    @Test public void translationNeverChangesVehicleProtocol() throws Exception {
        AppText.language("en");
        assertEquals("lock",RemoteCommand.LOCK.parameters(null).optString("action"));
        assertEquals("daily",RemoteCommand.LIMIT80_ON.parameters(null).optString("action"));
    }
    @Test public void storedStatusesCanBeShownInEitherLanguage(){
        String german="Automatischer Ladestopp · Versuch 2/3: wird gesendet …";
        AppText.language("en");String english=AppText.savedStatus(german);
        assertEquals("Automatic charge stop · attempt 2/3: sending …",english);
        AppText.language("de");assertEquals(german,AppText.savedStatus(english));
    }
    @Test public void numbersAndDatesUseTheSelectedLocale(){
        AppText.language("en");assertEquals("92.5",String.format(AppText.locale(),"%.1f",92.5));assertEquals("dd/MM/yyyy",AppText.datePattern());
        AppText.language("de");assertEquals("92,5",String.format(AppText.locale(),"%.1f",92.5));
    }
}
