package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class PressVfxMotionTest {
    @Test public void heldPressSettlesWithoutInfiniteFrames() {
        PressVfxMotion v=new PressVfxMotion();
        assertFalse(v.active(0));
        v.down(0);
        assertTrue(v.needsFrame(20));
        assertTrue(v.force(110)>.5f);
        assertTrue(v.active(10000));
        assertFalse(v.needsFrame(10000));
        assertEquals(1f,v.force(10000),.001f);
        assertEquals(0f,v.impact(10000),.001f);
    }
    @Test public void releaseMaintainsForceContinuityThenDecays() {
        PressVfxMotion v=new PressVfxMotion();
        v.down(0);float force=v.force(80);v.up(80);
        assertEquals(force,v.force(80),.001f);
        assertTrue(v.impact(230)>0f);
        assertTrue(v.force(300)<force);
        assertFalse(v.active(600));
        assertFalse(v.needsFrame(600));
        assertEquals(0f,v.force(600),.001f);
    }
    @Test public void frontRemainsVisibleAcrossMiddleOfRelease(){
        PressVfxMotion v=new PressVfxMotion();
        v.down(0);v.up(200);
        assertTrue(v.impact(400)>.85f);
        assertTrue(v.impact(500)>.85f);
        assertTrue(PressVfxMotion.frontTravel(.2f)<.35f);
        assertTrue(PressVfxMotion.frontTravel(.6f)>.5f);
        assertTrue(PressVfxMotion.frontTravel(.6f)<.8f);
        assertTrue(PressVfxMotion.isLightSurface(.80));
        assertFalse(PressVfxMotion.isLightSurface(.08));
    }
    @Test public void cancelAndFastRetapAreIndependent() {
        PressVfxMotion v=new PressVfxMotion();
        v.down(1);v.up(18);v.cancel();
        assertFalse(v.active(20));
        v.down(21);
        assertFalse(v.released());
        assertTrue(v.active(21));
        assertEquals(0f,v.force(21),.001f);
    }
}