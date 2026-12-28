package com.greensteps.mobile.ui;

/** Magnetic heading math, independent of Android and location services. */
final class CompassMath {
    enum Source { ROTATION_VECTOR, ACCEL_MAGNETIC, NONE }
    static Source chooseSource(boolean rotation,boolean accelerometer,boolean magnetic){return rotation?Source.ROTATION_VECTOR:accelerometer&&magnetic?Source.ACCEL_MAGNETIC:Source.NONE;}
    static double normalize(double deg){if(!Double.isFinite(deg))return Double.NaN;double result=deg%360;return result<0?result+360:result;}
    static double headingRadians(double rad){return normalize(Math.toDegrees(rad));}
    static int headingInteger(double heading){double deg=normalize(heading);return Double.isFinite(deg)?(int)Math.round(deg)%360:-1;}
    /** N, NE, E, SE, S, SW, W, NW. Boundaries half-way between cardinals. */
    static int directionIndex(double heading){double deg=normalize(heading);return Double.isFinite(deg)?((int)Math.floor((deg+22.5)/45))%8:-1;}
    static double smooth(double previous,double next,double alpha){
        next=normalize(next);if(!Double.isFinite(next))return Double.NaN;
        previous=normalize(previous);if(!Double.isFinite(previous))return next;
        double delta=((next-previous+540)%360)-180;return normalize(previous+delta*Math.max(0,Math.min(1,alpha)));
    }
    static boolean tilted(double pitchRadians,double rollRadians){return !Double.isFinite(pitchRadians)||!Double.isFinite(rollRadians)||Math.abs(Math.toDegrees(pitchRadians))>65||Math.abs(Math.toDegrees(rollRadians))>65;}
    /** Surface rotation 0,90,180,270 -> SensorManager AXIS constants. */
    static int[] rotationAxes(int rotation){return switch(rotation){case 1->new int[]{2,129};case 2->new int[]{129,130};case 3->new int[]{130,1};default->new int[]{1,2};};}
}