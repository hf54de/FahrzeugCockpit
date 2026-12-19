package de.stellantisapp;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ChargingCurveTest {
    private BatteryHistory.Point point(long time,double level,Boolean charging){return new BatteryHistory.Point(time,level,false,time,charging);}
    @Test public void chargingPeriodsRemainRedAndOthersGreenWithoutUsingSlope(){
        List<BatteryHistory.Point> points=Arrays.asList(point(0,40,false),point(10,40,true),point(20,40,true),point(30,60,false),point(40,70,false),point(50,70,true),point(60,80,false));
        List<BatteryCurve.ChargingSpan> spans=BatteryCurve.chargingSpans(points);assertEquals(2,spans.size());assertEquals(10,spans.get(0).start);assertEquals(30,spans.get(0).end);assertEquals(50,spans.get(1).start);assertEquals(60,spans.get(1).end);
    }
    @Test public void unknownOldReadingsNeverBecomeRedJustBecauseLevelRises(){
        assertTrue(BatteryCurve.chargingSpans(Arrays.asList(point(0,20,null),point(10,90,null))).isEmpty());
    }
    @Test public void currentChargingDoesNotPaintBeyondTheLastStoredPoint(){
        List<BatteryCurve.ChargingSpan> spans=BatteryCurve.chargingSpans(Arrays.asList(point(5,20,true),point(10,30,true)));assertEquals(1,spans.size());assertEquals(5,spans.get(0).start);assertEquals(10,spans.get(0).end);
    }
    @Test public void unknownStateEndsKnownChargingPeriod(){
        List<BatteryCurve.ChargingSpan> spans=BatteryCurve.chargingSpans(Arrays.asList(point(1,20,true),point(2,30,null),point(3,40,null)));assertEquals(2,spans.get(0).end);
    }
    @Test public void samplingPreservesEvenConstantLevelChargeStateTransitions(){
        HistorySampler sampler=new HistorySampler(0,1000000000L,10000000);
        sampler.add(point(1,60,false));sampler.add(point(2,60,false));sampler.add(point(3,60,true));sampler.add(point(4,60,true));sampler.add(point(5,60,false));
        List<BatteryHistory.Point> points=sampler.finish();List<BatteryCurve.ChargingSpan> spans=BatteryCurve.chargingSpans(points);assertEquals(1,spans.size());assertEquals(3,spans.get(0).start);assertEquals(5,spans.get(0).end);
    }
    @Test public void midnightAnchorKeepsStoredChargeState(){
        HistorySampler sampler=new HistorySampler(100,200,1000);sampler.add(point(150,90,false));List<BatteryHistory.Point> points=sampler.finish(point(50,80,true));assertEquals(Boolean.TRUE,points.get(0).charging);assertEquals(100,BatteryCurve.chargingSpans(points).get(0).start);assertEquals(50,points.get(0).observedAt);
    }
    @Test public void outlierFilterDoesNotDiscardAChargingBoundary(){
        List<BatteryHistory.Point> source=Arrays.asList(point(60000,74,false),point(120000,62,true),point(180000,73,true),point(240000,73,true));
        assertEquals(4,BatteryOutliers.filter(source).size());assertEquals(120000,BatteryCurve.chargingSpans(BatteryOutliers.filter(source)).get(0).start);
    }
    @Test public void gapsAndSyntheticBoundaryFlagsKeepChargingMetadata(){
        HistorySampler sampler=new HistorySampler(0,100000,1000);sampler.add(point(100,50,true));sampler.add(point(10000,70,true));List<BatteryHistory.Point> points=sampler.finish();assertEquals(Boolean.TRUE,points.get(1).charging);assertTrue(points.get(1).breakBefore);
    }
}
