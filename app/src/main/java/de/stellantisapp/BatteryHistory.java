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
        final long time,observedAt; final double level; final boolean breakBefore; final Boolean charging,plugged;
        Point(long time,double level){this(time,level,false);}
        Point(long time,double level,boolean breakBefore){this(time,level,breakBefore,time);}
        Point(long time,double level,boolean breakBefore,long observedAt){this(time,level,breakBefore,observedAt,null);}
        Point(long time,double level,boolean breakBefore,long observedAt,Boolean charging){this(time,level,breakBefore,observedAt,charging,null);}
        Point(long time,double level,boolean breakBefore,long observedAt,Boolean charging,Boolean plugged){this.time=time;this.level=level;this.breakBefore=breakBefore;this.observedAt=observedAt;this.charging=charging;this.plugged=plugged;}
    }
    private final Context appContext;
    BatteryHistory(Context context) { this(context, "battery_history.db"); }
    BatteryHistory(Context context,String databaseName) { super(context, databaseName, null, 3);appContext=context.getApplicationContext(); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE readings (vehicle TEXT NOT NULL, minute INTEGER NOT NULL, observed INTEGER NOT NULL, level REAL NOT NULL, charging INTEGER, plugged INTEGER, PRIMARY KEY(vehicle, minute))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {if(oldVersion<2)db.execSQL("ALTER TABLE readings ADD COLUMN charging INTEGER");if(oldVersion<3)db.execSQL("ALTER TABLE readings ADD COLUMN plugged INTEGER");}
    void record(String vehicle, VehicleSnapshot snapshot) {
        if (snapshot.level == null||snapshot.receivedAt<=0||snapshot.raw.optBoolean("_appCached")) return;
        android.content.ContentValues row = new android.content.ContentValues();
        row.put("vehicle", vehicle); row.put("minute", snapshot.receivedAt / 60000);
        row.put("observed", snapshot.receivedAt); row.put("level", snapshot.level);
        Boolean charging=charging(snapshot);if(charging!=null)row.put("charging",charging?1:0);
        if(snapshot.plugged!=null)row.put("plugged",snapshot.plugged?1:0);
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();
        try{if(db.update("readings",row,"vehicle=? AND minute=?",new String[]{vehicle,Long.toString(snapshot.receivedAt/60000)})==0)db.insertOrThrow("readings",null,row);db.setTransactionSuccessful();}
        finally{db.endTransaction();}
        try{recoverCharges(vehicle,snapshot.receivedAt);}catch(RuntimeException ignored){/* A summary failure must not invalidate stored readings. */}
    }
    List<Point> rawRecent(String vehicle,long now){
        List<Point> points=new ArrayList<>();long since=now-7L*24*60*60*1000;
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT observed,level,charging,plugged FROM readings WHERE vehicle=? AND minute>=? AND minute<=? AND observed>=? AND observed<=? ORDER BY minute",new String[]{vehicle,Long.toString(since/60000),Long.toString(now/60000),Long.toString(since),Long.toString(now)})){while(cursor.moveToNext())points.add(point(cursor));}
        return points;
    }
    void recoverCharges(String vehicle,long now){
        long gap=Math.max(30L,new BackgroundSettings(appContext).minutes()*2L)*60000;
        new ChargeActivityStore(appContext).recover(vehicle,rawRecent(vehicle,now),now,gap);
    }
    static Boolean charging(VehicleSnapshot sample){
        if("InProgress".equals(sample.charging)&&!Boolean.FALSE.equals(sample.plugged))return true;
        if(Boolean.FALSE.equals(sample.plugged)||"Stopped".equals(sample.charging)||"Finished".equals(sample.charging)||"Disconnected".equals(sample.charging))return false;
        return null;
    }
    private static Point point(Cursor cursor){return new Point(cursor.getLong(0),cursor.getDouble(1),false,cursor.getLong(0),cursor.isNull(2)?null:cursor.getInt(2)!=0,cursor.isNull(3)?null:cursor.getInt(3)!=0);}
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
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT observed,level,charging,plugged FROM readings WHERE vehicle=? AND minute<? ORDER BY minute DESC LIMIT 1",new String[]{vehicle,Long.toString(contextStart/60000)})){
            if(cursor.moveToFirst())observations.add(point(cursor));
        }
        try(Cursor cursor=getReadableDatabase().rawQuery("SELECT observed,level,charging,plugged FROM readings WHERE vehicle=? AND minute>=? AND minute<? ORDER BY minute",new String[]{vehicle,Long.toString(contextStart/60000),Long.toString(contextEnd/60000)})){
            while(cursor.moveToNext())observations.add(point(cursor));
        }
        Point preceding=null;
        for(Point point:BatteryOutliers.filter(observations)){
            if(point.time<start)preceding=point;
            else if(point.time<end)sampler.add(point);
        }
        return sampler.finish(preceding);
    }
}
