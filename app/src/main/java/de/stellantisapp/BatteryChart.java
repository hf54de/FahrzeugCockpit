package de.stellantisapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

final class BatteryChart extends View {
    private final List<BatteryHistory.Point> points;
    private final HistoryRange range;
    BatteryChart(Context context, LocalDate day, List<BatteryHistory.Point> points) {
        this(context,HistoryRange.day(day),points);
    }
    BatteryChart(Context context,HistoryRange range,List<BatteryHistory.Point> points){
        super(context);this.range=range;this.points=points;
        setContentDescription(AppText.text("Akkustandsverlauf als Stufenlinie für ")+range.label()+AppText.text(". Zwischen Messpunkten wird der letzte Wert fortgeführt."));
    }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float d=getResources().getDisplayMetrics().density;
        float left=36*d, top=18*d, right=getWidth()-14*d, bottom=getHeight()-55*d;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG); p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL)); p.setTextSize(10*d);
        for (int i=0;i<=5;i++) {
            float y=bottom-(bottom-top)*i/5;
            p.setColor(0xff151719); p.setStrokeWidth(d); canvas.drawLine(left,y,right,y,p);
            p.setColor(0xffeceef0); p.setTextAlign(Paint.Align.RIGHT); canvas.drawText(Integer.toString(i*20),left-7*d,y+3*d,p);
        }
        ZoneId zone=ZoneId.systemDefault();long start=range.start(zone),end=range.end(zone);
        int ticks=range.singleDay()?6:4;
        java.time.format.DateTimeFormatter format=java.time.format.DateTimeFormatter.ofPattern(range.singleDay()?"HH:mm":java.time.temporal.ChronoUnit.DAYS.between(range.from,range.to)>120?(AppText.english()?"MM/yy":"MM.yy"):(AppText.english()?"dd/MM":"dd.MM."));
        for(int i=0;i<=ticks;i++){
            float x=left+(right-left)*i/ticks;p.setColor(0xff151719);canvas.drawLine(x,top,x,bottom,p);
            if(range.singleDay()&&i==ticks)continue;
            long time=i==ticks?end-1:start+(end-start)*i/ticks;p.setColor(0xffeceef0);p.setTextAlign(i==0?Paint.Align.LEFT:i==ticks?Paint.Align.RIGHT:Paint.Align.CENTER);
            canvas.drawText(java.time.Instant.ofEpochMilli(time).atZone(zone).format(format),x,bottom+16*d,p);
        }
        p.setTextAlign(Paint.Align.LEFT);p.setColor(0xffeceef0);canvas.drawText("%",left,top-6*d,p);
        p.setColor(0xff43b44a); p.setStrokeWidth(1.5f*d); p.setStyle(Paint.Style.STROKE);
        // Display the last observation until the next sample; never insert synthetic readings.
        Path line=new Path(); boolean first=true;float previousY=0;
        for(BatteryHistory.Point point:points) {
            float x=left+(right-left)*(point.time-start)/(end-start), y=bottom-(bottom-top)*(float)(point.level/100);
            if(first){line.moveTo(x,y);first=false;}else{line.lineTo(x,previousY);line.lineTo(x,y);}
            previousY=y;
        }
        canvas.drawPath(line,p); p.setStyle(Paint.Style.FILL);
        p.setTextSize(11*d); p.setTextAlign(Paint.Align.CENTER);
        if(points.size()==1){p.setColor(0xff929aa4);canvas.drawText(AppText.text("Linie ab zwei Messwerten"),(left+right)/2,(top+bottom)/2,p);}
        if(points.isEmpty()) { p.setColor(0xff929aa4); canvas.drawText(AppText.text("Keine Messwerte im Zeitraum"),(left+right)/2,(top+bottom)/2,p); }
        p.setColor(0xffeceef0); canvas.drawText(AppText.text("—  Batterieladestand"),getWidth()/2f,getHeight()-10*d,p);
    }
}
