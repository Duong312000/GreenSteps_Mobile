package com.greensteps.mobile.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import androidx.recyclerview.widget.RecyclerView;
import androidx.core.content.ContextCompat;
import com.greensteps.mobile.R;

/** Preserve readable results when another source is still being fetched. */
public final class LoadingSurface extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final int fill, accent;
    private ValueAnimator pulse;
    private RecyclerView list;
    private float phase = .5f;
    public LoadingSurface(Context c, AttributeSet attrs) {
        super(c, attrs);
        dp = getResources().getDisplayMetrics().density;
        fill = ContextCompat.getColor(c,R.color.gs_border_hairline);
        accent = ContextCompat.getColor(c,R.color.gs_primary);
    }
    private RecyclerView locate(View v) {
        if (v instanceof RecyclerView) return (RecyclerView) v;
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) v;
            for (int i=0;i<group.getChildCount();i++) {
                RecyclerView result = locate(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }
    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        list = locate((View)getParent());
    }
    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        stop();
        if (!visible || !Motion.enabled()) return;
        pulse = ValueAnimator.ofFloat(0,1);
        pulse.setDuration(820);
        pulse.setRepeatCount(ValueAnimator.INFINITE);
        pulse.setRepeatMode(ValueAnimator.REVERSE);
        pulse.addUpdateListener(a -> { phase = (Float)a.getAnimatedValue(); invalidate(); });
        pulse.start();
    }
    private void stop() {
        if (pulse != null) { pulse.cancel(); pulse = null; }
    }
    @Override protected void onDetachedFromWindow() {
        stop();
        list = null;
        super.onDetachedFromWindow();
    }
    private void block(Canvas canvas,float x,float y,float w,float h,float r) {
        canvas.drawRoundRect(x,y,x+w,y+h,r,r,paint);
    }
    @Override protected void onDraw(Canvas canvas) {
        canvas.scale(dp, dp);
        float width = getWidth()/dp;
        if (list != null && list.isShown() && list.getAdapter()!=null && list.getAdapter().getItemCount()>0) {
            paint.setColor(accent);
            block(canvas,phase * width * .65f,0,width*.35f,3,1.5f);
            return;
        }
        paint.setColor(fill);
        paint.setAlpha(110+(int)(phase*115));
        if (width < 100) return;
        boolean feed = getId()==R.id.pbComm || getId()==R.id.pbCommunity;
        boolean inbox = getId()==R.id.pbNotif;
        boolean coupon = getId()==R.id.pbPromo || getContext() instanceof VouchersActivity;
        float w = (width-44)/2;
        for (float y=16; y<getHeight()/dp;) {
            if (feed || inbox) {
                canvas.drawCircle(36,y+20,20,paint);
                block(canvas,68,y+3,width*.38f,13,6);
                block(canvas,68,y+25,width*.57f,10,5);
                if (feed) {
                    block(canvas,16,y+60,width-32,14,7);
                    block(canvas,0,y+90,width,width*.58f,0);
                }
                y += feed ? width*.58f+144 : 78;
            } else {
                float photo = coupon ? 48 : w * (getId()==R.id.pbSearch ? 1.2f : .86f);
                for (int i=0;i<2;i++) {
                    float x=16+i*(w+12);
                    block(canvas,x,y,w,photo,16);
                    block(canvas,x+6,y+photo+12,w*.86f,14,6);
                    block(canvas,x+6,y+photo+38,w*.55f,12,6);
                }
                y += photo+80;
            }
        }
    }
}