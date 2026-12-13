package de.stellantisapp;

/** Direction is chosen once. A horizontal drag stays a chart gesture until release. */
final class ChartGesture {
    private final float slop;
    private float startX,startY;
    private int direction;
    ChartGesture(float slop){this.slop=slop;}
    void begin(float x,float y){startX=x;startY=y;direction=0;}
    boolean move(float x,float y){
        if(direction==1)return true;
        if(direction==2)return false;
        float dx=Math.abs(x-startX),dy=Math.abs(y-startY);
        if(dx>slop&&dx>=dy)direction=1;
        else if(dy>slop*2&&dy>dx*1.5f)direction=2;
        return direction!=2;
    }
}
