package de.stellantisapp;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Keeps actual first/min/max/last samples and starts a new group at a recording gap. */
final class HistorySampler {
    private final long start,bucketMillis,gapMillis;
    private final List<BatteryHistory.Point> result=new ArrayList<>();
    private BatteryHistory.Point first,min,max,last;
    private long bucket;
    private long previousTime=Long.MIN_VALUE;
    HistorySampler(long start,long end,long gapMillis){this.start=start;this.bucketMillis=Math.max(1,(end-start)/1000);this.gapMillis=gapMillis;}
    void add(BatteryHistory.Point point){
        boolean gap=point.breakBefore||(previousTime!=Long.MIN_VALUE&&point.time-previousTime>gapMillis);previousTime=point.time;
        point=new BatteryHistory.Point(point.time,point.level,gap,point.observedAt,point.charging);
        long next=(point.time-start)/bucketMillis;
        if(first!=null&&(next!=bucket||gap||!java.util.Objects.equals(last.charging,point.charging)))flush();
        if(first==null){first=min=max=point;bucket=next;}else{if(point.level<min.level)min=point;if(point.level>max.level)max=point;}
        last=point;
    }
    private void flush(){
        if(first==null)return;List<BatteryHistory.Point> group=new ArrayList<>();group.add(first);group.add(min);group.add(max);group.add(last);group.sort(Comparator.comparingLong(p->p.time));
        for(BatteryHistory.Point point:group)if(result.isEmpty()||result.get(result.size()-1).time!=point.time)result.add(point);
        first=min=max=last=null;
    }
    List<BatteryHistory.Point> finish(){flush();return result;}
    List<BatteryHistory.Point> finish(BatteryHistory.Point preceding){
        flush();
        // This is a drawing anchor, never an additional stored measurement.
        // No earlier value means no backward extrapolation; empty ranges stay empty.
        if(result.isEmpty()||preceding==null||preceding.time>=start||result.get(0).time<=start)return result;
        List<BatteryHistory.Point> visible=new ArrayList<>(result.size()+1);
        visible.add(new BatteryHistory.Point(start,preceding.level,false,preceding.observedAt,preceding.charging));
        visible.addAll(result);
        BatteryHistory.Point firstReading=result.get(0);
        if(firstReading.time-preceding.observedAt>gapMillis)
            visible.set(1,new BatteryHistory.Point(firstReading.time,firstReading.level,true,firstReading.observedAt,firstReading.charging));
        return visible;
    }
}
