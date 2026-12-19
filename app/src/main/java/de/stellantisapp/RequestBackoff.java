package de.stellantisapp;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.function.LongSupplier;

/** Shared, persistent manufacturer-request cooldown; never changes recording preferences. */
final class RequestBackoff {
    static final int TIMEOUT=-1;
    private static final Object LOCK=new Object();
    private final SharedPreferences prefs;
    private final LongSupplier clock;
    static final class PausedException extends IOException {
        final long until;
        PausedException(long until){super((AppText.english()?"Server requests paused until ":"Serverabrufe pausieren bis ")+DiagnosticData.date(until)+(AppText.english()?". Background recording stays enabled; saved readings remain visible.":". Hintergrundaufzeichnung bleibt eingeschaltet; gespeicherte Werte bleiben sichtbar."));this.until=until;}
    }
    RequestBackoff(Context context){this(context.getSharedPreferences("manufacturer_requests",Context.MODE_PRIVATE),System::currentTimeMillis);}
    RequestBackoff(SharedPreferences prefs,LongSupplier clock){this.prefs=prefs;this.clock=clock;}
    void check()throws PausedException{synchronized(LOCK){long until=prefs.getLong("until",0);if(until>clock.getAsLong())throw new PausedException(until);}}
    void response(int status,String retryAfter){synchronized(LOCK){
        long now=clock.getAsLong();
        if(status==500||status==503||status==429)prefs.edit().putInt("warning_status",status).apply();
        if(status==429||status>=500&&status<=599){
            int failures=Math.min(10,prefs.getInt("failures",0)+1);
            long minutes=status==429?15:failures<2?0:failures==2?5:failures==3?15:failures==4?30:60;
            long until=Math.max(now+minutes*60000,retryAt(retryAfter,now));
            prefs.edit().putInt("failures",failures).putLong("until",until).apply();
        }else if(status>=200&&status<300){prefs.edit().remove("failures").remove("until").apply();}
    }}
    void failed(Throwable error){synchronized(LOCK){for(int i=0;error!=null&&i<8;i++){if(error instanceof java.net.SocketTimeoutException){prefs.edit().putInt("warning_status",TIMEOUT).apply();return;}Throwable cause=error.getCause();if(cause==error)break;error=cause;}}}
    String warningText(){return warningStatus()==TIMEOUT?DiagnosticData.text("Hersteller antwortet nicht rechtzeitig.","Manufacturer is not responding in time."):DiagnosticData.text("Herstellerzugang möglicherweise wegen zu vieler Anfragen gesperrt.","Manufacturer access may be restricted due to too many requests.");}
    boolean warning(){return prefs.getInt("warning_status",0)!=0;}
    int warningStatus(){return prefs.getInt("warning_status",0);}
    void vehicleSucceeded(){synchronized(LOCK){prefs.edit().remove("warning_status").apply();}}
    static long retryAt(String text,long now){
        if(text==null)return 0;String value=text.trim();
        if(value.matches("[0-9]{1,15}"))try{long seconds=Long.parseLong(value);return seconds>(Long.MAX_VALUE-now)/1000?Long.MAX_VALUE:now+seconds*1000;}catch(Exception ignored){}
        try{return Math.max(0,ZonedDateTime.parse(value,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli());}catch(Exception ignored){return 0;}
    }
}
