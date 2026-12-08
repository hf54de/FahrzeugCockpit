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
}
