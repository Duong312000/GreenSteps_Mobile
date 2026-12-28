package com.greensteps.mobile.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.greensteps.mobile.R;
import java.util.WeakHashMap;

/** A one-shot skin reveal using an original alpha-textured foreground asset.
 * All layers are rendered in the editorial content overlay, never the destination banner. */
final class ForestReveal extends Drawable implements Runnable {
    private static final long DURATION=960L;
    private static final WeakHashMap<View,ForestReveal> running=new WeakHashMap<>();
    private static final WeakHashMap<View,Long> awaiting=new WeakHashMap<>();
    private final View host;
    private final Bitmap sprite;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Rect area=new Rect();
    private final RectF dest=new RectF();
    private long started;
    private ForestReveal(View host,Bitmap sprite){this.host=host;this.sprite=sprite;}
    static void play(View host){
        if(!Motion.ambientAllowed(host)||!host.isShown()||!host.isAttachedToWindow())return;
        Rect visible=new Rect();if(!host.getLocalVisibleRect(visible)||visible.height()<64*host.getResources().getDisplayMetrics().density)return;
        Bitmap sprite=ForestAtlas.get();
        if(sprite==null){
            long token=SystemClock.uptimeMillis();awaiting.put(host,token);
            java.lang.ref.WeakReference<View> ref=new java.lang.ref.WeakReference<>(host);
            ForestAtlas.request(host,()->{
                View view=ref.get();if(view==null||!java.util.Objects.equals(awaiting.get(view),token))return;
                awaiting.remove(view);
                if(SystemClock.uptimeMillis()-token<1500&&EnvironmentVisuals.last(view.getContext())==EnvironmentTheme.FOREST)play(view);
            });
            return;
        }
        ForestReveal prior=running.remove(host);if(prior!=null)prior.finish();
        ForestReveal fx=new ForestReveal(host,sprite);fx.setBounds(0,0,host.getWidth(),host.getHeight());running.put(host,fx);
        android.util.Log.i("GreenStepsWorld","Forest layered skin reveal played");fx.started=SystemClock.uptimeMillis();host.getOverlay().add(fx);host.postOnAnimation(fx);
    }
    private void finish(){host.removeCallbacks(this);host.getOverlay().remove(this);if(running.get(host)==this)running.remove(host);}
    @Override public void run(){
        if(!host.isAttachedToWindow()||!host.isShown()||!host.hasWindowFocus()||!Motion.ambientAllowed(host)||SystemClock.uptimeMillis()-started>=DURATION){finish();return;}
        invalidateSelf();host.postOnAnimation(this);
    }
    @Override public void draw(@NonNull Canvas c){
        if(sprite==null||!host.getLocalVisibleRect(area)||area.width()==0||area.height()==0)return;
        float p=Math.max(0,Math.min(1,(SystemClock.uptimeMillis()-started)/(float)DURATION));
        float envelope=(float)Math.sin(Math.PI*p);
        float spring=1f-(float)Math.pow(1f-Math.min(1f,p*2f),3);
        float exit=(float)Math.pow(Math.max(0,(p-.50f)*2),2);
        float w=area.width(),h=area.height(),u=area.left,v=area.top;
        int save=c.save();c.clipRect(area);
        // A diagonal god-ray opens the view, then recedes; artwork stays at the edges.
        float lightX=u+w*(-.28f+p*1.51f);
        paint.setShader(new LinearGradient(lightX-w*.30f,v,lightX+w*.28f,v+h*.58f,new int[]{0x00f4e5ab,((int)(envelope*76)<<24)|0x00fff0b6,0x00e3f4b9},new float[]{0,.48f,1},Shader.TileMode.CLAMP));
        c.drawRect(area,paint);paint.setShader(null);
        float bw=w*.58f,bh=bw*sprite.getHeight()/sprite.getWidth();
        float in=(spring*.65f-exit*.87f)*bw;
        int alpha=(int)(255*Math.min(1f,envelope*1.7f));
        // Front and rear sprites travel at different rates and angles, giving real parallax.
        branch(c,u+w+bw*.19f-in,v+h*.10f-exit*h*.18f,bw,bh,-17f+30f*p,false,alpha);
        branch(c,u-bw*.45f+in*.70f,v+h*.76f+exit*h*.16f,bw*.84f,bh*.84f,18f-25f*p,true,(int)(alpha*.76f));
        // Sparse luminous pollen, with a non-uniform depth and velocity, never an input layer.
        for(int i=0;i<34;i++){
            float depth=.22f+.78f*((i*13%31)/31f),r=(i*19%37)/37f;
            float x=u+w*((r+p*(.18f+.28f*depth))%1f),y=v+h*((i*.137f-p*(.12f+.44f*depth)+2f)%1f);
            float rad=(.8f+2.4f*depth)*host.getResources().getDisplayMetrics().density;
            int opacity=(int)(envelope*(70+105*depth));paint.setColor((opacity<<24)|0x00fff0ad);c.drawCircle(x,y,rad,paint);
            paint.setColor(((opacity/5)<<24)|0x00d7f2a2);c.drawCircle(x,y,rad*2.8f,paint);
        }
        c.restoreToCount(save);
    }
    private void branch(Canvas c,float centerX,float centerY,float width,float height,float angle,boolean flip,int alpha){
        int save=c.save();c.translate(centerX,centerY);c.rotate(angle);if(flip)c.scale(-1,1);
        dest.set(-width*.5f,-height*.5f,width*.5f,height*.5f);paint.setColor(Color.WHITE);paint.setAlpha(alpha);c.drawBitmap(sprite,null,dest,paint);paint.setAlpha(255);c.restoreToCount(save);
    }
    @Override public void setAlpha(int a){}
    @Override public void setColorFilter(@Nullable ColorFilter cf){}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
