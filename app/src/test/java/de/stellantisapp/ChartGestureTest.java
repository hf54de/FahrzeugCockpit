package de.stellantisapp;

import org.junit.Test;
import static org.junit.Assert.*;

public class ChartGestureTest {
    @Test public void horizontalGestureRemainsCapturedDespiteVerticalDrift(){
        ChartGesture gesture=new ChartGesture(8);gesture.begin(100,100);
        assertTrue(gesture.move(120,101));assertTrue(gesture.move(130,115));assertTrue(gesture.move(120,180));
    }
    @Test public void returningToOriginalXDoesNotCancelHorizontalDrag(){
        ChartGesture gesture=new ChartGesture(8);gesture.begin(100,100);assertTrue(gesture.move(150,101));
        assertTrue(gesture.move(100,115));assertTrue(gesture.move(80,130));
    }
    @Test public void smallInitialVerticalMovementDoesNotHideMarker(){
        ChartGesture gesture=new ChartGesture(8);gesture.begin(100,100);
        assertTrue(gesture.move(102,110));assertTrue(gesture.move(120,112));assertTrue(gesture.move(120,135));
    }
    @Test public void clearVerticalGestureStillAllowsPageScrolling(){
        ChartGesture gesture=new ChartGesture(8);gesture.begin(100,100);
        assertFalse(gesture.move(102,125));assertFalse(gesture.move(160,126));
    }
    @Test public void everyNewTouchChoosesItsDirectionIndependently(){
        ChartGesture gesture=new ChartGesture(8);gesture.begin(100,100);assertTrue(gesture.move(140,101));
        gesture.begin(100,100);assertFalse(gesture.move(101,140));
    }
}
