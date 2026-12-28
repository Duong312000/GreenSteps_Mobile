package com.greensteps.mobile.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.LinearGradient;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;

/** True page reveal driven by a moving transparent, textured surf front. No page translation. */
public final class WavePageContainer extends FrameLayout {
    private static final int COLS=24, ROWS=36;
    private static volatile Bitmap surf;
    private static final java.util.concurrent.atomic.AtomicBoolean SURF_LOADING=new java.util.concurrent.atomic.AtomicBoolean();
    private static final java.util.concurrent.ExecutorService SURF_IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final Bitmap[] PARTICLE_ART=new Bitmap[6];
    private final Path ribbon=new Path();private final RectF spriteBounds=new RectF();
    private final Paint vfx=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private int kind;
    private final Path revealed=new Path(),remaining=new Path();
    private final Paint waterPaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final float[] mesh=new float[(COLS+1)*(ROWS+1)*2];
    private View outgoing,incoming,revealRoot;
    private View cachedOutgoing,cachedIncoming;
    private final Matrix seasonMatrix=new Matrix();
    private RadialGradient mountainMist;
    private final LinearGradient[] silkGradients=new LinearGradient[3];
    private static final float[] SEEDS=new float[112];
    static{for(int i=0;i<SEEDS.length;i++){double raw=Math.sin(i*78.233+4.17)*43758.5453;SEEDS[i]=(float)(raw-Math.floor(raw));}}
    private int previousAccessibility;
    private ValueAnimator animator;
    private float progress,minFront,maxFront;
    private long lastEffectFrame=-1;
    private boolean forward=true,revealing,midDrawn,swallowOldGesture;

