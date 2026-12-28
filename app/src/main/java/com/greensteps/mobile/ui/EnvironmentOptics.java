package com.greensteps.mobile.ui;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;

/** Optional optical depth on the artwork layer. No text, sprites, touch, or
 * window overlay; a handful of clipped paths and cached unit light textures. */
final class EnvironmentOptics {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path ribbon=new Path();
    private final Path highlight=new Path();
    private final Matrix transform=new Matrix();
    private final RadialGradient[] gradient=new RadialGradient[6];
    private static final int[] TINT={
            0xffc7fbfa,0xffe7efff,0xfff8ffda,0xffffedaf,0xffffe1f4,0xffffcc9c};

    private RadialGradient glow(int kind){
        RadialGradient g=gradient[kind];
        if(g==null){
            int tint=TINT[kind]&0x00ffffff;
            g=new RadialGradient(0,0,1,new int[]{0xd8ffffff,0x8a000000|tint,
                    0x35000000|tint,0x00000000|tint},new float[]{0f,.24f,.59f,1f},Shader.TileMode.CLAMP);
            gradient[kind]=g;
        }
        return g;
    }

    void draw(Canvas c,Rect b,int kind,float t,int alpha){
        if(kind<0||kind>=TINT.length||b.width()<2||b.height()<2||alpha<=0)return;
        int clip=c.save();
        c.clipRect(b);
        if(kind==0)drawSea(c,b,t,alpha);
        else drawAir(c,b,kind,t,alpha);
        paint.setShader(null);paint.setAlpha(255);paint.setStyle(Paint.Style.FILL);
        c.restoreToCount(clip);
    }

    /** Caustic fragments are bent by overlapping waves, not a repeating flat
     * sinusoidal stripe. Two offset families of short filaments form sparse
     * glints only at the water edges. Existing main wave/foam remains intact. */
    private void drawSea(Canvas c,Rect b,float t,int alpha){
        float w=b.width(),h=b.height();
        for(int side=0;side<2;side++){
            float sign=side==0?1f:-1f;
            float sx=side==0?0f:1f;
            for(int j=0;j<4;j++){
                float seed=j+side*4.6f;
                float pulse=OpticalMotion.breathe(t,side+j);
                float cy=.11f+j*.075f+.028f*OpticalMotion.sin(t*.23f+seed);
                ribbon.reset();highlight.reset();
                float start=.01f+.014f*OpticalMotion.sin(seed*2.7f+t*.21f);
                float length=.15f+.045f*OpticalMotion.sin(seed*4.9f);
                for(int i=0;i<=18;i++){
                    float u=i/18f;
                    float x=sx+sign*(start+length*u);
                    float y=cy+OpticalMotion.caustic(u*.71f,seed,t)*.68f;
                    float px=b.left+x*w,py=b.top+y*h;
                    if(i==0)ribbon.moveTo(px,py);else ribbon.lineTo(px,py);
                    // Break the narrow crest at its darker nodes: no wireframe effect.
                    if(i==0||i==7||i==13)highlight.moveTo(px,py);
                    else if(i<5||(i>7&&i<12)||i>13)highlight.lineTo(px,py);
                    else highlight.moveTo(px,py);
                }
                paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(Math.max(1,w*.009f));paint.setColor(0xff66bbc7);
                paint.setAlpha(Math.round(alpha*.027f*pulse));c.drawPath(ribbon,paint);
                paint.setStrokeWidth(Math.max(1,w*.0058f));paint.setColor(0xffe2fffc);
                paint.setAlpha(Math.round(alpha*.13f*pulse));c.drawPath(ribbon,paint);
                paint.setStrokeWidth(Math.max(.8f,w*.0018f));paint.setColor(Color.WHITE);
                paint.setAlpha(Math.round(alpha*.22f*pulse));c.drawPath(highlight,paint);
            }
        }
        // Soft pools of refracted light beneath the crest.
        drawGlow(c,b,0,.035f,.22f,.23f,.105f,OpticalMotion.breathe(t,0)*.085f,alpha);
        drawGlow(c,b,0,.965f,.34f,.20f,.095f,OpticalMotion.breathe(t,4)*.075f,alpha);
    }

    private void drawAir(Canvas c,Rect b,int kind,float t,int alpha){
        // A few elliptical, softly rotated volumes of sunlight or atmosphere,
        // always centered outside or near the edge of the composition.
        for(int n=0;n<OpticalMotion.airCount(kind);n++){
            drawGlow(c,b,kind,OpticalMotion.airX(kind,n,t),OpticalMotion.airY(kind,n,t),
                    OpticalMotion.airScaleX(kind,n),OpticalMotion.airScaleY(kind,n),
                    OpticalMotion.airPower(kind,n,t),alpha,OpticalMotion.airAngle(kind,n,t));
        }
    }

    private void drawGlow(Canvas c,Rect b,int kind,float nx,float ny,float sx,float sy,float amount,int alpha){
        drawGlow(c,b,kind,nx,ny,sx,sy,amount,alpha,0f);
    }
    private void drawGlow(Canvas c,Rect b,int kind,float nx,float ny,float sx,float sy,float amount,int alpha,float angle){
        RadialGradient shader=glow(kind);
        float w=b.width(),h=b.height();
        transform.setScale(Math.max(1,w*sx),Math.max(1,h*sy));
        transform.postRotate(angle);
        transform.postTranslate(b.left+w*nx,b.top+h*ny);
        shader.setLocalMatrix(transform);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setShader(shader);
        paint.setAlpha(Math.round(alpha*Math.max(0,Math.min(kind==0?.12f:.18f,amount*OpticalMotion.edge(nx,ny)))));
        // Draw only the actual glow bounds, including rotation margin.
        float radius=Math.max(w*sx,h*sy)+2;
        float cx=b.left+w*nx,cy=b.top+h*ny;
        c.drawRect(cx-radius,cy-radius,cx+radius,cy+radius,paint);
        paint.setShader(null);
    }
}