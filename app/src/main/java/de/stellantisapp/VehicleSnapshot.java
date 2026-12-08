package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;

/** Optional API fields stay unknown when absent; absence never means locked or zero. */
public final class VehicleSnapshot {
    public final JSONObject raw;
    public final long receivedAt;
    public final long lockStateAt;
    public final Double level, range, temperature, mileage, trip, serviceBattery, soh, chargingRate, latitude, longitude;
    public final Boolean plugged, moving, conditioning,chargeLimit80;
    public final String charging, chargingMode, remainingTime, updatedAt, positionAt, locks, alarm;
    public final String driver, passenger, rearLeft, rearRight, trunk;

    private VehicleSnapshot(JSONObject raw, long receivedAt) {
        this.raw = raw; this.receivedAt = receivedAt;
        JSONObject energy = match(raw.optJSONArray("energies"), "type", "Electric");
        JSONObject electric = object(object(energy, "extension"), "electric");
        JSONObject charge = object(electric, "charging");
        level = percent(number(energy, "level")); range = nonnegative(number(energy, "autonomy"));
        temperature = number(object(object(raw, "environment"), "air"), "temp");
        mileage = nonnegative(number(object(raw, "odometer"), "mileage"));
        trip = nonnegative(number(object(raw, "trip"), "distance"));
        serviceBattery = percent(number(object(raw, "battery"), "voltage"));
        soh = percent(number(object(object(electric, "battery"), "health"), "capacity"));
        chargingRate = nonnegative(number(charge, "chargingRate"));
        plugged = bool(charge, "plugged");
        String chargeType=string(charge,"type");chargeLimit80="Partial".equalsIgnoreCase(chargeType)?Boolean.TRUE:"Full".equalsIgnoreCase(chargeType)?Boolean.FALSE:null;
        charging = string(charge, "status"); chargingMode = string(charge, "chargingMode");
        remainingTime = string(charge, "remainingTime");
        JSONObject metadata = match(raw.optJSONArray("energy"), "type", "Electric");
        updatedAt = string(energy, "updatedAt").isEmpty() ? string(metadata, "updatedAt") : string(energy, "updatedAt");
        JSONObject position = object(raw, "lastPosition");
        JSONArray coordinates = object(position, "geometry").optJSONArray("coordinates");
        Double lon = coordinate(coordinates, 0), lat = coordinate(coordinates, 1);
        boolean valid = lat != null && lon != null && Math.abs(lat) <= 90 && Math.abs(lon) <= 180;
        latitude = valid ? lat : null; longitude = valid ? lon : null;
        positionAt = string(object(position, "properties"), "updatedAt").isEmpty()
                ? string(object(position, "properties"), "createdAt") : string(object(position, "properties"), "updatedAt");
        moving = bool(object(raw, "kinetic"), "moving");
        JSONObject preconditioning=raw.optJSONObject("preconditioning");if(preconditioning==null)preconditioning=object(raw,"preconditionning");
        JSONObject air = object(preconditioning, "airConditioning");
        String climate = string(air, "status");
        conditioning = "Enabled".equals(climate) ? Boolean.TRUE : "Disabled".equals(climate) ? Boolean.FALSE : null;
        JSONObject doors = object(raw, "doorsState");
        Object lockValue = doors.opt("lockedStates");
        locks = normalizeLocks(lockValue);
        lockStateAt=locks.isEmpty()?0:raw.optLong("_appLockAt",0);
        alarm = string(object(object(raw, "alarm"), "status"), "activation");
        JSONArray openings = doors.optJSONArray("opening");
        driver = string(match(openings, "identifier", "Driver"), "state");
        passenger = string(match(openings, "identifier", "Passenger"), "state");
        rearLeft = string(match(openings, "identifier", "RearLeft"), "state");
        rearRight = string(match(openings, "identifier", "RearRight"), "state");
        trunk = string(match(openings, "identifier", "Trunk"), "state");
    }
    public static VehicleSnapshot parse(JSONObject raw, long receivedAt) { return new VehicleSnapshot(raw, receivedAt); }
    VehicleSnapshot withTrip(JSONObject trip) throws Exception {JSONObject copy=new JSONObject(raw.toString());if(trip==null)copy.remove("trip");else copy.put("trip",trip);return parse(copy,receivedAt);}
    static String normalizeLocks(Object value){
        if(value==null||value==JSONObject.NULL)return "";
        if(value instanceof JSONObject){JSONObject item=(JSONObject)value;return normalizeLocks(item.opt("state"));}
        if(value instanceof JSONArray){JSONArray list=(JSONArray)value;if(list.length()==0)return "";boolean locked=false,unknown=false;
            for(int i=0;i<list.length();i++){String state=normalizeLocks(list.opt(i));if("Unlocked".equals(state))return "Unlocked";if("Locked".equals(state))locked=true;else unknown=true;}
            return locked&&!unknown?"Locked":"";
        }
        String text=value.toString().replace("_","").replace(" ","");
        return "Locked".equalsIgnoreCase(text)||"SuperLocked".equalsIgnoreCase(text)?"Locked":"Unlocked".equalsIgnoreCase(text)?"Unlocked":"";
    }
    private static JSONObject object(JSONObject parent, String key) {
        JSONObject value = parent.optJSONObject(key); return value == null ? new JSONObject() : value;
    }
    private static JSONObject match(JSONArray array, String key, String value) {
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null && value.equalsIgnoreCase(item.optString(key))) return item;
        }
        return new JSONObject();
    }
    private static String string(JSONObject object, String key) { return object.isNull(key) ? "" : object.optString(key, ""); }
    private static Double number(JSONObject object, String key) {
        if (object.isNull(key)) return null;
        double value = object.optDouble(key, Double.NaN); return Double.isFinite(value) ? value : null;
    }
    private static Double coordinate(JSONArray array, int index) {
        if (array == null || array.isNull(index)) return null;
        double value = array.optDouble(index, Double.NaN); return Double.isFinite(value) ? value : null;
    }
    private static Boolean bool(JSONObject object, String key) {
        Object value = object.opt(key);
        return value instanceof Boolean ? (Boolean) value : null;
    }
    private static Double percent(Double value) { return value == null || value < 0 || value > 100 ? null : value; }
    private static Double nonnegative(Double value) { return value == null || value < 0 ? null : value; }
}
