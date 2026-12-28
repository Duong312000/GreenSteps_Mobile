package com.greensteps.mobile.ui;

/** Classifies a handle's initial gesture only; once reordered, the caller latches vertical intent. */
final class StopDragGesture {
    enum Intent { PENDING, VERTICAL, CANCEL }
    static Intent classify(float dx,float dy,float slop){
        if(!Float.isFinite(dx)||!Float.isFinite(dy))return Intent.CANCEL;
        float x=Math.abs(dx),y=Math.abs(dy);
        if(Math.max(x,y)<=Math.max(0,slop))return Intent.PENDING;
        return y>x?Intent.VERTICAL:Intent.CANCEL;
    }
    private StopDragGesture(){}
}
