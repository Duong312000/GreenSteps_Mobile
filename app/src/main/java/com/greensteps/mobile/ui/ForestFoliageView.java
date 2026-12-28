package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;

/** Original alpha foliage atlas, physically shaded and GPU-bent as a foreground
 * layer. Its entrance, drifting seeds and wind have a different composition from the sea. */
public final class ForestFoliageView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private static final java.util.concurrent.Executor SHADER_IO=java.util.concurrent.Executors.newSingleThreadExecutor();
    private static final android.os.Handler UI=new android.os.Handler(android.os.Looper.getMainLooper());
    private Bitmap asset;private Object gpu;private boolean failed,preparing,requested;
    private final AmbientFramePacer pacer=new AmbientFramePacer();
    private long entered=SystemClock.uptimeMillis();
    public ForestFoliageView(Context c,@Nullable AttributeSet a){
        super(c,a);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);setClickable(false);setFocusable(false);
    }
    @Override protected void onVisibilityChanged(View changed,int visibility){
        super.onVisibilityChanged(changed,visibility);if(visibility==VISIBLE){entered=SystemClock.uptimeMillis();invalidate();}
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);pacer.pause();if(focused)invalidate();}
    private void requestAsset(){
        if(requested)return;requested=true;
        java.lang.ref.WeakReference<ForestFoliageView> ref=new java.lang.ref.WeakReference<>(this);
        ForestAtlas.request(this,()->{ForestFoliageView view=ref.get();if(view!=null){view.asset=ForestAtlas.get();view.invalidate();}});
    }
    @androidx.annotation.RequiresApi(33)
    private void prepareShader(){
        if(preparing||failed||gpu!=null||asset==null)return;
        preparing=true;
        final Bitmap texture=asset;
        java.lang.ref.WeakReference<ForestFoliageView> ref=new java.lang.ref.WeakReference<>(this);
        SHADER_IO.execute(()->{
            Object prepared=null;
            try{prepared=new Api33(texture);}catch(RuntimeException|OutOfMemoryError e){android.util.Log.w("GreenStepsWorld","Forest GPU wind unavailable",e);}
            final Object result=prepared;
            UI.post(()->{
                ForestFoliageView view=ref.get();if(view==null)return;
                view.preparing=false;view.gpu=result;view.failed=result==null;
                if(result!=null)android.util.Log.i("GreenStepsWorld","Forest alpha foliage GPU wind ready");
                if(view.isAttachedToWindow())view.invalidate();
            });
        });
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(asset==null){asset=ForestAtlas.get();if(asset==null){requestAsset();return;}}
        if(asset==null||getWidth()<1||getHeight()<1)return;
        boolean live=Motion.ambientAllowed(this)&&isShown()&&hasWindowFocus();
        long frameDelay=live?pacer.nextDelay(SystemClock.uptimeMillis()):33L; boolean detailed=live&&frameDelay<100L;
        float t=live?(SystemClock.uptimeMillis()-entered)/1000f:4f;
        float reveal=live?Math.min(1f,t/.94f):1f;float ease=1f-(1f-reveal)*(1f-reveal)*(1f-reveal);
        float w=getWidth(),h=getHeight(),dw=Math.max(h*1.6f,w*.47f),dh=dw*asset.getHeight()/asset.getWidth();
        float left=w-dw*.84f+(1-ease)*dw*.29f,top=h-dh*.89f;
        int save=c.save();c.clipRect(Math.max(0,w*.52f),0,w,h);
        if(Build.VERSION.SDK_INT>=33&&detailed&&c.isHardwareAccelerated()&&!failed){
            try{
                if(gpu==null)prepareShader();
                else ((Api33)gpu).draw(c,paint,left,top,dw,dh,t,ease);
            }catch(RuntimeException e){gpu=null;failed=true;}
        }
        if(gpu==null||failed||!detailed||!c.isHardwareAccelerated()){
            paint.setAlpha(Math.round(ease*255));c.save();c.rotate((float)Math.sin(t*.9f)*1.5f,w,h);
            c.drawBitmap(asset,null,new RectF(left,top,left+dw,top+dh),paint);c.restore();paint.setAlpha(255);
        }
        paint.setShader(null);
        for(int i=0;i<14;i++){
            float seed=(i*37%97)/97f,depth=.25f+.75f*((i*13%31)/31f);
            float x=w*(.56f+.42f*((seed+t*(.014f+.02f*depth))%1f));
            float y=h*(1f-((i*.173f+t*.09f*depth)%1f));
            float a=(float)(.32+.34*Math.sin(t*1.4+i));int alpha=(int)(Math.max(.08,a)*ease*190);
            float radius=(.6f+depth*1.8f)*getResources().getDisplayMetrics().density;
            paint.setColor((alpha<<24)|0x00f9dc83);c.drawCircle(x,y,radius,paint);
            paint.setColor(((alpha/4)<<24)|0x00d9f4a3);c.drawCircle(x,y,radius*2.3f,paint);
        }
        c.restoreToCount(save);if(live)postInvalidateDelayed(frameDelay);else pacer.pause();
    }
    @androidx.annotation.RequiresApi(33)
    private static class Api33{
        private final RuntimeShader shader=new RuntimeShader(
            "uniform shader foliage;uniform float2 extent;uniform float2 imageSize;uniform float time;uniform float arrival;"+
            "half4 main(float2 p){float2 uv=p/extent;float sway=(1.-uv.x)*(1.-uv.x)*sin(time*1.25+uv.y*3.0)*.040;float flex=(1.-uv.x)*sin(time*.87+uv.x*4.-uv.y*2.)*.025;float2 tex=uv+float2(sway,flex);if(tex.x<0.||tex.x>1.||tex.y<0.||tex.y>1.)return half4(0.);half4 leaf=foliage.eval(tex*imageSize);float gleam=exp(-pow(abs((uv.x+uv.y*.35)-(.7+.32*sin(time*.72)))*8.,2.));float3 gold=float3(.20,.14,.025)*gleam;return half4(half3(clamp(float3(leaf.rgb)+gold*float(leaf.a)*.55,0.,1.)*arrival),half(leaf.a*arrival));}");
        Api33(Bitmap b){shader.setInputShader("foliage",new BitmapShader(b,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP));shader.setFloatUniform("imageSize",b.getWidth(),b.getHeight());}
        void draw(Canvas c,Paint p,float x,float y,float w,float h,float t,float a){shader.setFloatUniform("extent",w,h);shader.setFloatUniform("time",t);shader.setFloatUniform("arrival",a);int save=c.save();c.translate(x,y);p.setShader(shader);p.setColor(Color.WHITE);c.drawRect(0,0,w,h,p);p.setShader(null);c.restoreToCount(save);}
    }
}
