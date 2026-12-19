package de.stellantisapp;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.view.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.time.LocalDate;
import java.util.ArrayList;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

@RunWith(AndroidJUnit4.class)
public class HeaderStatusTest {
    @Test public void lampsReflectStatusAndLeaveTheNameCentered()throws Exception {
        Instrumentation instrumentation=InstrumentationRegistry.getInstrumentation();Context context=instrumentation.getTargetContext();
        assumeTrue(new SecureSessionStore(context).read()==null);
        Activity activity=instrumentation.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));instrumentation.waitForIdleSync();
        DashboardView[] dashboard=new DashboardView[1];
        VehicleSnapshot cached=VehicleSnapshot.parse(new JSONObject("{\"_appCached\":true,\"energies\":[{\"type\":\"Electric\",\"level\":74}]}"),System.currentTimeMillis());
        VehicleSnapshot fresh=VehicleSnapshot.parse(new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":74}]}"),System.currentTimeMillis());
        try{
            instrumentation.runOnMainSync(()->{
                DashboardView view=new DashboardView(activity,new DashboardView.Listener(){public void refresh(){} public void account(View anchor){} public void day(LocalDate date){} public void chooseDay(LocalDate date){} public void openMap(double latitude,double longitude){}},false);dashboard[0]=view;
                activity.setContentView(view);view.vehicleName("Mokka GSE");view.bind("documentation",cached,null,LocalDate.now(),new ArrayList<>());
                View connection=view.findViewWithTag("connection_status_led"),remote=view.findViewWithTag("remote_status_led");
                assertFalse(connection.isSelected());assertFalse(remote.isSelected());
                view.bind("documentation",fresh,null,LocalDate.now(),new ArrayList<>());assertTrue(connection.isSelected());
                view.connection(false);assertFalse(connection.isSelected());view.remote(true,"—");assertTrue(remote.isSelected());assertFalse(connection.isSelected());
                view.connection(true);assertTrue(connection.isSelected());
                view.busy(true,false);assertTrue(view.findViewWithTag("account_menu").isEnabled());view.remotePending(true);assertTrue(remote.getContentDescription().toString().contains("Befehl läuft"));
                assertNotNull(((android.view.ViewGroup)remote).getChildAt(0).getAnimation());
                assertNull(((android.view.ViewGroup)connection).getChildAt(0).getAnimation());
                view.remotePending(false);assertNull(((android.view.ViewGroup)remote).getChildAt(0).getAnimation());assertTrue(remote.isSelected());
                view.busy(false);view.connection(false);view.remote(false,"—");view.busy(true,true);
                assertFalse(connection.isSelected());assertTrue(remote.isSelected());assertTrue(remote.getContentDescription().toString().contains("Fahrzeugdaten werden abgerufen"));
                assertNull(((android.view.ViewGroup)connection).getChildAt(0).getAnimation());assertNotNull(((android.view.ViewGroup)remote).getChildAt(0).getAnimation());
                view.busy(false);assertFalse(remote.isSelected());assertNull(((android.view.ViewGroup)remote).getChildAt(0).getAnimation());view.connection(true);view.remote(true,"—");
                view.busy(true,false);assertNull(((android.view.ViewGroup)connection).getChildAt(0).getAnimation());assertNull(((android.view.ViewGroup)remote).getChildAt(0).getAnimation());view.busy(false);
            });instrumentation.waitForIdleSync();
            instrumentation.runOnMainSync(()->{
                DashboardView view=dashboard[0];View left=view.findViewWithTag("connection_status_led"),right=view.findViewWithTag("remote_status_led"),title=view.findViewWithTag("vehicle_header_title");
                int[] a=new int[2],b=new int[2],c=new int[2];left.getLocationOnScreen(a);right.getLocationOnScreen(b);title.getLocationOnScreen(c);
                assertEquals(a[1]+left.getHeight()/2,b[1]+right.getHeight()/2);assertTrue(a[0]+left.getWidth()<=b[0]);
                assertTrue(b[0]+right.getWidth()<=c[0]+title.getPaddingLeft());assertEquals(view.getWidth()/2,title.getLeft()+title.getWidth()/2);
                android.widget.TextView count=view.findViewWithTag("daily_command_count");assertNotNull(count);assertEquals(Integer.toString(new CommandJournal(context).today()),count.getText().toString());
                View warning=view.findViewWithTag("daily_command_warning");assertNotNull(warning);assertEquals(new CommandJournal(context).today()>=15?View.VISIBLE:View.GONE,warning.getVisibility());
                View firstDot=((android.view.ViewGroup)left).getChildAt(0),secondDot=((android.view.ViewGroup)right).getChildAt(0);
                int[] x=new int[2],y=new int[2],z=new int[2];firstDot.getLocationOnScreen(x);secondDot.getLocationOnScreen(y);count.getLocationOnScreen(z);
                int firstCenter=x[0]+firstDot.getWidth()/2,secondCenter=y[0]+secondDot.getWidth()/2,countCenter=z[0]+count.getWidth()/2;
                assertEquals(secondCenter-firstCenter,countCenter-secondCenter,2);assertEquals(y[1]+secondDot.getHeight()/2,z[1]+count.getHeight()/2,2);
                assertTrue(z[0]+count.getWidth()<=c[0]+title.getPaddingLeft());
                View help=view.findViewWithTag("header_status_help");assertNotNull(help);assertTrue(help.hasOnClickListeners());assertSame(help,left.getParent());assertSame(help,right.getParent());assertSame(help,count.getParent());
                assertFalse(left.hasOnClickListeners());assertFalse(right.hasOnClickListeners());assertFalse(count.hasOnClickListeners());
                View header=(View)title.getParent();Bitmap image=Bitmap.createBitmap(header.getWidth(),header.getHeight(),Bitmap.Config.ARGB_8888);
                try(FileOutputStream output=new FileOutputStream(new File(context.getExternalFilesDir(null),"header-leds.png"))){Canvas canvas=new Canvas(image);canvas.drawColor(DashboardView.BG);header.draw(canvas);assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,output));}catch(Exception error){throw new AssertionError(error);}finally{image.recycle();}
            });
            for(float fraction:new float[]{0.02f,0.35f,0.60f,0.88f}){
                instrumentation.runOnMainSync(()->{
                    DashboardView view=dashboard[0];View help=view.findViewWithTag("header_status_help");int[] target=new int[2],origin=new int[2];help.getLocationOnScreen(target);view.getLocationOnScreen(origin);long now=android.os.SystemClock.uptimeMillis();
                    float tapX=target[0]-origin[0]+help.getWidth()*fraction,tapY=target[1]-origin[1]+help.getHeight()/2f;
                    MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,tapX,tapY,0),up=MotionEvent.obtain(now,now+50,MotionEvent.ACTION_UP,tapX,tapY,0);
                    try{assertTrue(view.dispatchTouchEvent(down));assertTrue(view.dispatchTouchEvent(up));}finally{down.recycle();up.recycle();}
                });
                instrumentation.waitForIdleSync();
                instrumentation.runOnMainSync(()->{
                    try{java.lang.reflect.Field field=DashboardView.class.getDeclaredField("headerHelpDialog");field.setAccessible(true);AlertDialog dialog=(AlertDialog)field.get(dashboard[0]);assertNotNull(dialog);assertTrue(dialog.isShowing());android.widget.TextView message=dialog.findViewById(android.R.id.message);assertNotNull(message);String text=message.getText().toString();assertTrue(text.contains("Linke LED"));assertTrue(text.contains("Rechte LED"));assertTrue(text.contains("Wiederholungen"));dialog.dismiss();}catch(Exception error){throw new AssertionError(error);}
                });
                instrumentation.waitForIdleSync();
            }
        }finally{instrumentation.runOnMainSync(activity::finish);}
    }
}
