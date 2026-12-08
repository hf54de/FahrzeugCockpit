package de.stellantisapp;

import java.time.LocalDate;
import org.json.JSONObject;

/** Persist the choice, not just resolved dates: rolling presets advance when reopened. */
final class HistorySelection {
    enum Kind { TODAY, WEEK, MONTH, QUARTER, YEAR, FIXED }
    private final Kind kind;
    private final HistoryRange fixed;
    private HistorySelection(Kind kind,HistoryRange fixed){this.kind=kind;this.fixed=fixed;}
    static HistorySelection today(){return preset(Kind.TODAY);}
    static HistorySelection preset(Kind kind){if(kind==null||kind==Kind.FIXED)throw new IllegalArgumentException();return new HistorySelection(kind,null);}
    static HistorySelection fixed(HistoryRange range){if(range==null)throw new IllegalArgumentException();return new HistorySelection(Kind.FIXED,range);}
    HistoryRange resolve(LocalDate today){
        switch(kind){case WEEK:return HistoryRange.week(today);case MONTH:return HistoryRange.months(today,1);case QUARTER:return HistoryRange.months(today,3);case YEAR:return HistoryRange.year(today);case FIXED:return fixed;default:return HistoryRange.day(today);}
    }
    String encode()throws org.json.JSONException{
        JSONObject value=new JSONObject().put("kind",kind.name());
        if(kind==Kind.FIXED)value.put("from",fixed.from.toString()).put("to",fixed.to.toString());
        return value.toString();
    }
    static HistorySelection restore(String encoded){
        try{JSONObject value=new JSONObject(encoded);Kind kind=Kind.valueOf(value.getString("kind"));return kind==Kind.FIXED?fixed(new HistoryRange(LocalDate.parse(value.getString("from")),LocalDate.parse(value.getString("to")))):preset(kind);}
        catch(Exception invalid){return today();}
    }
}
