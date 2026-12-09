package de.stellantisapp;

import org.json.JSONArray;
import org.json.JSONObject;
import java.time.Duration;
import java.util.Arrays;

enum RemoteCommand {
    WAKE("Aufwecken","/VehCharge/state"), CHARGE_START("Laden starten","/VehCharge"), CHARGE_STOP("Laden stoppen","/VehCharge"),
    CLIMATE_START("Klima starten","/ThermalPrecond"), CLIMATE_STOP("Klima stoppen","/ThermalPrecond"),
    UNLOCK("Fahrzeug öffnen","/Doors"), LOCK("Fahrzeug schließen","/Doors"), HORN("Hupe","/Horn"), LIGHTS("Finder-Licht","/Lights"),
    LIMIT80_ON("80-%-Ladegrenze aktivieren","/VehCharge/limit"),LIMIT80_OFF("80-%-Ladegrenze deaktivieren","/VehCharge/limit");
    final String label,service;
    RemoteCommand(String label,String service){this.label=label;this.service=service;}
    String label(){return AppText.text(label);}
    String confirmation(){switch(this){case UNLOCK:return AppText.text("Fahrzeug wirklich entriegeln?");case LOCK:return AppText.text("Fahrzeug wirklich verriegeln?");case CLIMATE_START:return AppText.text("Klima wirklich starten?");case CLIMATE_STOP:return AppText.text("Klima wirklich stoppen?");case CHARGE_START:return AppText.text("Laden wirklich starten?");case CHARGE_STOP:return AppText.text("Laden wirklich stoppen?");case LIMIT80_ON:return AppText.text("80-%-Ladegrenze im Fahrzeug aktivieren?");case LIMIT80_OFF:return AppText.text("80-%-Ladegrenze im Fahrzeug deaktivieren?");default:return label()+"?";}}
    JSONObject parameters(VehicleSnapshot snapshot) throws Exception {
        JSONObject payload=new JSONObject();
        switch(this){
            case LIMIT80_ON:case LIMIT80_OFF:return payload.put("action",this==LIMIT80_ON?"daily":"trip");
            case WAKE:return payload.put("action","state");
            case LOCK:case UNLOCK:return payload.put("action",this==LOCK?"lock":"unlock");
            case HORN:return payload.put("nb_horn","2").put("action","activate");
            case LIGHTS:return payload.put("duration","10").put("action","activate");
            case CHARGE_START:case CHARGE_STOP:
                if(snapshot==null)throw new IllegalArgumentException(AppText.text("Bitte zuerst die Fahrzeugdaten aktualisieren."));
                String time="";JSONArray energies=snapshot.raw.optJSONArray("energies");
                if(energies!=null)for(int i=0;i<energies.length();i++){
                    JSONObject energy=energies.optJSONObject(i);if(energy==null||!"Electric".equalsIgnoreCase(energy.optString("type")))continue;
                    JSONObject ext=energy.optJSONObject("extension"),electric=ext==null?null:ext.optJSONObject("electric"),charging=electric==null?null:electric.optJSONObject("charging");
                    if(charging!=null)time=charging.optString("nextDelayedTime","");
                }
                int hour,minute;
                try {if(time.startsWith("P")){Duration duration=Duration.parse(time);hour=(int)duration.toHours();minute=(int)(duration.toMinutes()%60);}
                    else {String[] parts=time.split(":");hour=Integer.parseInt(parts[0]);minute=Integer.parseInt(parts[1]);}
                    if(hour<0||hour>23||minute<0||minute>59)throw new IllegalArgumentException();
                }catch(Exception error){throw new IllegalArgumentException(AppText.text("Der Fahrzeughersteller liefert keine gültige Lade-Startzeit. Der Ladebefehl kann damit noch nicht gesendet werden."));}
                return payload.put("program",new JSONObject().put("hour",hour).put("minute",minute)).put("type",this==CHARGE_START?"immediate":"delayed");
            case CLIMATE_START:case CLIMATE_STOP:
                JSONObject programs=new JSONObject();
                for(int i=1;i<=4;i++)programs.put("program"+i,new JSONObject().put("day",new JSONArray(Arrays.asList(0,0,0,0,0,0,0))).put("hour",34).put("minute",7).put("on",0));
                if(snapshot!=null){
                    JSONObject pre=snapshot.raw.optJSONObject("preconditioning");if(pre==null)pre=snapshot.raw.optJSONObject("preconditionning");
                    JSONObject air=pre==null?null:pre.optJSONObject("airConditioning");JSONArray slots=air==null?null:air.optJSONArray("programs");
                    if(slots!=null)for(int i=0;i<slots.length();i++){
                        JSONObject slot=slots.optJSONObject(i);if(slot==null)continue;int index=slot.optInt("slot",0);if(index<1||index>4)continue;
                        JSONObject occurrence=slot.optJSONObject("occurence");if(occurrence==null)occurrence=slot.optJSONObject("occurrence");
                        JSONArray days=occurrence==null?null:occurrence.optJSONArray("day");if(days==null)continue;
                        Duration start=Duration.parse(slot.getString("start"));JSONArray mask=new JSONArray();
                        for(String day:new String[]{"Mon","Tue","Wed","Thu","Fri","Sat","Sun"}){boolean enabled=false;for(int d=0;d<days.length();d++)enabled|=day.equals(days.optString(d));mask.put(enabled?1:0);}
                        programs.put("program"+index,new JSONObject().put("day",mask).put("hour",start.toHours()).put("minute",start.toMinutes()%60).put("on",slot.optBoolean("enabled")?1:0));
                    }
                }
                return payload.put("asap",this==CLIMATE_START?"activate":"deactivate").put("programs",programs);
            default:throw new IllegalArgumentException(AppText.text("Unbekannter Fahrzeugbefehl."));
        }
    }
}
