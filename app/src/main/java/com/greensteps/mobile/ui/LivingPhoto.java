package com.greensteps.mobile.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageView;

/** Move just the image inside the crop. Never change the bounds used by controls or text. */
public final class LivingPhoto extends AppCompatImageView {
    private ValueAnimator drift;
    private float fraction;
    private long resumeAt;
    private boolean visible;
    private boolean active = true;

    void setActive(boolean value) {
        if (active == value) return;
        active = value;
        sync();
    }

    public LivingPhoto(Context c) { this(c, null); }
    public LivingPhoto(Context c, AttributeSet attrs) { super(c, attrs); }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible = shown;
        sync();
    }
    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        sync();
    }
    @Override protected void onDetachedFromWindow() {
        visible = false;
        sync();
        super.onDetachedFromWindow();
    }

    void refreshMotion() { sync(); }

    private void sync() {
        if (active && visible && hasWindowFocus() && isAttachedToWindow() && Motion.ambientAllowed(this)) {
            if (drift != null) return;
            drift = ValueAnimator.ofFloat(0f, 1f);
            drift.setDuration(10500);
            drift.setRepeatMode(ValueAnimator.REVERSE);
            drift.setRepeatCount(ValueAnimator.INFINITE);
            drift.addUpdateListener(a -> {
                fraction = (Float) a.getAnimatedValue();
                invalidate();
            });
            if (resumeAt > 0) drift.setCurrentPlayTime(resumeAt);
            drift.start();
        } else if (drift != null) {
            resumeAt = drift.getCurrentPlayTime() % (2 * drift.getDuration());
            drift.cancel();
            drift = null;
            invalidate();
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        int checkpoint = canvas.save();
        float zoom = 1f + fraction * .078f;
        canvas.scale(zoom, zoom, getWidth() * .65f, getHeight() * .42f);
        super.onDraw(canvas);
        canvas.restoreToCount(checkpoint);
    }
}