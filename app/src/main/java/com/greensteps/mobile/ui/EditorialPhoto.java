package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.*;
import android.util.AttributeSet;
import androidx.appcompat.widget.AppCompatImageView;

/** An editorial photograph that dissolves into the surrounding scene, not a separate dark card. */
public final class EditorialPhoto extends AppCompatImageView {
    private final Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader horizontal, vertical;
    public EditorialPhoto(Context context, AttributeSet attrs) { super(context, attrs); }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh) {
        super.onSizeChanged(w,h,oldw,oldh);
        if(w<=0||h<=0)return;
        horizontal=new LinearGradient(0,0,w,0,new int[]{Color.TRANSPARENT,0xAAFFFFFF,Color.WHITE,Color.WHITE,Color.TRANSPARENT},
                new float[]{0f,.30f,.49f,.82f,1f},Shader.TileMode.CLAMP);
        vertical=new LinearGradient(0,0,0,h,new int[]{Color.TRANSPARENT,Color.WHITE,Color.WHITE,Color.TRANSPARENT},
                new float[]{0f,.14f,.78f,1f},Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas canvas) {
        if(horizontal==null||vertical==null){super.onDraw(canvas);return;}
        int layer=canvas.saveLayer(0,0,getWidth(),getHeight(),null);
        super.onDraw(canvas);
        mask.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        mask.setShader(horizontal);canvas.drawRect(0,0,getWidth(),getHeight(),mask);
        mask.setShader(vertical);canvas.drawRect(0,0,getWidth(),getHeight(),mask);
        mask.setShader(null);mask.setXfermode(null);
        canvas.restoreToCount(layer);
    }
}