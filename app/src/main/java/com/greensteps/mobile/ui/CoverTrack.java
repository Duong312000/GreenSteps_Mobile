package com.greensteps.mobile.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

public final class CoverTrack extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int count = 1;
    private float page;
    private long start;
    private long duration;

    void countdown(long millis) {
        start = android.os.SystemClock.uptimeMillis();
        duration = millis;
        invalidate();
    }
    public CoverTrack(Context context, AttributeSet attrs) { super(context,attrs); }
    public void show(float position, int pages) {
        count = Math.max(1, pages);
        page = Math.max(0, Math.min(position, count - 1));
        invalidate();
    }
    @Override protected void onDraw(Canvas c) {
        float h = getHeight(), step = getWidth() / (float) count;
        paint.setColor(0x77FFFFFF);
        for (int i = 0; i < count; i++)
            c.drawRoundRect(i*step, 0, (i+1)*step-h, h, h/2, h/2, paint);
        paint.setColor(0xFFD9F99D);
        float fraction = duration > 0 ? Math.min(1f, (android.os.SystemClock.uptimeMillis() - start) / (float)duration) : 1f;
        float width = h + Math.max(0,step - 2*h) * fraction;
        c.drawRoundRect(page*step, 0, page*step+width, h, h/2, h/2, paint);
        if (fraction < 1f && isShown()) postInvalidateDelayed(64);
    }
}