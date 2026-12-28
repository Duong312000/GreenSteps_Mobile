package com.greensteps.mobile.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.util.AttributeSet;
import android.view.View;
import androidx.annotation.Nullable;

/** A persistent background behind all four MainActivity tabs, independent of every scrolling view. */
public final class ThemeBackdropView extends View implements SharedPreferences.OnSharedPreferenceChangeListener {
    private SharedPreferences prefs;
    private EnvironmentWorldDrawable surface;
    private EnvironmentVisuals.Profile profile;
    private android.animation.ValueAnimator animation,anchorAnimation;
    private int anchor;
    public ThemeBackdropView(Context c,@Nullable AttributeSet attrs){super(c,attrs);setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        prefs=getContext().getSharedPreferences("display",Context.MODE_PRIVATE);
        prefs.registerOnSharedPreferenceChangeListener(this);
        profile=EnvironmentVisuals.profile(EnvironmentVisuals.last(getContext()));
        boolean dark=(getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;
        ThemeSpriteAtlas.request(this);
        surface=new EnvironmentWorldDrawable(this,dark,false,profile);setBackground(surface);surface.setAnchorOffset(anchor);
    }
    @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);invalidate();}
    @Override protected void onDetachedFromWindow(){
        if(anchorAnimation!=null)anchorAnimation.cancel();
        if(animation!=null)animation.cancel();
        if(prefs!=null)prefs.unregisterOnSharedPreferenceChangeListener(this);
        if(surface!=null)surface.setVisible(false,false);
        super.onDetachedFromWindow();
    }
    void setContentAnchor(int pixels,boolean animated){
        int target=Math.max(0,Math.min(pixels,Math.max(0,getHeight()-1)));
        if(anchorAnimation!=null){anchorAnimation.cancel();anchorAnimation=null;}
        if(target==anchor)return;
        if(animated&&Motion.ambientAllowed(this)){anchorAnimation=android.animation.ValueAnimator.ofInt(anchor,target);anchorAnimation.setDuration(390);anchorAnimation.setInterpolator(new android.view.animation.DecelerateInterpolator());anchorAnimation.addUpdateListener(a->{anchor=(int)a.getAnimatedValue();if(surface!=null)surface.setAnchorOffset(anchor);});anchorAnimation.start();}
        else {anchor=target;if(surface!=null)surface.setAnchorOffset(anchor);}
    }
    @Override public void onSharedPreferenceChanged(SharedPreferences p,String key){
        if(!"landscape_theme".equals(key)&&!"ambient".equals(key))return;
        post(()->{
            if(surface==null||!isAttachedToWindow())return;
            EnvironmentVisuals.Profile next=EnvironmentVisuals.profile(EnvironmentVisuals.last(getContext()));
            if(next==profile){invalidate();return;}
            profile=next;if(animation!=null)animation.cancel();
            if(!Motion.ambientAllowed(this)){surface.change(next,1f);return;}
            animation=android.animation.ValueAnimator.ofFloat(0,1);animation.setDuration(700);
            animation.setInterpolator(new android.view.animation.DecelerateInterpolator());
            animation.addUpdateListener(a->surface.change(next,(float)a.getAnimatedValue()));animation.start();
        });
    }
}
