package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;

public class StartupFrameGateTest {
    @Test public void noMotionBeforeSustainedResponsiveFrames(){
        StartupFrameGate gate=new StartupFrameGate();
        for(int i=0;i<12;i++)assertFalse(gate.ready(i*33L));
        assertTrue(gate.ready(396));
    }
    @Test public void slowDeviceEventuallyStartsLightweightMotion(){
        StartupFrameGate gate=new StartupFrameGate();
        assertFalse(gate.ready(0));assertFalse(gate.ready(1600));assertFalse(gate.ready(3200));assertTrue(gate.ready(4800));
    }
    @Test public void repeatedStallsResetHealthySequence(){
        StartupFrameGate gate=new StartupFrameGate();
        assertFalse(gate.ready(0));
        assertFalse(gate.ready(1200));assertFalse(gate.ready(2400));assertFalse(gate.ready(3300));
        long now=3300;for(int i=1;i<12;i++)assertFalse(gate.ready(now+=33));
        assertTrue(gate.ready(now+33));
    }
}