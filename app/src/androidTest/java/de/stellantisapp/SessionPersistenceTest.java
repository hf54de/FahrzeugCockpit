package de.stellantisapp;

import android.content.Context;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Isolated preferences and key: never modifies the real account's session. */
@RunWith(AndroidJUnit4.class)
public class SessionPersistenceTest {
    private Context context() { return InstrumentationRegistry.getInstrumentation().getTargetContext(); }
    private SecureSessionStore store() { return new SecureSessionStore(context(), "test_session", "stellantis_test_key"); }
    @After public void cleanup() throws Exception { store().clear(); }
    @Test public void encryptedSessionSurvivesNewStoreInstance() throws Exception {
        store().write(new JSONObject().put("access_token", "fake-access-token")
                .put("refresh_token", "fake-refresh-token").put("country", "DE").put("expires_at", 12345));
        JSONObject restored = store().read();
        assertEquals("fake-refresh-token", restored.getString("refresh_token"));
        assertEquals("DE", restored.getString("country"));
        String onDisk = context().getSharedPreferences("test_session", 0).getAll().toString();
        assertFalse(onDisk.contains("fake-access-token"));
        assertFalse(onDisk.contains("fake-refresh-token"));
    }
    @Test public void rotatingTokensPersistsLatestAndUsesFreshIv() throws Exception {
        store().write(new JSONObject().put("refresh_token", "old-fake"));
        String iv = context().getSharedPreferences("test_session", 0).getString("iv", "");
        store().write(new JSONObject().put("refresh_token", "rotated-fake"));
        assertEquals("rotated-fake", store().read().getString("refresh_token"));
        assertNotEquals(iv, context().getSharedPreferences("test_session", 0).getString("iv", ""));
    }
    @Test public void explicitLogoutRemovesSavedTokens() throws Exception {
        store().write(new JSONObject().put("refresh_token", "fake"));
        store().clear();
        assertNull(store().read());
    }
}
