package de.stellantisapp;

import org.json.JSONObject;
import org.json.JSONArray;
import org.junit.After;
import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticDataTest {
    @After public void german(){AppText.language("de");}
    private VehicleSnapshot sample(JSONObject health)throws Exception{
        JSONObject electric=new JSONObject().put("battery",new JSONObject().put("health",health));
        JSONObject raw=new JSONObject().put("energies",new JSONArray().put(new JSONObject().put("type","Electric").put("level",70).put("extension",new JSONObject().put("electric",electric))));
        return VehicleSnapshot.parse(raw,1700000000000L);
    }
    @Test public void validCapacityIsReadAndExplained()throws Exception{
        JSONObject data=DiagnosticData.battery(sample(new JSONObject().put("capacity",92).put("resistance",100)));
        assertEquals("valid",data.getString("soh_capacity_status"));assertEquals(92,data.getDouble("soh_read"),0);
        assertEquals(100,data.getDouble("soh_resistance_value"),0);assertTrue(DiagnosticData.sohSummary(data).contains("92.0"));
    }
    @Test public void missingAndNullAreDifferentFromInvalidFormat()throws Exception{
        JSONObject data=DiagnosticData.battery(sample(new JSONObject()));assertEquals("missing",data.getString("soh_capacity_status"));
        data=DiagnosticData.battery(sample(new JSONObject().put("capacity",JSONObject.NULL)));assertEquals("null",data.getString("soh_capacity_status"));
        data=DiagnosticData.battery(sample(new JSONObject().put("capacity",new JSONObject().put("secret","hidden"))));assertEquals("invalid",data.getString("soh_capacity_status"));assertFalse(data.has("soh_capacity_value"));
    }
    @Test public void outOfRangeValueExplainsWhyAppRejectsIt()throws Exception{
        JSONObject data=DiagnosticData.battery(sample(new JSONObject().put("capacity",105)));
        assertEquals("out_of_range",data.getString("soh_capacity_status"));assertTrue(data.isNull("soh_read"));assertTrue(DiagnosticData.sohSummary(data).contains("außerhalb"));
    }
    @Test public void numericStringsMatchExistingSnapshotParsing()throws Exception{
        JSONObject data=DiagnosticData.battery(sample(new JSONObject().put("capacity","93.5")));
        assertEquals("valid",data.getString("soh_capacity_status"));assertEquals(93.5,data.getDouble("soh_read"),0);
    }
    @Test public void missingNewValueNeverKeepsPreviousSohInDiagnostics()throws Exception{
        JSONObject state=new JSONObject();DiagnosticData.replaceBattery(state,sample(new JSONObject().put("capacity",99)));
        DiagnosticData.replaceBattery(state,sample(new JSONObject()));
        assertEquals("missing",state.getString("soh_capacity_status"));assertFalse(state.has("soh_capacity_value"));assertTrue(state.isNull("soh_read"));
    }
    @Test public void rawIdentifiersCredentialsLocationsAndUnexpectedStringsNeverEscape()throws Exception{
        VehicleSnapshot snapshot=sample(new JSONObject().put("capacity","SECRET_PASSWORD").put("other","SECRET_KEY"));
        snapshot.raw.put("vin","SECRET_VIN").put("access_token","SECRET_TOKEN").put("lastPosition",new JSONObject().put("secret","SECRET_LOCATION"));
        JSONObject data=DiagnosticData.battery(snapshot);data.put("unexpected","SECRET_EXTRA").put("command_code","SECRET_CODE").put("live_state","SECRET_STATUS");
        String output=DiagnosticData.summary(data)+DiagnosticData.technical(data);assertFalse(output.contains("SECRET"));
        assertFalse(DiagnosticData.battery(snapshot).toString().contains("SECRET"));
    }
    @Test public void errorCodesDoNotIncludeArbitraryManufacturerText()throws Exception{
        assertEquals("506",DiagnosticData.code(new JSONObject().put("return_code","506")));
        assertEquals("",DiagnosticData.code(new JSONObject().put("return_code","SECRET_TOKEN")));
    }
    @Test public void emptyStateDoesNotPretendThereWasASuccessfulFetch(){
        String summary=DiagnosticData.summary(new JSONObject());assertTrue(summary.contains("noch kein Fahrzeugabruf"));assertTrue(summary.contains("Bitte einmal aktualisieren"));
    }
    @Test public void englishReportAndMenuNamesFollowAppLanguage()throws Exception{
        AppText.language("en");JSONObject data=DiagnosticData.battery(sample(new JSONObject().put("capacity",92)));
        assertTrue(DiagnosticData.sohSummary(data).contains("SOH was supplied"));
        assertEquals("Operating log",AppText.text("Betriebsprotokoll"));assertEquals("Diagnostic report",AppText.text("Diagnosebericht"));
    }
    @Test public void unconfirmedCommandIsNotReportedAsDefinitelyRejected()throws Exception{
        JSONObject data=new JSONObject().put("command","CHARGE_STOP").put("command_state","unconfirmed").put("command_attempts",3);
        assertTrue(DiagnosticData.summary(data).contains("nicht sicher"));
    }
    @Test public void cacheIsExplicitlyDistinguishedFromFreshServerResponse()throws Exception{
        VehicleSnapshot snapshot=sample(new JSONObject().put("capacity",92));snapshot.raw.put("_appCached",true);
        assertTrue(DiagnosticData.sohSummary(DiagnosticData.battery(snapshot)).startsWith("Nur ein gespeicherter Stand"));
    }
}
