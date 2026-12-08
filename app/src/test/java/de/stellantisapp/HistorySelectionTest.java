package de.stellantisapp;

import java.time.LocalDate;
import org.junit.Test;
import static org.junit.Assert.*;

public class HistorySelectionTest {
    private static final LocalDate ORIGINAL=LocalDate.of(2026,12,8),REOPENED=LocalDate.of(2026,12,10);
    @Test public void customRangeSurvivesReopeningOnAnotherDay()throws Exception{
        HistoryRange expected=new HistoryRange(LocalDate.of(2026,10,1),LocalDate.of(2026,11,30));
        HistorySelection restored=HistorySelection.restore(HistorySelection.fixed(expected).encode());assertEquals(expected,restored.resolve(REOPENED));
    }
    @Test public void chosenSingleDayRemainsFixed()throws Exception{
        HistorySelection restored=HistorySelection.restore(HistorySelection.fixed(HistoryRange.day(ORIGINAL)).encode());assertEquals(HistoryRange.day(ORIGINAL),restored.resolve(REOPENED));
    }
    @Test public void weekStillMeansSevenDaysEndingAtTheNewToday()throws Exception{
        HistorySelection restored=HistorySelection.restore(HistorySelection.preset(HistorySelection.Kind.WEEK).encode());assertEquals(HistoryRange.week(REOPENED),restored.resolve(REOPENED));assertFalse(restored.resolve(ORIGINAL).equals(restored.resolve(REOPENED)));
    }
    @Test public void monthQuarterAndYearRetainTheirRollingMeaningAcrossYearBoundary()throws Exception{
        LocalDate next=LocalDate.of(2027,1,2);
        assertEquals(HistoryRange.months(next,1),HistorySelection.restore(HistorySelection.preset(HistorySelection.Kind.MONTH).encode()).resolve(next));
        assertEquals(HistoryRange.months(next,3),HistorySelection.restore(HistorySelection.preset(HistorySelection.Kind.QUARTER).encode()).resolve(next));
        assertEquals(HistoryRange.year(next),HistorySelection.restore(HistorySelection.preset(HistorySelection.Kind.YEAR).encode()).resolve(next));
    }
    @Test public void todayMovesForwardAfterRestart()throws Exception{assertEquals(HistoryRange.day(REOPENED),HistorySelection.restore(HistorySelection.today().encode()).resolve(REOPENED));}
    @Test public void missingUnknownAndInvalidStoredChoicesFallBackToToday(){
        for(String encoded:new String[]{"","broken","{}","{\"kind\":\"UNKNOWN\"}","{\"kind\":\"FIXED\",\"from\":\"2026-12-10\",\"to\":\"2026-12-01\"}","{\"kind\":\"FIXED\",\"from\":\"bad\",\"to\":\"2026-12-01\"}"})assertEquals(HistoryRange.day(REOPENED),HistorySelection.restore(encoded).resolve(REOPENED));
    }
}
