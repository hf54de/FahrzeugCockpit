package de.stellantisapp;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class CrashReportHistoryTest {
    @Test public void originalSingleReportIsKeptDuringFirstAppend(){
        List<String> reports=CrashReportHistory.read(CrashReportHistory.append("","old report","new report"),"new report");
        assertEquals(2,reports.size());assertEquals("new report",reports.get(0));assertEquals("old report",reports.get(1));
    }
    @Test public void onlyTenNewestReportsRemain(){
        String encoded="",last="";for(int i=0;i<15;i++){String next="report "+i;encoded=CrashReportHistory.append(encoded,last,next);last=next;}
        List<String> reports=CrashReportHistory.read(encoded,last);assertEquals(10,reports.size());assertEquals("report 14",reports.get(0));assertEquals("report 5",reports.get(9));
    }
    @Test public void reloadingDoesNotDuplicateTheLegacyLastKey(){
        String encoded=CrashReportHistory.append("","old","new");assertEquals(2,CrashReportHistory.read(encoded,"new").size());
    }
    @Test public void brokenHistoryFallsBackToTheExistingReport(){
        assertEquals("preserved",CrashReportHistory.read("broken JSON","preserved").get(0));assertTrue(CrashReportHistory.read("","").isEmpty());
    }
    @Test public void reportMetadataRemainsBoundToItsOriginalReport(){
        String report="FahrzeugCockpit\r\nApp-Version: 0.4.1\r\nZeit: 02.12.2026 14:17:14\r\nThread: Oberfläche";
        assertEquals("0.4.1",CrashReportHistory.line(report,"App-Version:"));assertEquals("02.12.2026 14:17:14",CrashReportHistory.line(report,"Zeit:"));assertEquals("",CrashReportHistory.line("older report","App-Version:"));
    }
}
