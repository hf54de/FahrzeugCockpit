package de.stellantisapp;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

/** Observations start with this installation; no Home Assistant history is imported. */
final class BatteryHistory extends SQLiteOpenHelper {
    static final class Point {
        final long time,observedAt; final double level; final boolean breakBefore;
        Point(long time,double level){this(time,level,false);}
        Point(long time,double level,boolean breakBefore){this(time,level,breakBefore,time);}
        Point(long time,double level,boolean breakBefore,long observedAt){this.time=time;this.level=level;this.breakBefore=breakBefore;this.observedAt=observedAt;}
    }
    private final Context appContext;
    BatteryHistory(Context context) { this(context, "battery_history.db"); }
    BatteryHistory(Context context,String databaseName) { super(context, databaseName, null, 1);appContext=context.getApplicationContext(); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE readings (vehicle TEXT NOT NULL, minute INTEGER NOT NULL, observed INTEGER NOT NULL, level REAL NOT NULL, PRIMARY KEY(vehicle, minute))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {}
    void record(String vehicle, VehicleSnapshot snapshot) {
        if (snapshot.level == null) return;
        android.content.ContentValues row = new android.content.ContentValues();
        row.put("vehicle", vehicle); row.put("minute", snapshot.receivedAt / 60000);
        row.put("observed", snapshot.receivedAt); row.put("level", snapshot.level);
        getWritableDatabase().insertWithOnConflict("readings", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }
    int deleteVehicle(String vehicle){return getWritableDatabase().delete("readings","vehicle=?",new String[]{vehicle});}
    List<Point> day(String vehicle, LocalDate day) {return range(vehicle,HistoryRange.day(day));}
    List<Point> range(String vehicle,HistoryRange range){
        ZoneId zone=ZoneId.systemDefault();long start=range.start(zone),end=range.end(zone);
        BackgroundSettings options=new BackgroundSettings(appContext);
        long gap=(options.enabled()?options.minutes()*2L:15L)*60000;
        HistorySampler sampler=new HistorySampler(start,end,gap);
        // Neighboring observations make filtering consistent at midnight and range boundaries.
        long contextStart=start-BatteryOutliers.CONTEXT,contextEnd=end+BatteryOutliers.CONTEXT;
        List<Point> observations=new ArrayList<>();
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT observed,level FROM readings WHERE vehicle=? AND minute<? ORDER BY minute DESC LIMIT 1",new String[]{vehicle,Long.toString(contextStart/60000)})){
            if(cursor.moveToFirst())observations.add(new Point(cursor.getLong(0),cursor.getDouble(1)));
        }
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT observed,level FROM readings WHERE vehicle=? AND minute>=? AND minute<? ORDER BY minute",new String[]{vehicle,Long.toString(contextStart/60000),Long.toString(contextEnd/60000)})){
            while(cursor.moveToNext())observations.add(new Point(cursor.getLong(0),cursor.getDouble(1)));
        }
        Point preceding=null;
        for(Point point:BatteryOutliers.filter(observations)){
            if(point.time<start)preceding=point;
            else if(point.time<end)sampler.add(point);
        }
        return sampler.finish(preceding);
    }
}
