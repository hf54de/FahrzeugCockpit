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
}
