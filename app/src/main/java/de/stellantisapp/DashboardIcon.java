package de.stellantisapp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Small vector icons drawn at a consistent 24-unit size, without emoji fonts. */
final class DashboardIcon extends View {
    private final String icon;
    private int color;
    DashboardIcon(Context context, String icon, int color) { super(context); this.icon = icon; this.color = color; setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    void color(int value) { color = value; invalidate(); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas); canvas.save();
        float width = getWidth() - getPaddingLeft() - getPaddingRight();
        float height = getHeight() - getPaddingTop() - getPaddingBottom();
        float size = Math.min(width, height);
        canvas.translate(getPaddingLeft() + (width - size) / 2, getPaddingTop() + (height - size) / 2); canvas.scale(size / 24, size / 24);
        draw(canvas, icon, color); canvas.restore();
    }
    static void draw(Canvas c, String icon, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(color); p.setStrokeWidth(1.8f);
        p.setStyle(Paint.Style.STROKE); p.setStrokeJoin(Paint.Join.ROUND); p.setStrokeCap(Paint.Cap.ROUND);
        switch (icon) {
            case "plug":
                line(c,p,8,2,8,7); line(c,p,15,2,15,7); c.drawRoundRect(5,7,18,15,2,2,p); line(c,p,11.5f,15,11.5f,20); line(c,p,11.5f,20,8,22); break;
            case "battery": case "charge": case "stop": case "heart":
                c.drawRoundRect(6,4,18,22,1.3f,1.3f,p); line(c,p,10,2,14,2);
                if ("charge".equals(icon)) path(c,p,13,7,9,13,13,13,11,18);
                else if ("stop".equals(icon)) line(c,p,3,3,21,22);
                else if ("heart".equals(icon)) { path(c,p,8,11,10,9,12,11,14,9,16,11,12,16,8,11); }
                else { line(c,p,9,11,15,11); line(c,p,9,15,15,15); } break;
            case "wall":
                c.drawRoundRect(3,3,14,21,1,1,p); c.drawRect(6,6,11,11,p); path(c,p,14,8,18,8,21,12,21,19,18,19,18,14); break;
            case "solar":
                path(c,p,5,11,19,11,22,19,2,19,5,11); line(c,p,8,11,7,19); line(c,p,16,11,17,19); line(c,p,4,15,20,15); line(c,p,12,19,12,22);
                c.drawCircle(12,5,2,p); line(c,p,12,0,12,1); line(c,p,6,4,7,4); line(c,p,17,4,18,4); break;
            case "refresh":
                c.drawArc(new RectF(4,4,20,20),35,290,false,p); path(c,p,15,4,20,4,20,9); break;
            case "wake":
                c.drawArc(new RectF(4,5,20,21),-55,290,false,p);line(c,p,12,2,12,12);break;
            case "lock": case "unlock":
                c.drawRoundRect(6,10,19,22,1.5f,1.5f,p); c.drawCircle(12.5f,15.5f,1,p);
                if ("lock".equals(icon)) c.drawArc(new RectF(8,2,17,17),180,180,false,p);
                else { c.drawArc(new RectF(9,2,18,17),180,160,false,p); } break;
            case "fan": case "fanoff":
                c.drawCircle(12,12,2,p); p.setStyle(Paint.Style.FILL);
                for(int i=0;i<4;i++) { c.save(); c.rotate(i*90,12,12); c.drawOval(11,2,17,11,p); c.restore(); }
                p.setStyle(Paint.Style.STROKE); if ("fanoff".equals(icon)) line(c,p,2,2,22,22); break;
            case "car": case "connected": case "trunk": case "moving":
                path(c,p,3,15,5,8,19,8,21,15,21,20,3,20,3,15); line(c,p,5,13,19,13);
                c.drawCircle(6,17,1,p); c.drawCircle(18,17,1,p); line(c,p,5,20,5,22); line(c,p,19,20,19,22);
                if ("connected".equals(icon)) { c.drawArc(new RectF(8,0,16,6),200,140,false,p); }
                if ("moving".equals(icon)) { path(c,p,3,2,1,5,3,6); path(c,p,20,2,22,5,20,6); }
                break;
            case "door":
                path(c,p,3,21,3,12,10,4,21,4,21,21,3,21); path(c,p,6,11,12,6,18,6,18,11,6,11); line(c,p,15,15,18,15); break;
            case "alarm":
                c.drawArc(new RectF(6,6,18,22),180,180,false,p); path(c,p,6,14,6,19,18,19,18,14); line(c,p,4,22,20,22);
                line(c,p,12,1,12,3); line(c,p,3,6,5,7); line(c,p,19,7,21,6); break;
            case "horn":
                path(c,p,3,9,8,9,14,4,14,20,8,15,3,15,3,9); c.drawArc(new RectF(11,6,23,18),-60,120,false,p); break;
            case "light":
                c.drawArc(new RectF(9,4,23,20),-90,180,false,p); path(c,p,16,4,8,5,8,19,16,20);
                line(c,p,1,6,5,7); line(c,p,1,12,5,12); line(c,p,1,18,5,17); break;
            case "clock":
                c.drawCircle(12,12,9,p); path(c,p,12,6,12,12,16,14); break;
            case "bolt":
                p.setStyle(Paint.Style.FILL); path(c,p,14,1,5,14,11,14,9,23,20,9,13,9,14,1); break;
            case "starter":
                c.drawRect(3,6,21,21,p); line(c,p,6,3,9,3); line(c,p,15,3,18,3); line(c,p,6,12,10,12); line(c,p,8,10,8,14); line(c,p,15,12,18,12); break;
            case "chat":
                path(c,p,3,3,21,3,21,17,10,17,5,22,5,17,3,17,3,3); c.drawCircle(7,10,.5f,p); c.drawCircle(12,10,.5f,p); c.drawCircle(17,10,.5f,p); break;
            case "person":
                c.drawCircle(9,6,3,p); c.drawArc(new RectF(2,10,16,23),180,180,false,p); path(c,p,18,9,15,14,19,14,17,20); break;
            case "pin":
                c.drawCircle(12,9,3,p); path(c,p,6,3,18,3,21,10,12,23,3,10,6,3); break;
            default:
                c.drawCircle(12,12,8,p); line(c,p,8,12,16,12); break;
        }
    }
    private static void line(Canvas c, Paint p, float x, float y, float x2, float y2) { c.drawLine(x,y,x2,y2,p); }
    private static void path(Canvas c, Paint p, float... values) {
        Path path = new Path(); path.moveTo(values[0], values[1]);
        for (int i=2;i<values.length;i+=2) path.lineTo(values[i],values[i+1]); c.drawPath(path,p);
    }
}
