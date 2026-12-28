package com.greensteps.mobile.util;

import java.util.Objects;

/** Pure exact visual comparison; callback identity is deliberately not visual identity. */
final class MapOverlayDelta {
    record MarkerState(double lat,double lng,String title,Object icon,float alpha,float z){}
    static final int POSITION=1,TITLE=2,ICON=4,ALPHA=8,Z=16;
    static int changed(MarkerState old,MarkerState next){
        int delta=0;
        if(Double.compare(old.lat(),next.lat())!=0||Double.compare(old.lng(),next.lng())!=0)delta|=POSITION;
        if(!Objects.equals(old.title(),next.title()))delta|=TITLE;
        if(!Objects.equals(old.icon(),next.icon()))delta|=ICON;
        if(Float.compare(old.alpha(),next.alpha())!=0)delta|=ALPHA;
        if(Float.compare(old.z(),next.z())!=0)delta|=Z;
        return delta;
    }
    static boolean sameRoute(double[] old,double[] next,int oldColor,int color,float oldWidth,float width){
        return oldColor==color&&Float.compare(oldWidth,width)==0&&java.util.Arrays.equals(old,next);
    }
}
