package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** PSA/MyOpel read-only API. All calls are serialized by the UI's executor. */
public final class StellantisClient {
    private static final String VEHICLES = "https://api.groupe-psa.com/connectedcar/v4/user/vehicles";
    public interface Transport {
        JSONObject request(String method, String url, Map<String, String> headers) throws Exception;
        default Object value(String method,String url,Map<String,String> headers,JSONObject body) throws Exception {
            if(body!=null)throw new UnsupportedOperationException("JSON transport is not available");
            return request(method,url,headers);
        }
    }
    public interface SessionStore {
        JSONObject read() throws Exception;
        void write(JSONObject session) throws Exception;
        void clear() throws Exception;
    }
    public static final class ApiException extends Exception {
        public final int status;
        public final boolean rejectedGrant;
        public ApiException(int status, boolean rejectedGrant) {
            this(status,rejectedGrant,"");
        }
        public ApiException(int status, boolean rejectedGrant,String serviceCode) {
            super(status == 401 || rejectedGrant
                    ? AppText.text("Anmeldung abgelaufen oder Code ungültig. Bitte neu anmelden.")
                    : status == 403 ? AppText.text("Zugriff vom Fahrzeughersteller abgelehnt (HTTP 403).")
                    : status == 429 ? AppText.text("Zu viele Anfragen. Bitte einige Minuten warten.")
                    : (status>=400&&status<500?AppText.text("Der Fahrzeughersteller hat die Anfrage abgelehnt"):AppText.text("Der Fahrzeughersteller ist momentan nicht erreichbar"))+" (HTTP " + status + ")"+(serviceCode.matches("[0-9]{3,6}")?AppText.text(", Dienstcode ")+serviceCode:"")+".");
            this.status = status;
            this.rejectedGrant = rejectedGrant;
        }
    }
    public static final class Vehicle {
        public final String id, vin, pictureUrl;
        Vehicle(String id, String vin) { this(id, vin, ""); }
        Vehicle(String id, String vin, String pictureUrl) { this.id = id; this.vin = vin; this.pictureUrl = pictureUrl; }
        public String label() { return "Opel · …" + vin.substring(Math.max(0, vin.length() - 6)); }
    }
    public static final class Battery {
        public final Double level, range;
        public final String updatedAt, charging;
        Battery(Double level, Double range, String updatedAt, String charging) {
            this.level = level; this.range = range; this.updatedAt = updatedAt; this.charging = charging;
        }
    }
    private final JSONObject config;
    private final Transport transport;
    private final SessionStore store;

    public StellantisClient(JSONObject config, Transport transport, SessionStore store) {
        this.config = config; this.transport = transport; this.store = store;
    }
    private JSONObject region(String country) throws Exception { return config.getJSONObject("configs").getJSONObject(country); }
    public String redirect(String country) throws Exception {
        region(country);
        return config.getString("scheme") + "://oauth2redirect/" + country.toLowerCase(java.util.Locale.ROOT);
    }
    public String authorizationUrl(String country, String state) throws Exception {
        return config.getString("oauth_url") + "/am/oauth2/authorize?client_id=" + enc(region(country).getString("client_id"))
                + "&response_type=code&redirect_uri=" + enc(redirect(country))
                + "&scope=openid%20profile%20email&locale=" + enc(region(country).getString("locale"))
                + "&state=" + enc(state);
    }
    public boolean hasSession() throws Exception { return store.read() != null; }
    public void logout() throws Exception { store.clear(); }
    String remoteDeviceId() throws Exception {
        String token=store.read().getString("access_token");return token.substring(0,Math.min(16,token.length()));
    }
    Object remoteRequest(String method,String path,JSONObject body) throws Exception {
        if(!path.startsWith("/applications/cvs/")&&!path.startsWith("/connectedcar/"))throw new IllegalArgumentException(AppText.text("Ungültiger Fernsteuerungs-Endpunkt."));
        JSONObject session=store.read();if(session==null)throw new IllegalArgumentException(AppText.text("Bitte zuerst bei Opel anmelden."));
        if(session.getLong("expires_at")<=System.currentTimeMillis()+60000)session=refresh(session);
        try{return remoteCall(method,path,body,session);}catch(ApiException e){if(e.status!=401)throw e;return remoteCall(method,path,body,refresh(session));}
    }
    private Object remoteCall(String method,String path,JSONObject body,JSONObject session) throws Exception {
        JSONObject region=region(session.getString("country"));Map<String,String> headers=new LinkedHashMap<>();
        headers.put("Authorization","Bearer "+session.getString("access_token"));headers.put("x-introspect-realm",config.getString("realm"));headers.put("Accept","application/hal+json");
        if(path.endsWith("/car-associations"))headers.put("x-transaction-id","1234");
        if(body!=null)headers.put("Content-Type","application/json");
        String url="https://api.groupe-psa.com"+path+"?client_id="+enc(region.getString("client_id"))+"&locale="+enc(region.getString("locale"));
        return transport.value(method,url,headers,body);
    }

