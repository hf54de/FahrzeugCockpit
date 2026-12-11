package de.stellantisapp;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.*;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

@RunWith(AndroidJUnit4.class)
public class ControlsTest {
    interface Check {void run(Activity activity,DashboardView dashboard,AtomicInteger refresh,AtomicInteger limit) throws Exception;}
    private void check(Check check) throws Exception {
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();assumeFalse(new SecureSessionStore(context).read()!=null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        DashboardView[] view=new DashboardView[1];AtomicInteger refresh=new AtomicInteger(),limit=new AtomicInteger();
        VehicleSnapshot snapshot=VehicleSnapshot.parse(new JSONObject("{\"doorsState\":{\"lockedStates\":[\"Locked\",\"SuperLocked\"]},\"energies\":[{\"type\":\"Electric\",\"level\":91}]}"),0);
        try{
            instrumentation.runOnMainSync(()->{
                view[0]=new DashboardView(activity,new DashboardView.Listener(){public void refresh(){refresh.incrementAndGet();}public void account(View anchor){}public void limit(int value){limit.set(value);}public void day(LocalDate day){}public void chooseDay(LocalDate day){}public void openMap(double lat,double lon){}},false);
                view[0].bind("fixture",snapshot,null,LocalDate.now(),new ArrayList<>());activity.setContentView(view[0]);
            });instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(()->{try{check.run(activity,view[0],refresh,limit);}catch(Exception e){throw new AssertionError(e);}});
        }finally{instrumentation.runOnMainSync(activity::finish);}
    }
    private View description(View root,String description){if(description.equals(String.valueOf(root.getContentDescription())))return root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){View found=description(group.getChildAt(i),description);if(found!=null)return found;}}return null;}
    private RefreshScrollView scroll(View root){if(root instanceof RefreshScrollView)return (RefreshScrollView)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){RefreshScrollView found=scroll(group.getChildAt(i));if(found!=null)return found;}}return null;}
    @Test public void vehicleTitleAndLockedIndicatorInStackedView() throws Exception {
        check((activity,view,refresh,limit)->{
            assertNull(description(view,"Wunsch-Ladelimit erhöhen"));assertNotNull(description(view,"80-Prozent-Ladegrenze im Fahrzeug"));
            ArrayList<View> labels=new ArrayList<>();view.findViewsWithText(labels,"Wallb.",View.FIND_VIEWS_WITH_TEXT);assertTrue(labels.isEmpty());view.findViewsWithText(labels,"PV",View.FIND_VIEWS_WITH_TEXT);assertTrue(labels.isEmpty());
            view.findViewsWithText(labels,"Ladestand · 91 %",View.FIND_VIEWS_WITH_TEXT);assertEquals(1,labels.size());labels.clear();view.findViewsWithText(labels,"Ladezustand",View.FIND_VIEWS_WITH_TEXT);assertTrue(labels.isEmpty());view.findViewsWithText(labels,"Schließen",View.FIND_VIEWS_WITH_TEXT);
            View lock=(View)labels.get(0).getParent();assertTrue(lock.isSelected());assertTrue(lock.isEnabled());assertTrue(lock.getForeground() instanceof android.graphics.drawable.RippleDrawable);view.busy(true);assertFalse(lock.isEnabled());assertTrue(lock.isSelected());view.busy(false);
            View picture=description(view,"Fahrzeugbild von Stellantis");assertTrue(((View)picture.getParent()).getLayoutParams().height>picture.getLayoutParams().height);assertTrue(picture.getScaleX()<1);
            view.vehicleName("Testmobil");labels.clear();view.findViewsWithText(labels,"Testmobil · Ladestand · 91 %",View.FIND_VIEWS_WITH_TEXT);assertEquals(1,labels.size());
            labels.clear();view.findViewsWithText(labels,"Testmobil · Ladestand · 91 %",View.FIND_VIEWS_WITH_TEXT);assertEquals(1,labels.size());
            view.vehicleName("  ");labels.clear();view.findViewsWithText(labels,"Testmobil",View.FIND_VIEWS_WITH_TEXT);assertTrue(labels.isEmpty());view.findViewsWithText(labels,"Ladestand · 91 %",View.FIND_VIEWS_WITH_TEXT);assertEquals(1,labels.size());
            view.bind("fixture",VehicleSnapshot.parse(new JSONObject(),0),null,LocalDate.now(),new ArrayList<>());labels.clear();view.findViewsWithText(labels,"Verriegelungsstatus: nicht verfügbar",View.FIND_VIEWS_WITH_TEXT);assertEquals(1,labels.size());
            assertFalse(scroll(view).isVerticalScrollBarEnabled());
            view.bind("fixture",VehicleSnapshot.parse(new JSONObject("{\"doorsState\":{\"lockedStates\":[\"Unlocked\"]}}"),0),null,LocalDate.now(),new ArrayList<>());labels.clear();view.findViewsWithText(labels,"Öffnen",View.FIND_VIEWS_WITH_TEXT);assertTrue(((View)labels.get(0).getParent()).isSelected());labels.clear();view.findViewsWithText(labels,"Schließen",View.FIND_VIEWS_WITH_TEXT);assertFalse(((View)labels.get(0).getParent()).isSelected());
        });
    }
    @Test public void pullingAtTopRefreshesOnce() throws Exception {
        check((activity,view,refresh,limit)->{
            RefreshScrollView scroll=scroll(view);assertNotNull(scroll);float d=activity.getResources().getDisplayMetrics().density;long time=SystemClock.uptimeMillis();
            int[] actions={MotionEvent.ACTION_DOWN,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP};float[] positions={8,35,95,100};
            for(int i=0;i<actions.length;i++){MotionEvent event=MotionEvent.obtain(time,time+i*30,actions[i],120*d,positions[i]*d,0);scroll.dispatchTouchEvent(event);event.recycle();}
            assertEquals(1,refresh.get());
        });
    }
    @Test public void screenshotsAllowedOnDashboardLoginAndPin() throws Exception {
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();assumeFalse(new SecureSessionStore(context).read()!=null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));instrumentation.waitForIdleSync();
        try{instrumentation.runOnMainSync(()->{
            try{
                assertEquals(0,activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE);
                java.lang.reflect.Method dashboard=MainActivity.class.getDeclaredMethod("showDashboard");dashboard.setAccessible(true);dashboard.invoke(activity);
                assertEquals(0,activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE);
                activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                java.lang.reflect.Method form=MainActivity.class.getDeclaredMethod("showRemoteForm");form.setAccessible(true);form.invoke(activity);
                assertEquals(0,activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE);
                java.lang.reflect.Field field=MainActivity.class.getDeclaredField("pinInput");field.setAccessible(true);
                android.widget.EditText pin=(android.widget.EditText)field.get(activity);
                android.view.inputmethod.EditorInfo editor=new android.view.inputmethod.EditorInfo();pin.onCreateInputConnection(editor);
                assertEquals(android.text.InputType.TYPE_CLASS_NUMBER,editor.inputType&android.text.InputType.TYPE_MASK_CLASS);
                assertEquals(0,editor.inputType&android.text.InputType.TYPE_MASK_VARIATION);
                assertFalse(pin.isSaveEnabled());assertNotNull(pin.getTransformationMethod());
                pin.setText("1234");assertFalse(pin.getTransformationMethod().getTransformation(pin.getText(),pin).toString().contains("1234"));
                pin.requestFocus();
                java.lang.reflect.Method release=MainActivity.class.getDeclaredMethod("releaseInput");release.setAccessible(true);release.invoke(activity);
                assertFalse(pin.hasFocus());assertEquals(0,activity.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SECURE);
                pin.setText("");
            }catch(Exception e){throw new AssertionError(e);}
        });}finally{instrumentation.runOnMainSync(activity::finish);}
    }
}
