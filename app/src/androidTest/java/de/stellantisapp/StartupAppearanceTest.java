package de.stellantisapp;

import android.app.*;
import android.content.*;
import android.view.*;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.*;
import java.lang.reflect.Field;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** A blocked startup queue exposes the initial frame; every transport is replaced before releasing it. */
@RunWith(AndroidJUnit4.class)
public class StartupAppearanceTest {
    @Test public void existingSessionNeverShowsLoginWhileItIsBeingRead()throws Exception{check(true);}
    @Test public void missingSessionShowsLoginOnlyAfterTheCheck()throws Exception{check(false);}
    private void check(boolean saved)throws Exception{
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();
        assumeTrue("Only on the isolated test emulator",android.os.Build.FINGERPRINT.contains("generic")||android.os.Build.MODEL.contains("sdk"));
        assumeTrue("Never touch a real account",new SecureSessionStore(context).read()==null);
        assumeFalse(new BackgroundSettings(context).enabled());assumeTrue(new BackgroundSettings(context).selected()==null);
        CountDownLatch blocked=new CountDownLatch(1),release=new CountDownLatch(1);
        Field localField=MainActivity.class.getDeclaredField("LOCAL");localField.setAccessible(true);ExecutorService local=(ExecutorService)localField.get(null);
        local.execute(()->{blocked.countDown();try{release.await(20,TimeUnit.SECONDS);}catch(InterruptedException e){Thread.currentThread().interrupt();}});
        assertTrue(blocked.await(5,TimeUnit.SECONDS));Activity activity=null;
        try{
            activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Activity current=activity;
            instrumentation.runOnMainSync(()->{
                assertFalse(hasLogin(current.getWindow().getDecorView()));
                assertTrue(has(current.getWindow().getDecorView(),"APP WIRD GESTARTET")||has(current.getWindow().getDecorView(),"STARTING APP"));
                StellantisClient.SessionStore sessions=new StellantisClient.SessionStore(){public JSONObject read(){return saved?new JSONObject():null;}public void write(JSONObject data){}public void clear(){}};
                StellantisClient mock=new StellantisClient(new JSONObject(),(method,url,headers)->new JSONObject().put("_embedded",new JSONObject().put("vehicles",new JSONArray())),sessions);
                try{Field field=MainActivity.class.getDeclaredField("client");field.setAccessible(true);field.set(current,mock);}catch(Exception e){throw new AssertionError(e);}
            });
            release.countDown();boolean[] ready={false};
            for(int i=0;i<100&&!ready[0];i++){
                instrumentation.waitForIdleSync();instrumentation.runOnMainSync(()->{View root=current.getWindow().getDecorView();ready[0]=saved?root.findViewWithTag("vehicle_header_title")!=null:hasLogin(root);if(saved)assertFalse(hasLogin(root));});
                if(!ready[0])Thread.sleep(50);
            }
            assertTrue("Session resolution completed",ready[0]);
        }finally{release.countDown();if(activity!=null){Activity current=activity;instrumentation.runOnMainSync(current::finish);}}
    }
    private static boolean hasLogin(View view){return has(view,"Bei MyOpel anmelden")||has(view,"Sign in to MyOpel")||has(view,"Mit deinem Opel verbinden");}
    private static boolean has(View view,String text){if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return true;if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(has(group.getChildAt(i),text))return true;}return false;}
}
