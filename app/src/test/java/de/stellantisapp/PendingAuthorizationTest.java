package de.stellantisapp;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class PendingAuthorizationTest {
    static final class MemoryStore implements StellantisClient.SessionStore {
        private String serialized;
        public JSONObject read() throws Exception { return serialized == null ? null : new JSONObject(serialized); }
        public void write(JSONObject value) { serialized = value.toString(); }
        public void clear() { serialized = null; }
    }
    private StellantisClient client(MemoryStore account) throws Exception {
        JSONObject config = new JSONObject("{\"scheme\":\"mymopsdk\",\"configs\":{\"DE\":{},\"AT\":{}}}");
        return new StellantisClient(config, (method, url, headers) -> { throw new AssertionError("No network in callback tests"); }, account);
    }
    @Test public void restoresPendingLoginAndAcceptsMatchingCallback() throws Exception {
        MemoryStore pending = new MemoryStore();
        new PendingAuthorization(pending).start("DE", "ours", 1000);
        PendingAuthorization.Result result = new PendingAuthorization(pending).consume(
                "mymopsdk://oauth2redirect/de?code=fake%2Bcode&state=ours", client(new MemoryStore()), 2000);
        assertEquals("fake+code", result.code); assertEquals("DE", result.country); assertNull(pending.read());
    }
    @Test public void foreignStateDoesNotConsumePendingLogin() throws Exception {
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("DE", "ours", 1000);
        try { flow.consume("mymopsdk://oauth2redirect/de?code=fake&state=foreign", client(new MemoryStore()), 2000); fail(); }
        catch (IllegalArgumentException expected) { assertNotNull(pending.read()); }
    }
    @Test public void wrongCountryDoesNotConsumePendingLogin() throws Exception {
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("AT", "ours", 1000);
        try { flow.consume("mymopsdk://oauth2redirect/de?code=fake&state=ours", client(new MemoryStore()), 2000); fail(); }
        catch (IllegalArgumentException expected) { assertNotNull(pending.read()); }
    }
    @Test public void expiredLoginIsRejected() throws Exception {
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("DE", "ours", 1000);
        try { flow.consume("mymopsdk://oauth2redirect/de?code=fake&state=ours", client(new MemoryStore()), 602000); fail(); }
        catch (IllegalArgumentException expected) { assertNull(pending.read()); }
    }
    @Test public void futureTimestampIsRejected() throws Exception {
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("DE", "ours", 2000);
        try { flow.consume("mymopsdk://oauth2redirect/de?code=fake&state=ours", client(new MemoryStore()), 1000); fail(); }
        catch (IllegalArgumentException expected) { assertNull(pending.read()); }
    }
    @Test public void callbackCanOnlyBeConsumedOnce() throws Exception {
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("DE", "ours", 1000);
        String callback = "mymopsdk://oauth2redirect/de?code=fake&state=ours";
        flow.consume(callback, client(new MemoryStore()), 2000);
        try { flow.consume(callback, client(new MemoryStore()), 2000); fail(); } catch (IllegalArgumentException expected) {}
    }
    @Test public void startingAndConsumingLoginNeverRemovesSavedAccountTokens() throws Exception {
        MemoryStore account = new MemoryStore(); account.write(new JSONObject().put("refresh_token", "saved-fake-token"));
        MemoryStore pending = new MemoryStore();
        PendingAuthorization flow = new PendingAuthorization(pending); flow.start("DE", "ours", 1000);
        flow.consume("mymopsdk://oauth2redirect/de?code=fake&state=ours", client(account), 2000);
        assertEquals("saved-fake-token", account.read().getString("refresh_token"));
    }
}
