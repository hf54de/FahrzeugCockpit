package de.stellantisapp;

import android.content.Context;
import android.os.Process;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Run individual phases via tools/session_lifecycle_tests.py, in separate processes. */
@RunWith(AndroidJUnit4.class)
public class SessionLifecycleTest {
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private SecureSessionStore store() {
        return new SecureSessionStore(context(), "lifecycle_test_session", "stellantis_lifecycle_test_key");
    }
    private android.content.SharedPreferences metadata() { return context().getSharedPreferences("lifecycle_test_metadata", 0); }
    private JSONObject config() throws Exception {
        return new JSONObject("{\"oauth_url\":\"https://example.invalid\",\"scheme\":\"mymopsdk\",\"realm\":\"test-realm\",\"configs\":{\"DE\":{\"client_id\":\"test-client\",\"client_secret\":\"test-secret\",\"locale\":\"de-DE\"}}}");
    }

    @Test public void seedExpiredSession() throws Exception {
        store().write(new JSONObject().put("access_token", "expired-fixture-access")
                .put("refresh_token", "fixture-refresh-before-rotation").put("country", "DE")
                .put("expires_at", System.currentTimeMillis() - 60000));
        assertTrue(metadata().edit().clear().putInt("seed_pid", Process.myPid()).commit());
    }

    @Test public void restoreInNewProcessAndRefresh() throws Exception {
        assertNotEquals("Must run after a real process restart", metadata().getInt("seed_pid", -1), Process.myPid());
        assertTrue(metadata().getInt("seed_pid", -1) > 0);
        assertEquals("fixture-refresh-before-rotation", store().read().getString("refresh_token"));
        AtomicInteger refreshCalls = new AtomicInteger();
        StellantisClient client = new StellantisClient(config(), (method, url, headers) -> {
            if ("POST".equals(method)) {
                assertTrue(url.contains("grant_type=refresh_token"));
                assertFalse("No interactive authentication", url.contains("authorization_code"));
                assertTrue(url.contains("refresh_token=fixture-refresh-before-rotation"));
                refreshCalls.incrementAndGet();
                return new JSONObject().put("access_token", "rotated-fixture-access")
                        .put("refresh_token", "rotated-fixture-refresh").put("expires_in", 3600);
            }
            assertEquals("Bearer rotated-fixture-access", headers.get("Authorization"));
            if (url.contains("/status")) return new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":67,\"autonomy\":280}]}" );
            return new JSONObject("{\"_embedded\":{\"vehicles\":[{\"id\":\"fixture-car\",\"vin\":\"FIXTURE123456\"}]}}" );
        }, store());
        assertTrue(client.hasSession());
        StellantisClient.Vehicle vehicle = client.vehicles().get(0);
        assertEquals(67, client.battery(vehicle).level, 0);
        assertEquals(1, refreshCalls.get());
        assertEquals("rotated-fixture-refresh", store().read().getString("refresh_token"));
        String disk = context().getSharedPreferences("lifecycle_test_session", 0).getAll().toString();
        assertFalse(disk.contains("rotated-fixture-access"));
        assertFalse(disk.contains("rotated-fixture-refresh"));
        assertTrue(metadata().edit().putInt("refresh_pid", Process.myPid()).commit());
    }

    @Test public void reuseRotatedSessionAfterRestartAndUpdate() throws Exception {
        assertNotEquals(metadata().getInt("refresh_pid", -1), Process.myPid());
        assertTrue(metadata().getInt("refresh_pid", -1) > 0);
        assertEquals("rotated-fixture-refresh", store().read().getString("refresh_token"));
        AtomicInteger calls = new AtomicInteger();
        StellantisClient client = new StellantisClient(config(), (method, url, headers) -> {
            assertEquals("A valid restored session must not authenticate again", "GET", method);
            assertEquals("Bearer rotated-fixture-access", headers.get("Authorization"));
            calls.incrementAndGet();
            return new JSONObject("{\"energies\":[{\"type\":\"Electric\",\"level\":67}]}" );
        }, store());
        assertEquals(67, client.battery(new StellantisClient.Vehicle("fixture-car", "FIXTURE123456")).level, 0);
        assertEquals(1, calls.get());
    }

    @Test public void cleanupFixture() throws Exception {
        store().clear();
        assertTrue(metadata().edit().clear().commit());
        assertNull(store().read());
    }
}
