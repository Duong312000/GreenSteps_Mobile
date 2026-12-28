package com.greensteps.mobile.ui;

import android.app.Activity;
import com.greensteps.mobile.R;
import android.app.Application;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.RequiresApi;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** GPU UI VFX layer. Never intercepts touch, changes scroll positions, or alters business state. */
public final class CinematicEffects implements Application.ActivityLifecycleCallbacks {
    private final Map<Activity, Scene> scenes = new WeakHashMap<>();
    private static volatile Object preparedGpu;
    private static volatile boolean gpuUnavailable;
    private static final java.util.concurrent.atomic.AtomicBoolean PREPARING=new java.util.concurrent.atomic.AtomicBoolean();
    static void prepareProgram(){if(Build.VERSION.SDK_INT<33||preparedGpu!=null||gpuUnavailable||!PREPARING.compareAndSet(false,true))return;Motion.VFX_IO.execute(()->{try{preparedGpu=new Api33();}catch(RuntimeException|OutOfMemoryError e){gpuUnavailable=true;}finally{PREPARING.set(false);}});}
    @Override public void onActivityCreated(@NonNull Activity activity,@Nullable Bundle state){}
    @Override public void onActivityStarted(@NonNull Activity activity){}
    @Override public void onActivityResumed(@NonNull Activity activity){
        View content=activity.findViewById(android.R.id.content);
        if(!(content instanceof ViewGroup))return;
        ViewGroup root=(ViewGroup)content;
        if(Motion.ambientAllowed(root)){prepareProgram();CinematicButton.prepareProgram();}
        if(activity.getClass().getSimpleName().equals("SepayPaymentActivity"))return;
        Scene scene=scenes.get(activity);
        if(scene==null){
            scene=new Scene(root);scenes.put(activity,scene);
            String name=activity.getClass().getSimpleName();
            // Keep the dedicated splash and true shared-image transition uncluttered.
            if(!name.equals("SplashActivity")&&!name.equals("MainActivity")&&
                    !activity.getIntent().hasExtra("sharedPhoto")){
                root.post(()->{if(!activity.isDestroyed()&&!activity.isFinishing())transition(root,true);});
            }
        }
        scene.resume();
    }
    @Override public void onActivityPaused(@NonNull Activity activity){Scene s=scenes.get(activity);if(s!=null)s.pause();}
    @Override public void onActivityStopped(@NonNull Activity activity){}
    @Override public void onActivitySaveInstanceState(@NonNull Activity activity,@NonNull Bundle outState){}
    @Override public void onActivityDestroyed(@NonNull Activity activity){Scene s=scenes.remove(activity);if(s!=null)s.destroy();}

    /** A short, translucent light sweep on page/tab entry; no artificial wait. */
    static void transition(ViewGroup root,boolean forward){
        if(!canRun(root)||root.getWidth()<=0||root.getHeight()<=0)return;
        OneShot light=new OneShot(root,0,forward?1:-1,780L);
        light.setBounds(0,0,root.getWidth(),root.getHeight());
        light.start();
    }

    /** A localized energy ring for successful UI actions or the selected nav icon. */
    static void pulse(View target){
        if(!canRun(target)||target.getWidth()<=0||target.getHeight()<=0)return;
        OneShot light=new OneShot(target,1,1,520L);
        light.setBounds(0,0,target.getWidth(),target.getHeight());
        light.start();
    }
    private static boolean canRun(View v){
        return v.isShown()&&v.isAttachedToWindow()&&v.hasWindowFocus()&&v.getWindowVisibility()==View.VISIBLE&&Motion.ambientAllowed(v);
    }

    private static class Scene implements ViewTreeObserver.OnGlobalLayoutListener,ViewTreeObserver.OnScrollChangedListener {
        private final ViewGroup root;
        private final IdentityHashMap<View,Integer> scrollY=new IdentityHashMap<>();
        private final IdentityHashMap<RecyclerView,RecyclerView.OnScrollListener> recyclers=new IdentityHashMap<>();
        private final ScrollLight glow;
        private boolean active,scanQueued;private long lastScan;
        private final Runnable scanTask=()->{scanQueued=false;if(active)scan();};
        private final Rect rect=new Rect();
        private final int[] origin=new int[2];

