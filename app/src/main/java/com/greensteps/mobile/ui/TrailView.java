package com.greensteps.mobile.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.util.AttributeSet;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.greensteps.mobile.R;

/** A small sun following a ridge, drawn in an isolated area away from the text. */
public final class TrailView extends View {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ridge = new Path();
    private final PathMeasure path = new PathMeasure();
    private final float[] point = new float[2];
    private int green;
    private int sun=0xfff2c14e;
    private ValueAnimator loop;
    private float progress = .3f;
    private boolean visible;

    public TrailView(Context context, AttributeSet attrs) {
        super(context, attrs);
        var config = getResources().getConfiguration();
        if (config.screenWidthDp < 365 || config.fontScale > 1.15f) setVisibility(GONE);
        green = ContextCompat.getColor(context, R.color.gs_primary);
        ridge.moveTo(6,29);
        ridge.cubicTo(28,28,38,1,57,14);
        ridge.cubicTo(69,22,78,10,94,8);
        path.setPath(ridge,false);
    }

    @Override public void onVisibilityAggregated(boolean shown) {
        super.onVisibilityAggregated(shown);
        visible = shown;
        sync();
    }
    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        sync();
    }
    @Override protected void onDetachedFromWindow() {
        visible = false;
        sync();
        super.onDetachedFromWindow();
    }
    private void sync() {
        if (visible && isAttachedToWindow() && hasWindowFocus() && Motion.ambientAllowed(this)) {
            if (loop != null) return;
            loop = ValueAnimator.ofFloat(.05f,.96f);
            loop.setDuration(6400);
            loop.setRepeatCount(ValueAnimator.INFINITE);
            loop.setRepeatMode(ValueAnimator.REVERSE);
            loop.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            loop.start();
        } else if (loop != null) {
            loop.cancel();
            loop = null;
        }
    }

    void setPalette(int ridge,int highlight){if(green!=ridge||sun!=highlight){green=ridge;sun=highlight;invalidate();}}
    @Override protected void onDraw(Canvas canvas) {
        int checkpoint = canvas.save();
        canvas.scale(getWidth()/100f,getHeight()/38f);
        ink.setColor(green);
        ink.setAlpha(125);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeWidth(1.7f);
        canvas.drawPath(ridge, ink);
        path.getPosTan(progress * path.getLength(),point,null);
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(sun);
        canvas.drawCircle(point[0],point[1],5.6f,ink);
        ink.setColor(green);ink.setStrokeWidth(1f);ink.setStyle(Paint.Style.STROKE);canvas.drawCircle(point[0],point[1],5.6f,ink);ink.setStyle(Paint.Style.FILL);
        ink.setColor(green);
        canvas.drawCircle(6,29,2.8f,ink);
        canvas.drawCircle(94,8,2.8f,ink);
        canvas.restoreToCount(checkpoint);
    }
}