    public void login(String input, String country) throws Exception {
        String code = OAuthInput.code(input);
        JSONObject tokens = token(country, "grant_type=authorization_code&redirect_uri=" + enc(redirect(country)) + "&code=" + enc(code));
        persist(tokens, country, null);
    }
    private JSONObject token(String country, String params) throws Exception {
        JSONObject r = region(country);
        String basic = Base64.getEncoder().encodeToString((r.getString("client_id") + ":" + r.getString("client_secret")).getBytes(StandardCharsets.UTF_8));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Basic " + basic);
        headers.put("Content-Type", "application/x-www-form-urlencoded");
        // Matches the upstream integration: grant parameters on a POST query.
        return transport.request("POST", config.getString("oauth_url") + "/am/oauth2/access_token?" + params, headers);
    }
    private void persist(JSONObject response, String country, String oldRefresh) throws Exception {
        String access = response.getString("access_token");
        String refresh = response.optString("refresh_token", oldRefresh);
        long seconds = response.getLong("expires_in");
        if (access.isEmpty() || refresh == null || refresh.isEmpty() || seconds <= 0 || seconds > 31536000)
            throw new Exception(AppText.text("Unvollständige Token-Antwort vom Fahrzeughersteller."));
        JSONObject session = new JSONObject();
        session.put("access_token", access);
        session.put("refresh_token", refresh);
        session.put("expires_at", System.currentTimeMillis() + seconds * 1000);
        session.put("country", country);
        store.write(session); // Persist rotated refresh token before any more API calls.
    }
    private JSONObject refresh(JSONObject previous) throws Exception {
        try {
            String oldRefresh = previous.getString("refresh_token");
            persist(token(previous.getString("country"), "grant_type=refresh_token&refresh_token=" + enc(oldRefresh)),
                    previous.getString("country"), oldRefresh);
            return store.read();
        } catch (ApiException e) {
            if (e.rejectedGrant || e.status == 401) store.clear();
            throw e;
        }
    }
    private JSONObject api(String path) throws Exception {
        return api(path,"");
    }
    private JSONObject api(String path,String extra) throws Exception {
        JSONObject session = store.read();
        if (session == null) throw new Exception(AppText.text("Bitte zuerst anmelden."));
        if (session.getLong("expires_at") <= System.currentTimeMillis() + 60000) session = refresh(session);
        try {
            return get(path, session,extra);
        } catch (ApiException e) {
            if (e.status != 401) throw e;
            session = refresh(session);
            try { return get(path, session,extra); }
            catch (ApiException retry) {
                if (retry.status == 401) store.clear();
                throw retry;
            }
        }
    }
    private JSONObject get(String path, JSONObject session,String extra) throws Exception {
        JSONObject r = region(session.getString("country"));
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Authorization", "Bearer " + session.getString("access_token"));
        headers.put("x-introspect-realm", config.getString("realm"));
        headers.put("Accept", "application/hal+json");
        return transport.request("GET", path + "?client_id=" + enc(r.getString("client_id")) + "&locale=" + enc(r.getString("locale"))+extra, headers);
    }
    public List<Vehicle> vehicles() throws Exception {
        JSONObject reply = api(VEHICLES);
        JSONArray entries = reply.getJSONObject("_embedded").getJSONArray("vehicles");
        List<Vehicle> vehicles = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject v = entries.getJSONObject(i);
            String picture = "";
            JSONArray pictures = v.optJSONArray("pictures");
            if (pictures != null && pictures.length() > 0) {
                Object first = pictures.opt(0);
                if (first instanceof String) picture = (String) first;
                else if (first instanceof JSONObject) picture = ((JSONObject) first).optString("url", ((JSONObject) first).optString("href", ""));
            }
            vehicles.add(new Vehicle(v.getString("id"), v.getString("vin"), picture));
        }
        return vehicles;
    }
    public Battery battery(Vehicle vehicle) throws Exception {
        return parseBattery(api(VEHICLES + "/" + enc(vehicle.id) + "/status"));
    }
    public VehicleSnapshot snapshot(Vehicle vehicle) throws Exception {
        return VehicleSnapshot.parse(api(VEHICLES + "/" + enc(vehicle.id) + "/status"), System.currentTimeMillis());
    }
    JSONObject lastTrip(Vehicle vehicle) throws Exception {
        String path=VEHICLES+"/"+enc(vehicle.id)+"/trips";
        String filter="&distance=0.1-";
        java.util.Set<String> visited=new java.util.HashSet<>();String page="";
        for(int count=0;count<4;count++){
            JSONObject reply;
            try{reply=api(path,filter+(page.isEmpty()?"":"&pageToken="+enc(page)));}
            catch(ApiException error){if(error.status==404)return null;throw error;}
            JSONObject links=reply.optJSONObject("_links"),last=links==null?null:links.optJSONObject("last");
            String next=pageToken(last==null?"":last.optString("href",""));
            if(next.isEmpty()||next.equals(page))return parseLastTrip(reply);
            if(!visited.add(next))throw new java.io.IOException(AppText.text("Unvollständige Fahrtliste."));page=next;
        }
        throw new java.io.IOException(AppText.text("Fahrtliste ist zu umfangreich."));
    }
    private static String pageToken(String href) throws Exception {
        if(href.isEmpty())return "";String query=new java.net.URI(href).getRawQuery();if(query==null)return "";
        for(String pair:query.split("&")){String[] parts=pair.split("=",2);if(parts.length==2&&parts[0].equals("pageToken")){String value=java.net.URLDecoder.decode(parts[1],"UTF-8");if(value.length()>4096)throw new java.io.IOException(AppText.text("Ungültige Fahrtseite."));return value;}}return "";
    }
    static JSONObject parseLastTrip(JSONObject reply){
        JSONObject embedded=reply.optJSONObject("_embedded");JSONArray trips=embedded==null?null:embedded.optJSONArray("trips");
        JSONObject trip=trips==null||trips.length()==0?null:trips.optJSONObject(trips.length()-1);
        Double distance=trip==null?null:number(trip,"distance");return distance==null||distance<0?null:trip;
    }
    public static Battery parseBattery(JSONObject reply) throws Exception {
        JSONArray energies = reply.optJSONArray("energies");
        if (energies != null) for (int i = 0; i < energies.length(); i++) {
            JSONObject energy = energies.optJSONObject(i);
            if (energy == null || !"Electric".equalsIgnoreCase(energy.optString("type"))) continue;
            Double level = number(energy, "level");
            if (level != null && (level < 0 || level > 100)) level = null;
            Double range = number(energy, "autonomy");
            if (range != null && range < 0) range = null;
            String updated = energy.optString("updatedAt", "");
            JSONArray metadata = reply.optJSONArray("energy");
            if (updated.isEmpty() && metadata != null) for (int j = 0; j < metadata.length(); j++) {
                JSONObject stamp = metadata.optJSONObject(j);
                if (stamp != null && "Electric".equalsIgnoreCase(stamp.optString("type"))) updated = stamp.optString("updatedAt", "");
            }
            JSONObject extension = energy.optJSONObject("extension");
            JSONObject electric = extension == null ? null : extension.optJSONObject("electric");
            JSONObject charging = electric == null ? null : electric.optJSONObject("charging");
            return new Battery(level, range, updated, charging == null ? "" : charging.optString("status", ""));
        }
        throw new Exception(AppText.text("Der Fahrzeughersteller hat noch keine Daten zur Antriebsbatterie geliefert."));
    }
    private static Double number(JSONObject object, String key) {
        if (object.isNull(key)) return null;
        double value = object.optDouble(key, Double.NaN);
        return Double.isFinite(value) ? value : null;
    }
    static String enc(String value) {
        try { return URLEncoder.encode(value, "UTF-8"); }
        catch (java.io.UnsupportedEncodingException impossible) { throw new AssertionError(impossible); }
    }
}
