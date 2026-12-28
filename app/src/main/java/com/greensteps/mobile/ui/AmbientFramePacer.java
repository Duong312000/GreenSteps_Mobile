package com.greensteps.mobile.ui;

/** A pressure-aware cadence for decorative animation only. Time-based movement never speeds up or slows down. */
final class AmbientFramePacer {
    private static final int[] DELAYS={33,66,100,150};
    private int level,late,healthy;
    private long previous;
    private boolean active;
    long nextDelay(long now){return nextDelay(now,false);}
    long nextDelay(long now,boolean balanced){
        int floor=EffectCadence.ambientFloor(balanced), cadence=Math.max(level,floor);
        if(active){
            long gap=now-previous;
            // Other invalidations may draw this view earlier than its own scheduled frame.
            if(gap<DELAYS[cadence]/2)return DELAYS[cadence];
            if(gap>=1000){level=Math.max(level,2);late=healthy=0;}else if(gap>=0&&gap<1500){
                if(gap>DELAYS[cadence]+45){healthy=0;if(++late>=3){if(cadence<DELAYS.length-1)level=cadence+1;late=0;}}
                else if(gap<=DELAYS[cadence]+17){late=0;if(++healthy>=24){if(level>0)level--;healthy=0;}}
                else{late=0;healthy=0;}
            }else{late=healthy=0;}
        }
        previous=now;active=true;return DELAYS[Math.max(level,floor)];
    }
    void pause(){active=false;late=healthy=0;}
}
