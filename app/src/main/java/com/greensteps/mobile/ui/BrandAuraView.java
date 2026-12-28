package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.RequiresApi;

/** Short GPU brand reveal: sparks converge through a luminous, soft-edged field. */
public final class BrandAuraView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private long start;
    private Object renderer;
    public BrandAuraView(Context c,AttributeSet a){super(c,a);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);}
    public void play(){if(Motion.ambientAllowed(this)){start=SystemClock.uptimeMillis();invalidate();}}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(start==0||!isShown()||!Motion.ambientAllowed(this))return;
        float phase=(SystemClock.uptimeMillis()-start)/920f;if(phase>=1){start=0;return;}
        boolean rendered=false;
        if(Build.VERSION.SDK_INT>=33&&canvas.isHardwareAccelerated()){
            try{if(renderer==null)renderer=new Api33();((Api33)renderer).draw(canvas,getWidth(),getHeight(),phase);rendered=true;}catch(RuntimeException ignored){}
        }
        if(!rendered){
            float radius=Math.max(1,getWidth()*.5f);int alpha=Math.round(65*(1f-phase));
            paint.setShader(new RadialGradient(getWidth()/2f,getHeight()/2f,radius,new int[]{(alpha<<24)|0xe8ce88,0x00e8ce88},null,Shader.TileMode.CLAMP));canvas.drawRect(0,0,getWidth(),getHeight(),paint);paint.setShader(null);
        }
        postInvalidateOnAnimation();
    }

    @RequiresApi(33) private static final class Api33 {
        final android.graphics.RuntimeShader shader=new android.graphics.RuntimeShader(
            "uniform float2 size; uniform float phase; float hash(float n){return fract(sin(n*127.1)*43758.54);} half4 main(float2 p){float2 q=(p-size*.5)/min(size.x,size.y);float r=length(q);float e=1.-phase;float field=0.; for(int i=0;i<22;i++){float fi=float(i)+1.;float angle=hash(fi)*6.28319+phase*.5;float distance=(.24+hash(fi+3.)*.26)*pow(e,.74)+.06;float2 point=float2(cos(angle),sin(angle))*distance;float2 t=q-point;float2 direction=float2(cos(angle),sin(angle));float trail=dot(t,direction);float trans=dot(t,float2(-direction.y,direction.x));field+=exp(-trans*trans*2200.-trail*trail*380.)*(.4+hash(fi+12.)*.6);}float ring=exp(-pow((r-(.28-.17*phase))*32.,2.))*.24;float flash=exp(-pow(r*5.,2.))*sin(phase*3.14159)*.45;float a=clamp((field*.36+ring+flash)*pow(e,.7),0.,.72);return half4(half3(float3(1.,.87,.53)*a),half(a));}");
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        void draw(Canvas c,float w,float h,float phase){shader.setFloatUniform("size",w,h);shader.setFloatUniform("phase",phase);paint.setShader(shader);c.drawRect(0,0,w,h,paint);}
    }
}
