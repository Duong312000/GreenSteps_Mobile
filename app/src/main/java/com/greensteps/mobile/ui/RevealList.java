package com.greensteps.mobile.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.*;
import androidx.recyclerview.widget.RecyclerView;

/** Animate only the first visible batch, never recycled rows during scrolling. */
public final class RevealList extends RecyclerView {
    private boolean presented;
    public RevealList(Context context, AttributeSet attrs) { super(context, attrs); }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed,l,t,r,b);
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