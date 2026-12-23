package com.greensteps.mobile.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatTextView;

/** The status remains readable by TalkBack while the decorative dots move. */
public final class TypingStatus extends AppCompatTextView {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float unit;
    private ValueAnimator wave;
    private float tick;

    public TypingStatus(Context context, AttributeSet attrs) {
        super(context, attrs);
        unit = getResources().getDisplayMetrics().density;
        setPadding(Math.round(53 * unit), getPaddingTop(), getPaddingRight(), getPaddingBottom());
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        cancelWave();
        if (!visible || !Motion.enabled()) return;
        wave = ValueAnimator.ofFloat(0f, 1f);
        wave.setDuration(1150);
        wave.setInterpolator(new android.view.animation.LinearInterpolator());
        wave.setRepeatCount(ValueAnimator.INFINITE);
        wave.addUpdateListener(a -> { tick = (Float) a.getAnimatedValue(); invalidate(); });
        wave.start();
    }

    private void cancelWave() {
        if (wave != null) { wave.cancel(); wave = null; }
        tick = 0;
    }

    @Override protected void onDetachedFromWindow() {
        cancelWave();
        super.onDetachedFromWindow();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        ink.setColor(getCurrentTextColor());
        for (int i = 0; i < 3; i++) {
            float lift = Math.max(0f, (float)Math.sin(2 * Math.PI * (tick - .14 * i)));
            canvas.drawCircle((18 + 10*i)*unit, getHeight()*.5f - lift*4*unit, 3*unit, ink);
        }
    }
}