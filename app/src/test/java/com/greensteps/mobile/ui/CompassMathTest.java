package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class CompassMathTest {
    @Test public void normalizesMagneticAzimuthAndRoundsWithout360(){
        assertEquals(270,CompassMath.headingRadians(-Math.PI/2),.0001);assertEquals(1,CompassMath.normalize(721),.0001);assertEquals(359,CompassMath.normalize(-1),.0001);
        assertEquals(0,CompassMath.headingInteger(359.8));assertEquals(-1,CompassMath.headingInteger(Double.NaN));assertTrue(Double.isNaN(CompassMath.normalize(Double.POSITIVE_INFINITY)));
    }
    @Test public void shortestCircularSmoothingDoesNotJumpAcrossNorth(){
        assertEquals(0,CompassMath.smooth(359,1,.5),.0001);assertEquals(0,CompassMath.smooth(1,359,.5),.0001);assertEquals(90,CompassMath.smooth(Double.NaN,90,.2),.0001);
        assertTrue(Double.isNaN(CompassMath.smooth(30,Double.NaN,.2)));
    }
    @Test public void directionSectorsMatchCardinalBoundaries(){
        assertEquals(0,CompassMath.directionIndex(0));assertEquals(0,CompassMath.directionIndex(359));assertEquals(1,CompassMath.directionIndex(22.5));assertEquals(2,CompassMath.directionIndex(90));assertEquals(4,CompassMath.directionIndex(180));assertEquals(6,CompassMath.directionIndex(270));assertEquals(0,CompassMath.directionIndex(337.5));assertEquals(-1,CompassMath.directionIndex(Double.NaN));
    }
    @Test public void actualSensorCapabilityChoosesRealFallbackOrUnavailable(){
        assertEquals(CompassMath.Source.ROTATION_VECTOR,CompassMath.chooseSource(true,true,true));assertEquals(CompassMath.Source.ROTATION_VECTOR,CompassMath.chooseSource(true,false,false));
        assertEquals(CompassMath.Source.ACCEL_MAGNETIC,CompassMath.chooseSource(false,true,true));assertEquals(CompassMath.Source.NONE,CompassMath.chooseSource(false,true,false));assertEquals(CompassMath.Source.NONE,CompassMath.chooseSource(false,false,true));
    }
    @Test public void remapsDisplayRotationToSensorAxes(){
        assertArrayEquals(new int[]{1,2},CompassMath.rotationAxes(0));assertArrayEquals(new int[]{2,129},CompassMath.rotationAxes(1));assertArrayEquals(new int[]{129,130},CompassMath.rotationAxes(2));assertArrayEquals(new int[]{130,1},CompassMath.rotationAxes(3));
    }
    @Test public void unstableTiltOrInvalidValuesCannotBecomeHeading(){
        assertFalse(CompassMath.tilted(Math.toRadians(20),Math.toRadians(-30)));assertTrue(CompassMath.tilted(Math.toRadians(80),0));assertTrue(CompassMath.tilted(0,Math.toRadians(-180)));assertTrue(CompassMath.tilted(Double.NaN,0));
    }
}