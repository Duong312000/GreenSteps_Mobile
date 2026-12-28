package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;

/** Only the banner's photographic background and cinematic scrim are feathered into the real theme below.
 * The logo, labels, search and shortcuts are drawn normally and remain fully opaque, clickable and scroll anchored. */
public final class BannerBlendLayout extends FrameLayout {
    private final Paint matte=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect clip=new Rect();
    private float fadeTop;
    private final Paint haze=new Paint(Paint.ANTI_ALIAS_FLAG);
    private Shader seaHaze,forestHaze;
    private int hazePrevious=-1,hazeNext=-1;
    private float hazeFraction=1f;

    void setSeamBlend(int previous,int next,float fraction){
        float f=Math.max(0f,Math.min(1f,fraction));
        if(hazePrevious==previous&&hazeNext==next&&hazeFraction==f)return;
        hazePrevious=previous;hazeNext=next;hazeFraction=f;invalidate();
    }
    private Shader hazeGradient(int pattern,int h,boolean night){
        int[] colors=BannerSeamHaze.colors(pattern,night);
        return colors==null||h<=fadeTop?null:new LinearGradient(0,fadeTop,0,h,colors,BannerSeamHaze.STOPS,Shader.TileMode.CLAMP);
    }
    private void drawHaze(Canvas canvas,int pattern,float opacity){
        Shader shader=pattern==0?seaHaze:pattern==2?forestHaze:null;
        if(shader==null||opacity<=0f)return;
        haze.setShader(shader);haze.setAlpha(Math.round(255f*opacity));
        canvas.drawRect(0,fadeTop,getWidth(),getHeight(),haze);
        haze.setShader(null);haze.setAlpha(255);
    }
    public BannerBlendLayout(Context context,@Nullable AttributeSet attrs){super(context,attrs);matte.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        float fade=Math.min(h,getResources().getDimensionPixelSize(R.dimen.gs_banner_blend_depth));
        fadeTop=h-fade;
        // A gradual, symmetric ease between the real overlapping images. Keep the
        // upper shortcut label area opaque and feather only photographed pixels.
        if(fade>0)matte.setShader(new LinearGradient(0,fadeTop,0,h,
            new int[]{Color.BLACK,0xf1000000,0xb8000000,0x80000000,0x47000000,0x16000000,Color.TRANSPARENT},
            new float[]{0f,.18f,.35f,.5f,.65f,.82f,1f},Shader.TileMode.CLAMP));
        boolean night=(getResources().getConfiguration().uiMode&android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                ==android.content.res.Configuration.UI_MODE_NIGHT_YES;
        seaHaze=hazeGradient(0,h,night);forestHaze=hazeGradient(2,h,night);
    }
    @Override protected void dispatchDraw(@NonNull Canvas canvas){
        if(getChildCount()<3||getWidth()==0||getHeight()==0){super.dispatchDraw(canvas);return;}
        if(!canvas.getClipBounds(clip))return;
        long time=getDrawingTime();
        // The first two fixed children are the independent hero photo and its dark legibility scrim.
        // Restrict the compositing layer to the transition band instead of the
        // whole tall banner (less fill-rate and temporary GPU memory on weak phones).
        if(clip.top<fadeTop){
            int opaque=canvas.save();
            canvas.clipRect(clip.left,clip.top,clip.right,Math.min(clip.bottom,fadeTop));
            drawBackdrop(canvas,time);
            canvas.restoreToCount(opaque);
        }
        if(clip.bottom>fadeTop){
            float top=Math.max(clip.top,fadeTop);
            int cropped=canvas.save();canvas.clipRect(clip.left,top,clip.right,clip.bottom);
            int layer=canvas.saveLayer(clip.left,top,clip.right,clip.bottom,null);
            drawBackdrop(canvas,time);
            canvas.drawRect(0,fadeTop,getWidth(),getHeight(),matte);
            canvas.restoreToCount(layer);
            // Haze sits above the two photographic layers but below all text,
            // buttons and navigation. Reuse the existing palette transition.
            if(hazePrevious==hazeNext)drawHaze(canvas,hazeNext,1f);
            else{drawHaze(canvas,hazePrevious,1f-hazeFraction);drawHaze(canvas,hazeNext,hazeFraction);}
            canvas.restoreToCount(cropped);
        }
        // Never fade or displace the interaction layer above the artwork.
        for(int i=2;i<getChildCount();i++){View child=getChildAt(i);if(child.getVisibility()==VISIBLE)drawChild(canvas,child,time);}
    }
    private void drawBackdrop(Canvas canvas,long time){
        canvas.drawColor(0xff10251d);
        for(int i=0;i<2;i++){
            View child=getChildAt(i);
            if(child.getVisibility()==VISIBLE)drawChild(canvas,child,time);
        }
    }
}
