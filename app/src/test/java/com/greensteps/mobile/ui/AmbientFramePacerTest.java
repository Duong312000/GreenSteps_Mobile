package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class AmbientFramePacerTest {
    @Test public void healthyRenderingRetainsNormalCadence(){
        AmbientFramePacer p=new AmbientFramePacer();
        for(long time=0;time<1000;time+=33)assertEquals(33,p.nextDelay(time));
    }
    @Test public void consecutiveMissedFramesReduceDecorativeWorkAndRecover(){
        AmbientFramePacer p=new AmbientFramePacer();p.nextDelay(0);
        assertEquals(33,p.nextDelay(100));assertEquals(33,p.nextDelay(200));assertEquals(66,p.nextDelay(300));
        assertEquals(66,p.nextDelay(450));assertEquals(66,p.nextDelay(600));assertEquals(100,p.nextDelay(750));
        long t=750;for(int i=0;i<24;i++){t+=100;p.nextDelay(t);}
        assertEquals(66,p.nextDelay(t+66));
        t+=66;for(int i=0;i<23;i++){t+=66;p.nextDelay(t);}
        assertEquals(33,p.nextDelay(t+33));
    }
    @Test public void backgroundPauseAndExtraInvalidationsDoNotCountAsLag(){
        AmbientFramePacer p=new AmbientFramePacer();p.nextDelay(0);p.nextDelay(100);p.nextDelay(200);
        p.pause();assertEquals(33,p.nextDelay(900));assertEquals(33,p.nextDelay(905));
        assertEquals(33,p.nextDelay(933));assertEquals(33,p.nextDelay(966));
    }
    @Test public void foregroundStallImmediatelyReducesDecorativeQuality(){
        AmbientFramePacer p=new AmbientFramePacer();
        assertEquals(33,p.nextDelay(0));
        assertTrue(p.nextDelay(1800)>=100);
        p.pause();
        assertTrue(p.nextDelay(6000)>=100);
    }
}