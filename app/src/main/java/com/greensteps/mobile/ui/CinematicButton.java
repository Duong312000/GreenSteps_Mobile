package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import androidx.annotation.RequiresApi;
import com.google.android.material.button.MaterialButton;

/** Layered pressure response on an existing button surface, never a new hit target.
 * Existing state-list animator supplies physical compression; this supplies the
 * light response behind the original icon and text. No business state or click changes. */
public final class CinematicButton extends MaterialButton {
    private static final int PARTICLES = 9;
    private final Paint fx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path clip = new Path();
    
    private final RectF rect = new RectF();
    private final Matrix gradientMatrix = new Matrix();
    private final PressVfxMotion motion = new PressVfxMotion();
    private final float[] rayX = new float[PARTICLES], rayY = new float[PARTICLES], seed = new float[PARTICLES];
    private final float[] accentRgb = new float[3];
    private float x,y,diagonal,density;
    private int accent,pattern,underglow,litColor;
    private boolean lightSurface;
    private RadialGradient halo;
    private LinearGradient materialSweep;
    private Object gpu;
    /* Worker builds only a spare; each view atomically claims its own mutable shader.
     * The worker never updates uniforms and the claimed instance is never reused by another button. */
    private static final java.util.concurrent.atomic.AtomicReference<Object> PREPARED_GPU =
            new java.util.concurrent.atomic.AtomicReference<>();
    private static final java.util.concurrent.atomic.AtomicBoolean PREPARING = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile boolean gpuUnavailable;
    private boolean gpuFailed;
    private long pendingFxFrame;

    static void prepareProgram() {
        if(Build.VERSION.SDK_INT<33||PREPARED_GPU.get()!=null||gpuUnavailable||!PREPARING.compareAndSet(false,true))return;
        Motion.VFX_IO.execute(()->{
            try{PREPARED_GPU.compareAndSet(null,new Api33());}
            catch(RuntimeException|OutOfMemoryError e){gpuUnavailable=true;}
            finally{PREPARING.set(false);}
        });
    }

