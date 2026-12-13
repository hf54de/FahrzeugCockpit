package de.stellantisapp;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

public class BatteryOutliersTest {
    private List<BatteryHistory.Point> points(double... levels){List<BatteryHistory.Point> points=new ArrayList<>();for(int i=0;i<levels.length;i++)points.add(new BatteryHistory.Point(i*60000L,levels[i]));return points;}
    @Test public void shortDownwardSpikeNeedsTwoRecoveredReadingsAndNeverChangesStoredObjects(){
        List<BatteryHistory.Point> raw=points(70,60,70,70);List<BatteryHistory.Point> visible=BatteryOutliers.filter(raw);
        assertEquals(3,visible.size());assertEquals(4,raw.size());assertEquals(60,raw.get(1).level,0);assertSame(raw.get(0),visible.get(0));assertSame(raw.get(2),visible.get(1));
    }
    @Test public void shortClusterOfBadLowReadingsIsRemoved(){
        List<BatteryHistory.Point> visible=BatteryOutliers.filter(points(70,60,61,62,70,70));assertEquals(3,visible.size());for(BatteryHistory.Point point:visible)assertEquals(70,point.level,0);
    }
    @Test public void sustainedLowerLevelIsKept(){assertEquals(5,BatteryOutliers.filter(points(70,60,60,59,59)).size());}
    @Test public void fastChargingAndUpwardSpikesAreKept(){assertEquals(4,BatteryOutliers.filter(points(20,40,70,90)).size());assertEquals(4,BatteryOutliers.filter(points(70,90,70,70)).size());}
    @Test public void ongoingRechargeIsNotMistakenForStableRecovery(){assertEquals(5,BatteryOutliers.filter(points(70,60,65,70,80)).size());}
    @Test public void unconfirmedLastDipIsKept(){assertEquals(3,BatteryOutliers.filter(points(70,60,70)).size());assertEquals(2,BatteryOutliers.filter(points(70,60)).size());}
    @Test public void smallDropsAreKept(){assertEquals(4,BatteryOutliers.filter(points(70,68,70,70)).size());}
    @Test public void slowChangesAndLongRecordingGapsAreKept(){
        List<BatteryHistory.Point> raw=Arrays.asList(new BatteryHistory.Point(0,70),new BatteryHistory.Point(3600000,60),new BatteryHistory.Point(3660000,70),new BatteryHistory.Point(3720000,70));
        assertEquals(4,BatteryOutliers.filter(raw).size());
    }
    @Test public void recoveryAfterSixtyMinutesIsTooLateToFilter(){
        List<BatteryHistory.Point> raw=Arrays.asList(new BatteryHistory.Point(0,70),new BatteryHistory.Point(60000,60),new BatteryHistory.Point(4000000,70),new BatteryHistory.Point(4060000,70));
        assertEquals(4,BatteryOutliers.filter(raw).size());
    }
    @Test public void normalFifteenMinuteBackgroundReadingsCanConfirmAnIsolatedServerError(){
        List<BatteryHistory.Point> raw=Arrays.asList(new BatteryHistory.Point(0,70),new BatteryHistory.Point(900000,60),new BatteryHistory.Point(1800000,70),new BatteryHistory.Point(2700000,70));
        assertEquals(3,BatteryOutliers.filter(raw).size());
    }
    @Test public void neighboringValuesResolveAnExcursionAcrossMidnight(){
        long midnight=86400000L;List<BatteryHistory.Point> raw=Arrays.asList(new BatteryHistory.Point(midnight-60000,70),new BatteryHistory.Point(midnight,60),new BatteryHistory.Point(midnight+60000,70),new BatteryHistory.Point(midnight+120000,70));
        List<BatteryHistory.Point> visible=BatteryOutliers.filter(raw);HistorySampler sampler=new HistorySampler(midnight,midnight+86400000L,1800000);
        for(BatteryHistory.Point point:visible)if(point.time>=midnight)sampler.add(point);
        List<BatteryHistory.Point> day=sampler.finish(visible.get(0));assertEquals(3,day.size());for(BatteryHistory.Point point:day)assertEquals(70,point.level,0);
    }
    @Test public void lowerRecoveryOnAnOtherwiseDecliningCurveStillConfirmsTheOutlier(){
        List<BatteryHistory.Point> raw=points(73,62,71,70);List<BatteryHistory.Point> visible=BatteryOutliers.filter(raw);
        assertEquals(3,visible.size());assertSame(raw.get(2),visible.get(1));assertEquals(62,raw.get(1).level,0);
    }
    @Test public void thirtyMinuteFetchIntervalsCanConfirmTheSameServerSpike(){
        List<BatteryHistory.Point> raw=Arrays.asList(new BatteryHistory.Point(0,73),new BatteryHistory.Point(1800000,62),new BatteryHistory.Point(3600000,71),new BatteryHistory.Point(5400000,70));
        assertEquals(3,BatteryOutliers.filter(raw).size());
    }
    @Test public void incompleteRecoveryDoesNotHideARealLowerLevel(){assertEquals(4,BatteryOutliers.filter(points(73,62,66,65)).size());}
}
