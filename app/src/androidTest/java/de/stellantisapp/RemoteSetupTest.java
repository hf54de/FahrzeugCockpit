package de.stellantisapp;

import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

/** UI regressions with an isolated fake transport: no SMS, account or vehicle calls. */
@RunWith(AndroidJUnit4.class)
public class RemoteSetupTest {
    private final Instrumentation ui=InstrumentationRegistry.getInstrumentation();
    private static class Store implements StellantisClient.SessionStore {
        JSONObject data;
        public JSONObject read(){return data;}
        public void write(JSONObject value){data=value;}
        public void clear(){data=null;}
    }
    private static void field(Object target,String name,Object value) throws Exception {Field field=MainActivity.class.getDeclaredField(name);field.setAccessible(true);field.set(target,value);}
    private static Object field(Object target,String name) throws Exception {Field field=MainActivity.class.getDeclaredField(name);field.setAccessible(true);return field.get(target);}
    private static void call(Object target,String name) throws Exception {Method method=MainActivity.class.getDeclaredMethod(name);method.setAccessible(true);method.invoke(target);}
    private void onUi(Runnable action){ui.runOnMainSync(action);}
    private void waitFor(BooleanSupplier condition) throws Exception {long end=System.currentTimeMillis()+6000;while(System.currentTimeMillis()<end){ui.waitForIdleSync();if(condition.getAsBoolean())return;Thread.sleep(20);}fail("UI did not complete the expected transition");}
    private boolean text(MainActivity activity,String value){boolean[] found={false};onUi(()->{ArrayList<View> views=new ArrayList<>();activity.getWindow().getDecorView().findViewsWithText(views,value,View.FIND_VIEWS_WITH_TEXT);found[0]=!views.isEmpty();});return found[0];}
    interface Check {void run(MainActivity activity,AtomicInteger sms,Store reader) throws Exception;}
    private void withFake(boolean denied,Check check) throws Exception {
        Context context=ui.getTargetContext();assumeFalse(new SecureSessionStore(context).read()!=null);
        SharedPreferences prefs=context.getSharedPreferences("dashboard",0);Map<String,?> previous=prefs.getAll();
        MainActivity activity=(MainActivity)ui.startActivitySync(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        AtomicInteger sms=new AtomicInteger();Store reader=new Store(),remote=new Store();
        try {
            waitFor(()->{try{return !(Boolean)field(activity,"busy");}catch(Exception e){throw new AssertionError(e);}});
            reader.write(new JSONObject().put("country","DE").put("access_token","fake-access").put("refresh_token","fake-refresh").put("expires_at",System.currentTimeMillis()+3600000));
            StellantisClient.Transport server=new StellantisClient.Transport(){
                public JSONObject request(String method,String url,Map<String,String> headers){throw new AssertionError("Unexpected network request");}
                public Object value(String method,String url,Map<String,String> headers,JSONObject body) throws Exception {
                    if(url.contains("car-associations"))return new JSONArray().put(new JSONObject().put("customer","fixture"));
                    if(url.contains("smsCode")){sms.incrementAndGet();if(denied)throw new StellantisClient.ApiException(403,false);return new JSONObject();}
                    throw new AssertionError("Unexpected network request");
                }
            };
            StellantisClient client=new StellantisClient(new JSONObject("{\"realm\":\"fixture\",\"configs\":{\"DE\":{\"client_id\":\"fixture\",\"locale\":\"de-DE\"}}}"),server,reader);
            onUi(()->{try{field(activity,"client",client);field(activity,"remoteAuthorization",new RemoteAuthorization(client,remote,(params,setup)->{throw new AssertionError("Unexpected OTP call");}));call(activity,"showDashboard");}catch(Exception e){throw new AssertionError(e);}});
            check.run(activity,sms,reader);
        } finally {
            onUi(activity::finish);SharedPreferences.Editor edit=prefs.edit();for(String key:new String[]{"remote_setup_deferred","remote_setup_attempted"}){if(previous.containsKey(key))edit.putBoolean(key,(Boolean)previous.get(key));else edit.remove(key);}edit.commit();
        }
    }
    @Test public void setupOpensTheSmsPinFormAndKeepsTheOpelSession() throws Exception {
        withFake(false,(activity,sms,reader)->{
            onUi(()->{try{call(activity,"startRemoteSetup");}catch(Exception e){throw new AssertionError(e);}});
            assertTrue(text(activity,"Fernsteuerung aktivieren"));
            waitFor(()->text(activity,"Der SMS-Code wurde angefordert"));assertEquals(1,sms.get());assertEquals("fake-refresh",reader.read().getString("refresh_token"));
        });
    }
    @Test public void aClickDuringRefreshRunsAfterTheRefreshInsteadOfDisappearing() throws Exception {
        withFake(false,(activity,sms,reader)->{
            CountDownLatch release=new CountDownLatch(1);
            try {
                Class<?> task=Class.forName("de.stellantisapp.MainActivity$Task");
                Object blocked=Proxy.newProxyInstance(task.getClassLoader(),new Class<?>[]{task},(proxy,method,args)->{if(!release.await(5,TimeUnit.SECONDS))throw new AssertionError("Fixture timeout");return (Runnable)()->{};});
                Method job=MainActivity.class.getDeclaredMethod("job",String.class,task);job.setAccessible(true);
                onUi(()->{try{job.invoke(activity,"Test-Abruf",blocked);call(activity,"startRemoteSetup");assertEquals(true,field(activity,"remoteSetupQueued"));}catch(Exception e){throw new AssertionError(e);}});
            } finally {release.countDown();}
            waitFor(()->text(activity,"Der SMS-Code wurde angefordert"));assertEquals(1,sms.get());
        });
    }
    @Test public void rejectedSmsProducesAVisibleDialogAndRetainsTheSession() throws Exception {
        withFake(true,(activity,sms,reader)->{
            onUi(()->{try{call(activity,"startRemoteSetup");}catch(Exception e){throw new AssertionError(e);}});
            waitFor(()->{AccessibilityNodeInfo root=ui.getUiAutomation().getRootInActiveWindow();return root!=null&&!root.findAccessibilityNodeInfosByText("HTTP 403").isEmpty();});
            assertEquals(1,sms.get());assertEquals("fake-refresh",reader.read().getString("refresh_token"));
        });
    }
    private boolean dialogText(String text){AccessibilityNodeInfo root=ui.getUiAutomation().getRootInActiveWindow();return root!=null&&!root.findAccessibilityNodeInfosByText(text).isEmpty();}
    private void cancelDialog(){AccessibilityNodeInfo root=ui.getUiAutomation().getRootInActiveWindow();assertNotNull(root);List<AccessibilityNodeInfo> buttons=root.findAccessibilityNodeInfosByText("Abbrechen");assertFalse(buttons.isEmpty());assertTrue(buttons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK));}
    private void press(MainActivity activity,String caption){onUi(()->{ArrayList<View> views=new ArrayList<>();activity.getWindow().getDecorView().findViewsWithText(views,caption,View.FIND_VIEWS_WITH_TEXT);assertFalse(views.isEmpty());assertTrue(((View)views.get(0).getParent()).performClick());});}
    @Test public void climateDoorsAndChargingAlwaysAskBeforeSending() throws Exception {
        withFake(false,(activity,sms,reader)->{
            onUi(()->{try{field(activity,"current",new StellantisClient.Vehicle("fixture","fixture-vin"));field(activity,"remoteReady",true);call(activity,"showDashboard");}catch(Exception e){throw new AssertionError(e);}});
            String[][] commands={{"Klima Start","Klima wirklich starten?"},{"Klima Stopp","Klima wirklich stoppen?"},{"Öffnen","Fahrzeug wirklich entriegeln?"},{"Schließen","Fahrzeug wirklich verriegeln?"},{"Laden Start","Laden wirklich starten?"},{"Laden Stopp","Laden wirklich stoppen?"}};
            for(String[] command:commands){press(activity,command[0]);waitFor(()->dialogText(command[1]));assertTrue(dialogText("Senden"));cancelDialog();waitFor(()->!dialogText(command[1]));}
            assertEquals(0,sms.get());
        });
    }
    @Test public void unconfiguredCommandsExplainSetupInsteadOfIgnoringTheTap() throws Exception {
        withFake(false,(activity,sms,reader)->{
            onUi(()->{try{field(activity,"current",new StellantisClient.Vehicle("fixture","fixture-vin"));call(activity,"showDashboard");}catch(Exception e){throw new AssertionError(e);}});
            press(activity,"Öffnen");waitFor(()->dialogText("Fahrzeug wirklich entriegeln?"));assertTrue(dialogText("Einrichten"));cancelDialog();assertEquals(0,sms.get());
        });
    }
}
