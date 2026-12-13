package de.stellantisapp;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

final class BatteryChart extends View {
    private final List<BatteryHistory.Point> points;
    private final HistoryRange range;
    private int selected=-1;
    private float downX,downY;
    private boolean tracking;
    BatteryChart(Context context, LocalDate day, List<BatteryHistory.Point> points) {this(context,HistoryRange.day(day),points);}
    BatteryChart(Context context,HistoryRange range,List<BatteryHistory.Point> points){
        super(context);this.range=range;this.points=points;
        setContentDescription((AppText.english()?"Smoothed battery history for ":"Geglätteter Batterieverlauf für ")+range.label()+(AppText.english()?". Touch or drag to read stored date, time and charge level.":". Antippen oder waagerecht bewegen zeigt gespeicherten Zeitpunkt und Ladestand."));
        setClickable(true);
    }
    private float density(){return getResources().getDisplayMetrics().density;}
    private float left(){return 36*density();}
    private float right(){return getWidth()-14*density();}
    private float top(){return 18*density();}
    private float bottom(){return getHeight()-55*density();}
    private float x(long time,long start,long end){return left()+(right()-left())*(float)((double)(time-start)/(end-start));}
    private float y(double level){return bottom()-(bottom()-top())*(float)(Math.max(0,Math.min(100,level))/100);}
    private void select(float touchX){
        ZoneId zone=ZoneId.systemDefault();long start=range.start(zone),end=range.end(zone);
        double position=Math.max(0,Math.min(1,(touchX-left())/Math.max(1,right()-left())));
        selected=BatteryCurve.nearest(points,start+(long)((end-start)*position));invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(points.isEmpty()||event.getX()<left()||event.getX()>right()||event.getY()<top()||event.getY()>bottom())return false;
                downX=event.getX();downY=event.getY();tracking=true;select(downX);return true;
            case MotionEvent.ACTION_MOVE:
                if(!tracking)return false;
                float dx=Math.abs(event.getX()-downX),dy=Math.abs(event.getY()-downY);int slop=ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if(dy>slop&&dy>dx){tracking=false;selected=-1;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);invalidate();return false;}
                if(dx>slop&&getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);
                select(event.getX());return true;
            case MotionEvent.ACTION_UP:
                if(!tracking)return false;tracking=false;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);performClick();return true;
            case MotionEvent.ACTION_CANCEL:
                tracking=false;selected=-1;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;
            default:return tracking;
        }
    }
    @Override public boolean performClick(){super.performClick();return true;}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);float d=density(),left=left(),top=top(),right=right(),bottom=bottom();
        if(right<=left||bottom<=top)return;
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));p.setTextSize(10*d);
        for(int i=0;i<=5;i++){
            float y=bottom-(bottom-top)*i/5;p.setColor(0xff151719);p.setStrokeWidth(d);canvas.drawLine(left,y,right,y,p);
            p.setColor(0xffeceef0);p.setTextAlign(Paint.Align.RIGHT);canvas.drawText(Integer.toString(i*20),left-7*d,y+3*d,p);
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
        p.setColor(0xff43b44a);p.setStrokeWidth(1.5f*d);p.setStyle(Paint.Style.STROKE);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
        Path line=new Path();BatteryHistory.Point previous=null;
        for(BatteryHistory.Point point:points){
            float x=x(point.time,start,end),y=y(point.level);
            if(previous==null)line.moveTo(x,y);
            else{
                long transition=BatteryCurve.transitionStart(previous,point,end-start);float from=x(transition,start,end),previousY=y(previous.level);
                if(transition>previous.time)line.lineTo(from,previousY);
                // Cubic controls stay within the two observations: no percentage overshoot.
                float span=x-from;line.cubicTo(from+span/3,previousY,from+2*span/3,y,x,y);
            }
            previous=point;
        }
        int saved=canvas.save();canvas.clipRect(left,top,right,bottom);canvas.drawPath(line,p);canvas.restoreToCount(saved);p.setStyle(Paint.Style.FILL);
        p.setTextSize(11*d);p.setTextAlign(Paint.Align.CENTER);
        if(points.size()==1){p.setColor(0xff929aa4);canvas.drawText(AppText.text("Linie ab zwei Messwerten"),(left+right)/2,(top+bottom)/2,p);}
        if(points.isEmpty()){p.setColor(0xff929aa4);canvas.drawText(AppText.text("Keine Messwerte im Zeitraum"),(left+right)/2,(top+bottom)/2,p);}
        p.setColor(0xffeceef0);canvas.drawText(AppText.text("—  Batterieladestand"),getWidth()/2f,getHeight()-10*d,p);
        if(selected>=0&&selected<points.size()){
            BatteryHistory.Point point=points.get(selected);float marker=x(point.time,start,end);
            p.setColor(0xff64b5f6);p.setStrokeWidth(d);p.setPathEffect(new DashPathEffect(new float[]{4*d,3*d},0));canvas.drawLine(marker,top,marker,bottom,p);p.setPathEffect(null);
            String first=BatteryCurve.dateLine(point,zone),second=BatteryCurve.levelLine(point);p.setTextAlign(Paint.Align.LEFT);p.setTextSize(11*d);
            float width=Math.min(right-left,Math.max(p.measureText(first),p.measureText(second))+16*d),height=43*d;
            // Right of a left-hand marker, left of a right-hand marker; always inside plot.
            float boxX=BatteryCurve.tooltipLeft(marker,left,right,width,8*d);float boxY=top+4*d;
            p.setColor(0xf0282b2e);canvas.drawRoundRect(boxX,boxY,boxX+width,boxY+height,4*d,4*d,p);
            int clip=canvas.save();canvas.clipRect(boxX+4*d,boxY,boxX+width-4*d,boxY+height);
            p.setColor(0xffeceef0);canvas.drawText(first,boxX+8*d,boxY+16*d,p);canvas.drawText(second,boxX+8*d,boxY+33*d,p);canvas.restoreToCount(clip);
        }
    }
}
