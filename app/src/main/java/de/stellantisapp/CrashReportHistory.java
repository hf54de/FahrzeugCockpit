package de.stellantisapp;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;

/** Bounded, newest-first report history; compatible with the original single-report key. */
final class CrashReportHistory {
    static final int LIMIT=10;
    static List<String> read(String encoded,String legacy){
        List<String> reports=new ArrayList<>();
        try{JSONArray array=new JSONArray(encoded);for(int i=0;i<array.length()&&reports.size()<LIMIT;i++){Object value=array.opt(i);if(value instanceof String&&!((String)value).trim().isEmpty())reports.add((String)value);}}catch(Exception ignored){}
        if(legacy!=null&&!legacy.trim().isEmpty()&&!reports.contains(legacy))reports.add(0,legacy);
        while(reports.size()>LIMIT)reports.remove(reports.size()-1);
        return reports;
    }
    static String append(String encoded,String legacy,String report){
        List<String> reports=read(encoded,legacy);if(report!=null&&!report.trim().isEmpty())reports.add(0,report);
        while(reports.size()>LIMIT)reports.remove(reports.size()-1);
        return new JSONArray(reports).toString();
    }
    static String line(String report,String prefix){
        for(String line:report.split("\\r?\\n"))if(line.startsWith(prefix))return line.substring(prefix.length()).trim();
        return "";
    }
}
