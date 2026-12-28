package com.greensteps.mobile.ui;
import org.junit.Test;import static org.junit.Assert.*;
public class LoadingPulseTest{
 @Test public void indeterminateSweepStartsAndRepeatsOutsideContent(){assertEquals(-50f,LoadingPulse.sweepPosition(100,0),.01);assertEquals(-50f,LoadingPulse.sweepPosition(100,1800),.01);assertTrue(LoadingPulse.sweepPosition(100,900)>0);}
 @Test public void indicatorMovesAcrossTrackRatherThanPretendingPercentComplete(){assertEquals(-30f,LoadingPulse.indicatorPosition(100,0),.01);assertTrue(LoadingPulse.indicatorPosition(100,1799)>90);assertEquals(-30f,LoadingPulse.indicatorPosition(100,1800),.01);}
}
