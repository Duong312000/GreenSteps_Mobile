package com.greensteps.mobile.ui;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import androidx.annotation.NonNull;
import androidx.core.graphics.ColorUtils;

/** A decorative editorial map-paper placeholder, not a substitute photo of a real place.
 * Static geometry; no clock, shader, bitmap, recurring callback or invalidation loop. */
final class CatalogPhotoPlaceholder extends Drawable {
    private static final Path CONTOURS=contours();
    private static final Path LANDSCAPE=landscape();
    private static final Path NO_PHOTO=noPhoto();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private final boolean missing;
    private final boolean dark;
    private int paper,ink,contour,medallion,alpha=255;
    private EnvironmentTheme theme;
    private final String label;

    CatalogPhotoPlaceholder(Context c,boolean missing){
        this.missing=missing;
        this.dp=c.getResources().getDisplayMetrics().density;
        this.dark=(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        this.label=missing?"Ch\u01b0a c\u00f3 \u1ea3nh":"\u0110ang t\u1ea3i \u1ea3nh";
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));paint.setTextAlign(Paint.Align.CENTER);
        setTheme(EnvironmentVisuals.last(c));
    }
    boolean isMissing(){return missing;}
    EnvironmentTheme theme(){return theme;}
    void setTheme(EnvironmentTheme next){
        if(next==theme&&paper!=0)return;
        theme=next;
        var p=EnvironmentVisuals.profile(next);
        var world=EnvironmentVisuals.world(p);
        paper=dark?ColorUtils.blendARGB(world.darkPaper(),0xff17242a,.20f):ColorUtils.blendARGB(world.paper(),p.soft(),.32f);
        ink=dark?p.accent():p.ink();
        contour=ColorUtils.blendARGB(paper,ink,dark?.20f:.16f);
        medallion=ColorUtils.blendARGB(paper,dark?Color.BLACK:Color.WHITE,dark?.12f:.70f);
        invalidateSelf();
    }
    private static Path contours(){
        Path p=new Path();
        // Offset organic survey contours, concentrated in opposite corners so the icon stays clear.
        for(int i=0;i<6;i++){
            float d=i*5.5f;
            p.moveTo(-9,-18+d);p.cubicTo(12,-8+d,28,-12+d,29,0+d);
            p.cubicTo(30,10+d,12,8+d,10,21+d);p.cubicTo(7,29+d,0,33+d,-10,36+d);
            p.moveTo(111,47+d);p.cubicTo(94,42+d,80,48+d,79,60+d);
            p.cubicTo(78,72+d,92,73+d,86,85+d);p.cubicTo(81,95+d,65,96+d,58,109+d);
        }
        return p;
    }
    private static Path landscape(){
        Path p=new Path();
        p.moveTo(39,53);p.lineTo(46,45);p.lineTo(51,50);p.lineTo(55,46);p.lineTo(61,53);
        return p;
    }
    private static Path noPhoto(){
        Path p=new Path();p.moveTo(40,62);p.lineTo(60,42);return p;
    }
    private void color(int value){paint.setColor(value);paint.setAlpha(Math.round(Color.alpha(value)*alpha/255f));}
    @Override public void draw(@NonNull Canvas c){
        Rect b=getBounds();if(b.isEmpty())return;
        float w=b.width(),h=b.height(),size=Math.min(w,h);
        if(size<=0)return;
        paint.setStyle(Paint.Style.FILL);color(paper);c.drawRect(b,paint);
        int save=c.save();
        c.clipRect(b);c.translate(b.exactCenterX()-size*.5f,b.exactCenterY()-size*.5f);
        c.scale(size/100f,size/100f);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.55f);color(contour);c.drawPath(CONTOURS,paint);
        boolean wide=size>=120*dp;
        // Move icon a little above the caption on full cards. Compact list rows simply use the symbol.
        if(wide)c.translate(0,-7);
        paint.setStyle(Paint.Style.FILL);color(medallion);c.drawCircle(50,50,18,paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(.85f);color(contour);c.drawCircle(50,50,18,paint);
        color(ink);paint.setStrokeWidth(1.25f);
        c.drawRoundRect(38,41,62,57,2.5f,2.5f,paint);
        c.drawPath(LANDSCAPE,paint);c.drawCircle(55.5f,44.5f,1.4f,paint);
        if(missing){
            // A small slash is confined to the symbol, not placed over the whole card.
            paint.setStrokeWidth(3.1f);color(medallion);c.drawPath(NO_PHOTO,paint);
            paint.setStrokeWidth(1.45f);color(ink);c.drawPath(NO_PHOTO,paint);
        }
        if(wide){
            c.translate(0,7);
            paint.setStyle(Paint.Style.FILL);paint.setTextSize(Math.max(6.1f,Math.min(8.3f,1100f*dp/size)));
            color(ink);c.drawText(label,50,70,paint);
        }
        c.restoreToCount(save);
    }
    @Override public void setAlpha(int a){alpha=Math.max(0,Math.min(255,a));invalidateSelf();}
    @Override public int getAlpha(){return alpha;}
    @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
