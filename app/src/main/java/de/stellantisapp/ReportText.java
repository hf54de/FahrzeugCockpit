package de.stellantisapp;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.StyleSpan;
import android.graphics.Typeface;

/** Readable headings and distinct event timestamps; exports remain plain text. */
final class ReportText {
    static CharSequence format(String value){
        SpannableString result=new SpannableString(value);int start=0;
        for(String line:value.split("\n",-1)){
            if(line.matches("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4} [0-9]{2}:[0-9]{2}:[0-9]{2}.*")||line.matches("[0-9]{2}/[0-9]{2}/[0-9]{4} [0-9]{2}:[0-9]{2}:[0-9]{2}.*")
                ||line.startsWith("Heute gesendete Fahrzeugbefehle:")||line.startsWith("Vehicle commands transmitted today:")||line.startsWith("EREIGNISSE –")||line.startsWith("EVENTS –")
                ||line.equals("ZUSAMMENFASSUNG")||line.equals("SUMMARY")||line.startsWith("TECHNISCHE")||line.startsWith("TECHNICAL")
                ||line.equals("Batteriezustand (SOH)")||line.equals("Battery health (SOH)")||line.equals("Live-Verbindung")||line.equals("Live connection")
                ||line.equals("Letzter manueller Fernbefehl")||line.equals("Last manual remote command")||line.equals("Anmeldung und Fernsteuerung")||line.equals("Sign-in and remote control")
                ||line.equals("Hintergrundaufzeichnung")||line.equals("Background recording")||line.equals("Ladeüberwachung")||line.equals("Charge monitoring"))
                result.setSpan(new StyleSpan(Typeface.BOLD),start,start+line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if(ChargeActivityReport.isChargeLine(line))result.setSpan(new android.text.style.ForegroundColorSpan(0xffef5350),start,start+line.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            start+=line.length()+1;
        }
        return result;
    }
}
