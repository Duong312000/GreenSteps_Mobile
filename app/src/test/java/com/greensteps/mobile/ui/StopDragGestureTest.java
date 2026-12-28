package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class StopDragGestureTest {
    @Test public void smallMovementIsTapCandidate(){
        assertEquals(StopDragGesture.Intent.PENDING,StopDragGesture.classify(0,0,8));
        assertEquals(StopDragGesture.Intent.PENDING,StopDragGesture.classify(8,-8,8));
    }
    @Test public void verticalMovementReorders(){
        assertEquals(StopDragGesture.Intent.VERTICAL,StopDragGesture.classify(3,14,8));
        assertEquals(StopDragGesture.Intent.VERTICAL,StopDragGesture.classify(-4,-14,8));
    }
    @Test public void horizontalOrAmbiguousMovementCancels(){
        assertEquals(StopDragGesture.Intent.CANCEL,StopDragGesture.classify(50,4,8));
        assertEquals(StopDragGesture.Intent.CANCEL,StopDragGesture.classify(-20,-12,8));
        assertEquals(StopDragGesture.Intent.CANCEL,StopDragGesture.classify(15,15,8));
        assertEquals(StopDragGesture.Intent.CANCEL,StopDragGesture.classify(Float.NaN,0,8));
    }
}