    public CinematicButton(Context context) { super(context); }
    public CinematicButton(Context context,AttributeSet attrs) { super(context,attrs); }
    public CinematicButton(Context context,AttributeSet attrs,int defStyleAttr) { super(context,attrs,defStyleAttr); }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) {
            motion.cancel();pendingFxFrame=0L;
            if (Motion.ambientAllowed(this) && isEnabled() && getWidth()>0 && getHeight()>0) {
                if (!gpuFailed && gpu==null) {
                    gpu=PREPARED_GPU.getAndSet(null);
                    // Refill off the UI thread for another view; never block a tap.
                    prepareProgram();
                }
                x = Math.max(0,Math.min(getWidth(),e.getX()));
                y = Math.max(0,Math.min(getHeight(),e.getY()));
                prepareTouch();
                motion.down(now);
                invalidate();
            }
        } else if (action == MotionEvent.ACTION_UP) {
            if (isPressed()) motion.up(now); else motion.cancel();pendingFxFrame=0L;
            invalidate();
        } else if (action == MotionEvent.ACTION_CANCEL) {
            motion.cancel();pendingFxFrame=0L;
            invalidate();
        } else if (action == MotionEvent.ACTION_MOVE && motion.active(now)) {
            // Leave the light layer as soon as the gesture moves well outside the button.
            float slop = 8f * density;
            if (e.getX() < -slop || e.getX() > getWidth()+slop ||
                    e.getY() < -slop || e.getY() > getHeight()+slop) {
                motion.cancel();pendingFxFrame=0L;
                invalidate();
            }
        }
        return super.onTouchEvent(e);
    }

    private void prepareTouch() {
        density = getResources().getDisplayMetrics().density;
        EnvironmentVisuals.Profile palette = EnvironmentVisuals.profile(EnvironmentVisuals.last(getContext()));
        accent = palette.accent();
        pattern = palette.pattern();
        android.content.res.ColorStateList fill=getBackgroundTintList();
        int face=fill!=null?fill.getColorForState(getDrawableState(),fill.getDefaultColor()):palette.accent();
        lightSurface=PressVfxMotion.isLightSurface(androidx.core.graphics.ColorUtils.calculateLuminance(face));
        underglow=lightSurface?palette.ink():palette.accent();
        litColor=lightSurface?0xfffafff8:0xfff5fff9;
        accentRgb[0]=Color.red(accent)/255f;
        accentRgb[1]=Color.green(accent)/255f;
        accentRgb[2]=Color.blue(accent)/255f;
        diagonal = Math.max(1f,(float)Math.hypot(Math.max(x,getWidth()-x),Math.max(y,getHeight()-y)));
        // Roles: sea = drifting glints; mountain = clear icy streaks; forest = leaflike
        // flecks; countryside = golden pollen; flowers = petal slivers; festival = embers.
        for (int i=0;i<PARTICLES;i++) {
            float angle = (float)(i * Math.PI * 2 / PARTICLES + .36 * Math.sin(i * 7.31 + x * .015));
            float r = .58f + .42f * (float)Math.abs(Math.sin(i*13.17+y*.012));
            rayX[i]=(float)Math.cos(angle)*r;
            rayY[i]=(float)Math.sin(angle)*r;
            seed[i]=.48f+.52f*(float)Math.abs(Math.sin(i*8.31+x*.019));
        }
        // Built once per interaction. Unit-sized gradient transformed in draw, no
        // allocating shader, paths, or geometry every animation frame.
        halo = new RadialGradient(0,0,1,new int[]{0xe6ffffff,
                (0x86<<24)|(underglow&0xffffff),(0x34<<24)|(underglow&0xffffff),0x00ffffff},
                new float[]{0f,.16f,.50f,1f},Shader.TileMode.CLAMP);
        // Original soft colored diffusion with a thin, embedded specular light
        // band. Cache once per press, then animate only its local matrix.
        int body=androidx.core.graphics.ColorUtils.blendARGB(underglow,accent,lightSurface?.23f:.42f);
        int bright=androidx.core.graphics.ColorUtils.blendARGB(accent,Color.WHITE,.42f);
        materialSweep=new LinearGradient(-1,0,1,0,new int[]{
                0x00ffffff,(0x30<<24)|(body&0xffffff),
                (0x98<<24)|(body&0xffffff),(0xba<<24)|(body&0xffffff),
                (0xc8<<24)|(bright&0xffffff),0xeafffff8,
                (0xb8<<24)|(bright&0xffffff),(0x5a<<24)|(body&0xffffff),0x00ffffff},
                new float[]{0,.12f,.30f,.40f,.47f,.52f,.62f,.82f,1},Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (motion.active(now)) {
            if (!isEnabled() || !isAttachedToWindow() || !hasWindowFocus() || !isShown() ||
                    !Motion.ambientAllowed(this)) {
                motion.cancel();pendingFxFrame=0L;
            } else {
                drawPress(c, now);
                if (motion.needsFrame(now)) pendingFxFrame=Motion.schedulePressFrame(this,now,pendingFxFrame);
            }
        }
        // MaterialButton's real text, icon and accessibility stay above decoration.
        super.onDraw(c);
    }

    private void drawPress(Canvas c,long now) {
        rect.set(1,Math.max(1,getInsetTop()),getWidth()-1,getHeight()-Math.max(1,getInsetBottom()));
        if(rect.width()<2||rect.height()<2)return;
        int state=c.save();
        float corner = Math.min(getCornerRadius(), rect.height()*.5f);
        clip.reset();clip.addRoundRect(rect,corner,corner,Path.Direction.CW);c.clipPath(clip);
        float force=motion.force(now), phase=motion.released()?motion.release(now):motion.ingress(now);
        float energy=motion.impact(now);
        float radius=diagonal*(.035f+.90f*phase);
        boolean done=false;
        // A cold tap uses the fallback until a spare arrives; no UI-thread shader compilation.
        if (gpu==null&&!gpuFailed) gpu=PREPARED_GPU.getAndSet(null);
        if(Build.VERSION.SDK_INT>=33&&!gpuFailed&&gpu!=null&&c.isHardwareAccelerated()){
            try{
                ((Api33)gpu).draw(c,getWidth(),getHeight(),x,y,phase,force,energy,
                        radius,accentRgb,pattern,density,motion.released());
                done=true;
            }catch(RuntimeException ignored){gpuFailed=true;gpu=null;}
        }
        if(!done)drawFallback(c,force,phase,energy,radius);
        // Shared high-contrast optical surface: GPU and fallback both show the actual
        // moving crest and edge light, even on pastel buttons where white is invisible.
        drawRefraction(c,force,phase,energy);
        drawParticles(c,phase,energy);
        c.restoreToCount(state);
    }

    private void drawFallback(Canvas c,float force,float phase,float energy,float radius){
        if(force>.001f){
            fx.setColor(0xff102021);fx.setAlpha(Math.round(37*force));
            c.drawRect(rect,fx);
        }
        if(halo!=null&&(force+energy)>.001f){
            gradientMatrix.setScale(Math.max(density*12,radius*.72f),Math.max(density*12,radius*.72f));
            gradientMatrix.postTranslate(x,y);
            halo.setLocalMatrix(gradientMatrix);
            fx.setShader(halo);fx.setAlpha(Math.round(Math.min(1,force*.32f+energy*.75f)*180));
            c.drawRect(rect,fx);fx.setShader(null);
        }
        if(energy>.004f){
            fx.setStyle(Paint.Style.STROKE);
            fx.setStrokeWidth(density*5);fx.setColor(accent);fx.setAlpha(Math.round(energy*42));
            c.drawCircle(x,y,radius,fx);
            fx.setStrokeWidth(density*1.2f);fx.setColor(Color.WHITE);fx.setAlpha(Math.round(energy*150));
            c.drawCircle(x,y,radius,fx);
            fx.setStyle(Paint.Style.FILL);
        }
    }

    /** The energy travels in smooth, shaded material bands rather than dark
     * outlined seams: an asymmetric leading sweep, a receding soft wake, and
     * directional edge light. The core of the control remains the real label. */
    private void drawRefraction(Canvas c,float force,float phase,float energy){
        float top=rect.top+1.5f*density,bottom=rect.bottom-1.5f*density;
        float middle=(top+bottom)*.5f;
        if(force>.005f){
            fx.setStyle(Paint.Style.STROKE);fx.setStrokeCap(Paint.Cap.ROUND);
            fx.setColor(underglow);fx.setStrokeWidth(1.6f*density);
            fx.setAlpha(Math.round(force*(lightSurface?73:85)));
            c.drawLine(rect.left+8*density,top,rect.right-8*density,top,fx);
            fx.setColor(litColor);fx.setStrokeWidth(density);
            fx.setAlpha(Math.round(force*140));
            c.drawLine(rect.left+8*density,bottom,rect.right-8*density,bottom,fx);
        }
        if(energy>.015f&&materialSweep!=null){
            float progression=PressVfxMotion.frontTravel(phase);
            float strength=Math.min(1f,energy);
            int main=x<rect.centerX()?1:-1;
            fx.setStyle(Paint.Style.FILL);
            for(int pass=0;pass<2;pass++){
                int side=pass==0?main:-main;
                float reach=side<0?Math.max(0,x-rect.left):Math.max(0,rect.right-x);
                if(reach<8*density)continue;
                float travel=pass==0?progression:progression*.87f;
                float cx=x+side*reach*travel;
                float width=Math.min(rect.width()*.34f,Math.max(30f*density,reach*.43f));
                float alpha=strength*(pass==0?.95f:.49f);
                // Near the label the broad coloured material is softened, while the fine
                // specular strip remains luminous and moves behind the original text.
                float labelZone=Math.abs(cx-rect.centerX())/Math.max(1,rect.width());
                alpha*=.70f+.30f*Math.min(1f,labelZone/.20f);
                // Slanted, smoothly diffused material response; reverse the gradient
                // for the second front so its specular crease faces the motion.
                gradientMatrix.setScale(side*width,Math.max(1f,bottom-top));
                gradientMatrix.postRotate(side*(pass==0?-17f:10f));
                gradientMatrix.postTranslate(cx,middle);
                materialSweep.setLocalMatrix(gradientMatrix);
                fx.setShader(materialSweep);fx.setColor(Color.WHITE);
                fx.setAlpha(Math.round(255*alpha));c.drawRect(rect,fx);
                fx.setShader(null);

                // A fine travelling edge glint, no dark full-height outline.
                float edgeLength=Math.min(30*density,reach*.30f);
                float back=cx-side*edgeLength;
                fx.setStyle(Paint.Style.STROKE);fx.setStrokeCap(Paint.Cap.ROUND);
                fx.setColor(accent);fx.setStrokeWidth(4.5f*density);
                fx.setAlpha(Math.round(alpha*115));
                c.drawLine(back,top,cx,top,fx);
                c.drawLine(back,bottom,cx,bottom,fx);
                fx.setColor(litColor);fx.setStrokeWidth(1.25f*density);
                fx.setAlpha(Math.round(alpha*240));
                c.drawLine(back,top,cx,top,fx);
                c.drawLine(back,bottom,cx,bottom,fx);
                fx.setStyle(Paint.Style.FILL);
            }
        }
        fx.setShader(null);fx.setStyle(Paint.Style.FILL);fx.setAlpha(255);
    }
    private void drawParticles(Canvas c,float phase,float energy){
        if(energy<.01f)return;
        float travel=PressVfxMotion.frontTravel(phase);
        float distance=Math.min(diagonal,rect.width()*.46f);
        float halfHeight=rect.height()*.42f;
        float drift=(pattern==0?.40f:pattern==2?.22f:pattern==3?.18f:pattern==4?.14f:.10f);
        fx.setStrokeCap(Paint.Cap.ROUND);
        fx.setStyle(Paint.Style.STROKE);
        for(int i=0;i<PARTICLES;i++){
            float f=seed[i];
            float px=x+rayX[i]*distance*travel;
            float py=Math.max(rect.top+2*density,Math.min(rect.bottom-2*density,
                    y+rayY[i]*halfHeight*travel-drift*density*7*phase*phase));
            float len=density*(4f+7f*f)*(1f-phase*.8f);
            float dx=rayX[i]*len,dy=rayY[i]*len;
            // Soft luminous tail, bright tip, then rapid decay. Nine particles total.
            fx.setStrokeWidth(density*2.9f);fx.setColor(underglow);fx.setAlpha(Math.round(energy*(lightSurface?92:82)*f));
            c.drawLine(px-dx,py-dy,px,py,fx);
            fx.setStrokeWidth(density*1.2f);fx.setColor(litColor);fx.setAlpha(Math.round(energy*230*f));
            c.drawLine(px-dx*.54f,py-dy*.54f,px,py,fx);
            if((i&1)==0){
                ThemeEnergyMotif.draw(c,fx,pattern,px,py,density*(2.2f+1.1f*f),
                        (float)Math.toDegrees(Math.atan2(rayY[i],rayX[i]))+35f,accent,energy*f);
            }else{
                fx.setStyle(Paint.Style.FILL);c.drawCircle(px,py,density*(.7f+.42f*f),fx);
            }
            fx.setStyle(Paint.Style.STROKE);
        }
        fx.setStyle(Paint.Style.FILL);
        fx.setAlpha(255);
    }

    @Override protected void onDetachedFromWindow(){
        motion.cancel();pendingFxFrame=0L;gpu=null;halo=null;materialSweep=null;
        super.onDetachedFromWindow();
    }
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused){motion.cancel();pendingFxFrame=0L;invalidate();}
    }

    @RequiresApi(33)
    private static final class Api33 {
        final android.graphics.RuntimeShader shader=new android.graphics.RuntimeShader(
            "uniform float2 size;uniform float2 origin;uniform float phase;uniform float power;"+
            "uniform float force;uniform float radius;uniform float density;uniform float released;"+
            "uniform float3 accentColor;uniform float themeKind;"+
            "half4 main(float2 p){"+
            "float2 q=(p-origin)/max(density,1.);float d=length(q);float r=radius/max(density,1.);"+
            "float a=d>.001?atan(q.y,q.x):0.;float aspect=max(size.y/density,1.);"+
            "float curve=sin(a*3.+phase*5.)*1.5+sin(a*7.-phase*4.)*.6;"+
            "if(themeKind<.5)curve+=sin(q.x*.14-phase*8.)*1.6;"+
            "float front=d-r+curve;float width=1.0+phase*1.35;"+
            "float v0=front/width;float crest=exp(-v0*v0);"+
            "float v1=front/(5.0+phase*4.0);float halo=exp(-v1*v1);"+
            "float v2=(front+5.5)/(2.4+phase*2.);float wake=exp(-v2*v2);"+
            "float v3=.50+.50*cos(a*4.+phase*4.1);float spec=v3*v3*v3*v3;"+
            "float impact=exp(-d*d/(aspect*aspect*.36))*force;"+
            "float edge=exp(-abs(q.y+origin.y/density-3.5)*.21);"+
            "float v4=(q.x+origin.x/density-size.x/density*(.08+.84*phase))/max(12.,aspect*.45);float glint=exp(-v4*v4);"+
            "float sheen=edge*glint*(.35+.65*released);"+
            "float broad=(halo*.19+wake*.09+crest*.19)*power;"+
            "float hot=(crest*.31*(.38+spec*.62)+sheen*.14)*power;"+
            "float shade=force*.12;float bloom=impact*.12;"+
            "float alpha=clamp(shade+broad+hot+bloom,0.,.55);"+
            "float3 rgb=float3(.025,.065,.070)*shade+accentColor*(broad+bloom)+float3(1.,.99,.94)*hot;"+
            "return half4(half3(min(rgb,float3(alpha))),half(alpha));}");
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        void draw(Canvas c,float w,float h,float x,float y,float phase,float force,float power,
                  float radius,float[] accent,float pattern,float density,boolean released){
            shader.setFloatUniform("accentColor",accent);
            shader.setFloatUniform("size",w,h);shader.setFloatUniform("origin",x,y);
            shader.setFloatUniform("phase",phase);shader.setFloatUniform("force",force);
            shader.setFloatUniform("power",power);shader.setFloatUniform("radius",radius);
            shader.setFloatUniform("density",density);shader.setFloatUniform("themeKind",pattern);
            shader.setFloatUniform("released",released?1f:0f);
            p.setShader(shader);c.drawRect(0,0,w,h,p);
        }
    }
}