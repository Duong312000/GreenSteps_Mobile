package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;
import androidx.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Opt-in press optics on ordinary native card/row surfaces. The existing
 * layout owns its click, nested controls and parent scrolling exactly as before. */
public final class CinematicActionLayout extends LinearLayout {
    private static final WeakHashMap<View,WeakReference<CinematicActionLayout>> ACTIVE=new WeakHashMap<>();
    private final PressVfxMotion motion=new PressVfxMotion();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path border=new Path(),clip=new Path();
    private final Rect located=new Rect();
    private final RectF frame=new RectF();
    private final Matrix transform=new Matrix();
    private final int slop;
    private final float dp;
    private float downX,downY;
    private LinearGradient light,rimGlow,rimSpecular;
    private int ink,accent,pattern;
    private View photo;
    private WeakReference<View> activeWindow;
    private long pendingFxFrame;

    public CinematicActionLayout(Context c){this(c,null);}
    public CinematicActionLayout(Context c,@Nullable AttributeSet attrs){this(c,attrs,0);}
    public CinematicActionLayout(Context c,@Nullable AttributeSet attrs,int defStyle){
        super(c,attrs,defStyle);slop=ViewConfiguration.get(c).getScaledTouchSlop();
        dp=getResources().getDisplayMetrics().density;
    }

    /** Catalog mode uses only the existing photo-frame edge, not a replacement photo. */
    void setCatalogFrame(View existingPhoto){photo=existingPhoto;}
    void resetPressSurface(){
        boolean wasActive=motion.active(SystemClock.uptimeMillis());
        motion.cancel();pendingFxFrame=0L;light=null;rimGlow=null;rimSpecular=null;
        View root=activeWindow==null?null:activeWindow.get();activeWindow=null;
        if(root!=null){
            WeakReference<CinematicActionLayout> current=ACTIVE.get(root);
            if(current!=null&&current.get()==this)ACTIVE.remove(root);
        }
        if(wasActive)invalidate();
    }

