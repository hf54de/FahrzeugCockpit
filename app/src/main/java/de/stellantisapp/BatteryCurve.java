package de.stellantisapp;

import java.util.List;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Display interpolation only; selection always refers to an actual observation. */
final class BatteryCurve {
    static int nearest(List<BatteryHistory.Point> points,long time){
        if(points.isEmpty())return -1;
        int low=0,high=points.size()-1;
        while(low<high){int middle=(low+high)/2;if(points.get(middle).time<time)low=middle+1;else high=middle;}
        if(low>0&&time-points.get(low-1).time<=points.get(low).time-time)return low-1;
        return low;
    }
    static long transitionStart(BatteryHistory.Point previous,BatteryHistory.Point next,long duration){
        if(!next.breakBefore)return previous.time;
        // Keep long recording gaps horizontal; round just the transition at the next sample.
        long width=Math.min(Math.max(1,duration/100),Math.max(1,(next.time-previous.time)/4));
        return Math.max(previous.time,next.time-width);
    }
    static float tooltipLeft(float marker,float left,float right,float width,float gap){
        float box=marker<=(left+right)/2?marker+gap:marker-width-gap;
        return Math.max(left,Math.min(right-width,box));
    }
    static double blend(double from,double to,double fraction){
        double t=Math.max(0,Math.min(1,fraction));return from+(to-from)*t*t*(3-2*t);
    }
    static String dateLine(BatteryHistory.Point point,ZoneId zone){
        return (AppText.english()?"Date ":"Datum ")+Instant.ofEpochMilli(point.observedAt).atZone(zone).format(DateTimeFormatter.ofPattern(AppText.english()?"dd/MM/yy - HH:mm":"dd.MM.yy - HH:mm",AppText.locale()));
    }
    static String levelLine(BatteryHistory.Point point){return (AppText.english()?"Charge level: ":"Ladestand: ")+String.format(AppText.locale(),"%.1f",point.level)+" %";}
}
