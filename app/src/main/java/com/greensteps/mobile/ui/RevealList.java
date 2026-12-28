package com.greensteps.mobile.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.*;
import androidx.recyclerview.widget.RecyclerView;

/** Animate only the first visible batch, never recycled rows during scrolling. */
public final class RevealList extends RecyclerView {
    private boolean presented;
    private boolean pendingDepth;
    private final android.graphics.Rect viewport=new android.graphics.Rect();
    private final int[] location=new int[2];
    private final java.util.HashSet<View> rotated=new java.util.HashSet<>();
    private final android.view.ViewTreeObserver.OnScrollChangedListener ancestorScroll=this::queueDepth;
    private final Runnable updateDepth=this::applyDepth;

    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(ancestorScroll);
        queueDepth();
    }
    @Override protected void onDetachedFromWindow(){
        if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnScrollChangedListener(ancestorScroll);
        removeCallbacks(updateDepth);pendingDepth=false;resetDepth();
        super.onDetachedFromWindow();
    }
    @Override public void onScrolled(int dx,int dy){
        super.onScrolled(dx,dy);if(dy!=0)queueDepth();
    }

    private void queueDepth(){
        if(pendingDepth)return;pendingDepth=true;postOnAnimation(updateDepth);
    }
    private void resetDepth(){
        for(View row:rotated)row.setRotationX(0);rotated.clear();
    }
    /** Small real GPU perspective transformation at the viewport edges. The square
     * image frame, touch geometry, adapter data, and centered rows stay unchanged. */
    private void applyDepth(){
        pendingDepth=false;
        if(!(getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager)
                ||!isShown()||!Motion.ambientAllowed(this)||!getGlobalVisibleRect(viewport)){
            resetDepth();return;
        }
        getLocationOnScreen(location);
        float mid=(viewport.top+viewport.bottom)*.5f,half=Math.max(1f,viewport.height()*.5f);
        java.util.HashSet<View> next=new java.util.HashSet<>();
        for(int i=0;i<getChildCount();i++){
            View row=getChildAt(i);
            float top=location[1]+row.getTop(),bottom=location[1]+row.getBottom();
            if(bottom<viewport.top-10||top>viewport.bottom+10)continue;
            if(row.isPressed()){row.setRotationX(0);continue;}
            float signed=Math.max(-1f,Math.min(1f,((top+bottom)*.5f-mid)/half));
            float edge=Math.max(0f,(Math.abs(signed)-.30f)/.70f);
            float angle=Math.signum(signed)*edge*edge*5f;
            row.setCameraDistance(6000f*getResources().getDisplayMetrics().density);
            row.setRotationX(angle);
            if(Math.abs(angle)>.01f)next.add(row);
        }
        for(View row:rotated)if(!next.contains(row))row.setRotationX(0);
        rotated.clear();rotated.addAll(next);
    }
    public RevealList(Context context, AttributeSet attrs) { super(context, attrs); }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed,l,t,r,b);
        queueDepth();
        if (presented || getChildCount() == 0 || !isShown()) return;
        presented = true;
        if (!Motion.enabled() || getScrollState() != SCROLL_STATE_IDLE) return;
        float rise = 14 * getResources().getDisplayMetrics().density;
        for (int i = 0; i < Math.min(6, getChildCount()); i++) {
            View row = getChildAt(i);
            AnimationSet entry = new AnimationSet(true);
            entry.addAnimation(new AlphaAnimation(.25f, 1f));
            entry.addAnimation(new TranslateAnimation(0f,0f,rise,0f));
            entry.setInterpolator(new DecelerateInterpolator(1.6f));
            entry.setDuration(260);
            entry.setStartOffset(i * 35L);
            row.startAnimation(entry);
        }
    }
}