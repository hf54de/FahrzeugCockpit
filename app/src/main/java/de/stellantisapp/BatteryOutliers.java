package de.stellantisapp;

import java.util.ArrayList;
import java.util.List;

/** Presentation filter only. Raw database rows and charge-control decisions stay unchanged. */
final class BatteryOutliers {
    static final long MINUTE=60000;
    static final long CONTEXT=120*MINUTE;
    private static final long MAX_DROP_INTERVAL=30*MINUTE,MAX_DIP_DURATION=60*MINUTE,MAX_CONFIRM_INTERVAL=60*MINUTE;
    private static final double MIN_DROP=5;
    static List<BatteryHistory.Point> filter(List<BatteryHistory.Point> source){
        List<BatteryHistory.Point> visible=new ArrayList<>(source.size());
        for(int i=0;i<source.size();i++){
            BatteryHistory.Point low=source.get(i);
            if(!visible.isEmpty()){
                BatteryHistory.Point before=visible.get(visible.size()-1);
                long fall=low.time-before.time;
                double drop=before.level-low.level;
                if(fall>0&&fall<=MAX_DROP_INTERVAL&&drop>=MIN_DROP&&java.util.Objects.equals(before.charging,low.charging)){
                    // A normal slow decline after recovery must not prevent recognizing a dip.
                    double tolerance=Math.min(3,Math.max(1,drop*.30));
                    for(int j=i+1;j+1<source.size();j++){
                        BatteryHistory.Point recovered=source.get(j),confirmation=source.get(j+1);
                        if(!java.util.Objects.equals(before.charging,recovered.charging)||!java.util.Objects.equals(before.charging,confirmation.charging))break;
                        if(recovered.time-low.time>MAX_DIP_DURATION||recovered.level>before.level+1)break;
                        if(recovered.level>=before.level-tolerance&&recovered.level-low.level>=drop*.65){
                            long spacing=confirmation.time-recovered.time;
                            double baselineChange=recovered.level-before.level;
                            double elapsed=recovered.time-before.time;
                            double expected=recovered.level+Math.min(0,baselineChange)*spacing/Math.max(1,elapsed);
                            if(spacing>0&&spacing<=MAX_CONFIRM_INTERVAL&&confirmation.level<=before.level+1
                                &&Math.abs(confirmation.level-expected)<=Math.max(1,tolerance)){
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
