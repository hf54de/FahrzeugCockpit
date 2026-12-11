package de.stellantisapp;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.graphics.*;
import android.os.Build;
import android.view.*;
import android.widget.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.*;
import java.lang.reflect.*;
import java.util.ArrayList;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Explicit documentation capture on an empty emulator only; never requests an SMS or sends credentials. */
@RunWith(AndroidJUnit4.class)
public class OnboardingScreenshotsTest {
    private static void capture(Activity activity,String name)throws Exception {
        View view=activity.getWindow().getDecorView();
        Bitmap image=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);
        try(FileOutputStream output=new FileOutputStream(new File(activity.getExternalFilesDir(null),name))){view.draw(new Canvas(image));assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,output));}
        finally{image.recycle();}
    }
    private static void show(Activity activity,String method)throws Exception {Method action=MainActivity.class.getDeclaredMethod(method);action.setAccessible(true);action.invoke(activity);}
    @Test public void captureEmptyOnboardingScreens()throws Exception {
        assumeTrue("Explicit documentation run only", "true".equals(InstrumentationRegistry.getArguments().getString("documentation_capture")));
        assumeTrue("Emulator only",Build.HARDWARE.contains("ranchu")||Build.HARDWARE.contains("goldfish"));
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();
        assumeTrue(new SecureSessionStore(context).read()==null);assumeTrue(new SecureSessionStore(context,"remote_session","stellantis_remote_v1").read()==null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Field busy=MainActivity.class.getDeclaredField("busy");busy.setAccessible(true);
        for(int i=0;i<80;i++){instrumentation.waitForIdleSync();boolean[] working={false};instrumentation.runOnMainSync(()->{try{working[0]=busy.getBoolean(activity);}catch(Exception error){throw new AssertionError(error);}});if(!working[0])break;Thread.sleep(100);}
        try{
            instrumentation.runOnMainSync(()->{try{show(activity,"showLogin");}catch(Exception error){throw new AssertionError(error);}});instrumentation.waitForIdleSync();Thread.sleep(250);
            instrumentation.runOnMainSync(()->{try{capture(activity,"anmeldung-01-app-start.png");show(activity,"showRemoteForm");}catch(Exception error){throw new AssertionError(error);}});instrumentation.waitForIdleSync();Thread.sleep(250);
            instrumentation.runOnMainSync(()->{try{
                Field sms=MainActivity.class.getDeclaredField("smsInput"),pin=MainActivity.class.getDeclaredField("pinInput");sms.setAccessible(true);pin.setAccessible(true);
                assertEquals("",((EditText)sms.get(activity)).getText().toString());assertEquals("",((EditText)pin.get(activity)).getText().toString());capture(activity,"anmeldung-03-fernsteuerung.png");
                show(activity,"showLogin");
            }catch(Exception error){throw new AssertionError(error);}});instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(()->{
                ArrayList<View> buttons=new ArrayList<>();activity.getWindow().getDecorView().findViewsWithText(buttons,"Bei MyOpel anmelden",View.FIND_VIEWS_WITH_TEXT);assertFalse(buttons.isEmpty());buttons.get(0).performClick();
            });instrumentation.waitForIdleSync();Thread.sleep(1500);
        }finally{instrumentation.runOnMainSync(activity::finish);}
    }
}
