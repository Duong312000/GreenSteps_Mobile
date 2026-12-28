package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.view.View;
import android.widget.ImageView;
import com.greensteps.mobile.data.model.CatalogItem;

final class Motion {
    private Motion() {}
    static final java.util.concurrent.Executor VFX_IO=java.util.concurrent.Executors.newSingleThreadExecutor();

    static boolean enabled() {
        return android.os.Build.VERSION.SDK_INT < 26 || android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    // These OS checks are device-wide. Avoid several Binder calls per scene frame;
    // the app preference and animator scale remain immediately responsive.
    // Cold launch renders the existing static art until the window actually delivers
    // responsive frames. Never persist this temporary quality decision as a user setting.
    private static boolean bootMotionBlocked,bootMotionReady;
    private static int bootGuardId;
    static void beginResponsiveBoot(){
        if(!bootMotionReady)bootMotionBlocked=true;
    }
    static void releaseBootMotionWhenResponsive(View root,Runnable onReady){
        if(!bootMotionBlocked)return;
        int guard=++bootGuardId;
        StartupFrameGate gate=new StartupFrameGate();
        java.lang.ref.WeakReference<View> ref=new java.lang.ref.WeakReference<>(root);
        Runnable probe=new Runnable(){
            @Override public void run(){
                View v=ref.get();
                if(v==null||guard!=bootGuardId||!bootMotionBlocked)return;
                if(!v.isAttachedToWindow()||!v.hasWindowFocus()||!v.isShown()){
                    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(this,500);return;
                }
                if(gate.ready(android.os.SystemClock.uptimeMillis())){
                    bootMotionBlocked=false;bootMotionReady=true;
                    invalidateArt(v);
                    if(onReady!=null)onReady.run();
                    return;
                }
                v.postOnAnimation(this);
            }
        };
        root.post(probe);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(()->{
            View v=ref.get();if(v==null||guard!=bootGuardId||!bootMotionBlocked)return;
            bootMotionBlocked=false;bootMotionReady=true;invalidateArt(v);
            android.util.Log.i("GreenStepsMotion","Boot fallback released, system animator="+enabled());
            if(onReady!=null)onReady.run();
        },4500);
    }
    private static void invalidateArt(View v){
        if(v.getVisibility()!=View.VISIBLE)return;
        v.invalidate();
        if(v instanceof android.view.ViewGroup){
            android.view.ViewGroup group=(android.view.ViewGroup)v;
            for(int i=0;i<group.getChildCount();i++)invalidateArt(group.getChildAt(i));
        }
    }
    private static long policyChecked=-1000;
    private static boolean policyAllowsMotion=true;
    static boolean ambientAllowed(View v) {
        return !bootMotionBlocked&&interactionAllowed(v);
    }
    static boolean balanced(View v){
        return "balanced".equals(v.getContext().getSharedPreferences("display",android.content.Context.MODE_PRIVATE)
                .getString("effect_quality","full"));
    }
    /** Throttle self-scheduled VFX only. Framework content invalidation remains free. */
    static long schedulePressFrame(View v,long now,long pending){
        if(!balanced(v)){v.postInvalidateOnAnimation();return 0L;}
        long next=EffectCadence.pendingUntil(now,pending,true);
        if(next!=pending)v.postInvalidateDelayed(EffectCadence.BALANCED_INTERACTIVE_MS);
        return next;
    }
    static void postFxFrame(View v,Runnable frame){
        if(balanced(v))v.postDelayed(frame,EffectCadence.BALANCED_INTERACTIVE_MS);
        else v.postOnAnimation(frame);
    }
    static boolean interactionAllowed(View v) {
        android.content.Context c=v.getContext();
        if(!enabled()||!c.getSharedPreferences("display",android.content.Context.MODE_PRIVATE).getBoolean("ambient",true))return false;
        long now=android.os.SystemClock.uptimeMillis();
        if(now-policyChecked>=500){
            android.os.PowerManager power=c.getSystemService(android.os.PowerManager.class);
            android.view.accessibility.AccessibilityManager access=c.getSystemService(android.view.accessibility.AccessibilityManager.class);
            policyAllowsMotion=(power==null||!power.isPowerSaveMode())&&(access==null||!access.isTouchExplorationEnabled());
            policyChecked=now;
        }
        return policyAllowsMotion;
    }

    static void openDetail(Activity host, CatalogItem item, ImageView photo) {
        EnvironmentVisuals.activateContext(host,EnvironmentVisuals.resolveItem(host,item));
        Intent intent = new Intent(host, ServiceDetailActivity.class).putExtra("item", item);
        if (!enabled() || photo == null || !photo.isLaidOut() || photo.getDrawable() == null || item.id == null || photo.getTransitionName() == null) {
            host.startActivity(intent);
            return;
        }
        String name = photo.getTransitionName();
        intent.putExtra("sharedPhoto", name);
        host.startActivity(intent, ActivityOptions.makeSceneTransitionAnimation(host, photo, name).toBundle());
    }

    static com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions photoFade() {
        com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions fade =
                new com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions();
        return enabled() ? fade.crossFade(190) : fade.dontTransition();
    }

    static void rise(View view) {
        if (!enabled() || !view.isShown()) return;
        view.animate().cancel();
        view.setAlpha(.28f);
        view.setTranslationY(12 * view.getResources().getDisplayMetrics().density);
        view.animate().alpha(1f).translationY(0f).setDuration(245)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f)).start();
    }

    static void acknowledge(View view) {
        if (!view.isShown()) return;
        view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
        if (!enabled()) return;
        view.animate().cancel();
        CinematicEffects.pulse(view);
        view.setScaleX(.94f);
        view.setScaleY(.94f);
        view.animate().scaleX(1f).scaleY(1f).setDuration(230)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f)).start();
    }
}