        Scene(ViewGroup root){this.root=root;glow=new ScrollLight(root);}
        void resume(){
            if(active)return;active=true;
            root.getViewTreeObserver().addOnGlobalLayoutListener(this);
            root.getViewTreeObserver().addOnScrollChangedListener(this);
            scan();
        }
        void pause(){
            if(!active)return;active=false;glow.stop();root.removeCallbacks(scanTask);scanQueued=false;
            ViewTreeObserver t=root.getViewTreeObserver();
            if(t.isAlive()){t.removeOnGlobalLayoutListener(this);t.removeOnScrollChangedListener(this);}
            for(Map.Entry<RecyclerView,RecyclerView.OnScrollListener> entry:recyclers.entrySet())entry.getKey().removeOnScrollListener(entry.getValue());
            scrollY.clear();recyclers.clear();
        }
        void destroy(){pause();}
        @Override public void onGlobalLayout(){
            if(!active||scanQueued)return;
            scanQueued=true;
            root.postDelayed(scanTask,Math.max(0,180-(SystemClock.uptimeMillis()-lastScan)));
        }
        private void scan(){
            lastScan=SystemClock.uptimeMillis();
            scrollY.keySet().removeIf(v->!v.isAttachedToWindow());
            ArrayList<RecyclerView> dead=new ArrayList<>();
            for(RecyclerView r:recyclers.keySet())if(!r.isAttachedToWindow())dead.add(r);
            for(RecyclerView r:dead)r.removeOnScrollListener(recyclers.remove(r));
            visit(root);
        }
        private void visit(View view){
            if(view instanceof RecyclerView){
                RecyclerView r=(RecyclerView)view;
                // Vertical top-level lists only: nested lists are handled by their parent.
                if(r.isNestedScrollingEnabled()&&!recyclers.containsKey(r)){
                    RecyclerView.OnScrollListener l=new RecyclerView.OnScrollListener(){
                        @Override public void onScrolled(@NonNull RecyclerView list,int dx,int dy){
                            if(active&&dy!=0&&list.getLayoutManager()!=null&&list.getLayoutManager().canScrollVertically())trigger(list,dy);
                        }
                    };r.addOnScrollListener(l);recyclers.put(r,l);
                }
                return;
            }
            if(view instanceof ScrollView||view instanceof NestedScrollView){
                if(!scrollY.containsKey(view))scrollY.put(view,view.getScrollY());
            }
            if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++)visit(g.getChildAt(i));}
        }
        @Override public void onScrollChanged(){
            if(!active)return;
            View chosen=null;int biggest=0;
            for(Map.Entry<View,Integer> e:scrollY.entrySet()){
                View view=e.getKey();int current=view.getScrollY(),dy=current-e.getValue();e.setValue(current);
                if(Math.abs(dy)>Math.abs(biggest)&&view.isShown()){chosen=view;biggest=dy;}
            }
            if(chosen!=null)trigger(chosen,biggest);
        }
        private void trigger(View source,int dy){
            if(WavePageContainer.windowRevealing(root)){glow.stop();return;}
            if(!active||!canRun(root)||!canRun(source)||Math.abs(dy)<2||!source.getGlobalVisibleRect(rect))return;
            if(source.getId()==R.id.homeScroll){View content=source.findViewById(R.id.catalogContent);Rect catalog=new Rect();if(content==null||!content.getGlobalVisibleRect(catalog)||!rect.intersect(catalog))return;}
            root.getLocationOnScreen(origin);
            int w=root.getWidth(),h=root.getHeight();
            int l=Math.max(0,rect.left-origin[0]),r=Math.min(w,rect.right-origin[0]);
            int t=Math.max(0,rect.top-origin[1]),b=Math.min(h,rect.bottom-origin[1]);
            if(r-l<80||b-t<80)return;
            int band=Math.min((int)(76*root.getResources().getDisplayMetrics().density),(b-t)/3);
            // Direction follows content: new items enter from bottom when scrolling down.
            boolean down=dy>0;
            glow.setBounds(l,down?b-band:t,r,down?b:t+band);
            glow.scroll(dy,down);
        }
    }

    private abstract static class Light extends Drawable {
        final View host;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Object gpu;boolean gpuFailed;
        Light(View host){this.host=host;gpu=preparedGpu;}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void setAlpha(int value){}
        @Override public void setColorFilter(@Nullable ColorFilter filter){}
        void drawLight(Canvas canvas,int kind,float phase,float intensity,float direction){
            Rect b=getBounds();if(b.width()==0||b.height()==0||intensity<=0)return;
            int c=canvas.save();canvas.translate(b.left,b.top);canvas.clipRect(0,0,b.width(),b.height());
            // The premium destination banner is not part of any environment theme.
            View editorial=host.findViewById(com.greensteps.mobile.R.id.editorialFeed);
            if(editorial!=null&&editorial.isShown()){
                Rect region=new Rect();int[] at=new int[2];
                if(!editorial.getGlobalVisibleRect(region)){canvas.restoreToCount(c);return;}
                host.getLocationOnScreen(at);region.offset(-at[0]-b.left,-at[1]-b.top);
                canvas.clipRect(region);
            }
            if(Build.VERSION.SDK_INT>=33&&!gpuFailed&&gpu!=null&&canvas.isHardwareAccelerated()){
                try {
                    ((Api33)gpu).draw(canvas,b.width(),b.height(),kind,phase,intensity,direction,EnvironmentVisuals.profile(EnvironmentVisuals.last(host.getContext())));
                    canvas.restoreToCount(c);return;
                }catch(RuntimeException e){gpuFailed=true;gpu=null;}
            }
            int alpha=Math.min(110,Math.round(intensity*(kind==2?76:102)));
            int gold=(alpha<<24)|(EnvironmentVisuals.profile(EnvironmentVisuals.last(host.getContext())).accent()&0x00ffffff);
            if(kind==0){
                float x=(direction>0?phase:1-phase)*b.width();
                paint.setShader(new LinearGradient(x-b.width()*.25f,0,x+b.width()*.25f,0,new int[]{0,gold,0},null,Shader.TileMode.CLAMP));
            }else if(kind==1){
                paint.setShader(new RadialGradient(b.width()*.5f,b.height()*.5f,Math.max(1,Math.max(b.height(),b.width())*(.25f+phase)),new int[]{0,gold,0},new float[]{0,.7f,1},Shader.TileMode.CLAMP));
            }else {
                paint.setShader(new LinearGradient(0,direction>0?0:b.height(),0,direction>0?b.height():0,0,gold,Shader.TileMode.CLAMP));
            }
            canvas.drawRect(0,0,b.width(),b.height(),paint);canvas.restoreToCount(c);paint.setShader(null);
        }
    }
    private static final class OneShot extends Light implements Runnable {
        final int kind;final float direction;final long duration;long start;
        OneShot(View v,int kind,float direction,long duration){super(v);this.kind=kind;this.direction=direction;this.duration=duration;}
        void start(){start=SystemClock.uptimeMillis();host.getOverlay().add(this);Motion.postFxFrame(host,this);}
        @Override public void run(){
            if(!canRun(host)||SystemClock.uptimeMillis()-start>=duration){host.getOverlay().remove(this);return;}
            invalidateSelf();Motion.postFxFrame(host,this);
        }
        @Override public void draw(@NonNull Canvas c){
            float p=Math.min(1f,(SystemClock.uptimeMillis()-start)/(float)duration);
            float intensity=kind==0?(float)Math.sin(Math.PI*p):1-p;
            drawLight(c,kind,p,intensity,direction);
        }
    }
    private static final class ScrollLight extends Light implements Runnable {
        long last;boolean attached;float energy,direction;
        ScrollLight(View root){super(root);}
        void scroll(int dy,boolean down){
            float dp=host.getResources().getDisplayMetrics().density;
            float hit=Math.min(1f,.35f+Math.abs(dy)/(34f*dp));
            energy=Math.max(hit,energy*.78f);
            direction=down?1f:-1f;last=SystemClock.uptimeMillis();
            boolean first=!attached;
            if(first){gpu=preparedGpu;attached=true;host.getOverlay().add(this);Motion.postFxFrame(host,this);}
            if(first||!Motion.balanced(host))invalidateSelf();
        }
        void stop(){host.removeCallbacks(this);if(attached)host.getOverlay().remove(this);attached=false;energy=0;}
        @Override public void run(){
            if(!canRun(host)||WavePageContainer.windowRevealing(host)||SystemClock.uptimeMillis()-last>=310){stop();return;}
            invalidateSelf();Motion.postFxFrame(host,this);
        }
        @Override public void draw(@NonNull Canvas canvas){
            float p=Math.min(1f,(SystemClock.uptimeMillis()-last)/310f);
            drawLight(canvas,2,p,energy*(1-p)*(1-p),direction);
        }
    }

    @RequiresApi(33) private static final class Api33 {
        private final android.graphics.RuntimeShader shader=new android.graphics.RuntimeShader(
            "uniform float2 size;uniform float mode;uniform float phase;uniform float power;uniform float direction;uniform float3 accentColor;uniform float themeKind;"+
            "half4 main(float2 p){float2 uv=p/size;float a=0.;float3 tint=accentColor;"+
            "if(themeKind<.5&&mode<.5){float travel=direction>0.?phase:1.-phase;float curl=sin(uv.y*8.+phase*5.)*.09+sin(uv.y*18.-phase*8.)*.018;float d=uv.x+uv.y*.16+curl-(travel*1.50-.18);float crest=exp(-d*d*340.);float foam=exp(-pow(abs((d+.025)*23.),2.))*pow(.5+.5*sin(uv.y*38.+phase*10.),3.);float water=exp(-d*d*27.);a=(crest*.44+foam*.26+water*.21)*power;tint=mix(float3(.11,.60,.64),float3(.92,1.,.98),clamp(crest+foam,0.,1.));}"+
            "else if(mode<.5){float travel=direction>0.?phase:1.-phase;float front=(travel*1.50-.18);float d=uv.x+uv.y*.12-front;if(themeKind<1.5)d=uv.y+sin(uv.x*4.+phase*3.)*.07-front;else if(themeKind<2.5)d=uv.x*.6+uv.y*.4-front;else if(themeKind<3.5)d=uv.x*.90+sin(uv.y*15.+phase*4.)*.035-front;else if(themeKind<4.5)d=length((uv-float2(.7,.32))*float2(.93,1.15))-front;else d=abs(uv.x-.5)*1.8+uv.y*.12-front;float veil=exp(-d*d*19.);float seam=exp(-d*d*210.);float2 q=uv*float2(13.,19.)+float2(-phase*2.4,phase*3.1);float2 cell=floor(q),r=fract(q)-.5;float seed=fract(sin(dot(cell,float2(127.1,311.7)))*43758.5453);float angle=seed*6.28+phase*4.;float2 w=float2(r.x*cos(angle)-r.y*sin(angle),r.x*sin(angle)+r.y*cos(angle));float leaf=1.-smoothstep(.76,1.,length(w/float2(.30,.11)));float dust=exp(-dot(r,r)*72.);float detail=0.;"+
            "if(themeKind<1.5){float ridge=sin(uv.y*9.+phase*3.)*.06+sin(uv.y*21.)*.025;detail=exp(-pow(abs((d+ridge)*8.),2.))*.34;tint=mix(accentColor,float3(.88,.91,1.),detail);}"+
            "else if(themeKind<2.5){detail=leaf*step(.38,seed)*veil*.42;tint=mix(accentColor,float3(.67,.88,.36),detail);}"+
            "else if(themeKind<3.5){detail=pow(max(0.,sin(uv.y*48.+uv.x*7.-phase*16.)),9.)*veil*.30+dust*veil*.14;tint=mix(accentColor,float3(1.,.82,.32),detail);}"+
            "else if(themeKind<4.5){detail=leaf*step(.24,seed)*veil*.50;tint=mix(accentColor,float3(1.,.83,.95),detail);}"+
            "else{detail=exp(-pow(abs((abs(r.x)+abs(r.y)-.33)*28.),2.))*veil*.27+dust*veil*.23;tint=mix(accentColor,float3(1.,.78,.39),detail);}"+
            "a=(seam*.25+veil*.13+detail)*power;}"+
            "else if(mode<1.5){float2 q=(p-size*.5)/max(size.x,size.y);float r=length(q);float wave=exp(-pow(abs((r-phase*.80)*24.),2.));float flare=exp(-dot(q,q)*13.);float sparks=pow(max(0.,sin(atan(q.y,q.x)*15.+phase*4.)),9.)*wave;a=(wave*.35+flare*.13+sparks*.16)*power;}"+
            "else if(themeKind<.5){float edge=direction>0.?uv.y:1.-uv.y;float surge=.90+sin(uv.x*16.+phase*6.)*.028+sin(uv.x*6.-phase*3.)*.04;float line=exp(-pow(abs((edge-surge+phase*.065)*38.),2.));float glow=pow(clamp(edge,0.,1.),7.);a=(line*.29+glow*.21)*power;tint=mix(float3(.07,.55,.60),float3(.85,1.,.98),line);}"+
            "else {float edge=direction>0.?uv.y:1.-uv.y;float band=pow(clamp(edge,0.,1.),3.);float beam=.45+.55*exp(-pow(abs((uv.x-.5-.14*sin(phase*3.14159))*2.1),2.));float line=exp(-pow(abs((edge-(.94-phase*.12))*28.),2.));float glimmer=.85+.15*sin(uv.x*25.+phase*6.);a=(band*.19+line*.075)*beam*power*glimmer;tint=mix(accentColor*.65,accentColor,.65+line*.3);}"+
            "a=clamp(a,0.,.55);return half4(half3(tint*a),half(a));}");
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        void draw(Canvas c,int w,int h,int kind,float phase,float intensity,float direction,EnvironmentVisuals.Profile palette){
            shader.setFloatUniform("accentColor",EnvironmentVisuals.rgb(palette.accent()));shader.setFloatUniform("themeKind",(float)palette.pattern());
            shader.setFloatUniform("size",w,h);shader.setFloatUniform("mode",kind);shader.setFloatUniform("phase",phase);
            shader.setFloatUniform("power",intensity);shader.setFloatUniform("direction",direction);paint.setShader(shader);c.drawRect(0,0,w,h,paint);
        }
    }
}
