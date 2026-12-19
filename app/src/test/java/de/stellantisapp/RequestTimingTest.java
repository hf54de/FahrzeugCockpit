package de.stellantisapp;
import org.junit.Test;
import org.junit.After;
import static org.junit.Assert.*;
public class RequestTimingTest {
    @After public void german(){AppText.language("de");}
    @Test public void slowRequestLogContainsOnlyCategoryAndDuration(){AppText.language("de");String text=RequestTiming.slow("https://example.invalid/user/vehicles/SECRET_VIN/status?token=SECRET_TOKEN",62000);assertTrue(text.contains("Fahrzeugdaten"));assertTrue(text.contains("62 Sekunden"));assertFalse(text.contains("SECRET"));assertFalse(text.contains("https"));}
    @Test public void supplementaryAndTokenRequestsHaveDistinctCategories(){AppText.language("en");assertEquals("Last trip",RequestTiming.category("https://example.invalid/user/vehicles/A/trips"));assertEquals("Remote-control token",RequestTiming.category("https://example.invalid/virtualkey/remoteaccess/token"));assertEquals("Vehicle list",RequestTiming.category("https://example.invalid/user/vehicles"));}
}
