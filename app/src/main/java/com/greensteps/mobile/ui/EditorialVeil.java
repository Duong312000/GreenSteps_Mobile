package com.greensteps.mobile.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;

/** Soft paper light that fades at every edge, so the theme is not sliced by a rectangle. */
final class EditorialVeil extends Drawable {
    private final int paper;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    EditorialVeil(int paper){this.paper=paper;}
    @Override protected void onBoundsChange(Rect b){
        super.onBoundsChange(b);
        if(b.width()<=0||b.height()<=0)return;
        int clear=paper&0x00ffffff,opaque=clear|0xf0000000,mid=clear|0xc9000000,soft=clear|0x70000000;
        Shader h=new LinearGradient(b.left,b.top,b.right,b.top,new int[]{clear,opaque,mid,soft,clear},
                new float[]{0f,.055f,.56f,.77f,1f},Shader.TileMode.CLAMP);
        Shader v=new LinearGradient(b.left,b.top,b.left,b.bottom,new int[]{Color.TRANSPARENT,Color.WHITE,Color.WHITE,Color.TRANSPARENT},
                new float[]{0f,.12f,.84f,1f},Shader.TileMode.CLAMP);
        paint.setShader(new ComposeShader(h,v,PorterDuff.Mode.DST_IN));
    }
    @Override public void draw(@NonNull Canvas canvas){canvas.drawRect(getBounds(),paint);}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}