    @Override public boolean onTouchEvent(MotionEvent event){
        int action=event.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){
            boolean accepted=super.onTouchEvent(event);
            if(accepted&&isEnabled()&&isClickable()&&allowed()){
                startPress(event.getX(),event.getY());
            }
            return accepted;
        }
        if(action==MotionEvent.ACTION_CANCEL){resetPressSurface();}
        else if(action==MotionEvent.ACTION_MOVE){
            if(Math.abs(event.getX()-downX)>slop||Math.abs(event.getY()-downY)>slop)resetPressSurface();
        }else if(action==MotionEvent.ACTION_UP){
            if(motion.active(SystemClock.uptimeMillis())){
                motion.up(SystemClock.uptimeMillis());invalidate();
            }
        }
        return super.onTouchEvent(event);
    }

    private boolean allowed(){
        return Motion.ambientAllowed(this)&&!WavePageContainer.windowRevealing(this)
                &&isAttachedToWindow()&&hasWindowFocus()&&isShown();
    }
    private void startPress(float x,float y){
        resetPressSurface();
        View root=getRootView();
        WeakReference<CinematicActionLayout> current=ACTIVE.get(root);
        CinematicActionLayout previous=current==null?null:current.get();
        if(previous!=null&&previous!=this)previous.resetPressSurface();
        ACTIVE.put(root,new WeakReference<>(this));activeWindow=new WeakReference<>(root);
        downX=x;downY=y;
        EnvironmentVisuals.Profile palette=EnvironmentVisuals.profile(EnvironmentVisuals.last(getContext()));
        ink=palette.ink();accent=palette.accent();pattern=palette.pattern();
        int body=androidx.core.graphics.ColorUtils.blendARGB(ink,accent,.23f);
        light=new LinearGradient(-1,0,1,0,new int[]{0x00ffffff,(0x32<<24)|(body&0xffffff),
                (0x92<<24)|(body&0xffffff),0xf2fffdf7,(0xa0<<24)|(accent&0xffffff),
                (0x29<<24)|(body&0xffffff),0x00ffffff},
                new float[]{0,.16f,.38f,.49f,.58f,.80f,1},Shader.TileMode.CLAMP);
        if(photo!=null){
            // A shaded colored material rim + independent narrow luminous crest.
            // Strong enough over both bright sky and dark scenic image edges.
            int saturated=androidx.core.graphics.ColorUtils.blendARGB(ink,accent,.42f);
            int frost=androidx.core.graphics.ColorUtils.blendARGB(accent,Color.WHITE,.55f);
            rimGlow=new LinearGradient(-1,0,1,0,new int[]{
                    0x00ffffff,(0x44<<24)|(ink&0xffffff),(0xa0<<24)|(saturated&0xffffff),
                    (0xca<<24)|(saturated&0xffffff),(0xe0<<24)|(frost&0xffffff),
                    (0xb0<<24)|(accent&0xffffff),(0x45<<24)|(saturated&0xffffff),0x00ffffff},
                    new float[]{0,.12f,.30f,.43f,.51f,.61f,.81f,1},Shader.TileMode.CLAMP);
            rimSpecular=new LinearGradient(-1,0,1,0,new int[]{
                    0x00ffffff,0x18ffffff,(0x90<<24)|(accent&0xffffff),
                    0xf9fffdf4,0xffffffff,(0xbf<<24)|(frost&0xffffff),0x20ffffff,0x00ffffff},
                    new float[]{0,.28f,.40f,.47f,.53f,.61f,.74f,1},Shader.TileMode.CLAMP);
        }
        motion.down(SystemClock.uptimeMillis());invalidate();
    }

    @Override protected void dispatchDraw(Canvas c){
        long time=SystemClock.uptimeMillis();
        boolean animate=motion.active(time)&&allowed()&&isEnabled();
        if(!animate&&activeWindow!=null)resetPressSurface();
        // Row optical material belongs underneath the original label/icon.
        if(animate&&photo==null)drawRow(c,time);
        super.dispatchDraw(c);
        // Photo edge accent is deliberately separate from the actual image view,
        // so the shared-element photo stays pixel-identical to its original.
        if(animate&&photo!=null)drawCatalog(c,time);
        if(animate&&motion.needsFrame(time))pendingFxFrame=Motion.schedulePressFrame(this,time,pendingFxFrame);
    }

    private void drawRow(Canvas c,long time){
        float force=motion.force(time),energy=motion.impact(time);
        float phase=motion.released()?motion.release(time):motion.ingress(time);
        float t=PressVfxMotion.frontTravel(phase);
        int saved=c.save();c.clipRect(0,0,getWidth(),getHeight());
        float reach=Math.max(getWidth()-downX,downX);
        float side=downX<getWidth()*.5f?1:-1;
        float cx=downX+side*reach*t;
        float strength=Math.min(1f,.55f*energy+.12f*force);
        if(light!=null&&strength>.005f){
            transform.setScale(side*Math.max(dp*24,getWidth()*.25f),Math.max(dp,getHeight()));
            transform.postRotate(side*-13f);transform.postTranslate(cx,getHeight()*.55f);
            light.setLocalMatrix(transform);
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setShader(light);
            paint.setAlpha(Math.round(strength*255));c.drawRect(0,0,getWidth(),getHeight(),paint);paint.setShader(null);
        }
        if(force>.003f||energy>.01f){
            // Fine leading edge echoes; the original foreground/ripple and text
            // are untouched and will draw afterwards.
            paint.setColor(ink);paint.setStrokeWidth(dp*1.5f);paint.setAlpha(Math.round(force*48));
            c.drawLine(dp*8,dp*1.5f,getWidth()-dp*8,dp*1.5f,paint);
            // The contact sends a short colored wake into the existing edge light.
            paint.setColor(accent);paint.setStrokeWidth(dp*3.5f);paint.setAlpha(Math.round(energy*116));
            c.drawLine(cx-side*dp*25,getHeight()-dp*2,cx,getHeight()-dp*2,paint);
            paint.setColor(Color.WHITE);paint.setStrokeWidth(dp*1.4f);paint.setAlpha(Math.round(energy*200));
            c.drawLine(cx-side*dp*23,getHeight()-dp*2,cx,getHeight()-dp*2,paint);
            if(energy>.08f)for(int n=0;n<3;n++){
                float px=cx-side*dp*(7+n*9),py=getHeight()-dp*(4+n%2*3);
                if(px>dp*6&&px<getWidth()-dp*6)ThemeEnergyMotif.draw(c,paint,pattern,px,py,dp*(2f+.36f*n),side*(20f+n*45f),accent,energy*.74f);
            }
        }
        paint.setAlpha(255);c.restoreToCount(saved);
    }

    private void drawCatalog(Canvas c,long time){
        if(photo.getWidth()==0||photo.getHeight()==0)return;
        located.set(0,0,photo.getWidth(),photo.getHeight());offsetDescendantRectToMyCoords(photo,located);
        frame.set(located);frame.inset(dp*.8f,dp*.8f);
        if(frame.width()<dp*24||frame.height()<dp*24)return;
        float force=motion.force(time),energy=motion.impact(time);
        float phase=motion.released()?motion.release(time):motion.ingress(time);
        float t=PressVfxMotion.frontTravel(phase);
        int saved=c.save();
        clip.reset();clip.addRoundRect(frame,dp*5,dp*5,Path.Direction.CW);c.clipPath(clip);
        // Curved rim is inset into a narrow band, not centered on the clip edge
        // as before. The original center image and all text have no optical overlay.
        float inset=Math.min(dp*6f,Math.min(frame.width(),frame.height())*.055f);
        float l=frame.left+inset,r=frame.right-inset,
                top=frame.top+inset,bottom=frame.bottom-inset,corner=Math.min(dp*7f,Math.min(frame.width(),frame.height())*.065f);
        float safeTopEnd=Math.max(l+corner,frame.right-dp*66f);
        float safeRightStart=Math.min(bottom-corner,frame.top+dp*66f);
        border.reset();border.moveTo(safeTopEnd,top);
        border.lineTo(l+corner,top);border.quadTo(l,top,l,top+corner);
        border.lineTo(l,bottom-corner);border.quadTo(l,bottom,l+corner,bottom);
        border.lineTo(r-corner,bottom);border.quadTo(r,bottom,r,bottom-corner);
        border.lineTo(r,safeRightStart);
        float origin=Math.max(l,Math.min(r,downX));
        float side=origin<frame.centerX()?1f:-1f;
        float reach=side>0?r-origin:origin-l;
        float lightX=origin+side*reach*t;
        float power=Math.max(energy,.36f*force);
        paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.STROKE);paint.setShader(null);
        if(power>.006f&&rimGlow!=null){
            // Light follows the point of contact and travels toward the far edge;
            // the effect is visible even at the end of a held press.
            transform.setScale(side*Math.max(dp*36f,frame.width()*.45f),Math.max(dp,frame.height()));
            transform.postRotate(side*-19f);transform.postTranslate(lightX,frame.centerY());
            rimGlow.setLocalMatrix(transform);rimSpecular.setLocalMatrix(transform);
            // Dark material depth stays near the rim. Four diffusion widths
            // taper opacity inward instead of making a hard inner rectangle;
            // the concentrated inner band and white filament remain vivid.
            paint.setColor(ink);paint.setShader(null);paint.setAlpha(Math.round(power*45));
            paint.setStrokeWidth(Math.min(dp*8f,frame.width()*.065f));c.drawPath(border,paint);
            paint.setColor(Color.WHITE);paint.setShader(rimGlow);
            paint.setStrokeWidth(Math.min(dp*21f,frame.width()*.14f));paint.setAlpha(Math.round(power*31));c.drawPath(border,paint);
            paint.setStrokeWidth(Math.min(dp*16f,frame.width()*.11f));paint.setAlpha(Math.round(power*74));c.drawPath(border,paint);
            paint.setStrokeWidth(Math.min(dp*11f,frame.width()*.08f));paint.setAlpha(Math.round(power*142));c.drawPath(border,paint);
            paint.setStrokeWidth(Math.min(dp*6.5f,frame.width()*.052f));paint.setAlpha(Math.round(power*222));c.drawPath(border,paint);
            // The thin luminous filament embedded within the color body.
            paint.setShader(rimSpecular);paint.setStrokeWidth(dp*2.6f);
            paint.setAlpha(Math.round(power*255));c.drawPath(border,paint);paint.setShader(null);

            // The sparks live only in that edge band: soft colored shoulders,
            // a white point and a short directional glint. No central stickers.
            if(energy>.025f)for(int n=0;n<5;n++){
                float f=(n+.55f)/5f;
                float offset=(f-.5f)*frame.width()*.37f;
                float sx=Math.max(l+dp*3,Math.min(r-dp*3,lightX+side*offset));
                float sy=bottom-dp*(.3f+1.1f*(float)Math.sin(n*2.1f+phase*3.5f));
                // Two rising glints trace the left edge; three follow the foot of the rim.
                if(n<2){sx=l+dp*.6f;sy=Math.max(top+dp*4,Math.min(bottom-dp*4,
                        Math.max(top,Math.min(bottom,downY))+(bottom-top)*t*(.44f+.18f*n)));}
                float strength=energy*(.66f+.34f*(float)Math.abs(Math.sin(n*4.8f+phase*4)));
                paint.setStyle(Paint.Style.FILL);paint.setColor(ink);paint.setAlpha(Math.round(strength*120));
                c.drawCircle(sx,sy,dp*4.3f,paint);
                paint.setColor(accent);paint.setAlpha(Math.round(strength*185));c.drawCircle(sx,sy,dp*2.8f,paint);
                if((n&1)==0)ThemeEnergyMotif.draw(c,paint,pattern,sx,sy,dp*2.65f,side*(28+n*32f),accent,strength);
                else {paint.setColor(Color.WHITE);paint.setAlpha(Math.round(strength*255));c.drawCircle(sx,sy,dp*1.5f,paint);}
                paint.setColor(Color.WHITE);paint.setAlpha(Math.round(strength*255));
                paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp*1.2f);
                if(n<2)c.drawLine(sx,sy-dp*4.3f,sx,sy+dp*2f,paint);
                else c.drawLine(sx-side*dp*5f,sy,sx+side*dp*2.8f,sy,paint);
            }
        }
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setAlpha(255);c.restoreToCount(saved);
    }
    @Override protected void onDetachedFromWindow(){resetPressSurface();super.onDetachedFromWindow();}
    @Override public void onWindowFocusChanged(boolean hasFocus){super.onWindowFocusChanged(hasFocus);if(!hasFocus)resetPressSurface();}
    @Override public void setEnabled(boolean enabled){super.setEnabled(enabled);if(!enabled&&motion!=null)resetPressSurface();}
}