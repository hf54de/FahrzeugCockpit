package de.stellantisapp;

import java.util.ArrayList;
import java.util.List;

/** Presentation filter only. Raw database rows and charge-control decisions stay unchanged. */
final class BatteryOutliers {
    static final long MINUTE=60000;
    static final long CONTEXT=90*MINUTE;
    private static final long MAX_DROP_INTERVAL=15*MINUTE,MAX_DIP_DURATION=30*MINUTE,MAX_CONFIRM_INTERVAL=30*MINUTE;
    private static final double MIN_DROP=5,RETURN_TOLERANCE=1;
    static List<BatteryHistory.Point> filter(List<BatteryHistory.Point> source){
        List<BatteryHistory.Point> visible=new ArrayList<>(source.size());
        for(int i=0;i<source.size();i++){
            BatteryHistory.Point low=source.get(i);
            if(!visible.isEmpty()){
                BatteryHistory.Point before=visible.get(visible.size()-1);
                long fall=low.time-before.time;
                if(fall>0&&fall<=MAX_DROP_INTERVAL&&before.level-low.level>=MIN_DROP){
                    for(int j=i+1;j+1<source.size();j++){
                        BatteryHistory.Point recovered=source.get(j),confirmation=source.get(j+1);
                        if(recovered.time-low.time>MAX_DIP_DURATION||recovered.level>before.level+RETURN_TOLERANCE)break;
                        if(Math.abs(recovered.level-before.level)<=RETURN_TOLERANCE){
                            long spacing=confirmation.time-recovered.time;
                            if(spacing>0&&spacing<=MAX_CONFIRM_INTERVAL&&Math.abs(confirmation.level-before.level)<=RETURN_TOLERANCE){
                                // Drop only the low excursion; preserve the real recovery observation.
                                i=j;low=recovered;
                            }
                            break;
                        }
                    }
                }
            }
            visible.add(low);
        }
        return visible;
    }
}
