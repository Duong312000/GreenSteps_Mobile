package com.greensteps.mobile.ui;
/** Shared page-mask geometry. The input hit test must use the exact same front as drawing. */
final class RevealGeometry {
    private RevealGeometry(){}
    private static float sin(float p){return (float)Math.sin(p);}
    private static float smooth(float x){float t=Math.max(0,Math.min(1,x));return t*t*(3-2*t);}
    static float front(int kind,float progress,float y,float width,boolean forward){
        float p=Math.max(0,Math.min(1,progress)),t=p*1.4f,travel=.14f*p+.86f*smooth(p);
        float head=(-.30f+1.60f*travel)*width;
        float wave=kind==0?.048f*sin(y*6.7f-2.7f*t)+.019f*sin(y*13.9f+3.8f*t)+.008f*sin(y*29f-5f*t):.032f*sin(y*5.8f-t*2.7f);
        float x=head+width*(wave+.048f*(y-.5f));
        return forward?x:width-x;
    }
    static boolean incomingHit(int kind,float progress,float x,float y,float width,float height,boolean forward){
        if(width<=0||height<=0||x<0||x>width||y<0||y>height)return false;
        float boundary=front(kind,progress,y/height,width,forward);
        return forward?x<=boundary:x>=boundary;
    }
    /** Rectangular fast path when the full sampled boundary is outside the viewport. */
    static int maskCoverage(boolean leftSide,float minFront,float maxFront,float width){
        if(leftSide){if(maxFront<=0)return -1;if(minFront>=width)return 1;}
        else {if(minFront>=width)return -1;if(maxFront<=0)return 1;}
        return 0;
    }
    static int bandLeft(float minFront,int width){return Math.max(0,Math.min(width,(int)Math.floor(minFront)-2));}
    static int bandRight(float maxFront,int width){return Math.max(0,Math.min(width,(int)Math.ceil(maxFront)+2));}
    static long duration(int kind){return kind==0?920L:790L;}
}
