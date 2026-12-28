package com.greensteps.mobile.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;
import java.lang.ref.WeakReference;

/** A single stable atmospheric canvas. Real artwork is deformed only within its own background mesh. */
final class EnvironmentWorldDrawable extends Drawable {
    private static final int COLS=16, ROWS=24;
    private static final LruCache<Integer,Bitmap> TEXTURES=new LruCache<Integer,Bitmap>(12*1024*1024){
        @Override protected int sizeOf(Integer key,Bitmap b){return b.getAllocationByteCount();}
    };
    // Decoding even once can block first layout for seconds on a slow device. The lock
    // protects only the set of listeners, never the resource decode itself.
    private static final java.util.concurrent.ExecutorService TEXTURE_IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final java.util.Map<Integer,java.util.List<WeakReference<View>>> pending=new java.util.HashMap<>();
    private static final java.util.Set<Integer> failed=new java.util.HashSet<>();
    private static final android.os.Handler UI=new android.os.Handler(android.os.Looper.getMainLooper());
    private final WeakReference<View> owner;
    private Bitmap currentBitmap,previousBitmap;
    private final Paint imagePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Paint atmosphere=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint naturalSpritePaint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF naturalSpriteBounds=new RectF();
    private final Path movingWater=new Path();
    private final EnvironmentOptics optics=new EnvironmentOptics();
    private final Matrix lightMatrix=new Matrix();
    private final RadialGradient[] sunlight=new RadialGradient[6];
    private final LinearGradient waterBand=new LinearGradient(0,-1,0,1,
        new int[]{Color.TRANSPARENT,Color.argb(48,238,255,255),Color.argb(82,255,255,250),Color.TRANSPARENT},
        new float[]{0f,.40f,.56f,1f},Shader.TileMode.CLAMP);
    private final float[][] meshByTheme=new float[6][];
    private final float[] meshTime=new float[6];
    private final int[] meshWidth=new int[6],meshHeight=new int[6];
    private final Rect visible=new Rect(), anchored=new Rect();
    private int anchorOffset;
    private final int[] screenOrigin=new int[2];
    private final Runnable frame=this::invalidateSelf;
    private final boolean dark;
    private float fraction=1f;
    private EnvironmentVisuals.Profile current,previous;
    private boolean reported,initialReported;
    private final AmbientFramePacer pacer=new AmbientFramePacer();
    private float lastRenderedTime;
    private boolean lastDetailed;