    public WavePageContainer(Context context,@Nullable AttributeSet attrs){super(context,attrs);}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();ThemeSpriteAtlas.request(this);postDelayed(()->{if(isAttachedToWindow()&&Motion.interactionAllowed(this))loadSurf();},1400);}

    /** Keep clear water translucent and give natural white foam a little more opacity than the approved preview. */
    private void loadSurf(){
        if(surf!=null||!SURF_LOADING.compareAndSet(false,true))return;
        final android.content.res.Resources resources=getResources();
        final java.lang.ref.WeakReference<WavePageContainer> owner=new java.lang.ref.WeakReference<>(this);
        SURF_IO.execute(()->{
        Bitmap src=null;
        try{
        src=BitmapFactory.decodeResource(resources,R.drawable.gs_surf_transition);
        if(src==null)return;
        int w=src.getWidth(),h=src.getHeight();int[] px=new int[w*h];src.getPixels(px,0,w,0,0,w,h);
        for(int i=0;i<px.length;i++){
            int c=px[i],r=Color.red(c),g=Color.green(c),b=Color.blue(c);
            float foam=smooth(.62f,.95f,Math.min(r,Math.min(g,b))/255f);
            float translucency=.18f+.47f*foam;
            float sunlight=.14f+.13f*(1f-foam);
            px[i]=Color.argb(Math.round(Color.alpha(c)*translucency),Math.round(r+(255-r)*sunlight),Math.round(g+(255-g)*sunlight),Math.round(b+(255-b)*sunlight));
        }
        surf=Bitmap.createBitmap(px,w,h,Bitmap.Config.ARGB_8888); 
        }catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsWave","Surf texture unavailable",e);}
        finally{
            if(src!=null)src.recycle();
            SURF_LOADING.set(false);
            WavePageContainer target=owner.get();if(target!=null)target.postInvalidate();
        }
        });
    }

    static boolean windowRevealing(View view){
        return view!=null&&view.getRootView().getTag(R.id.fragmentContainer) instanceof WavePageContainer;
    }
    private void beginVisualPriority(){
        revealRoot=getRootView();
        revealRoot.setTag(R.id.fragmentContainer,this);
        // Let the compositor cache bounded page render nodes, never a CPU
        // screenshot of either full page. Preserve any pre-existing layer type.
        postOnAnimation(()->{
            if(!revealing||!isHardwareAccelerated())return;
            long remaining=3_000_000L; // <=12MB raw RGBA, no forced buildLayer
            if(outgoing!=null){long n=(long)outgoing.getWidth()*outgoing.getHeight();
                if(n>0&&n<=remaining&&outgoing.getLayerType()==View.LAYER_TYPE_NONE){cachedOutgoing=outgoing;outgoing.setLayerType(View.LAYER_TYPE_HARDWARE,null);remaining-=n;}}
            if(incoming!=null){long n=(long)incoming.getWidth()*incoming.getHeight();
                if(n>0&&n<=remaining&&incoming.getLayerType()==View.LAYER_TYPE_NONE){cachedIncoming=incoming;incoming.setLayerType(View.LAYER_TYPE_HARDWARE,null);}}
        });
    }
    private void endVisualPriority(){
        if(cachedOutgoing!=null){cachedOutgoing.setLayerType(View.LAYER_TYPE_NONE,null);cachedOutgoing=null;}
        if(cachedIncoming!=null){cachedIncoming.setLayerType(View.LAYER_TYPE_NONE,null);cachedIncoming=null;}
        View root=revealRoot;revealRoot=null;
        if(root!=null&&root.getTag(R.id.fragmentContainer)==this){
            root.setTag(R.id.fragmentContainer,null);resumeDecorations(root);
        }
    }
    private static void resumeDecorations(View v){
        if(!v.isShown())return;
        if(v instanceof ThemeBackdropView||v instanceof CinematicSurface){
            v.invalidate();return;
        }
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup g=(android.view.ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++)resumeDecorations(g.getChildAt(i));
        }
    }
    void finishReveal(){
        ValueAnimator running=animator;animator=null;
        if(running!=null){running.removeAllListeners();running.cancel();}
        if(outgoing!=null&&outgoing!=incoming){outgoing.setVisibility(GONE);outgoing.setImportantForAccessibility(previousAccessibility);}
        if(incoming!=null)incoming.setVisibility(VISIBLE);
        outgoing=incoming=null;revealing=false;endVisualPriority();invalidate();
    }

    void reveal(@Nullable View oldPage,@Nullable View newPage,boolean toRight){
        finishReveal();
        if(oldPage==null||newPage==null||oldPage==newPage||getWidth()==0||getHeight()==0||!Motion.interactionAllowed(this))return;
        kind=EnvironmentVisuals.profile(EnvironmentVisuals.last(getContext())).pattern();
        if(kind==0)loadSurf();else if(kind>=2)ThemeSpriteAtlas.request(this);
        outgoing=oldPage;incoming=newPage;forward=toRight;progress=0f;revealing=true;midDrawn=false;lastEffectFrame=-1;
        previousAccessibility=oldPage.getImportantForAccessibility();oldPage.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        oldPage.setVisibility(VISIBLE);newPage.setVisibility(VISIBLE);
        beginVisualPriority();
        animator=ValueAnimator.ofFloat(0f,1f);animator.setDuration(RevealGeometry.duration(kind));
        animator.setInterpolator(new android.view.animation.LinearInterpolator());
        animator.addUpdateListener(a->{
            progress=(float)a.getAnimatedValue();
            long now=android.os.SystemClock.uptimeMillis();
            if(EffectCadence.requestDue(now,lastEffectFrame,Motion.balanced(this),progress>=1f)){
                lastEffectFrame=now;postInvalidateOnAnimation();
            }
        });
        animator.addListener(new AnimatorListenerAdapter(){@Override public void onAnimationEnd(Animator a){finishReveal();}});
        animator.start();invalidate();
    }
    private static float sin(float p){return (float)Math.sin(p);}
    private static float smooth(float a,float b,float x){float t=Math.max(0,Math.min(1,(x-a)/(b-a)));return t*t*(3-2*t);}
    private float crest(float y,float w){return RevealGeometry.front(kind,progress,y,w,forward);}
    private void buildMasks(){
        float w=getWidth(),h=getHeight();revealed.reset();remaining.reset();
        float start=crest(0,w);minFront=maxFront=start;revealed.moveTo(forward?0:w,0);revealed.lineTo(start,0);
        remaining.moveTo(forward?w:0,0);remaining.lineTo(start,0);
        for(int i=1;i<=72;i++){float y=i/72f,x=crest(y,w);minFront=Math.min(minFront,x);maxFront=Math.max(maxFront,x);revealed.lineTo(x,h*y);remaining.lineTo(x,h*y);}
        revealed.lineTo(forward?0:w,h);revealed.close();remaining.lineTo(forward?w:0,h);remaining.close();
    }
    @Override protected void dispatchDraw(@NonNull Canvas c){
        if(!revealing){super.dispatchDraw(c);return;}
        buildMasks();super.dispatchDraw(c);
        if(!midDrawn&&progress>.25f&&progress<.75f){midDrawn=true;android.util.Log.i("GreenStepsWave","Rendered real page mask kind="+kind+" progress="+progress);}
        if(kind==0){if(surf!=null){drawSurf(c,true);drawSurf(c,false);}else drawSurfFallback(c);} else {drawSeasonLight(c);drawSeason(c);}
    }
    private void drawSurf(Canvas c,boolean trailing){
        float w=getWidth(),h=getHeight(),t=progress*1.4f,dir=forward?1f:-1f;
        float life=smooth(0,.10f,progress)*(1f-smooth(.90f,1f,progress));
        if(trailing)life*=.40f*(1f-smooth(.39f,.99f,progress));
        if(life<=0)return;
        float thickness=w*(trailing?.64f:.52f),lag=trailing?w*.11f:0f;int i=0;
        for(int row=0;row<=ROWS;row++){
            float y=row/(float)ROWS,rowFront=crest(y,w);
            float rowSkew=.035f*sin(y*14.6f-t*9.2f+(trailing?1:0));
            float rowRise=.006f*sin(y*38f-12f*t+(trailing?2:0));
            for(int col=0;col<=COLS;col++){
                float u=col/(float)COLS;
                float skew=rowSkew+.014f*sin(y*37f+t*13f+u*7f);
                float rel=(u-.57f-skew)*thickness-lag;
                mesh[i++]=rowFront+dir*rel;
                float rise=.011f*sin(u*17f+y*15f-t*6.8f)+rowRise;
                mesh[i++]=h*(y+rise);
            }
        }
        waterPaint.setColor(Color.WHITE);waterPaint.setAlpha(Math.round(255*life));
        c.drawBitmapMesh(surf,COLS,ROWS,mesh,0,null,0,waterPaint);waterPaint.setAlpha(255);
    }
    private void drawSurfFallback(Canvas c){
        float w=getWidth(),h=getHeight(),life=smooth(.02f,.15f,progress)*(1-smooth(.86f,1f,progress));
        if(life<=0)return;float dir=forward?1f:-1f,r=w*.20f;
        ribbon.reset();for(int i=0;i<=48;i++){float y=i/48f,x=crest(y,w);if(i==0)ribbon.moveTo(x,h*y);else ribbon.lineTo(x,h*y);}
        vfx.setShader(null);vfx.setStyle(Paint.Style.STROKE);vfx.setStrokeWidth(w*.14f);vfx.setColor(Color.argb(Math.round(42*life),210,247,245));c.drawPath(ribbon,vfx);
        vfx.setStrokeWidth(Math.max(1,w*.008f));vfx.setColor(Color.argb(Math.round(150*life),252,255,253));c.drawPath(ribbon,vfx);vfx.setStyle(Paint.Style.FILL);
    }
    private void drawTexturedSprite(Canvas c,Bitmap sprite,float x,float y,float size,float angle,float turn,int alpha){
        if(sprite==null||alpha<=0)return;
        float scale=size/Math.max(sprite.getWidth(),sprite.getHeight());float ww=sprite.getWidth()*scale,hh=sprite.getHeight()*scale;
        vfx.setShader(null);vfx.setColor(Color.WHITE);vfx.setAlpha(alpha);int save=c.save();c.translate(x,y);c.rotate(angle);c.scale(turn,1f);
        spriteBounds.set(-ww*.5f,-hh*.5f,ww*.5f,hh*.5f);c.drawBitmap(sprite,null,spriteBounds,vfx);c.restoreToCount(save);vfx.setAlpha(255);
    }
    private static float seed(int k){return SEEDS[k];}
    /** A tiny moving light filament at the existing seasonal frontier, not
     * another full-screen reveal or a change to the page mask/sea foam. */
    private void drawSeasonLight(Canvas c){
        float life=smooth(.08f,.19f,progress)*(1f-smooth(.69f,.94f,progress));
        if(life<=0)return;
        float w=getWidth(),h=getHeight(),dir=forward?1f:-1f,d=getResources().getDisplayMetrics().density;
        int tint=switch(kind){case 1->0xffdce9ff;case 2->0xffb9e4a0;case 3->0xfff7d78f;case 4->0xffffc3dd;default->0xffffcb93;};
        for(int n=0;n<3;n++){
            float y=(n+.62f)/3.5f+.038f*sin(progress*5f+n*2f);
            float x=crest(y,w)-dir*w*(.025f+.021f*n);
            float py=y*h;
            float strength=life*(.52f+.18f*sin(progress*8f+n*2f));
            vfx.setShader(null);vfx.setStyle(Paint.Style.STROKE);vfx.setStrokeCap(Paint.Cap.ROUND);
            vfx.setColor(tint);vfx.setAlpha(Math.round(strength*95));vfx.setStrokeWidth(d*3.1f);
            c.drawLine(x-dir*d*(8+n*3),py+d*2,x,py,vfx);
            vfx.setColor(Color.WHITE);vfx.setAlpha(Math.round(strength*180));vfx.setStrokeWidth(d*.9f);
            c.drawLine(x-dir*d*(5+n*2),py+d*1.3f,x,py,vfx);
            ThemeEnergyMotif.draw(c,vfx,kind,x,py,d*(2.8f+.35f*n),dir*(35f+progress*70f+n*24f),tint,strength);
        }
        vfx.setAlpha(255);vfx.setStyle(Paint.Style.FILL);
    }
    /** A handful of shaded, turning particles rather than a persistent sticker layer. */
    private void drawSeason(Canvas c){
        float w=getWidth(),h=getHeight(),dir=forward?1f:-1f,d=getResources().getDisplayMetrics().density;
        float life=smooth(.02f,.19f,progress)*(1-smooth(.78f,.99f,progress));
        if(life<=0)return;
        if(kind==1){ // mountain mist: soft translucent clouds drifting through the frontier
            for(int n=0;n<5;n++){
                float y=(n+.6f)*h/5f+sin(progress*4+n)*h*.04f;
                float x=crest(y/h,w)-dir*w*(.04f+seed(n)*.15f);
                vfx.setStyle(Paint.Style.FILL);vfx.setColor(Color.WHITE);
                if(mountainMist==null)mountainMist=new RadialGradient(0,0,1,new int[]{Color.argb(100,247,252,255),Color.argb(28,225,235,248),Color.TRANSPARENT},null,Shader.TileMode.CLAMP);
                seasonMatrix.setScale(w*.29f,w*.29f);seasonMatrix.postTranslate(x,y);mountainMist.setLocalMatrix(seasonMatrix);
                vfx.setShader(mountainMist);vfx.setAlpha(Math.round(255*life));
                c.save();c.scale(1f,.58f,x,y);c.drawCircle(x,y,w*.29f,vfx);c.restore();vfx.setShader(null);vfx.setAlpha(255);
            }
            return;
        }
        if(kind==5){ // original satin folds lead the moving front; procedural silk is the instant fallback
            Bitmap satin=ThemeSpriteAtlas.get(5,0);
            if(satin!=null){
                for(int n=0;n<4;n++){float y=(n+.45f)/4f+.035f*sin(progress*4f+n*2f),x=crest(y,w)-dir*w*(.045f+.045f*seed(n+19));
                    float size=w*(.28f+.10f*seed(n+5));
                    drawTexturedSprite(c,satin,x,h*y,size,(forward?1:-1)*(15f+22f*sin(n+progress*4f)),.86f+.14f*sin(n+progress*5f),Math.round(190*life));}
                return;
            }
            for(int band=0;band<3;band++){
                float tail=(band*.034f+.015f)*w,width=(band==0?.11f:band==1?.071f:.027f)*w;
                ribbon.reset();
                for(int i=0;i<=60;i++){float y=i/60f,x=crest(y,w)-dir*(tail+sin(y*9f+progress*6f+band)*w*.036f);if(i==0)ribbon.moveTo(x,h*y);else ribbon.lineTo(x,h*y);}
                for(int i=60;i>=0;i--){float y=i/60f,x=crest(y,w)-dir*(tail+width*(.65f+.35f*sin(y*8f-progress*4f+band))+sin(y*9f+progress*6f+band)*w*.036f);ribbon.lineTo(x,h*y);}ribbon.close();
                vfx.setColor(Color.WHITE);
                LinearGradient silk=silkGradients[band];
                if(silk==null){silk=new LinearGradient(0,0,0,1,new int[]{Color.argb(65,135,5,42),Color.argb(band==2?170:120,220,43,65),Color.argb(100,255,129,130),Color.argb(155,167,9,45),Color.argb(50,240,99,107)},new float[]{0,.22f,.43f,.72f,1},Shader.TileMode.CLAMP);silkGradients[band]=silk;}
                seasonMatrix.setScale(1,h);silk.setLocalMatrix(seasonMatrix);vfx.setShader(silk);vfx.setAlpha(Math.round(255*life));c.drawPath(ribbon,vfx);vfx.setShader(null);vfx.setAlpha(255);
            }
            return;
        }
        int count=kind==3?18:kind==4?15:13;
        for(int k=0;k<count;k++){
            float y=(k+.36f)/count+(.11f+.035f*seed(k+8))*sin(progress*3.2f+k*2.25f);
            float x=crest(y,w)+dir*w*((seed(k+32)-.68f)*.36f+.048f*sin(progress*6.4f+k*1.8f));
            float size=d*(kind==3?8f+12f*seed(k+2):13f+21f*seed(k+2));
            float depth=.38f+.62f*Math.abs(sin(progress*7.9f+k*1.57f));
            int alpha=Math.round(255*life*(.50f+.49f*seed(k+80)));
            Bitmap sprite=ThemeSpriteAtlas.get(kind,k);if(sprite==null)sprite=particleArt(kind);
            drawTexturedSprite(c,sprite,x,h*y,size,(forward?1:-1)*progress*(140+260*seed(k+5))+k*53f,depth,alpha);
        }
        vfx.setAlpha(255);
    }
    /** Gradients and shape details give each little sprite a light-facing surface and a shaded edge. */
    private static synchronized Bitmap particleArt(int kind){
        if(kind<0||kind>=PARTICLE_ART.length||kind==0||kind==1||kind==5)return null;
        if(PARTICLE_ART[kind]!=null)return PARTICLE_ART[kind];
        Bitmap art=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(art);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Path shape=new Path(),vein=new Path();
        if(kind==2){
            shape.moveTo(12,83);shape.cubicTo(8,47,32,18,81,6);shape.cubicTo(86,42,70,71,12,83);shape.close();
            p.setShader(new LinearGradient(10,8,81,82,new int[]{0xffd7eaa1,0xff7dbb5c,0xff357c43,0xff245d37},new float[]{0,.37f,.68f,1},Shader.TileMode.CLAMP));c.drawPath(shape,p);p.setShader(null);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.5f);p.setColor(0xb8f2f8c6);vein.moveTo(10,85);vein.cubicTo(35,62,57,34,81,6);c.drawPath(vein,p);
            for(int n=0;n<4;n++){float a=n*9f; c.drawLine(26+a,69-a,17+a*.40f,53-a*1.04f,p);c.drawLine(26+a,69-a,46+a,77-a*1.18f,p);}
        }else if(kind==3){
            shape.moveTo(44,5);shape.cubicTo(73,25,78,62,52,91);shape.cubicTo(25,71,15,30,44,5);shape.close();
            p.setShader(new LinearGradient(21,6,72,85,new int[]{0xffffe9a9,0xffe2b74b,0xffa77524},null,Shader.TileMode.CLAMP));c.drawPath(shape,p);p.setShader(null);p.setColor(0xcffff4cb);p.setStrokeWidth(2);p.setStyle(Paint.Style.STROKE);vein.moveTo(44,12);vein.cubicTo(45,34,49,70,52,85);c.drawPath(vein,p);
        }else{
            shape.moveTo(47,88);shape.cubicTo(12,66,7,24,33,13);shape.cubicTo(46,2,58,16,60,20);shape.cubicTo(72,3,91,18,88,44);shape.cubicTo(83,67,61,80,47,88);shape.close();
            p.setShader(new LinearGradient(16,11,74,90,new int[]{0xfffff5f2,0xffffc3d6,0xffd96b9a,0xffbd4779},new float[]{0,.35f,.77f,1},Shader.TileMode.CLAMP));c.drawPath(shape,p);p.setShader(null);p.setStyle(Paint.Style.STROKE);p.setColor(0x92fff6f8);p.setStrokeWidth(1.5f);vein.moveTo(47,85);vein.cubicTo(40,63,36,42,34,19);c.drawPath(vein,p);
        }
        PARTICLE_ART[kind]=art;return art;
    }
    @Override protected boolean drawChild(Canvas c,View child,long drawingTime){
        if(!revealing||(child!=outgoing&&child!=incoming))return super.drawChild(c,child,drawingTime);
        boolean leftSide=child==incoming?forward:!forward;
        int coverage=RevealGeometry.maskCoverage(leftSide,minFront,maxFront,getWidth());
        if(coverage<0)return false;
        if(coverage>0)return super.drawChild(c,child,drawingTime);
        Path mask=child==incoming?revealed:remaining;
        int w=getWidth(),h=getHeight(),l=RevealGeometry.bandLeft(minFront,w),r=RevealGeometry.bandRight(maxFront,w);
        boolean hasSolid=leftSide?l>0:r<w;
        // Only split a cached GPU layer and only when the nonrectangular
        // frontier is narrow. The same mask still controls every seam pixel.
        if(c.isHardwareAccelerated()&&child.getLayerType()==View.LAYER_TYPE_HARDWARE
                &&hasSolid&&r>l&&r-l<w*.35f){
            boolean more=false;
            int save=c.save();
            if(c.clipRect(leftSide?0:r,0,leftSide?l:w,h))more=super.drawChild(c,child,drawingTime);
            c.restoreToCount(save);
            save=c.save();
            if(c.clipRect(l,0,r,h)&&c.clipPath(mask))more|=super.drawChild(c,child,drawingTime);
            c.restoreToCount(save);return more;
        }
        int save=c.save();
        boolean result=c.clipPath(mask)&&super.drawChild(c,child,drawingTime);
        c.restoreToCount(save);return result;
    }
    @Override public boolean dispatchTouchEvent(MotionEvent ev){
        int action=ev.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){swallowOldGesture=false;if(revealing){boolean incomingHit=RevealGeometry.incomingHit(kind,progress,ev.getX(),ev.getY(),getWidth(),getHeight(),forward);finishReveal();if(!incomingHit){swallowOldGesture=true;return true;}}}
        if(swallowOldGesture){if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)swallowOldGesture=false;return true;}
        return super.dispatchTouchEvent(ev);
    }
    @Override public boolean onInterceptTouchEvent(MotionEvent ev){return revealing||super.onInterceptTouchEvent(ev);}
    @Override public boolean onTouchEvent(MotionEvent ev){return revealing||super.onTouchEvent(ev);}
    @Override protected void onDetachedFromWindow(){finishReveal();super.onDetachedFromWindow();}
}