package com.greensteps.mobile.ui;
import android.graphics.*;
import android.os.SystemClock;
import android.view.View;
import androidx.core.content.ContextCompat;
import com.greensteps.mobile.R;
/** Hardware Canvas gradient, no frame allocations, stopped when not visible or ambient motion is disabled. */
final class LoadingPulse {
 static final long PERIOD=1800L;
 private final View view; private final Matrix matrix=new Matrix(); private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private LinearGradient gradient; private float width; private final int accent; private boolean running; private long lastCheck;
 private final Runnable frame=new Runnable(){public void run(){if(!running)return;long now=SystemClock.uptimeMillis();if(now-lastCheck>=300){lastCheck=now;if(!allowed()){stop();view.invalidate();return;}}view.invalidate();view.postDelayed(this,33);}};
 LoadingPulse(View view){this.view=view;int surface=ContextCompat.getColor(view.getContext(),R.color.gs_bg_primary);accent=Color.red(surface)>140?0xFFFFFFFF:ContextCompat.getColor(view.getContext(),R.color.gs_primary);}
 boolean active(){return running;}
 private boolean allowed(){return view.isAttachedToWindow()&&view.getWindowVisibility()==View.VISIBLE&&view.isShown()&&view.isHardwareAccelerated()&&Motion.ambientAllowed(view);}
 void refresh(){if(!allowed()){stop();view.invalidate();return;}if(running)return;running=true;lastCheck=SystemClock.uptimeMillis();view.post(frame);}
 void stop(){running=false;view.removeCallbacks(frame);}
 void size(float w){if(w==width)return;width=w;if(w<=0){gradient=null;return;}float sweep=Math.max(1,w*.38f);int clear=accent&0x00ffffff;int soft=(accent&0xffffff)|0x26000000;int bright=(accent&0xffffff)|0x48000000;gradient=new LinearGradient(0,0,sweep,sweep*.55f,new int[]{clear,soft,bright,soft,clear},new float[]{0,.27f,.5f,.73f,1},Shader.TileMode.CLAMP);}
 Paint overlay(){paint.setShader(null);if(!running||gradient==null)return paint;matrix.setTranslate(sweepPosition(width,SystemClock.uptimeMillis()),0);gradient.setLocalMatrix(matrix);paint.setShader(gradient);paint.setAlpha(255);return paint;}
 static float sweepPosition(float width,long millis){float phase=Math.floorMod(millis,PERIOD)/(float)PERIOD;return -.5f*width+phase*1.7f*width;}
 static float indicatorPosition(float width,long millis){float phase=Math.floorMod(millis,PERIOD)/(float)PERIOD;return -.30f*width+phase*1.30f*width;}
}