    EnvironmentWorldDrawable(View view,boolean dark,boolean header,EnvironmentVisuals.Profile p){
        owner=new WeakReference<>(view);this.dark=dark;current=previous=p;
    }
    static int textureResource(int k){return switch(k){
        case 0 -> R.drawable.gs_sea_surface;case 1 -> R.drawable.gs_mountain_surface;
        case 2 -> R.drawable.gs_forest_surface;case 3 -> R.drawable.gs_field_surface;
        case 4 -> R.drawable.gs_flower_surface;case 5 -> R.drawable.gs_festival_surface;
        default -> R.drawable.gs_forest_surface;
    };}
    private static Bitmap texture(View v,int k){
        int id=textureResource(k);Bitmap cached=TEXTURES.get(id);if(cached!=null)return cached;
        final android.content.res.Resources resources=v.getResources();
        boolean start;
        synchronized(pending){
            cached=TEXTURES.get(id);if(cached!=null)return cached;
            if(failed.contains(id))return null;
            java.util.List<WeakReference<View>> listeners=pending.get(id);
            start=listeners==null;
            if(start){listeners=new java.util.ArrayList<>();pending.put(id,listeners);}
            boolean seen=false;
            for(WeakReference<View> ref:listeners)if(ref.get()==v){seen=true;break;}
            if(!seen)listeners.add(new WeakReference<>(v));
        }
        if(start)TEXTURE_IO.execute(()->{
            Bitmap decoded=null;
            try{decoded=BitmapFactory.decodeResource(resources,id);if(decoded!=null)TEXTURES.put(id,decoded);}
            catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsWorld","Background art unavailable",e);}
            java.util.List<WeakReference<View>> listeners;
            synchronized(pending){listeners=pending.remove(id);if(decoded==null)failed.add(id);}
            UI.post(()->{if(listeners!=null)for(WeakReference<View> ref:listeners){View target=ref.get();if(target!=null&&target.isAttachedToWindow())target.invalidate();}});
        });
        return null;
    }
    void setAnchorOffset(int pixels){int value=Math.max(0,pixels);if(value!=anchorOffset){anchorOffset=value;invalidateSelf();}}
    void change(EnvironmentVisuals.Profile p,float f){if(current!=p){previous=current;previousBitmap=currentBitmap;current=p;currentBitmap=null;}fraction=Math.max(0,Math.min(1,f));invalidateSelf();}
    @Override public void draw(@NonNull Canvas c){
        View v=owner.get();if(v==null||!v.getLocalVisibleRect(visible))return;
        Rect b=getBounds();if(b.isEmpty())return;
        int top=Math.max(b.top,visible.top),bottom=Math.min(b.bottom,visible.bottom);if(bottom<=top)return;
        if(currentBitmap==null)currentBitmap=texture(v,current.pattern());
        if(current.pattern()>=2)ThemeSpriteAtlas.request(v);
        Bitmap next=currentBitmap,old=previousBitmap;
        // A completed transition must not keep decoding or holding its old texture.
        if(fraction>=.999f&&next!=null){previous=current;previousBitmap=null;old=null;}
        boolean live=Motion.ambientAllowed(v)&&v.isShown()&&v.getWindowVisibility()==View.VISIBLE&&v.isAttachedToWindow()&&v.hasWindowFocus();
        if(next!=null&&!initialReported){initialReported=true;android.util.Log.i("GreenStepsWorld","Initial scene kind="+current.pattern()+" live="+live+" focus="+v.hasWindowFocus()+" animation="+Motion.enabled());}
        boolean yielding=live&&WavePageContainer.windowRevealing(v);
        long frameDelay=live&&!yielding?pacer.nextDelay(SystemClock.uptimeMillis(),Motion.balanced(v)):33L;
        boolean detailed=live&&(yielding?lastDetailed:frameDelay<100L);
        float time=live?(yielding?lastRenderedTime:(SystemClock.uptimeMillis()%600000L)*.001f):0f;
        if(live&&!yielding){lastRenderedTime=time;lastDetailed=detailed;}
        int clip=c.save();c.clipRect(b.left,top,b.right,bottom);
        Rect scene=b;
        if(anchorOffset>0){EnvironmentVisuals.World world=EnvironmentVisuals.world(current);atmosphere.setShader(null);atmosphere.setStyle(Paint.Style.FILL);atmosphere.setColor(dark?world.darkPaper():world.paper());c.drawRect(b,atmosphere);anchored.set(b);anchored.offset(0,Math.min(anchorOffset,b.height()-1));scene=anchored;}
        if(next==null){
            if(old!=null)render(c,scene,old,previous.pattern(),time,255,live,detailed);
            else{EnvironmentVisuals.World world=EnvironmentVisuals.world(current);atmosphere.setShader(null);atmosphere.setStyle(Paint.Style.FILL);atmosphere.setColor(dark?world.darkPaper():world.paper());c.drawRect(scene,atmosphere);}
        }else if(old!=null&&next!=old&&fraction<.999f){
            render(c,scene,old,previous.pattern(),time,255,live,detailed);render(c,scene,next,current.pattern(),time,Math.round(255*fraction),live,detailed);
        }else render(c,scene,next,current.pattern(),time,255,live,detailed);
        if(dark){atmosphere.setShader(null);atmosphere.setColor(0xc415252c);c.drawRect(b,atmosphere);}
        // Protect system icons from busy scenery on edge-to-edge detail/activity roots.
        androidx.core.view.WindowInsetsCompat wi=androidx.core.view.ViewCompat.getRootWindowInsets(v);
        if(wi!=null){
            int bar=wi.getInsets(androidx.core.view.WindowInsetsCompat.Type.statusBars()|androidx.core.view.WindowInsetsCompat.Type.displayCutout()).top;v.getLocationOnScreen(screenOrigin);
            int cut=Math.max(0,Math.min(b.height(),bar-screenOrigin[1]));
            if(cut>0){EnvironmentVisuals.World world=EnvironmentVisuals.world(current);atmosphere.setShader(null);atmosphere.setStyle(Paint.Style.FILL);atmosphere.setColor(dark?world.darkPaper():world.paper());c.drawRect(b.left,b.top,b.right,b.top+cut,atmosphere);}
        }
        c.restoreToCount(clip);
        if(!reported&&next!=null&&live){reported=true;android.util.Log.i("GreenStepsWorld","Live art drawn id="+v.getId()+" kind="+current.pattern()+" detailed="+detailed);}
        if(live&&!yielding&&isVisible()&&next!=null)v.postInvalidateDelayed(frameDelay);else pacer.pause();
    }
    private static float sin(float v){return (float)Math.sin(v);}
    private static float cos(float v){return (float)Math.cos(v);}
    private static float smooth(float a,float b,float x){float t=Math.max(0,Math.min(1,(x-a)/(b-a)));return t*t*(3-2*t);}
    private static float gauss(float x){return (float)Math.exp(-x*x);}
    private void render(Canvas c,Rect b,Bitmap texture,int k,float t,int alpha,boolean live,boolean detailed){
        float w=b.width(),h=b.height();float cycle=(t%9f)/9f;float arrival=smooth(.02f,.14f,cycle)*(1f-smooth(.72f,.98f,cycle));
        imagePaint.setShader(null);imagePaint.setColor(Color.WHITE);imagePaint.setAlpha(alpha);
        if(!live){c.drawBitmap(texture,null,b,imagePaint);if(k==0){atmosphere.setShader(null);atmosphere.setColor(Color.argb(Math.round(alpha*.29f),255,255,250));c.drawRect(b,atmosphere);}imagePaint.setAlpha(255);return;}
        if(!detailed){c.drawBitmap(texture,null,b,imagePaint);}else{
        // During a reveal the atmosphere clock is frozen but the banner anchor
        // may still move. Reuse exact mesh geometry in local coordinates.
        float[] mesh=meshByTheme[k];
        boolean fresh=mesh==null;
        if(fresh){mesh=new float[(COLS+1)*(ROWS+1)*2];meshByTheme[k]=mesh;}
        if(fresh||meshTime[k]!=t||meshWidth[k]!=b.width()||meshHeight[k]!=b.height()){
        meshTime[k]=t;meshWidth[k]=b.width();meshHeight[k]=b.height();
        int i=0;
        for(int row=0;row<=ROWS;row++){
            float y=row/(float)ROWS;
            for(int col=0;col<=COLS;col++){
                float x=col/(float)COLS,dx=0,dy=0;
                if(live){
                    // Leave mesh perimeter secure and never move any UI above this canvas.
                    float edge=sin((float)Math.PI*x)*sin((float)Math.PI*y);
                    float canopy=(1-smooth(.09f,.39f,y));
                    switch(k){
                        case 0 -> {float crest=gauss((y-(cycle*1.60f-.27f+sin(x*5.0f)*.07f))*11f)*arrival; dx=(sin(y*14+x*3+t*1.55f)+sin(y*6-t*.8f))*.022f+crest*.038f;dy=(cos(x*12-y*4+t*1.18f)+sin(x*5+y*6-t*.92f))*.018f-crest*.049f;}
                        case 1 -> {dx=sin(x*5+y*8+t*.26f)*.004f;dy=sin(x*6-t*.25f)*.003f;}
                        case 2 -> {dx=sin(y*10+x*5+t*1.1f)*.034f*canopy;dy=cos(x*7+t*.8f)*.007f*canopy;}
                        case 3 -> {dx=sin(y*12+x*7-t*.9f)*.027f*canopy;dy=sin(x*4+t*.7f)*.004f*canopy;}
                        case 4 -> {float side=smooth(.30f,.95f,x);dx=sin(x*6+y*9+t*.87f)*.032f*canopy*side;dy=cos(x*8-t*.71f)*.008f*canopy*side;}
                        case 5 -> {float region=canopy*smooth(.55f,.98f,x);dx=sin(y*8+x*5+t*.66f)*.006f*region;dy=sin(x*6-t*.70f)*.003f*region;}
                    }
                    dx*=edge;dy*=edge;
                }
                mesh[i++]=w*(x+dx);mesh[i++]=h*(y+dy);
            }
        }
        }
        int meshSave=c.save();c.translate(b.left,b.top);
        c.drawBitmapMesh(texture,COLS,ROWS,mesh,0,null,0,imagePaint);c.restoreToCount(meshSave);}
        if(k==0){atmosphere.setShader(null);atmosphere.setColor(Color.argb(Math.round(alpha*.29f),255,255,250));c.drawRect(b,atmosphere);}
        if(live&&alpha>0){
            if(detailed)optics.draw(c,b,k,t,alpha);
            if(k==0)drawWaterLight(c,b,t,alpha,detailed);else if(k>=2)drawNaturalEdge(c,b,k,t,alpha);
            int light=Math.round(alpha*(k==0?.09f*arrival:k==1?.15f:k==5?.08f:.10f));
            float cx=b.left+w*(k==5?.79f+.10f*sin(t*.38f):.50f+.30f*sin(t*.26f));
            float cy=b.top+h*(k==0?cycle*1.1f-.04f:k==1?.24f+.075f*sin(t*.42f):.20f+.07f*sin(t*.31f));
            if(light>0){
                atmosphere.setColor(Color.WHITE);
                RadialGradient sun=sunlight[k];
                if(sun==null){sun=new RadialGradient(0,0,1,
                    new int[]{Color.rgb(255,k==5?201:255,k==3||k==5?167:252),Color.TRANSPARENT},null,Shader.TileMode.CLAMP);sunlight[k]=sun;}
                float radius=Math.max(1,w*.46f);lightMatrix.setScale(radius,radius);lightMatrix.postTranslate(cx,cy);sun.setLocalMatrix(lightMatrix);
                atmosphere.setShader(sun);atmosphere.setAlpha(light);
                c.drawRect(b,atmosphere);atmosphere.setShader(null);atmosphere.setAlpha(255);
            }
        }
        imagePaint.setAlpha(255);
    }
    /** Sparse photographic details live underneath the content, near the edges only.
     * Time envelope makes them intermittent; the static art remains dominant. */
    private void drawNaturalEdge(Canvas c,Rect b,int kind,float time,int alpha){
        View v=owner.get();if(v==null)return;float d=v.getResources().getDisplayMetrics().density,w=b.width(),h=b.height();
        int count=kind==5?1:kind==3?3:2;
        for(int n=0;n<count;n++){
            Bitmap bitmap=ThemeSpriteAtlas.get(kind,n);if(bitmap==null)continue;
            float phase=((time/13f+n*.39f)%1f),envelope=smooth(.08f,.25f,phase)*(1-smooth(.57f,.90f,phase));
            if(envelope<=0)continue;
            float x=b.left+w*OpticalMotion.spriteX(kind,n,phase,time);
            float y=b.top+h*OpticalMotion.spriteY(kind,n,phase,time);
            float size=d*(kind==5?38f:kind==3?10f+3f*n:15f+6f*n);
            float sc=size/Math.max(bitmap.getWidth(),bitmap.getHeight()),sw=bitmap.getWidth()*sc,sh=bitmap.getHeight()*sc;
            int save=c.save();c.translate(x,y);c.rotate(OpticalMotion.spriteAngle(kind,n,phase,time));c.scale(OpticalMotion.spriteTurn(kind,n,phase,time),1);
            naturalSpriteBounds.set(-sw*.5f,-sh*.5f,sw*.5f,sh*.5f);naturalSpritePaint.setAlpha(Math.round(alpha*envelope*(kind==5?.18f:.36f)));c.drawBitmap(bitmap,null,naturalSpriteBounds,naturalSpritePaint);c.restoreToCount(save);
        }
        naturalSpritePaint.setAlpha(255);
    }
    /** Broad and soft sunlight on water, followed by a narrow broken crest. It is only drawn beneath the interface. */
    private void drawWaterLight(Canvas c,Rect b,float t,int alpha,boolean detailed){
        float w=b.width(),h=b.height();
        for(int n=0;n<(detailed?2:1);n++){
            float phase=((t/9f+n*.52f)%1f);
            float fade=smooth(.02f,.18f,phase)*(1f-smooth(.62f,.98f,phase));
            float level=.05f+phase*.67f;
            float y0=b.top+h*level;
            // The light slowly travels through the water, fading into the near-white shore.
            atmosphere.setStyle(Paint.Style.FILL);atmosphere.setColor(Color.WHITE);
            lightMatrix.setScale(1,Math.max(1,h*.10f));lightMatrix.postTranslate(0,y0);waterBand.setLocalMatrix(lightMatrix);
            atmosphere.setShader(waterBand);atmosphere.setAlpha(Math.round(alpha*fade));
            c.drawRect(b.left,Math.max(b.top,y0-h*.10f),b.right,Math.min(b.bottom,y0+h*.10f),atmosphere);atmosphere.setShader(null);atmosphere.setAlpha(255);
            movingWater.reset();
            for(int j=0;j<=48;j++){
                float x=j/48f;
                float y=y0+h*(.028f*sin(x*7.8f+t*.58f+n)+.010f*sin(x*17f-t*.55f));
                if(j==0)movingWater.moveTo(b.left+w*x,y);else movingWater.lineTo(b.left+w*x,y);
            }
            atmosphere.setStyle(Paint.Style.STROKE);atmosphere.setStrokeCap(Paint.Cap.ROUND);
            atmosphere.setStrokeWidth(Math.max(1,w*.009f));atmosphere.setColor(Color.argb(Math.round(alpha*.12f*fade),240,255,255));c.drawPath(movingWater,atmosphere);
            // Broken reflected light rather than one continuous white line.
            for(int j=0;j<15;j++){float x=(j+.24f*sin(j*3.9f+t*.4f))/15f;float x2=Math.min(1,x+.025f+.02f*sin(j*4.7f+t*.7f));float y=y0+h*(.028f*sin(x*7.8f+t*.58f+n)+.010f*sin(x*17f-t*.55f));float y2=y0+h*(.028f*sin(x2*7.8f+t*.58f+n)+.010f*sin(x2*17f-t*.55f));atmosphere.setStrokeWidth(Math.max(1,w*.0018f));atmosphere.setColor(Color.argb(Math.round(alpha*.54f*fade*(.5f+.5f*sin(j*5.3f+t))),255,255,255));c.drawLine(b.left+x*w,y,b.left+x2*w,y2,atmosphere);}
            atmosphere.setStyle(Paint.Style.FILL);
        }
    }
    @Override public boolean setVisible(boolean v,boolean restart){if(!v)unscheduleSelf(frame);return super.setVisible(v,restart);}
    @Override public void setAlpha(int a){}
    @Override public void setColorFilter(@Nullable ColorFilter f){}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}
