package de.stellantisapp;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeFalse;

@RunWith(AndroidJUnit4.class)
public class BrowserLoginTest {
    @Test public void officialLoginOpensBrowserWithPersistedStateWithoutNetwork() throws Exception {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Context context = instrumentation.getTargetContext();
        assumeFalse(new SecureSessionStore(context).read() != null);
        CountDownLatch browserRequested = new CountDownLatch(1);
        AtomicReference<Intent> browserIntent = new AtomicReference<>();
        Instrumentation.ActivityMonitor monitor = new Instrumentation.ActivityMonitor() {
            @Override public Instrumentation.ActivityResult onStartActivity(Intent intent) {
                if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null
                        && "idpcvs.opel.com".equals(intent.getData().getHost())) {
                    browserIntent.set(intent); browserRequested.countDown();
                    // Intercept the browser launch: tests do not visit the site or trigger authentication.
                    return new Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null);
                }
                return null;
            }
        };
        instrumentation.addMonitor(monitor);
        Activity activity = instrumentation.startActivitySync(new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            instrumentation.waitForIdleSync();
            AtomicReference<View> button = new AtomicReference<>();
            for (int i = 0; i < 50 && button.get() == null; i++) {
                instrumentation.runOnMainSync(() -> {
                    ArrayList<View> views = new ArrayList<>();
                    activity.getWindow().getDecorView().findViewsWithText(views, "Bei MyOpel anmelden", View.FIND_VIEWS_WITH_TEXT);
                    if (!views.isEmpty() && views.get(0).isEnabled()) button.set(views.get(0));
                });
                if (button.get() == null) Thread.sleep(40);
            }
            assertNotNull(button.get());
            instrumentation.runOnMainSync(() -> button.get().performClick());
            assertTrue("External browser was not requested", browserRequested.await(5, TimeUnit.SECONDS));
            Uri target = browserIntent.get().getData();
            assertEquals("https", target.getScheme());
            assertEquals("mymopsdk://oauth2redirect/de", target.getQueryParameter("redirect_uri"));
            JSONObject pending = new SecureSessionStore(context, "pending_login", "stellantis_pending_v1").read();
            assertEquals(target.getQueryParameter("state"), pending.getString("state"));
            assertEquals("DE", pending.getString("country"));
            assertNull(new SecureSessionStore(context).read());
        } finally {
            instrumentation.removeMonitor(monitor);
            instrumentation.runOnMainSync(activity::finish);
            new SecureSessionStore(context, "pending_login", "stellantis_pending_v1").clear();
        }
    }

    @Test public void manufacturerCallbackResolvesToSameActivity() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Intent callback = new Intent(Intent.ACTION_VIEW, Uri.parse("mymopsdk://oauth2redirect/de?code=fake&state=fake"))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.getPackageName());
        ResolveInfo resolved = context.getPackageManager().resolveActivity(callback, PackageManager.MATCH_DEFAULT_ONLY);
        assertNotNull(resolved);
        assertEquals(MainActivity.class.getName(), resolved.activityInfo.name);
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, resolved.activityInfo.launchMode);
    }
}
