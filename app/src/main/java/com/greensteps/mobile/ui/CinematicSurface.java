package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.RequiresApi;

/**
 * A real-time cinematic photo surface, not a stack of moving decorative shapes.
 * On Android 13+, an AGSL fragment shader composes a real destination photo with
 * layered moving volumetric haze, soft directional light, highlight bloom,
 * lenticular film texture and depth-separated airborne sparks.
 * The view never intercepts touch and renders only while its owner is visible.
 */
public final class CinematicSurface extends View {
    private final AmbientFramePacer pacer=new AmbientFramePacer();
    private static final long FADE_MS=850L;
    private static final int MAX_PHOTO=1440;
    private static final java.util.concurrent.Executor SHADER_IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.concurrent.Executor PHOTO_IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final android.util.LruCache<Integer,Bitmap> PHOTO_CACHE=new android.util.LruCache<Integer,Bitmap>(24*1024){
        @Override protected int sizeOf(Integer k,Bitmap b){return Math.max(1,b.getAllocationByteCount()/1024);}
    };
    private final Paint fallback=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint overlay=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF sourceRect=new RectF();
    private Bitmap current, previous;
    private int resourceId,requestedId,sceneGeneration;
    private long themeChangeAt;
    private boolean preserveBannerGrade;
    private EnvironmentTheme environment=EnvironmentTheme.FOREST;
    private long start, changeAt, pauseAt;
    private boolean visible, active=true, ready;
    private float scrollDepth;
    private int exposedHeight = Integer.MAX_VALUE;
    private Object gpu;
    private boolean gpuFailed,gpuPreparing;

    public CinematicSurface(Context context){this(context,null);}
    public CinematicSurface(Context context,AttributeSet attrs){
        super(context,attrs);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
        start=SystemClock.uptimeMillis();
    }

    /** A full environment scene for login/splash; distinct from destination banners. */
    public void showTheme(EnvironmentTheme theme){
        if(theme==null)theme=EnvironmentTheme.FOREST;
        applyEnvironmentPalette(theme,false);
        setScene(EnvironmentVisuals.profile(theme).image());
    }

    /** Change the environmental VFX and palette only, never the banner photograph. */
    public void applyEnvironmentPalette(EnvironmentTheme theme,boolean preservePhoto){
        if(theme==null)theme=EnvironmentTheme.FOREST;
        if(environment==theme&&preserveBannerGrade==preservePhoto)return;
        themeChangeAt=SystemClock.uptimeMillis();
        environment=theme;preserveBannerGrade=preservePhoto;
        if(Build.VERSION.SDK_INT>=33&&gpu!=null&&!gpuFailed){
            try{((Api33)gpu).theme(profileForSurface(),preserveBannerGrade);}catch(RuntimeException e){gpuFailed=true;gpu=null;}
        }
        invalidate();
    }

    private EnvironmentVisuals.Profile profileForSurface(){return preserveBannerGrade?EnvironmentVisuals.bannerProfile():EnvironmentVisuals.profile(environment);}
    public void setBannerScene(int resource){
        if(!preserveBannerGrade)applyEnvironmentPalette(EnvironmentTheme.FOREST,true);
        setScene(resource);
    }

    /** Decode off the UI thread and reject stale responses during rapid swipes. */
    public void setScene(int resource) {
        if(resource==0||resource==requestedId)return;
        requestedId=resource;
        int generation=++sceneGeneration;
        Bitmap cached=PHOTO_CACHE.get(resource);
        if(cached!=null){installPhoto(resource,generation,cached);return;}
        android.content.res.Resources resources=getResources();
        java.lang.ref.WeakReference<CinematicSurface> target=new java.lang.ref.WeakReference<>(this);
        PHOTO_IO.execute(()->{
            Bitmap next=PHOTO_CACHE.get(resource);
            if(next==null) {
                try{
                    BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
                    BitmapFactory.decodeResource(resources,resource,bounds);
                    BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=1;
                    while(Math.max(bounds.outWidth,bounds.outHeight)/options.inSampleSize>MAX_PHOTO*1.5f)options.inSampleSize*=2;
                    options.inPreferredConfig=Bitmap.Config.ARGB_8888;
                    next=BitmapFactory.decodeResource(resources,resource,options);
                    if(next!=null)PHOTO_CACHE.put(resource,next);
                }catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsCinema","Destination image could not be decoded",e);}
            }
            CinematicSurface surface=target.get();if(surface==null)return;
            final Bitmap resolved=next;
            surface.post(()->{
                CinematicSurface view=target.get();
                if(view==null||view.sceneGeneration!=generation)return;
                if(resolved==null){view.requestedId=view.resourceId;view.invalidate();return;}
                view.installPhoto(resource,generation,resolved);
            });
        });
    }

