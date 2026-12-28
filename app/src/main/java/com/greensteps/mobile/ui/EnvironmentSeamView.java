package com.greensteps.mobile.ui;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

/** Shoreline between the atmospheric chrome and the raised content surface.
 * This decoration occupies its own noninteractive layer; it cannot obscure a control. */
public final class EnvironmentSeamView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final long start=SystemClock.uptimeMillis();
    private Object runtime;private boolean failed;
    private EnvironmentVisuals.Profile current=EnvironmentVisuals.profile(EnvironmentTheme.FOREST);
    void theme(EnvironmentVisuals.Profile p){if(current!=p){current=p;invalidate();}}
    public EnvironmentSeamView(Context c,@Nullable AttributeSet a){super(c,a);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);setFocusable(false);}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);int w=getWidth(),h=getHeight();if(w<1||h<1)return;
        boolean animate=Motion.ambientAllowed(this)&&isShown()&&hasWindowFocus();float t=animate?(SystemClock.uptimeMillis()-start)/1000f:0f;
        if(Build.VERSION.SDK_INT>=33&&c.isHardwareAccelerated()&&!failed){
            try{if(runtime==null)runtime=new Api33();((Api33)runtime).draw(c,paint,w,h,t,current);}
            catch(RuntimeException e){runtime=null;failed=true;android.util.Log.w("GreenStepsWorld","Environment seam fallback",e);}
        }
        if(runtime==null||failed||!c.isHardwareAccelerated()){
            paint.setColor(EnvironmentVisuals.world(current).indicator());path.reset();path.moveTo(0,0);path.lineTo(w,0);path.lineTo(w,h*.5f);
            for(int i=64;i>=0;i--){float x=i*w/64f;float y=h*(.52f+.16f*(float)Math.sin(i*.12f+t*1.5f));path.lineTo(x,y);}
            path.close();c.drawPath(path,paint);
        }
        if(animate)postInvalidateDelayed(33);
    }
    @androidx.annotation.RequiresApi(33)
    private static final class Api33{
        final RuntimeShader shader=new RuntimeShader(
            "uniform float2 size;uniform float time;uniform float kind;uniform float3 deep;uniform float3 mid;uniform float3 accent;"+
            "float hash(float2 p){return fract(sin(dot(p,float2(127.1,311.7)))*43758.5453);}"+
            "float peak(float x,float n){return abs(fract(x*n+.5)-.5)*2.;}"+
            "half4 main(float2 p){float2 uv=p/size;float x=uv.x,y=uv.y;float t=time;float alpha=0.;float3 col=deep;"+
            "if(kind<.5){float back=.31+.17*sin(x*10.5-t*1.20)+.06*sin(x*23.+t*.8);float front=.57+.23*sin(x*13.2-t*1.6)+.055*sin(x*33.+t*1.05);float db=y-back,df=y-front;float fill=1.-smoothstep(-.015,.022,df);float wake=exp(-pow(abs(db*15.),2.));float foam=exp(-pow(abs(df*13.),2.));float crest=exp(-pow(abs((df+.028)*28.),2.));float bubbles=pow(max(0.,sin(x*103.+t*3.2+sin(y*10.)*2.)),6.)*foam;float under=1.-smoothstep(-.30,-.02,df);col=mix(mid,deep,under*.70);col+=float3(.04,.17,.18)*wake;col=mix(col,float3(.91,1.,.98),clamp(foam*.66+crest*.30+bubbles*.11,0.,1.));alpha=max(fill,foam*.91);float2 spray=uv*float2(45.,5.)+float2(-t*.6,0.);float drop=exp(-length(fract(spray)-.5)*12.)*step(.77,hash(floor(spray)))*exp(-pow(abs((df-.10)*8.),2.));col=mix(col,float3(.89,1.,.99),drop);alpha=max(alpha,drop*.82);}"+
            "else if(kind<1.5){float ridge0=.34+.17*peak(x+.03,5.)+.09*peak(x+.11,13.);float ridge1=.60+.21*peak(x+.18,4.)+.075*peak(x,11.);float a=1.-smoothstep(-.015,.045,y-ridge0);float b=1.-smoothstep(-.015,.035,y-ridge1);float fog=exp(-pow(abs((y-.58-.09*sin(x*12.-t*.7))*6.),2.));col=mix(mid,deep,b*.81);col=mix(col,accent,fog*.39);alpha=max(a*.8,b);alpha=max(alpha,fog*.16);}"+
            "else if(kind<2.5){float2 q=uv*float2(13.,2.4)+float2(sin(t*.5)*.25,0.);float2 id=floor(q);float2 v=fract(q)-float2(.5,.37+.18*hash(id));float angle=(hash(id)-.5)*2.+sin(t+hash(id)*6.)*.32;float2 r=float2(v.x*cos(angle)-v.y*sin(angle),v.x*sin(angle)+v.y*cos(angle));float leaf=1.-smoothstep(.76,1.,length(r/float2(.48,.17)));float base=1.-smoothstep(.23,.46,y+.085*sin(x*13.+t*.75));float vein=exp(-r.y*r.y*670.)*leaf;col=mix(deep,mid,leaf*.87);col=mix(col,accent,vein*.55);alpha=max(base,max(leaf*.98,vein*.30));}"+
            "else if(kind<3.5){float edge=.44+.11*sin(x*11.+t*.65)+.05*sin(x*28.-t*.7);float b=1.-smoothstep(-.016,.050,y-edge);float path=exp(-pow(abs((y-edge+.05)*17.),2.));float stalk=pow(max(0.,cos(x*133.+sin(y*6.+t*1.7)*1.5)),12.)*(1.-smoothstep(.57,.94,y));float grain=pow(max(0.,cos(x*133.+sin(y*6.+t*1.7)*1.5+y*18.)),20.)*stalk;col=mix(deep,mid,b*.48);col=mix(col,accent,clamp(path*.63+grain*.62,0.,1.));alpha=max(b,stalk*.69*smoothstep(.12,.42,y));}"+
            "else if(kind<4.5){float edge=.31+.11*sin(x*12.+t*.43);float b=1.-smoothstep(-.01,.035,y-edge);float2 q=uv*float2(12.,3.0)+float2(-t*.17,-t*.26);float2 id=floor(q),v=fract(q)-float2(.23+.54*hash(id),.23+.54*hash(id+4.));float a0=hash(id)*6.28+t*.44;float2 w=float2(v.x*cos(a0)-v.y*sin(a0),v.x*sin(a0)+v.y*cos(a0));float petal=1.-smoothstep(.75,1.,length(w/float2(.30,.15)));float gl=exp(-dot(w,w)*75.);col=mix(deep,accent,clamp(petal*.82+gl*.11,0.,1.));alpha=max(b,petal*.88*step(.25,hash(id+5.)));}"+
            "else {float edge=.40+.10*step(.48,fract(x*8.));float b=1.-smoothstep(-.025,.045,y-edge);float tile=exp(-pow(abs((abs(fract(x*20.)-.5)-.34)*24.),2.));float gold=exp(-pow(abs((y-edge)*17.),2.));float lantern=exp(-pow(abs((fract(x*5.+.5)-.5)*6.),2.))*exp(-pow(abs((y-.53)*4.4),2.));float pulse=.78+.22*sin(t*.8+x*10.);col=mix(deep,mid,b*.5);col=mix(col,accent,clamp(gold*.72+tile*.29*b+lantern*.35*pulse,0.,1.));alpha=max(b,lantern*.34);}"+
            "return half4(half3(clamp(col,0.,1.)*alpha),half(clamp(alpha,0.,1.)));}");
        void draw(Canvas c,Paint p,int w,int h,float t,EnvironmentVisuals.Profile profile){EnvironmentVisuals.World palette=EnvironmentVisuals.world(profile);shader.setFloatUniform("kind",(float)profile.pattern());shader.setFloatUniform("deep",EnvironmentVisuals.rgb(palette.nav()));shader.setFloatUniform("mid",EnvironmentVisuals.rgb(palette.indicator()));shader.setFloatUniform("accent",EnvironmentVisuals.rgb(palette.text()));shader.setFloatUniform("size",w,h);shader.setFloatUniform("time",t);p.setShader(shader);c.drawRect(0,0,w,h,p);p.setShader(null);}
    }
}
