package de.stellantisapp;

import org.junit.Test;
import org.junit.After;
import org.json.JSONObject;
import java.time.Instant;
import static org.junit.Assert.*;

public class DashboardInfoTest {
    @After public void german(){AppText.language("de");}
    private VehicleSnapshot snapshot(boolean cached)throws Exception{
        return VehicleSnapshot.parse(new JSONObject().put("_appCached",cached).put("_appLockAt",Instant.parse("2026-12-14T09:06:00Z").toEpochMilli()).put("doorsState",new JSONObject().put("lockedStates","Locked")).put("energies",new org.json.JSONArray().put(new JSONObject().put("type","Electric").put("level",91).put("updatedAt","2026-12-14T12:40:00Z"))),Instant.parse("2026-12-14T15:53:00Z").toEpochMilli());
    }
    @Test public void successfulFetchHasFourCompactLinesWithoutDuplicateTimestamps()throws Exception{
        AppText.language("de");String text=DashboardInfo.text(snapshot(false),true,"Verbunden; warte auf neue Fahrzeugmeldung.","Fahrzeugdaten: old\nServerabfrage: old");
        assertEquals(4,text.split("\n").length);assertTrue(text.contains("Live: verbunden"));assertTrue(text.contains("Verriegelung: verriegelt"));assertTrue(text.contains("Letzter Abruf:"));assertFalse(text.contains("old"));
    }
    @Test public void errorsAndCommandFeedbackAreNeverHidden()throws Exception{
        String text=DashboardInfo.text(snapshot(false),true,"","Fahrzeugdaten: duplicate\nServerabfrage: duplicate\nFernsteuerung: Anfrage fehlgeschlagen\nLetzte Fahrt: derzeit nicht verfügbar");
        assertTrue(text.contains("Fernsteuerung: Anfrage fehlgeschlagen"));assertTrue(text.contains("Letzte Fahrt: derzeit nicht verfügbar"));assertFalse(text.contains("duplicate"));
    }
    @Test public void cachedDataIsStillIdentifiedAsCached()throws Exception{assertTrue(DashboardInfo.text(snapshot(true),true,"","").contains("(gespeichert)"));}
    @Test public void missingLockIsUnknownRatherThanUnlocked(){String text=DashboardInfo.text(null,false,"","");assertTrue(text.contains("Verriegelung: unbekannt"));assertFalse(text.contains("entriegelt"));}
    @Test public void englishStandardFetchLinesAreAlsoRemoved()throws Exception{
        AppText.language("en");String text=DashboardInfo.text(snapshot(false),true,AppText.text("Verbunden; warte auf neue Fahrzeugmeldung."),"Vehicle data: duplicate\nServer request: duplicate");
        assertEquals(4,text.split("\n").length);assertTrue(text.contains("Lock state: locked"));assertTrue(text.contains("Last fetch:"));assertFalse(text.contains("duplicate"));
    }
    @Test public void locationHasDateAndBothCoordinatesOnOneLine(){
        AppText.language("de");String line=DashboardInfo.location("2026-12-14T12:40:00Z",51.37764,7.77166);
        assertTrue(line.startsWith("Standort: "));assertTrue(line.contains("14.12.26"));assertTrue(line.endsWith("51,37764 / 7,77166"));assertFalse(line.contains("\n"));
    }
}
