package de.stellantisapp;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.LocalDate;
import java.time.ZoneId;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class BatteryHistoryTest {
    private final Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
    private final BatteryHistory history=new BatteryHistory(context,"battery_history_test.db");
    @After public void cleanup(){history.close();context.deleteDatabase("battery_history_test.db");}
    private VehicleSnapshot snapshot(long time,int level) throws Exception {
        return VehicleSnapshot.parse(new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":"+level+"}]}"),time);
    }
    @Test public void readingsAreSeparatedByVehicleAndDuplicatesWithinMinuteReplace() throws Exception {
        LocalDate day=LocalDate.now();long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        history.record("first",snapshot(start+3600000,91));history.record("first",snapshot(start+3601000,90));history.record("second",snapshot(start+3600000,80));
        assertEquals(1,history.day("first",day).size());assertEquals(90,history.day("first",day).get(0).level,0);
        assertEquals(80,history.day("second",day).get(0).level,0);
    }
    @Test public void dayBoundariesAndMissingValuesDoNotCreateFakeHistory() throws Exception {
        LocalDate day=LocalDate.now();long end=day.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        history.record("car",snapshot(end-1,91));history.record("car",snapshot(end,90));history.record("car",VehicleSnapshot.parse(new JSONObject(),end+1000));
        assertEquals(1,history.day("car",day).size());assertEquals(1,history.day("car",day.plusDays(1)).size());
        assertEquals(90,history.day("car",day.plusDays(1)).get(0).level,0);
    }
    private VehicleSnapshot charging(long time,int level,String status)throws Exception{
        VehicleSnapshot sample=snapshot(time,level);sample.raw.getJSONArray("energies").getJSONObject(0).put("extension",new JSONObject().put("electric",new JSONObject().put("charging",new JSONObject().put("status",status))));return VehicleSnapshot.parse(sample.raw,time);
    }
    @Test public void migrationRetainsOldLevelsAndLeavesChargingUnknown()throws Exception{
        java.io.File file=context.getDatabasePath("battery_history_test.db");file.getParentFile().mkdirs();android.database.sqlite.SQLiteDatabase old=android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null);
        old.execSQL("CREATE TABLE readings (vehicle TEXT NOT NULL, minute INTEGER NOT NULL, observed INTEGER NOT NULL, level REAL NOT NULL, PRIMARY KEY(vehicle, minute))");
        LocalDate day=LocalDate.now();long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();old.execSQL("INSERT INTO readings VALUES(?,?,?,?)",new Object[]{"car",start/60000,start,54});old.setVersion(1);old.close();
        java.util.List<BatteryHistory.Point> points=history.day("car",day);assertEquals(1,points.size());assertEquals(54,points.get(0).level,0);assertNull(points.get(0).charging);
        history.record("car",charging(start+60000,55,"InProgress"));assertEquals(Boolean.TRUE,history.day("car",day).get(1).charging);
    }
    @Test public void chargingStatePersistsAcrossDatabaseReopenAndUnknownSameMinuteDoesNotEraseIt()throws Exception{
        LocalDate day=LocalDate.now();long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();history.record("car",charging(start,54,"InProgress"));history.record("car",snapshot(start+1000,55));history.close();
        try(BatteryHistory reopened=new BatteryHistory(context,"battery_history_test.db")){assertEquals(Boolean.TRUE,reopened.day("car",day).get(0).charging);assertEquals(55,reopened.day("car",day).get(0).level,0);reopened.record("car",charging(start+60000,80,"Finished"));assertEquals(Boolean.FALSE,reopened.day("car",day).get(1).charging);}
    }
    @Test public void recoveryUsesRawStoredPointsWithoutChartAnchorsAndKeepsLastRealCharge()throws Exception{
        long start=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();String car="history-recovery-test";
        int[] minutes={1,2,20,40,60,80,100,120,140,160,180,181,182,200,215,245,246,260};
        int[] levels={39,39,44,50,56,63,70,76,82,88,89,89,89,91,91,91,91,91};
        boolean[] active={false,true,true,true,true,true,true,true,true,true,true,false,true,false,false,true,false,false};
        for(int i=0;i<minutes.length;i++)history.record(car,charging(start+minutes[i]*60000L,levels[i],active[i]?"InProgress":"Stopped"));
        java.util.List<BatteryHistory.Point> raw=history.rawRecent(car,start+260*60000L);assertEquals(minutes.length,raw.size());assertEquals(start+60000L,raw.get(0).time);assertEquals(raw.get(0).time,raw.get(0).observedAt);
        ChargeActivityStore store=new ChargeActivityStore(context);assertTrue(store.summary(car).contains("39 % → 91 %"));history.close();
        try(BatteryHistory reopened=new BatteryHistory(context,"battery_history_test.db")){reopened.recoverCharges(car,start+260*60000L);assertTrue(new ChargeActivityStore(context).summary(car).contains("+52"));}
    }

    @Test public void versionTwoMigrationPreservesReadingsAndLeavesOldCableStateUnknown()throws Exception{
        java.io.File file=context.getDatabasePath("battery_history_test.db");file.getParentFile().mkdirs();android.database.sqlite.SQLiteDatabase old=android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file,null);
        old.execSQL("CREATE TABLE readings (vehicle TEXT NOT NULL, minute INTEGER NOT NULL, observed INTEGER NOT NULL, level REAL NOT NULL, charging INTEGER, PRIMARY KEY(vehicle, minute))");
        long now=System.currentTimeMillis();old.execSQL("INSERT INTO readings VALUES(?,?,?,?,?)",new Object[]{"car",now/60000,now,54,1});old.setVersion(2);old.close();
        java.util.List<BatteryHistory.Point> points=history.rawRecent("car",now);assertEquals(1,points.size());assertEquals(54,points.get(0).level,0);assertEquals(Boolean.TRUE,points.get(0).charging);assertNull(points.get(0).plugged);
    }
    @Test public void rawCableStateIsPersistedAndUnknownSameMinuteDoesNotEraseIt()throws Exception{
        long now=LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();VehicleSnapshot known=charging(now,91,"Stopped");
        known.raw.getJSONArray("energies").getJSONObject(0).getJSONObject("extension").getJSONObject("electric").getJSONObject("charging").put("plugged",false);
        history.record("cabletest",VehicleSnapshot.parse(known.raw,now));history.record("cabletest",snapshot(now+1000,91));history.close();
        try(BatteryHistory reopened=new BatteryHistory(context,"battery_history_test.db")){java.util.List<BatteryHistory.Point> points=reopened.rawRecent("cabletest",now+2000);assertEquals(1,points.size());assertEquals(Boolean.FALSE,points.get(0).plugged);}
    }

}