    private void installPhoto(int resource,int generation,Bitmap next){
        if(generation!=sceneGeneration||next==null)return;
        previous=current;current=next;resourceId=resource;changeAt=SystemClock.uptimeMillis();
        if(Build.VERSION.SDK_INT>=33&&!gpuFailed){
            if(gpu!=null)updateShaderImages();
        }
        invalidate();
    }

    // RuntimeShader compiles AGSL at construction. Create it away from input/layout work;
    // all uniforms and drawing remain confined to the UI thread after publication.
    private void prepareShader(){
        if(gpuPreparing)return;
        gpuPreparing=true;
        java.lang.ref.WeakReference<CinematicSurface> ref=new java.lang.ref.WeakReference<>(this);
        SHADER_IO.execute(()->{
            Object shader=null;
            try{shader=new Api33();}catch(RuntimeException e){android.util.Log.w("GreenStepsCinema","AGSL unavailable; using photo compositor",e);}
            final Object prepared=shader;
            CinematicSurface view=ref.get();if(view==null)return;
            view.post(()->{
                CinematicSurface target=ref.get();if(target==null)return;
                target.gpuPreparing=false;
                if(prepared==null){target.gpuFailed=true;return;}
                target.gpu=prepared;target.updateShaderImages();target.invalidate();
            });
        });
    }
    private void updateShaderImages(){
        if(current==null||gpu==null)return;
        try{
            ((Api33)gpu).images(current,previous==null?current:previous,preserveBannerGrade?(resourceId==com.greensteps.mobile.R.drawable.gs_coast||resourceId==com.greensteps.mobile.R.drawable.gs_dalat):environment==EnvironmentTheme.SEA);
            ((Api33)gpu).theme(profileForSurface(),preserveBannerGrade);
        }catch(RuntimeException e){gpuFailed=true;gpu=null;android.util.Log.w("GreenStepsCinema","AGSL unavailable; using photo compositor",e);}
    }

    public void setActive(boolean value){
        if(active==value)return;
        active=value;sync();
    }

    /** The scene is full-screen, but do not shade pixels already covered by the opaque feed. */
    public void setExposedHeight(int pixels){
        int next=Math.max(0,pixels);
        if(next==exposedHeight)return;
        exposedHeight=next;invalidate();
    }

    public void setScrollDepth(float value){
        float next=Math.max(0f,Math.min(1f,value));
        if(Math.abs(scrollDepth-next)<.015f)return;
        scrollDepth=next;invalidate();
    }

    private boolean animateNow(){
        return active&&exposedHeight>0&&visible&&hasWindowFocus()&&isAttachedToWindow()&&Motion.ambientAllowed(this)&&!WavePageContainer.windowRevealing(this);
    }
    private void sync(){
        long now=SystemClock.uptimeMillis();
        if(animateNow()){
            if(pauseAt>0){start+=now-pauseAt;pauseAt=0;}
            invalidate();
        }else if(pauseAt==0){pauseAt=now;invalidate();}
    }

