package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class EffectCadenceTest {
    @Test public void balancedKeepsDetailedAmbientCadenceWithoutChangingDefault(){
        AmbientFramePacer full=new AmbientFramePacer(),balanced=new AmbientFramePacer();
        for(long t=0;t<990;t+=33)assertEquals(33,full.nextDelay(t,false));
        for(long t=0;t<990;t+=66)assertEquals(66,balanced.nextDelay(t,true));
        assertEquals(33,balanced.nextDelay(1056,false));
    }
    @Test public void balancedStillRespondsToPressure(){
        AmbientFramePacer pacer=new AmbientFramePacer();
        assertEquals(66,pacer.nextDelay(0,true));
        assertEquals(66,pacer.nextDelay(150,true));
        assertEquals(66,pacer.nextDelay(300,true));
        assertEquals(100,pacer.nextDelay(450,true));
    }
    @Test public void requestCapRetainsFirstAndFinalFrame(){
        assertTrue(EffectCadence.requestDue(0,-1,true,false));
        assertFalse(EffectCadence.requestDue(16,0,true,false));
        assertTrue(EffectCadence.requestDue(33,0,true,false));
        assertTrue(EffectCadence.requestDue(16,0,true,true));
        assertTrue(EffectCadence.requestDue(16,0,false,false));
        assertEquals(33,EffectCadence.pendingUntil(0,0,true));
        assertEquals(33,EffectCadence.pendingUntil(16,33,true));
        assertEquals(66,EffectCadence.pendingUntil(33,33,true));
        assertEquals(0,EffectCadence.pendingUntil(16,33,false));
    }
}