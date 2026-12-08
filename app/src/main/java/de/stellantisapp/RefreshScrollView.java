package de.stellantisapp;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

/** Pull only from the top; map panning and normal scrolling keep their gestures. */
final class RefreshScrollView extends ScrollView {
    interface Listener{void pulling(float fraction);void refresh();void cancelled();}
    private final Listener listener;private final float threshold;private final int slop;
    private float startX,startY;private boolean pulling,allowed,refreshing;
    RefreshScrollView(Context context,Listener listener){super(context);setVerticalScrollBarEnabled(false);setHorizontalScrollBarEnabled(false);this.listener=listener;threshold=64*getResources().getDisplayMetrics().density;slop=ViewConfiguration.get(context).getScaledTouchSlop();}
    void refreshing(boolean value){refreshing=value;}
    private Integer pendingScrollPosition;
    void restorePosition(int value){pendingScrollPosition=value;requestLayout();}
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        super.onLayout(changed,left,top,right,bottom);
        if(pendingScrollPosition!=null&&getHeight()>0){int position=pendingScrollPosition;pendingScrollPosition=null;scrollTo(0,position);}
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){startX=event.getX();startY=event.getY();allowed=getScrollY()==0;pulling=false;}
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE&&allowed&&!refreshing&&getScrollY()==0){float dy=event.getY()-startY,dx=Math.abs(event.getX()-startX);if(dy>slop*2&&dy>dx*1.3f){pulling=true;return true;}}
        return super.onInterceptTouchEvent(event);
    }
    @Override public boolean onTouchEvent(MotionEvent event){
        if(event.getActionMasked()==MotionEvent.ACTION_DOWN){startX=event.getX();startY=event.getY();allowed=getScrollY()==0;pulling=false;}
        if(!pulling&&event.getActionMasked()==MotionEvent.ACTION_MOVE&&allowed&&!refreshing&&getScrollY()==0){
            float dy=event.getY()-startY,dx=Math.abs(event.getX()-startX);
            if(dy>slop*2&&dy>dx*1.3f){
                MotionEvent cancel=MotionEvent.obtain(event);cancel.setAction(MotionEvent.ACTION_CANCEL);super.onTouchEvent(cancel);cancel.recycle();pulling=true;
            }
        }
        if(!pulling)return super.onTouchEvent(event);
        float distance=Math.max(0,event.getY()-startY);
        if(event.getActionMasked()==MotionEvent.ACTION_MOVE){listener.pulling(Math.min(1,distance/threshold));return true;}
        if(event.getActionMasked()==MotionEvent.ACTION_UP){pulling=false;if(distance>=threshold&&!refreshing)listener.refresh();else listener.cancelled();return true;}
        if(event.getActionMasked()==MotionEvent.ACTION_CANCEL){pulling=false;listener.cancelled();return true;}
        return true;
    }
}