    @Override public void onVisibilityAggregated(boolean shown){super.onVisibilityAggregated(shown);visible=shown;sync();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);sync();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();visible=isShown();sync();}
    @Override protected void onDetachedFromWindow(){visible=false;sync();super.onDetachedFromWindow();}
    @Override public boolean onTouchEvent(android.view.MotionEvent event){return false;}

    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(current==null||getWidth()==0||getHeight()==0){canvas.drawColor(0xff10251d);return;}
        if(exposedHeight<=0)return;
        int clip=canvas.save();canvas.clipRect(0,0,getWidth(),Math.min(getHeight(),exposedHeight));
        long now=SystemClock.uptimeMillis();
        boolean ambient=Motion.ambientAllowed(this);
        boolean yielding=ambient&&WavePageContainer.windowRevealing(this);
        boolean running=active&&exposedHeight>0&&visible&&hasWindowFocus()&&isAttachedToWindow()&&ambient&&!yielding;
        if(running&&pauseAt>0){start+=now-pauseAt;pauseAt=0;}
        if(!running&&pauseAt==0)pauseAt=now;
        long time=running?now:pauseAt;
        float seconds=(time-start)/1000f;
        float fade=previous==null?1f:(ambient?Math.min(1f,(now-changeAt)/(float)FADE_MS):1f);
        fade=fade*fade*(3f-2f*fade);
        float themeFade=!ambient||themeChangeAt==0?1f:Math.min(1f,(now-themeChangeAt)/(float)FADE_MS);
        themeFade=themeFade*themeFade*(3f-2f*themeFade);
        long frameDelay=running?pacer.nextDelay(now,Motion.balanced(this)):33L; boolean detailed=(running&&frameDelay<100L)||(yielding&&gpu!=null); boolean rendered=false;
        if(Build.VERSION.SDK_INT>=33&&detailed&&!gpuFailed&&gpu==null&&canvas.isHardwareAccelerated())prepareShader();
        if(Build.VERSION.SDK_INT>=33 && detailed && gpu!=null && !gpuFailed && canvas.isHardwareAccelerated()){
            try {
                ((Api33)gpu).draw(canvas,getWidth(),getHeight(),seconds,fade,themeFade,scrollDepth);
                rendered=true;if(!ready){ready=true;android.util.Log.i("GreenStepsCinema","RuntimeShader photo compositor rendered");}
            }catch(RuntimeException e){gpuFailed=true;gpu=null;android.util.Log.w("GreenStepsCinema","GPU surface disabled; compatibility compositor active",e);}
        }
        if(!rendered)drawFallback(canvas,seconds,fade);
        canvas.restoreToCount(clip);
        if(running)postInvalidateDelayed(frameDelay);
        else {pacer.pause();if(!yielding&&(fade<1f||themeFade<1f))postInvalidateDelayed(33L);}
    }

    private void drawFallback(Canvas c,float seconds,float fade){
        c.drawColor(0xff10251d);
        if(previous!=null&&fade<1f)drawPhoto(c,previous,seconds,255);
        drawPhoto(c,current,seconds,Math.round(fade*255));
        float w=getWidth(),h=getHeight();
        overlay.setShader(new LinearGradient(0,0,w*.3f,h,
                new int[]{0x28071c15,0x00000000,0x2f000000|(profileForSurface().ink()&0x00ffffff),0x880b211b},new float[]{0,.36f,.8f,1},Shader.TileMode.CLAMP));
        c.drawRect(0,0,w,h,overlay);
        overlay.setShader(null);
    }
    private void drawPhoto(Canvas c,Bitmap photo,float sec,int alpha){
        float w=getWidth(),h=getHeight(),scale=Math.max(w/photo.getWidth(),h/photo.getHeight())*(1.04f+.022f*(float)Math.sin(sec*.20));
        float dw=photo.getWidth()*scale,dh=photo.getHeight()*scale;
        float dx=(w-dw)*.5f+(float)Math.sin(sec*.15)*w*.012f;
        float dy=(h-dh)*.5f+(float)Math.cos(sec*.17)*h*.009f+scrollDepth*h*.035f;
        sourceRect.set(dx,dy,dx+dw,dy+dh);
        fallback.setAlpha(alpha);
        c.drawBitmap(photo,null,sourceRect,fallback);
    }

    @RequiresApi(33)
    private static final class Api33 {
        // Coordinates are pixels. Sampling the photo itself creates a fully animated
        // backdrop, while noise layers move at different apparent depths.
        private static final String CODE =
                "uniform shader scene; uniform shader prior; uniform float2 size; uniform float2 imageSize; uniform float2 priorSize; uniform float t; uniform float blend; uniform float depth; uniform float water; uniform float kind; uniform float oldKind; uniform float themeBlend; uniform float bannerGrade; uniform float3 accent; uniform float3 tone; uniform float3 atmosphere;\n"+
                "float hash(float2 p){float3 q=fract(float3(p.x,p.y,p.x)*.1031);q+=dot(q,q.yzx+33.33);return fract((q.x+q.y)*q.z);}\n"+
                "float noise(float2 p){float2 i=floor(p),f=fract(p); float2 u=f*f*(3.0-2.0*f); return mix(mix(hash(i),hash(i+float2(1,0)),u.x),mix(hash(i+float2(0,1)),hash(i+1.0),u.x),u.y);}\n"+
                "float fbm(float2 p){float v=0.0;float a=.5; for(int i=0;i<3;i++){v+=a*noise(p);p=p*2.03+float2(7.13,3.17);a*=.48;}return v;}\n"+
                "float2 coord(float2 p,float2 tex,float time){float cover=max(size.x/tex.x,size.y/tex.y);float zoom=1.055+.016*sin(time*.19);float2 drift=float2(sin(time*.13)*.014,cos(time*.17)*.012+depth*.026)*size;return clamp((p-size*.5-drift)/(cover*zoom)+tex*.5,float2(0),tex-1.0);}\n"+
                "float sparkle(float2 uv,float time,float scale,float speed){float2 p=uv*scale+float2(time*speed,-time*speed*.7);float2 id=floor(p);float2 fp=fract(p);float n=hash(id);float2 center=float2(.15+.7*n,.15+.7*hash(id+12.8));float d=length(fp-center);float life=.55+.45*sin(time*(.55+n)+n*31.);return exp(-d*d*(115.+n*90.))*life*step(.79,n);}\n"+
                "float contour(float x){return exp(-pow(abs((fract(x)-.5)*16.),2.));}\n"+
                "float motif(float2 uv,float time,float themeKind){if(themeKind<0.)return 0.;float u=0.;if(themeKind<.5){u=contour(uv.y*15.+sin(uv.x*8.-time*.34)*.8);}else if(themeKind<1.5){u=contour((length((uv-float2(.78,.24))*float2(1.1,.7))+noise(uv*3.)*.13)*26.);}else if(themeKind<2.5){float2 v=uv*float2(9.,9.);u=exp(-pow(abs((abs(fract(v.x)-.5)-abs(fract(v.y+sin(v.x)*.18)-.5)) *17.),2.));}else if(themeKind<3.5){u=contour((uv.y+uv.x*.22+sin(uv.x*6.-time*.23)*.025)*22.);}else if(themeKind<4.5){float2 q=fract(uv*5.)-.5;float r=length(q);float petal=.20+.095*cos(atan(q.y,q.x)*5.);u=exp(-pow(abs((r-petal)*38.),2.));}else{float2 q=abs(fract(uv*8.)-.5);u=exp(-pow(abs((q.x+q.y-.37)*35.),2.));}float border=(1.-smoothstep(.05,.24,uv.x))+smoothstep(.73,.96,uv.x);return u*clamp(border,0.,1.)*.12;}\n"+
                "float petals(float2 uv,float time){float2 v=uv*float2(11.,14.)+float2(-time*.12,-time*.25);float2 id=floor(v),q=fract(v)-float2(hash(id)*.6+.2,hash(id+7.)*.6+.2);float a=hash(id)*6.28+time*.45;float2 w=float2(q.x*cos(a)-q.y*sin(a),q.x*sin(a)+q.y*cos(a));return exp(-w.x*w.x*180.-w.y*w.y*550.)*step(.76,hash(id+3.));}\n"+
                "half4 main(float2 frag){float2 uv=frag/size;float2 a=coord(frag,imageSize,t);float2 b=coord(frag,priorSize,t);float waterMask=water*(1.-bannerGrade*.90)*smoothstep(.64,.91,a.y/imageSize.y);float ripple=sin(a.y*.15+t*1.7+sin(a.x*.027-t*.61)*1.1)+.46*sin(a.y*.29-t*2.2);a.x+=waterMask*ripple*1.6;half3 c=mix(prior.eval(b).rgb,scene.eval(a).rgb,half(blend));\n"+
                "float lum=dot(float3(c),float3(.2126,.7152,.0722));float2 delta=float2(7.0+size.x*.001,7.0+size.y*.001);half3 blur=(scene.eval(a+delta).rgb+scene.eval(a-delta).rgb+scene.eval(a+float2(delta.x,-delta.y)).rgb+scene.eval(a+float2(-delta.x,delta.y)).rgb)*.25;\n"+
                "float hi=smoothstep(.65,.99,dot(float3(blur),float3(.2126,.7152,.0722)));float bloom=hi*.15;\n"+
                "float fog1=fbm(uv*float2(2.9,4.8)+float2(-t*.055,t*.018));float fog2=fbm(uv*float2(6.1,7.5)+float2(t*.028,-t*.021));float mist=smoothstep(.34,.78,fog1*.74+fog2*.26)*(.12+.12*smoothstep(.35,.9,uv.y));\n"+
                "float2 light=uv-float2(.83+.07*sin(t*.14),-.08);float beam=exp(-pow(abs((light.x+light.y*.54)*3.1),2.))*max(0.,1.-light.y*.80);float ray=pow(max(0.,sin((atan(light.y,light.x)+t*.016)*16.+2.2*noise(uv*4.))),4.)*.23;float glow=beam*(.11+ray*.24);\n"+
                "float sparks=sparkle(uv,t,17.,.14)*.30+sparkle(uv,t,29.,.075)*.12;float edge=smoothstep(.23,.77,length((uv-float2(.52,.42))*float2(.87,1.0)));\n"+
                "float3 color=float3(c);color=mix(color,float3(lum),.13);color*=mix(tone,float3(.98,1.0,.98),bannerGrade*.78);float flower=kind>3.5&&kind<4.5?petals(uv,t)*.22:0.;color+=accent*(glow+bloom*.42+sparks+(mix(motif(uv,t,oldKind),motif(uv,t,kind),themeBlend)+flower*themeBlend)*(1.-bannerGrade*.55));color+=waterMask*float3(.035,.055,.045)*pow(max(0.,ripple*.68),3.)*smoothstep(.20,.82,lum);color=mix(color,atmosphere,mist*(.66+.34*(1.-lum))*(1.-bannerGrade*.40));color*=1.-edge*.42;float grain=(hash(frag+floor(t*24.0))-.5)*.015;color+=grain;\n"+
                "return half4(half3(clamp(color,0.,1.)),1.0);}";
        private final android.graphics.RuntimeShader shader=new android.graphics.RuntimeShader(CODE);
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        private Bitmap current,previous;
        private EnvironmentVisuals.Profile currentPalette,oldPalette;
        void theme(EnvironmentVisuals.Profile p,boolean banner){
            if(currentPalette!=p){oldPalette=currentPalette==null?p:currentPalette;currentPalette=p;}
            shader.setFloatUniform("kind",(float)p.pattern());
            shader.setFloatUniform("oldKind",(float)oldPalette.pattern());
            shader.setFloatUniform("bannerGrade",banner?1f:0f);
            if(!banner)shader.setFloatUniform("water",p.pattern()==0?1f:0f);
        }
        private static float[] mix(float[] a,float[] b,float f){return new float[]{a[0]+(b[0]-a[0])*f,a[1]+(b[1]-a[1])*f,a[2]+(b[2]-a[2])*f};}
        void images(Bitmap image,Bitmap old,boolean movingWater){
            current=image;previous=old;
            BitmapShader currentSampler=new BitmapShader(current,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP); currentSampler.setFilterMode(BitmapShader.FILTER_MODE_LINEAR); shader.setInputShader("scene",currentSampler);
            BitmapShader previousSampler=new BitmapShader(previous,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP); previousSampler.setFilterMode(BitmapShader.FILTER_MODE_LINEAR); shader.setInputShader("prior",previousSampler);
            shader.setFloatUniform("imageSize",current.getWidth(),current.getHeight());
            shader.setFloatUniform("water",movingWater?1f:0f);
            shader.setFloatUniform("priorSize",previous.getWidth(),previous.getHeight());
        }
        void draw(Canvas canvas,int w,int h,float t,float blend,float themeBlend,float depth){
            shader.setFloatUniform("size",w,h);
            EnvironmentVisuals.Profile next=currentPalette,old=oldPalette==null?next:oldPalette;
            if(next!=null){
                shader.setFloatUniform("accent",mix(EnvironmentVisuals.rgb(old.accent()),EnvironmentVisuals.rgb(next.accent()),themeBlend));
                shader.setFloatUniform("tone",mix(old.tint(),next.tint(),themeBlend));
                shader.setFloatUniform("atmosphere",mix(old.atmosphere(),next.atmosphere(),themeBlend));
                shader.setFloatUniform("t",t*(old.tempo()+(next.tempo()-old.tempo())*themeBlend));
            }else shader.setFloatUniform("t",t);
            shader.setFloatUniform("blend",blend);shader.setFloatUniform("themeBlend",themeBlend);shader.setFloatUniform("depth",depth);
            paint.setShader(shader);canvas.drawRect(0,0,w,h,paint);
        }
    }
}
