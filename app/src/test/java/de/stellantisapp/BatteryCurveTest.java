package de.stellantisapp;

import org.junit.Test;
import org.junit.After;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class BatteryCurveTest {
    @After public void german(){AppText.language("de");}
    @Test public void denseFlatSamplesDoNotHideCornerRounding(){
        java.util.ArrayList<BatteryCurve.Vertex> vertices=new java.util.ArrayList<>();
        for(int x=0;x<=100;x++)BatteryCurve.vertex(vertices,x,20);
        BatteryCurve.vertex(vertices,100,80);
        assertEquals(3,vertices.size());assertEquals(4,BatteryCurve.cornerDistance(vertices.get(0),vertices.get(1),vertices.get(2),4),0);
    }
    @Test public void shortSegmentsLimitRoundingAndReversalsRemainVisible(){
        BatteryCurve.Vertex a=new BatteryCurve.Vertex(0,0),b=new BatteryCurve.Vertex(2,0),c=new BatteryCurve.Vertex(2,10);
        assertEquals(1,BatteryCurve.cornerDistance(a,b,c,4),0);
        java.util.ArrayList<BatteryCurve.Vertex> vertices=new java.util.ArrayList<>();
        BatteryCurve.vertex(vertices,0,20);BatteryCurve.vertex(vertices,10,70);BatteryCurve.vertex(vertices,20,20);
        assertEquals(3,vertices.size());assertEquals(70,vertices.get(1).y,0);
    }
    @Test public void longGapRemainsHorizontalUntilShortRoundedTransition(){
        BatteryHistory.Point previous=new BatteryHistory.Point(0,55),next=new BatteryHistory.Point(36000000,90,true);
        assertEquals(36000000-864000,BatteryCurve.transitionStart(previous,next,86400000));
        assertEquals(0,BatteryCurve.transitionStart(previous,new BatteryHistory.Point(900000,60),86400000));
    }
    @Test public void tooltipUsesLastActualObservationWhileCursorMovesContinuously(){
        List<BatteryHistory.Point> points=Arrays.asList(new BatteryHistory.Point(0,56,false,-100),new BatteryHistory.Point(1000,55),new BatteryHistory.Point(2000,90));
        assertEquals(0,BatteryCurve.observationAt(points,999));assertEquals(1,BatteryCurve.observationAt(points,1000));assertEquals(1,BatteryCurve.observationAt(points,1700));
        assertEquals(1700,BatteryCurve.cursorTime(points,0,2000,.85));assertEquals(600,BatteryCurve.cursorTime(points,0,2000,.30));
        assertEquals(2000,BatteryCurve.cursorTime(points,0,2000,2));assertEquals(0,BatteryCurve.cursorTime(points,0,2000,-1));
        assertEquals(-1,BatteryCurve.observationAt(Collections.emptyList(),100));
    }
    @Test public void cursorDoesNotSnapToMidnightOrTenOClockWhenDraggedAcrossMorning(){
        List<BatteryHistory.Point> points=Arrays.asList(new BatteryHistory.Point(0,56),new BatteryHistory.Point(36000000,55),new BatteryHistory.Point(43200000,90));
        for(int hour=1;hour<10;hour++)assertEquals(hour*3600000L,BatteryCurve.cursorTime(points,0,86400000L,hour/24.0));
        assertEquals(0,BatteryCurve.observationAt(points,9*3600000L));
    }
    @Test public void tooltipSwitchesSidesAndStaysInsideGraph(){
        assertTrue(BatteryCurve.tooltipLeft(20,0,300,120,8)>20);
        assertTrue(BatteryCurve.tooltipLeft(280,0,300,120,8)+120<280);
        for(int x=0;x<=300;x++){float left=BatteryCurve.tooltipLeft(x,0,300,190,8);assertTrue(left>=0);assertTrue(left+190<=300);}
    }
    @Test public void germanTooltipHasTwoShortLabelsAndDecimalComma(){
        AppText.language("de");BatteryHistory.Point point=new BatteryHistory.Point(Instant.parse("2026-12-12T02:00:00Z").toEpochMilli(),55.8);
        assertEquals("Datum 12.12.26 - 03:00",BatteryCurve.dateLine(point,ZoneId.of("Europe/Berlin")));
        assertEquals("Ladestand: 55,8 %",BatteryCurve.levelLine(point));
    }
    @Test public void midnightAnchorKeepsRealMeasurementTimeForTooltip(){
        long midnight=Instant.parse("2026-12-11T23:00:00Z").toEpochMilli(),actual=midnight-3600000;
        HistorySampler sampler=new HistorySampler(midnight,midnight+86400000,1800000);sampler.add(new BatteryHistory.Point(midnight+3600000,56));
        BatteryHistory.Point anchor=sampler.finish(new BatteryHistory.Point(actual,55)).get(0);
        assertEquals(midnight,anchor.time);assertEquals(actual,anchor.observedAt);
        assertEquals("Datum 11.12.26 - 23:00",BatteryCurve.dateLine(anchor,ZoneId.of("Europe/Berlin")));
    }
    @Test public void midnightBoundaryDoesNotSmoothAcrossAnEntireUnrecordedNight(){
        long midnight=86400000L,first=midnight+36000000L;
        HistorySampler sampler=new HistorySampler(midnight,midnight+86400000L,1800000);
        sampler.add(new BatteryHistory.Point(first,90));
        List<BatteryHistory.Point> points=sampler.finish(new BatteryHistory.Point(midnight-3600000,55));
        assertTrue(points.get(1).breakBefore);
        assertTrue(BatteryCurve.transitionStart(points.get(0),points.get(1),86400000L)>first-1000000);
    }
    @Test public void englishTooltipUsesSelectedLanguage(){
        AppText.language("en");BatteryHistory.Point point=new BatteryHistory.Point(Instant.parse("2026-12-12T02:00:00Z").toEpochMilli(),55.8);
        assertEquals("Date 12/12/26 - 03:00",BatteryCurve.dateLine(point,ZoneId.of("Europe/Berlin")));assertEquals("Charge level: 55.8 %",BatteryCurve.levelLine(point));
    }
}
