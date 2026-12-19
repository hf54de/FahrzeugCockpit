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
    static final int DETAIL_LIFT_DP=10;
    private final List<BatteryHistory.Point> points;
    private final HistoryRange range;
    private int selected=-1;
    private long cursorTime;
    private Path curvePath;
    private final java.util.List<BatteryCurve.ChargingSpan> chargingSpans;
    private final ChartGesture gesture;
    private boolean tracking;
    BatteryChart(Context context, LocalDate day, List<BatteryHistory.Point> points) {this(context,HistoryRange.day(day),points);}
    BatteryChart(Context context,HistoryRange range,List<BatteryHistory.Point> points){
        super(context);this.range=range;this.points=points;this.chargingSpans=BatteryCurve.chargingSpans(points);gesture=new ChartGesture(ViewConfiguration.get(context).getScaledTouchSlop());
        setContentDescription((AppText.english()?"Smoothed battery history for ":"Geglätteter Batterieverlauf für ")+range.label()+(AppText.english()?". Touch or drag to read stored date, time and charge level.":". Antippen oder waagerecht bewegen zeigt gespeicherten Zeitpunkt und Ladestand."));
        setClickable(true);
    }
    private float density(){return getResources().getDisplayMetrics().density;}
    private float left(){return 36*density();}
    private float right(){return getWidth()-14*density();}
    private float top(){return (18+DETAIL_LIFT_DP)*density();}
    private float bottom(){return getHeight()-31*density();}
    private float x(long time,long start,long end){return left()+(right()-left())*(float)((double)(time-start)/(end-start));}
    private float y(double level){return bottom()-(bottom()-top())*(float)(Math.max(0,Math.min(100,level))/100);}
    private void select(float touchX){
        ZoneId zone=ZoneId.systemDefault();long start=range.start(zone),end=range.end(zone);
        double position=Math.max(0,Math.min(1,(touchX-left())/Math.max(1,right()-left())));
        cursorTime=BatteryCurve.cursorTime(points,start,end,position);
        selected=BatteryCurve.observationAt(points,cursorTime);invalidate();
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        switch(event.getActionMasked()){
            case MotionEvent.ACTION_DOWN:
                if(points.isEmpty()||event.getX()<left()||event.getX()>right()||event.getY()<top()||event.getY()>bottom())return false;
                gesture.begin(event.getX(),event.getY());tracking=true;select(event.getX());
                if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);return true;
            case MotionEvent.ACTION_MOVE:
                if(!tracking)return false;
                if(!gesture.move(event.getX(),event.getY())){
                    tracking=false;selected=-1;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;
                }
                select(event.getX());return true;
            case MotionEvent.ACTION_UP:
                if(!tracking)return false;tracking=false;selected=-1;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);invalidate();performClick();return true;
            case MotionEvent.ACTION_CANCEL:
                tracking=false;selected=-1;if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(false);invalidate();return true;
            default:return tracking;
        }
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);curvePath=null;}
    private Path roundedCurve(long start,long end,float radius){
        java.util.List<BatteryCurve.Vertex> vertices=new java.util.ArrayList<>();BatteryHistory.Point previous=null;
        for(BatteryHistory.Point point:points){
            if(previous!=null){long transition=BatteryCurve.transitionStart(previous,point,end-start);if(transition>previous.time)BatteryCurve.vertex(vertices,x(transition,start,end),y(previous.level));}
            BatteryCurve.vertex(vertices,x(point.time,start,end),y(point.level));previous=point;
        }
        Path line=new Path();if(vertices.isEmpty())return line;
        BatteryCurve.Vertex first=vertices.get(0);line.moveTo(first.x,first.y);
        for(int i=1;i<vertices.size()-1;i++){
            BatteryCurve.Vertex a=vertices.get(i-1),corner=vertices.get(i),next=vertices.get(i+1);
            float distance=BatteryCurve.cornerDistance(a,corner,next,radius);
            double incoming=Math.hypot(corner.x-a.x,corner.y-a.y),outgoing=Math.hypot(next.x-corner.x,next.y-corner.y);
            if(distance<=0||incoming==0||outgoing==0){line.lineTo(corner.x,corner.y);continue;}
            float beforeX=corner.x+(float)((a.x-corner.x)*distance/incoming),beforeY=corner.y+(float)((a.y-corner.y)*distance/incoming);
            float afterX=corner.x+(float)((next.x-corner.x)*distance/outgoing),afterY=corner.y+(float)((next.y-corner.y)*distance/outgoing);
            line.lineTo(beforeX,beforeY);line.quadTo(corner.x,corner.y,afterX,afterY);
        }
        BatteryCurve.Vertex last=vertices.get(vertices.size()-1);line.lineTo(last.x,last.y);return line;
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
        if(curvePath==null)curvePath=roundedCurve(start,end,4*d);
        int saved=canvas.save();canvas.clipRect(left,top,right,bottom);canvas.drawPath(curvePath,p);
        p.setColor(0xffef5350);
        float capPadding=p.getStrokeWidth()/2+d;
        for(BatteryCurve.ChargingSpan span:chargingSpans){
            // Include the complete rounded end cap of an active charging line.
            float from=x(span.start,start,end),until=x(span.end,start,end);
            if(!points.isEmpty()){
                BatteryHistory.Point first=points.get(0),last=points.get(points.size()-1);
                if(span.start==first.time&&Boolean.TRUE.equals(first.charging))from-=capPadding;
                if(span.end==last.time&&Boolean.TRUE.equals(last.charging))until+=capPadding;
            }
            int clipped=canvas.save();canvas.clipRect(from,top,until,bottom);canvas.drawPath(curvePath,p);canvas.restoreToCount(clipped);
        }
        canvas.restoreToCount(saved);p.setStyle(Paint.Style.FILL);
        p.setTextSize(11*d);p.setTextAlign(Paint.Align.CENTER);
        if(points.size()==1){p.setColor(0xff929aa4);canvas.drawText(AppText.text("Linie ab zwei Messwerten"),(left+right)/2,(top+bottom)/2,p);}
        if(points.isEmpty()){p.setColor(0xff929aa4);canvas.drawText(AppText.text("Keine Messwerte im Zeitraum"),(left+right)/2,(top+bottom)/2,p);}
        if(selected>=0&&selected<points.size()){
            BatteryHistory.Point point=points.get(selected);float marker=x(cursorTime,start,end);
            p.setColor(0xff64b5f6);p.setStrokeWidth(d);p.setPathEffect(new DashPathEffect(new float[]{4*d,3*d},0));canvas.drawLine(marker,top,marker,bottom,p);p.setPathEffect(null);
            String timestamp=java.time.Instant.ofEpochMilli(point.time).atZone(zone).format(java.time.format.DateTimeFormatter.ofPattern(AppText.english()?"dd/MM/yy · HH:mm":"dd.MM.yy · HH:mm",AppText.locale()));
            String details=timestamp+" · "+BatteryCurve.levelLine(point);
            // This header overlaps only the title padding; plot coordinates stay unchanged.
            p.setTextAlign(Paint.Align.CENTER);p.setTextSize(11*d);
            float available=Math.max(1,getWidth()-2*(left+12*d)),textWidth=p.measureText(details);
            if(textWidth>available)p.setTextSize(p.getTextSize()*available/textWidth);
            p.setColor(0xffeceef0);canvas.drawText(details,getWidth()/2f,12*d,p);
        }
    }
}
