package de.stellantisapp;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Inclusive local dates; the database uses an exclusive next-day boundary. */
final class HistoryRange {
    final LocalDate from,to;
    HistoryRange(LocalDate from,LocalDate to){if(from==null||to==null||from.isAfter(to))throw new IllegalArgumentException(AppText.text("Ungültiger Zeitraum"));this.from=from;this.to=to;}
    static HistoryRange day(LocalDate date){return new HistoryRange(date,date);}
    static HistoryRange week(LocalDate today){return new HistoryRange(today.minusDays(6),today);}
    static HistoryRange months(LocalDate today,int count){return new HistoryRange(today.minusMonths(count).plusDays(1),today);}
    static HistoryRange year(LocalDate today){return new HistoryRange(today.minusYears(1).plusDays(1),today);}
    boolean singleDay(){return from.equals(to);}
    HistoryRange shift(int direction){
        long days=java.time.temporal.ChronoUnit.DAYS.between(from,to)+1;
        long offset=direction<0?-days:days;
        return new HistoryRange(from.plusDays(offset),to.plusDays(offset));
    }
    long start(ZoneId zone){return from.atStartOfDay(zone).toInstant().toEpochMilli();}
    long end(ZoneId zone){return to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();}
    String label(){DateTimeFormatter format=DateTimeFormatter.ofPattern(AppText.datePattern(),AppText.locale());return singleDay()?from.format(format):from.format(format)+" – "+to.format(format);}
    @Override public boolean equals(Object other){return other instanceof HistoryRange&&from.equals(((HistoryRange)other).from)&&to.equals(((HistoryRange)other).to);}
    @Override public int hashCode(){return from.hashCode()*31+to.hashCode();}
}
