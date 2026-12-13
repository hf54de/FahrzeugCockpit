package de.stellantisapp;

import java.time.*;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class HistoryRangeTest {
    @Test public void weekIncludesSevenDatesEndingToday(){HistoryRange range=HistoryRange.week(LocalDate.of(2026,12,3));assertEquals(LocalDate.of(2026,11,27),range.from);assertEquals(LocalDate.of(2026,12,3),range.to);}
    @Test public void localDayBoundariesRespectDaylightSaving(){ZoneId zone=ZoneId.of("Europe/Berlin");HistoryRange spring=HistoryRange.day(LocalDate.of(2026,3,29)),autumn=HistoryRange.day(LocalDate.of(2026,10,25));assertEquals(23*3600000L,spring.end(zone)-spring.start(zone));assertEquals(25*3600000L,autumn.end(zone)-autumn.start(zone));}
    @Test public void presetsAndInclusiveEndHandleLeapYears(){LocalDate today=LocalDate.of(2024,3,1);assertEquals(LocalDate.of(2024,2,2),HistoryRange.months(today,1).from);assertEquals(LocalDate.of(2023,12,2),HistoryRange.months(today,3).from);HistoryRange year=HistoryRange.year(today);assertEquals(LocalDate.of(2023,3,2),year.from);assertEquals(366L,Duration.ofMillis(year.end(ZoneOffset.UTC)-year.start(ZoneOffset.UTC)).toDays());}
    @Test(expected=IllegalArgumentException.class) public void reversedDatesAreRejected(){new HistoryRange(LocalDate.of(2026,12,3),LocalDate.of(2026,12,2));}
    @Test public void compressionKeepsActualExtremaAndEndpoints(){HistorySampler sampler=new HistorySampler(0,1000000,1000);sampler.add(new BatteryHistory.Point(10,50));sampler.add(new BatteryHistory.Point(20,99));sampler.add(new BatteryHistory.Point(30,2));sampler.add(new BatteryHistory.Point(40,40));sampler.add(new BatteryHistory.Point(50,45));List<BatteryHistory.Point> points=sampler.finish();assertEquals(4,points.size());assertEquals(10,points.get(0).time);assertEquals(99,points.get(1).level,0);assertEquals(2,points.get(2).level,0);assertEquals(50,points.get(3).time);}
    @Test public void gapInsideOneBucketIsNotBridged(){HistorySampler sampler=new HistorySampler(0,1000000,20);sampler.add(new BatteryHistory.Point(10,50));sampler.add(new BatteryHistory.Point(20,51));sampler.add(new BatteryHistory.Point(100,52));sampler.add(new BatteryHistory.Point(110,53));List<BatteryHistory.Point> points=sampler.finish();assertEquals(4,points.size());assertFalse(points.get(1).breakBefore);assertTrue(points.get(2).breakBefore);assertFalse(points.get(3).breakBefore);}
    @Test public void largeContinuousDataIsReducedWithoutInventedGaps(){HistorySampler sampler=new HistorySampler(0,1000000000L,2);for(int i=1;i<=10000;i++)sampler.add(new BatteryHistory.Point(i,i%100));List<BatteryHistory.Point> points=sampler.finish();assertTrue(points.size()<100);assertEquals(1,points.get(0).time);assertEquals(10000,points.get(points.size()-1).time);for(BatteryHistory.Point point:points)assertFalse(point.breakBefore);}

    @Test public void rangeStartsAtMidnightAndKeepsAllNightChanges(){
        long start=100000000L,end=start+86400000L;
        HistorySampler sampler=new HistorySampler(start,end,1800000);
        sampler.add(new BatteryHistory.Point(start+3600000,54));
        sampler.add(new BatteryHistory.Point(start+10800000,52));
        sampler.add(new BatteryHistory.Point(start+36000000,55));
        List<BatteryHistory.Point> points=sampler.finish(new BatteryHistory.Point(start-7200000,56));
        assertEquals(4,points.size());assertEquals(start,points.get(0).time);assertEquals(56,points.get(0).level,0);
        assertEquals(start+3600000,points.get(1).time);assertEquals(54,points.get(1).level,0);
        assertEquals(start+10800000,points.get(2).time);assertEquals(52,points.get(2).level,0);
        assertEquals(start+36000000,points.get(3).time);assertEquals(55,points.get(3).level,0);
    }
    @Test public void midnightMeasurementOverridesEarlierValue(){
        HistorySampler sampler=new HistorySampler(1000,1000000,1000);
        sampler.add(new BatteryHistory.Point(1000,60));sampler.add(new BatteryHistory.Point(2000,61));
        List<BatteryHistory.Point> points=sampler.finish(new BatteryHistory.Point(500,80));
        assertEquals(2,points.size());assertEquals(1000,points.get(0).time);assertEquals(60,points.get(0).level,0);
    }
    @Test public void noEarlierMeasurementMeansNoInventedStart(){
        HistorySampler sampler=new HistorySampler(1000,1000000,1000);sampler.add(new BatteryHistory.Point(2000,60));
        List<BatteryHistory.Point> points=sampler.finish(null);assertEquals(1,points.size());assertEquals(2000,points.get(0).time);
    }
    @Test public void emptyRangeDoesNotInventARecordedDay(){
        HistorySampler sampler=new HistorySampler(1000,1000000,1000);
        assertTrue(sampler.finish(new BatteryHistory.Point(500,80)).isEmpty());
    }
    @Test public void dayCurveMatchesTwoDayCurveAtBoundary(){
        long midnight=86400000L,end=2*midnight;
        BatteryHistory.Point previous=new BatteryHistory.Point(midnight-3600000,55);
        BatteryHistory.Point early=new BatteryHistory.Point(midnight+7200000,54),later=new BatteryHistory.Point(midnight+36000000,90);
        HistorySampler day=new HistorySampler(midnight,end,1800000),twoDays=new HistorySampler(0,end,1800000);
        day.add(early);day.add(later);twoDays.add(previous);twoDays.add(early);twoDays.add(later);
        List<BatteryHistory.Point> single=day.finish(previous),combined=twoDays.finish();
        assertEquals(midnight,single.get(0).time);assertEquals(combined.get(0).level,single.get(0).level,0);
        for(int i=1;i<single.size();i++){assertEquals(combined.get(i).time,single.get(i).time);assertEquals(combined.get(i).level,single.get(i).level,0);}
    }
    @Test public void singleDaySelectionKeepsEveryRecordedMinuteIncludingNight(){
        long start=100000000L;HistorySampler sampler=new HistorySampler(start,start+86400000L,1800000);
        for(int minute=0;minute<1440;minute++)sampler.add(new BatteryHistory.Point(start+minute*60000L,50+minute%40));
        List<BatteryHistory.Point> points=sampler.finish();assertEquals(1440,points.size());
        for(int minute=0;minute<1440;minute++){assertEquals(start+minute*60000L,points.get(minute).time);assertEquals(50+minute%40,points.get(minute).level,0);}
    }
    @Test public void customRangePagingPreservesLengthAndHasNoOverlap(){
        HistoryRange range=new HistoryRange(LocalDate.of(2026,12,7),LocalDate.of(2026,12,13));
        HistoryRange previous=range.shift(-1),next=range.shift(1);
        assertEquals(LocalDate.of(2026,11,30),previous.from);assertEquals(LocalDate.of(2026,12,6),previous.to);
        assertEquals(LocalDate.of(2026,12,14),next.from);assertEquals(LocalDate.of(2026,12,20),next.to);
        assertEquals(range,previous.shift(1));
    }
    @Test public void twoDayRangesAndSingleDaysPageByTheirInclusiveLength(){
        HistoryRange two=new HistoryRange(LocalDate.of(2026,12,11),LocalDate.of(2026,12,12));
        assertEquals(new HistoryRange(LocalDate.of(2026,12,13),LocalDate.of(2026,12,14)),two.shift(1));
        assertEquals(HistoryRange.day(LocalDate.of(2027,1,1)),HistoryRange.day(LocalDate.of(2026,12,31)).shift(1));
    }
}
