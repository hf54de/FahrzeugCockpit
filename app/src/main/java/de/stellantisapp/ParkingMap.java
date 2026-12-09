package de.stellantisapp;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import java.io.File;
import java.io.FileOutputStream;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.net.ssl.HttpsURLConnection;

/** Visible OpenStreetMap tiles only, seven-day cache, app User-Agent; no prefetch. */
final class ParkingMap extends View {
    private static final ExecutorService TILES=Executors.newFixedThreadPool(2);
    private static final android.os.Handler MAIN=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Map<String,Bitmap> bitmaps=new java.util.LinkedHashMap<String,Bitmap>(32,.75f,true){
        @Override protected boolean removeEldestEntry(Map.Entry<String,Bitmap> entry){return size()>24;}
    };
    private final Set<String> requested=new HashSet<>();
    private final double latitude,longitude;
    private double centerLat,centerLon;
    private int zoom=16;
    private float lastX,lastY;
    private int pending;
    private boolean failed;
    private volatile int generation;
    private final boolean network;
    ParkingMap(Context context,double lat,double lon,boolean network) {
        super(context); latitude=centerLat=lat; longitude=centerLon=lon; this.network=network;
        setContentDescription(AppText.text("Letzter Fahrzeugstandort auf OpenStreetMap"));
    }
    void zoom(int direction) { zoom=Math.max(3,Math.min(18,zoom+direction)); invalidate(); }
    void recenter() { centerLat=latitude;centerLon=longitude;invalidate(); }
    private double px(double lon) {return (lon+180)/360*(1<<zoom)*256;}
    private double py(double lat) {double r=Math.toRadians(Math.max(-85.0511,Math.min(85.0511,lat)));return (1-Math.log(Math.tan(r)+1/Math.cos(r))/Math.PI)/2*(1<<zoom)*256;}
    @Override protected void onDraw(Canvas c) {
        super.onDraw(c); c.drawColor(0xffdfe4dc);
        double x=px(centerLon),y=py(centerLat);
        // Raster tiles retain their native scale on all densities, keeping the marker readable.
        float scale=getResources().getDisplayMetrics().density;
        double halfW=getWidth()/(2*scale),halfH=getHeight()/(2*scale);
        int left=(int)Math.floor((x-halfW)/256),right=(int)Math.floor((x+halfW)/256);
        int top=(int)Math.floor((y-halfH)/256),bottom=(int)Math.floor((y+halfH)/256);
        Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        for(int tx=left;tx<=right;tx++) for(int ty=top;ty<=bottom;ty++) {
            if(ty<0||ty>=(1<<zoom)) continue;
            int wrapped=Math.floorMod(tx,1<<zoom); String key=zoom+"_"+wrapped+"_"+ty;
            float sx=(float)((tx*256-x)*scale+getWidth()/2f),sy=(float)((ty*256-y)*scale+getHeight()/2f);
            Bitmap tile=bitmaps.get(key);
            if(tile!=null) c.drawBitmap(tile,null,new RectF(sx,sy,sx+256*scale,sy+256*scale),paint);
            else if(network && isAttachedToWindow() && pending<12 && requested.add(key)) {pending++;load(key,zoom,wrapped,ty);}
        }
        if(bitmaps.isEmpty()) {
            paint.setColor(0xff67796a);paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(13*scale);
            c.drawText(network ? failed && pending==0 ? AppText.text("Karte momentan nicht erreichbar") : AppText.text("Karte wird geladen …") : AppText.text("Kartenansicht · Vorschau"),getWidth()/2f,getHeight()/2f+50*scale,paint);
        }
        float mx=(float)((px(longitude)-x)*scale+getWidth()/2f),my=(float)((py(latitude)-y)*scale+getHeight()/2f);
        paint.setColor(0xff222428); c.drawRoundRect(mx-21*scale,my-43*scale,mx+21*scale,my-3*scale,9*scale,9*scale,paint);
        Path tip=new Path();tip.moveTo(mx-7*scale,my-4*scale);tip.lineTo(mx,my+5*scale);tip.lineTo(mx+7*scale,my-4*scale);tip.close();c.drawPath(tip,paint);
        c.save();c.translate(mx-12*scale,my-35*scale);c.scale(scale,scale);DashboardIcon.draw(c,"car",0xffe9ecef);c.restore();
        paint.setColor(0xff00bfa5);c.drawCircle(mx,my+15*scale,5*scale,paint);
    }
    private void load(String key,int z,int x,int y) {
        final Context app=getContext().getApplicationContext();
        final int requestGeneration=generation;
        final java.lang.ref.WeakReference<ParkingMap> target=new java.lang.ref.WeakReference<>(this);
        TILES.execute(() -> {
            ParkingMap owner=target.get();if(owner==null||owner.generation!=requestGeneration)return;owner=null;
            Bitmap bitmap=null;
            try {
                File directory=new File(app.getCacheDir(),"osm_tiles");
                if(!directory.isDirectory()&&!directory.mkdirs())throw new java.io.IOException("Tile cache unavailable");
                File file=new File(directory,key+".png");
                if(file.isFile()&&System.currentTimeMillis()-file.lastModified()<7L*86400000) bitmap=BitmapFactory.decodeFile(file.toString());
                if(bitmap==null) {
                    HttpsURLConnection request=(HttpsURLConnection)new URL("https://tile.openstreetmap.org/"+z+"/"+x+"/"+y+".png").openConnection();
                    request.setConnectTimeout(10000);request.setReadTimeout(10000);request.setInstanceFollowRedirects(false);
                    request.setRequestProperty("User-Agent","FahrzeugCockpit/0.2.0 (Android; personal vehicle dashboard)");
                    if(file.isFile())request.setIfModifiedSince(file.lastModified());
                    try {
                        int status=request.getResponseCode();
                        if(status==304&&file.isFile()){file.setLastModified(System.currentTimeMillis());bitmap=BitmapFactory.decodeFile(file.toString());}
                        else if(status==200){byte[] bytes=VehicleMedia.read(request.getInputStream(),1024*1024);bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                            if(bitmap!=null)try(FileOutputStream out=new FileOutputStream(file)){out.write(bytes);}
                        }
                    } finally {request.disconnect();}
                }
                if(bitmap==null&&file.isFile())bitmap=BitmapFactory.decodeFile(file.toString());
            }catch(Exception ignored){}
            Bitmap complete=bitmap;
            MAIN.post(() -> {ParkingMap view=target.get();if(view==null||view.generation!=requestGeneration||!view.isAttachedToWindow())return;view.pending--;if(complete!=null)view.bitmaps.put(key,complete);else view.failed=true;view.invalidate();});
        });
    }
    @Override protected void onDetachedFromWindow(){generation++;pending=0;requested.clear();bitmaps.clear();failed=false;super.onDetachedFromWindow();}
    private void disallowParent(boolean value){android.view.ViewParent parent=getParent();if(parent!=null)parent.requestDisallowInterceptTouchEvent(value);}
    @Override public boolean onTouchEvent(MotionEvent event) {
        float scale=getResources().getDisplayMetrics().density;
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){lastX=event.getX();lastY=event.getY();disallowParent(true);return true;}
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE){
            double x=px(centerLon)+(lastX-event.getX())/scale,y=py(centerLat)+(lastY-event.getY())/scale;
            centerLon=x/((1<<zoom)*256)*360-180;
            centerLat=Math.toDegrees(Math.atan(Math.sinh(Math.PI*(1-2*y/((1<<zoom)*256)))));
            centerLat=Math.max(-85,Math.min(85,centerLat));centerLon=((centerLon+540)%360)-180;
            lastX=event.getX();lastY=event.getY();invalidate();return true;
        }
        if(event.getActionMasked()==MotionEvent.ACTION_UP){disallowParent(false);performClick();return true;}
        if(event.getActionMasked()==MotionEvent.ACTION_CANCEL){disallowParent(false);return true;}
        return true;
    }
    @Override public boolean performClick(){return super.performClick();}
}
