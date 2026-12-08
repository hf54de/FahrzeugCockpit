package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class StellantisClientTest {
    static final class Store implements StellantisClient.SessionStore {
        JSONObject session;
        int writes;
        @Override public JSONObject read() { return session; }
        @Override public void write(JSONObject value) { session = value; writes++; }
        @Override public void clear() { session = null; }
    }
    static final class Http implements StellantisClient.Transport {
        final ArrayDeque<Object> replies = new ArrayDeque<>();
        final List<String> urls = new ArrayList<>();
        final List<String> methods = new ArrayList<>();
        final List<Map<String, String>> headers = new ArrayList<>();
        @Override public JSONObject request(String method, String url, Map<String, String> header) throws Exception {
            urls.add(url); methods.add(method); headers.add(header);
            Object reply = replies.remove();
            if (reply instanceof Exception) throw (Exception) reply;
            return (JSONObject) reply;
        }
    }
    private static JSONObject json(String value) throws Exception { return new JSONObject(value); }
    private static JSONObject config() throws Exception {
        return json("{\"oauth_url\":\"https://idpcvs.opel.com\",\"scheme\":\"mymopsdk\",\"realm\":\"clientsB2COpel\",\"configs\":{\"DE\":{\"client_id\":\"test-client\",\"client_secret\":\"test-secret\",\"locale\":\"de-DE\"}}}");
    }
    private static JSONObject tokens(String access, String refresh) throws Exception {
        return new JSONObject().put("access_token", access).put("refresh_token", refresh).put("expires_in", 3600);
    }
    private static Store session(boolean expired) throws Exception {
        Store store = new Store();
        store.session = tokens("old-access", "old-refresh").put("country", "DE")
                .put("expires_at", System.currentTimeMillis() + (expired ? -1000 : 3600000));
        return store;
    }
    @Test public void acceptsRawCodeWithoutDecodingPlus() {
        assertEquals("abc+123%3D", OAuthInput.code(" abc+123%3D "));
    }
    @Test public void extractsAndDecodesFullRedirect() {
        assertEquals("abc+123=", OAuthInput.code("mymopsdk://oauth2redirect/de?state=x&code=abc%2B123%3D"));
    }
    @Test public void rejectsMissingCodeAndOAuthError() {
        for (String invalid : new String[]{"", "two words", "https://example.org/?state=x", "mymopsdk://oauth2redirect/de?error=denied&code=abc"}) {
            try { OAuthInput.code(invalid); fail(invalid); } catch (IllegalArgumentException expected) {}
        }
    }
    @Test public void exchangesCodeWithMatchingRegionAndPersistsTokens() throws Exception {
        Store store = new Store(); Http http = new Http(); http.replies.add(tokens("access", "refresh"));
        StellantisClient client = new StellantisClient(config(), http, store);
        client.login("a+b", "DE");
        assertEquals("POST", http.methods.get(0));
        assertTrue(http.urls.get(0).contains("redirect_uri=mymopsdk%3A%2F%2Foauth2redirect%2Fde"));
        assertTrue(http.urls.get(0).contains("code=a%2Bb"));
        assertEquals("access", store.session.getString("access_token"));
        assertEquals("DE", store.session.getString("country"));
        assertTrue(store.session.getLong("expires_at") > System.currentTimeMillis());
    }
    @Test public void reopeningWithSavedSessionDoesNotAuthenticateAgain() throws Exception {
        Store store = session(false); Http http = new Http();
        http.replies.add(json("{\"_embedded\":{\"vehicles\":[{\"id\":\"one\",\"vin\":\"TEST123456\"}]}}"));
        StellantisClient client = new StellantisClient(config(), http, store);
        assertTrue(client.hasSession()); assertEquals(1, client.vehicles().size());
        assertEquals(1, http.urls.size()); assertEquals("GET", http.methods.get(0));
        assertEquals("Bearer old-access", http.headers.get(0).get("Authorization")); assertEquals(0, store.writes);
    }
    @Test public void expiredSessionRefreshesAndPersistsRotatedTokenBeforeReadingVehicles() throws Exception {
        Store store = session(true); Http http = new Http();
        http.replies.add(tokens("new-access", "new-refresh"));
        http.replies.add(json("{\"_embedded\":{\"vehicles\":[]}}"));
        new StellantisClient(config(), http, store).vehicles();
        assertTrue(http.urls.get(0).contains("grant_type=refresh_token"));
        assertEquals("new-refresh", store.session.getString("refresh_token"));
        assertEquals("Bearer new-access", http.headers.get(1).get("Authorization"));
    }
    @Test public void unauthorizedApiRefreshesAndRetriesOnlyOnce() throws Exception {
        Store store = session(false); Http http = new Http();
        http.replies.add(new StellantisClient.ApiException(401, false));
        http.replies.add(tokens("new", "rotated"));
        http.replies.add(new StellantisClient.ApiException(401, false));
        try { new StellantisClient(config(), http, store).vehicles(); fail(); }
        catch (StellantisClient.ApiException expected) { assertEquals(401, expected.status); }
        assertEquals(3, http.urls.size()); assertNull(store.read());
    }
    @Test public void transientRefreshFailureKeepsSavedSession() throws Exception {
        Store store = session(true); Http http = new Http(); http.replies.add(new IOException("offline"));
        try { new StellantisClient(config(), http, store).vehicles(); fail(); } catch (IOException expected) {}
        assertEquals("old-refresh", store.session.getString("refresh_token"));
    }
    @Test public void rateLimitKeepsSavedSessionWithoutRefreshLoop() throws Exception {
        Store store = session(false); Http http = new Http(); http.replies.add(new StellantisClient.ApiException(429, false));
        try { new StellantisClient(config(), http, store).vehicles(); fail(); } catch (StellantisClient.ApiException expected) {}
        assertNotNull(store.session); assertEquals(1, http.urls.size());
    }
    @Test public void invalidRefreshGrantRequiresNewLogin() throws Exception {
        Store store = session(true); Http http = new Http(); http.replies.add(new StellantisClient.ApiException(400, true));
        try { new StellantisClient(config(), http, store).vehicles(); fail(); } catch (StellantisClient.ApiException expected) {}
        assertNull(store.session);
    }
    @Test public void missingRotatedRefreshTokenPreservesPreviousOne() throws Exception {
        Store store = session(true); Http http = new Http();
        http.replies.add(new JSONObject().put("access_token", "new").put("expires_in", 3600));
        http.replies.add(json("{\"_embedded\":{\"vehicles\":[]}}"));
        new StellantisClient(config(), http, store).vehicles();
        assertEquals("old-refresh", store.session.getString("refresh_token"));
    }
    @Test public void readsElectricBatteryRatherThanFuelOnHybrid() throws Exception {
        StellantisClient.Battery battery = StellantisClient.parseBattery(json("{\"energies\":[{\"type\":\"Fuel\",\"level\":10},{\"type\":\"Electric\",\"level\":72,\"autonomy\":302,\"extension\":{\"electric\":{\"charging\":{\"status\":\"InProgress\"}}}}],\"energy\":[{\"type\":\"Electric\",\"updatedAt\":\"2026-11-29T08:00:00Z\"}]}"));
        assertEquals(72, battery.level, 0); assertEquals(302, battery.range, 0);
        assertEquals("InProgress", battery.charging); assertEquals("2026-11-29T08:00:00Z", battery.updatedAt);
    }
    @Test public void zeroPercentIsValidButMissingAndOutOfRangeAreUnknown() throws Exception {
        assertEquals(0, StellantisClient.parseBattery(json("{\"energies\":[{\"type\":\"Electric\",\"level\":0}]}" )).level, 0);
        assertNull(StellantisClient.parseBattery(json("{\"energies\":[{\"type\":\"Electric\"}]}" )).level);
        assertNull(StellantisClient.parseBattery(json("{\"energies\":[{\"type\":\"Electric\",\"level\":120}]}" )).level);
    }
    @Test public void authorizationUrlIncludesStateAndGermanRedirect() throws Exception {
        StellantisClient client = new StellantisClient(config(), new Http(), new Store());
        String url = client.authorizationUrl("DE", "random-state");
        assertTrue(url.contains("state=random-state")); assertTrue(url.contains("locale=de-DE"));
        assertTrue(url.contains("mymopsdk%3A%2F%2Foauth2redirect%2Fde"));
    }
    @Test public void officialCallbackRejectsWrongCountryStateAndHost() {
        String redirect = "mymopsdk://oauth2redirect/de";
        assertEquals("abc", OAuthInput.callback(redirect + "?code=abc&state=ours", redirect, "ours"));
        for (String url : new String[]{redirect + "?code=abc&state=foreign", redirect + "?code=abc",
                "mymopsdk://oauth2redirect/fr?code=abc&state=ours",
                "mymopsdk://foreign/de?code=abc&state=ours"}) {
            try { OAuthInput.callback(url, redirect, "ours"); fail(); } catch (IllegalArgumentException expected) {}
        }
    }
}
