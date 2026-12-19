package de.stellantisapp;

import java.util.List;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Display interpolation only; selection always refers to an actual observation. */
final class BatteryCurve {
    static final class ChargingSpan {final long start,end;ChargingSpan(long start,long end){this.start=start;this.end=end;}}
    static java.util.List<ChargingSpan> chargingSpans(List<BatteryHistory.Point> points){
        java.util.List<ChargingSpan> spans=new java.util.ArrayList<>();Long from=null;
        for(BatteryHistory.Point point:points){
            if(Boolean.TRUE.equals(point.charging)){if(from==null)from=point.time;}
            else if(from!=null){if(point.time>from)spans.add(new ChargingSpan(from,point.time));from=null;}
        }
        if(from!=null&&!points.isEmpty()){long until=points.get(points.size()-1).time;if(until>from)spans.add(new ChargingSpan(from,until));}
        return spans;
    }
    static int observationAt(List<BatteryHistory.Point> points,long time){
        if(points.isEmpty())return -1;
        int low=0,high=points.size()-1;
        while(low<high){int middle=(low+high+1)/2;if(points.get(middle).time<=time)low=middle;else high=middle-1;}
        return low;
    }
    static long cursorTime(List<BatteryHistory.Point> points,long start,long end,double fraction){
        if(points.isEmpty())return start;
        long time=start+(long)((end-start)*Math.max(0,Math.min(1,fraction)));
        return Math.max(points.get(0).time,Math.min(points.get(points.size()-1).time,time));
    }
    static final class Vertex {
        final float x,y;
        Vertex(float x,float y){this.x=x;this.y=y;}
    }
    static void vertex(List<Vertex> vertices,float x,float y){
        Vertex next=new Vertex(x,y);
        if(!vertices.isEmpty()){
            Vertex last=vertices.get(vertices.size()-1);if(last.x==x&&last.y==y)return;
        }
        while(vertices.size()>=2){
            Vertex a=vertices.get(vertices.size()-2),b=vertices.get(vertices.size()-1);
            double dx=b.x-a.x,dy=b.y-a.y,ex=x-b.x,ey=y-b.y;
            double scale=Math.hypot(dx,dy)*Math.hypot(ex,ey);
            if(dx*ex+dy*ey<0||Math.abs(dx*ey-dy*ex)>0.0001*scale)break;
            vertices.remove(vertices.size()-1);
        }
        vertices.add(next);
    }
    static float cornerDistance(Vertex a,Vertex b,Vertex c,float radius){
        return (float)Math.min(radius,Math.min(Math.hypot(b.x-a.x,b.y-a.y),Math.hypot(c.x-b.x,c.y-b.y))/2);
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
    static String dateLine(BatteryHistory.Point point,ZoneId zone){
        return (AppText.english()?"Date ":"Datum ")+Instant.ofEpochMilli(point.observedAt).atZone(zone).format(DateTimeFormatter.ofPattern(AppText.english()?"dd/MM/yy - HH:mm":"dd.MM.yy - HH:mm",AppText.locale()));
    }
    static String levelLine(BatteryHistory.Point point){return (AppText.english()?"Charge level: ":"Ladestand: ")+String.format(AppText.locale(),"%.1f",point.level)+" %";}
}
