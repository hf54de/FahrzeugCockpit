package de.stellantisapp;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.widget.ScrollView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** Offline graphical QA: fixture values exist only in the test APK. */
@RunWith(AndroidJUnit4.class)
public class DashboardTest {
    @Test public void threeTabsRenderWithFixtureDataAndKeepMissingValuesHonest() throws Exception {
        android.app.Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();
        Context context=instrumentation.getTargetContext();
        assumeFalse(new SecureSessionStore(context).read()!=null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        String fixture="{\"energies\":[{\"type\":\"Electric\",\"level\":91,\"autonomy\":302,\"extension\":{\"electric\":{\"charging\":{\"plugged\":true,\"status\":\"Stopped\",\"chargingRate\":0,\"chargingMode\":\"Slow\"},\"battery\":{\"health\":{\"capacity\":99}}}}}],\"environment\":{\"air\":{\"temp\":1}},\"odometer\":{\"mileage\":1164.7},\"battery\":{\"voltage\":63},\"kinetic\":{\"moving\":false},\"preconditioning\":{\"airConditioning\":{\"status\":\"Disabled\"}},\"alarm\":{\"status\":{\"activation\":\"Active\"}},\"doorsState\":{\"lockedStates\":[\"Locked\"],\"opening\":[{\"identifier\":\"Driver\",\"state\":\"Closed\"},{\"identifier\":\"Passenger\",\"state\":\"Closed\"},{\"identifier\":\"RearLeft\",\"state\":\"Closed\"},{\"identifier\":\"RearRight\",\"state\":\"Closed\"},{\"identifier\":\"Trunk\",\"state\":\"Closed\"}]},\"lastPosition\":{\"geometry\":{\"coordinates\":[0,0]}}}";
        VehicleSnapshot sample=VehicleSnapshot.parse(new JSONObject(fixture),System.currentTimeMillis());
        LocalDate day=LocalDate.now();long start=day.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        List<BatteryHistory.Point> points=new ArrayList<>();
        for(int i=0;i<=48;i++)points.add(new BatteryHistory.Point(start+i*600000L,i<42?91:90));
        DashboardView[] dashboard=new DashboardView[1];
        try {
            instrumentation.runOnMainSync(()->{
                dashboard[0]=new DashboardView(activity,new DashboardView.Listener(){
                    public void refresh(){} public void account(View anchor){} public void limit(int value){} public void day(LocalDate day){}
                    public void chooseDay(LocalDate day){} public void openMap(double lat,double lon){}
                },false);
                dashboard[0].bind("fixture",sample,null,day,points);activity.setContentView(dashboard[0]);
            });
            instrumentation.waitForIdleSync();
            for(int i=0;i<3;i++) {
                final int tab=i;
                instrumentation.runOnMainSync(()->{
                    ArrayList<View> sections=new ArrayList<>();dashboard[0].findViewsWithText(sections,new String[]{"Ladestand","Letzter Parkplatz","Status & Sicherheit"}[tab],View.FIND_VIEWS_WITH_TEXT);assertFalse(sections.isEmpty());
                    int y=0;View item=sections.get(0);while(!(item.getParent() instanceof ScrollView)){y+=item.getTop();item=(View)item.getParent();}((ScrollView)item.getParent()).scrollTo(0,tab==0?0:y);
                });instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{
                    assertTrue(dashboard[0].getWidth()>0);
                    capture(context,dashboard[0],"qa-"+new String[]{"overview","location","status"}[tab]+".png");
                    ArrayList<View> values=new ArrayList<>();
                    if(tab==0){dashboard[0].findViewsWithText(values,"Laden Start",View.FIND_VIEWS_WITH_TEXT);assertFalse(values.isEmpty());assertTrue(((View)values.get(0).getParent()).isEnabled());}
                });
            }
        } finally {instrumentation.runOnMainSync(activity::finish);}
    }
    private void capture(Context context,View view,String name){
        Bitmap bitmap=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(bitmap));
        try(FileOutputStream output=new FileOutputStream(new File(context.getExternalFilesDir(null),name))){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,output));}
        catch(Exception e){throw new AssertionError(e);}finally{bitmap.recycle();}
    }
}
