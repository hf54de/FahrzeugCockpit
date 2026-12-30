package de.stellantisapp;

import org.junit.*;
import org.json.*;
import java.time.Instant;
import java.util.*;
import static org.junit.Assert.*;

public class ChargeDisplayTest {
    private static final long NOW=Instant.parse("2026-12-22T20:00:00Z").toEpochMilli();
    @After public void german(){AppText.language("de");}
    private long at(int minute){return NOW+minute*60000L;}
    private JSONObject session(String id,int start,int end,double from,double to)throws Exception{return new JSONObject().put("id",id).put("start_at",at(start)).put("first_charge_at",at(start)).put("end_at",at(end)).put("start_level",from).put("last_level",to).put("active",false).put("start_known",true);}
    private BatteryHistory.Point p(int minute,double level,boolean charging,Boolean plugged){return new BatteryHistory.Point(at(minute),level,false,at(minute),charging,plugged);}
    private List<BatteryHistory.Point> history(Boolean plugged){
        List<BatteryHistory.Point> points=new ArrayList<>(Arrays.asList(p(0,48,false,plugged),p(1,48,true,plugged),p(15,70,true,plugged),p(30,90,true,plugged)));
        for(int i=45;i<=285;i+=15)points.add(p(i,90,false,plugged));
        points.addAll(Arrays.asList(p(300,90,true,plugged),p(315,92,true,plugged),p(330,92,false,plugged),p(345,92,false,plugged)));return points;
    }
    private ChargeActivity.Observation sample(int minute,double level,boolean plugged,boolean running){return new ChargeActivity.Observation(at(minute),at(minute),level,plugged,running,true,false,running?"InProgress":"Finished");}
    @Test public void zeroOneAndTwoPointTopUpsAreHiddenButLargerChargesAreVisible()throws Exception{
        JSONObject main=session("main",1,30,48,90);
        for(double gain:new double[]{0,1,2})assertTrue(ChargeDisplay.topUp(main,session("topup",300,315,90,90+gain),Collections.emptyList()));
        assertFalse(ChargeDisplay.topUp(main,session("larger",300,315,90,92.1),Collections.emptyList()));
        assertFalse(ChargeDisplay.topUp(main,main,Collections.emptyList()));
    }
    @Test public void standaloneSmallChargeAndLaterLargeChargeRemainVisible()throws Exception{
        JSONObject small=session("small",1,30,48,49),large=session("large",300,345,49,80);
        assertEquals(1,ChargeDisplay.visible(Collections.singletonList(small),Collections.emptyList()).size());
        List<JSONObject> visible=ChargeDisplay.visible(Arrays.asList(small,large),Collections.emptyList());assertEquals(2,visible.size());assertEquals("large",ChargeDisplay.prefer(small,large,Collections.emptyList()).getString("id"));
    }
    @Test public void explicitUnplugAlwaysStartsASeparateSessionIncludingSameMinuteEnd()throws Exception{
        JSONObject main=session("main",1,30,48,90),small=session("new-cable",60,75,90,91);
        for(long unplug:new long[]{at(30)-20000,at(30),at(50)})assertFalse(ChargeDisplay.topUp(main,small,Collections.singletonList(unplug)));
    }
    @Test public void drivingOrLongUnknownGapCannotBeHiddenAsATopUp()throws Exception{
        JSONObject main=session("main",1,30,48,90);
        assertFalse(ChargeDisplay.topUp(main,session("after-drive",300,315,70,72),Collections.emptyList()));
        assertFalse(ChargeDisplay.topUp(main,session("uncertain",300,315,90,92).put("cable_uncertain",true),Collections.emptyList()));
    }
    @Test public void historicalOvernightTwoPointTopUpDoesNotReplaceMainCharge()throws Exception{
        List<JSONObject> segments=ChargeHistory.sessions(history(null),Collections.emptyList(),30*60000L);assertEquals(2,segments.size());
        List<JSONObject> visible=ChargeDisplay.visible(segments,Collections.emptyList());assertEquals(1,visible.size());assertEquals(48,visible.get(0).getDouble("start_level"),0);assertEquals(90,visible.get(0).getDouble("last_level"),0);
    }
    @Test public void historicalWrongSummaryAndOldTopUpBlocksAreRepairedWithoutTouchingCommands()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();JSONObject small=session("bad",300,330,90,92);
        m.disk.put("vehicle:A",new JSONObject().put("session",small).toString());m.disk.put("verified:A",small.toString());m.disk.put("command_counts","{\"2026-12-22\":17}");
        JSONArray old=new JSONArray().put(new JSONObject().put("time",at(330)).put("vehicle_key","A").put("charge_session",small)).put(new JSONObject().put("time",at(300)).put("text","Ladeereignis: Laden begonnen – vom Fahrzeug gemeldet.")).put(new JSONObject().put("time",at(329)).put("text","Automatischer Ladestopp: bestätigt."));m.disk.put("events",old.toString());
        ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",history(null),at(345),30*60000L);
        assertTrue(store.summary("A").contains("48 % → 90 % · +42 Prozentpunkte"));assertEquals("{\"2026-12-22\":17}",m.disk.get("command_counts"));
        JSONArray events=store.events(at(345));assertEquals(2,events.length());assertEquals("Automatischer Ladestopp: bestätigt.",events.getJSONObject(0).getString("text"));assertTrue(events.getJSONObject(1).getString("text").contains("+42 Prozentpunkte"));
        store=new ChargeActivityStore(m.prefs);assertTrue(store.summary("A").contains("48 % → 90 %"));
    }
    @Test public void liveTopUpsStayHiddenAcrossRestartButGenuineReplugChargeIsShown()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);
        store.record("A",sample(0,48,true,false));store.record("A",sample(1,48,true,true));store.record("A",sample(30,90,true,false));
        for(int i=45;i<=285;i+=15)store.record("A",sample(i,90,true,false));
        store.record("A",sample(300,90,true,true));store=new ChargeActivityStore(m.prefs);store.record("A",sample(315,92,true,true));store.record("A",sample(330,92,true,false));
        assertTrue(store.summary("A").contains("48 % → 90 %"));assertEquals(1,store.events(at(330)).length());
        store.record("A",sample(340,92,false,false));store.record("A",sample(345,92,true,true));store.record("A",sample(350,93,true,false));
        assertTrue(store.summary("A").contains("92 % → 93 %"));assertTrue(store.events(at(350)).length()>1);
    }
    @Test public void persistedRawCableStateSeparatesHistoricalCharges()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();ChargeActivityStore store=new ChargeActivityStore(m.prefs);List<BatteryHistory.Point> points=history(true);
        points.set(7,p(90,90,false,false));store.recover("A",points,at(345),30*60000L);
        assertTrue(store.summary("A").contains("90 % → 92 %"));assertEquals(2,store.events(at(345)).length());
    }
    @Test public void longGapInLegacyHistoryDoesNotClaimSameCableConnection()throws Exception{
        List<BatteryHistory.Point> points=Arrays.asList(p(0,48,false,null),p(1,48,true,null),p(15,90,true,null),p(30,90,false,null),p(45,90,false,null),p(300,90,true,null),p(315,92,true,null),p(330,92,false,null),p(345,92,false,null));
        List<JSONObject> visible=ChargeDisplay.visible(ChargeHistory.sessions(points,Collections.emptyList(),30*60000L),Collections.emptyList());assertEquals(2,visible.size());
    }
    @Test public void clearingLogAndMultipleVehiclesKeepTheirExistingSemantics()throws Exception{
        BackgroundSettingsTest.Memory m=new BackgroundSettingsTest.Memory();m.disk.put("vehicle:A","{}");m.disk.put("vehicle:B","{}");JSONObject other=session("other",300,330,90,92);
        m.disk.put("events",new JSONArray().put(new JSONObject().put("time",at(330)).put("vehicle_key","B").put("charge_session",other)).toString());
        ChargeActivityStore store=new ChargeActivityStore(m.prefs);store.recover("A",history(null),at(345),30*60000L);assertEquals(2,store.events(at(345)).length());
        m.disk.put("events_cleared_at",at(345));m.disk.remove("events");store.recover("A",history(null),at(345),30*60000L);assertEquals(0,store.events(at(345)).length());assertTrue(store.summary("A").contains("+42 Prozentpunkte"));
    }
}
