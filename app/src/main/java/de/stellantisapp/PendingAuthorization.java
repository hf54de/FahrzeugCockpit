package de.stellantisapp;

import org.json.JSONObject;

/** Preserve a browser login across activity/process recreation, separately from account tokens. */
public final class PendingAuthorization {
    private static final long MAX_AGE_MS = 10 * 60 * 1000;
    private final StellantisClient.SessionStore store;

    public static final class Result {
        public final String code, country;
        Result(String code, String country) { this.code = code; this.country = country; }
    }

    public PendingAuthorization(StellantisClient.SessionStore store) { this.store = store; }

    public void start(String country, String state, long now) throws Exception {
        store.write(new JSONObject().put("country", country).put("state", state).put("created_at", now));
    }

    public Result consume(String url, StellantisClient client, long now) throws Exception {
        JSONObject pending = store.read();
        if (pending == null) throw new IllegalArgumentException(AppText.text("Keine offene Browser-Anmeldung gefunden. Bitte die Anmeldung in FahrzeugCockpit beginnen."));
        long age = now - pending.getLong("created_at");
        if (age < 0 || age > MAX_AGE_MS) {
            store.clear();
            throw new IllegalArgumentException(AppText.text("Die Browser-Anmeldung ist abgelaufen. Bitte erneut beginnen."));
        }
        String country = pending.getString("country");
        String code = OAuthInput.callback(url, client.redirect(country), pending.getString("state"));
        store.clear();
        return new Result(code, country);
    }
}
