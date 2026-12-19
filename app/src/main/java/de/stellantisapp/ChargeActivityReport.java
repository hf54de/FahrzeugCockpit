package de.stellantisapp;

import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.*;

/** Presentation of observed sessions; missing starts are never reconstructed. */
final class ChargeActivityReport {
    static String format(JSONObject session){
        boolean en=AppText.english(),known=session.optBoolean("start_known"),active=session.optBoolean("active");
        boolean recovered=session.optBoolean("history_recovered");
        long start=session.optLong("start_at"),end=session.optLong("end_at");
        boolean sameDay=date(start,"yyyyMMdd").equals(date(end,"yyyyMMdd"));
        String begin=known||recovered?date(start,sameDay||active?"HH:mm":"dd.MM.yy HH:mm")+" · "+level(session,"start_level")+(!known?(en?" (recorded)":" (erfasst)"):""):(en?"not recorded":"nicht erfasst");
        String finish=active?(session.has("pending_stop_at")?(en?"being checked":"wird geprüft"):(en?"still charging":"läuft noch")):!session.optBoolean("end_known",true)?(en?"not recorded":"nicht erfasst"):date(end,"HH:mm")+" · "+level(session,"last_level");
        String gain=en?"Increase unavailable":"Zuwachs nicht bestimmbar";
        if(session.has("start_level")&&session.has("last_level")){
            double change=session.optDouble("last_level")-session.optDouble("start_level");
            if(change>=0)gain="+"+number(change)+(en?" percentage points":" Prozentpunkte");
        }
        return (en?"Charge start: ":"Ladebeginn: ")+begin+"\n"+(en?"Charge end: ":"Ladeende: ")+finish+"\n"
            +(known?(en?"Charged: ":"Geladen: "):(en?"Recorded: ":"Erfasst: "))
            +(!known?level(session,"start_level")+" → "+level(session,"last_level")+" · ":"")+gain;
    }
    static String legacy(String text,long at){
        if(!(text.startsWith("Ladeereignis: Laden beendet")||text.startsWith("Ladeereignis: Laden abgeschlossen")||text.startsWith("Charging event: Charging ended")||text.startsWith("Charging event: Charging completed")))return text;
        Matcher match=Pattern.compile("([0-9]+(?:[.,][0-9]+)?) % → ([0-9]+(?:[.,][0-9]+)?) %").matcher(text);
        if(!match.find())return text;
        try{return format(new JSONObject().put("start_known",false).put("end_at",at).put("start_level",Double.parseDouble(match.group(1).replace(',','.'))).put("last_level",Double.parseDouble(match.group(2).replace(',','.'))));}catch(Exception ignored){return text;}
    }
    static boolean isChargeLine(String text){for(String prefix:new String[]{"Ladebeginn:","Ladeende:","Geladen:","Erfasst:","Ladeereignis:","Charge start:","Charge end:","Charged:","Recorded:","Charging event:"})if(text.startsWith(prefix))return true;return false;}
    private static String date(long at,String pattern){return new SimpleDateFormat(pattern,Locale.ROOT).format(new Date(at));}
    private static String level(JSONObject s,String key){return s.has(key)?number(s.optDouble(key))+" %":"—";}
    private static String number(double value){return String.format(AppText.english()?Locale.UK:Locale.GERMANY,Math.abs(value-Math.rint(value))<0.0001?"%.0f":"%.1f",value);}
}
