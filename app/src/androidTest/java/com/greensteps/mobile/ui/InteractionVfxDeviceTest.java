package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Non-consequential staging smoke. Never enters credentials, calls auth,
 * navigates to web pages, creates orders, or records private screen content.
 * It checks touch delivery and layout stability, not artistic fidelity. */
@RunWith(AndroidJUnit4.class)
public class InteractionVfxDeviceTest {
    private static Instrumentation stagingDevice(){
        Instrumentation device=InstrumentationRegistry.getInstrumentation();
        // Defense in depth: this test must not edit normal installed app preferences.
        Assume.assumeTrue("Staging APK required",BuildConfig.STAGING
                && device.getTargetContext().getPackageName().endsWith(".staging"));
        return device;
    }

    @Test public void realButtonDeliversOneClickAndCancelsWithoutChangingLayout(){
        Instrumentation device=stagingDevice();
        Context context=device.getTargetContext();
        SharedPreferences prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),oldAmbient=prefs.getBoolean("ambient",true);
        Activity activity=null;
        try{
            device.runOnMainSync(()->prefs.edit().putBoolean("ambient",true).commit());
            activity=device.startActivitySync(new Intent(context,AuthActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity screen=activity;
            AtomicInteger clicks=new AtomicInteger();
            CinematicButton[] button={null};
            Rect[] original={null};
            device.runOnMainSync(()->{
                button[0]=screen.findViewById(R.id.btnAuthSubmit);
                assertNotNull(button[0]);
                // Replace real login listener before any touch. Synthetic callback
                // verifies the real MaterialButton's click path without backend access.
                button[0].setOnClickListener(v->clicks.incrementAndGet());
                button[0].requestRectangleOnScreen(new Rect(0,0,button[0].getWidth(),button[0].getHeight()),true);
            });
            SystemClock.sleep(400);
            device.runOnMainSync(()->{
                assertTrue(button[0].getWidth()>0&&button[0].getHeight()>0);
                original[0]=layoutBounds(button[0]);
            });
            long down=SystemClock.uptimeMillis();
            send(device,button[0],down,MotionEvent.ACTION_DOWN,0);
            SystemClock.sleep(110); // real UI frames during pressure build-up
            send(device,button[0],down,MotionEvent.ACTION_UP,0);
            awaitCount(clicks,1);
            SystemClock.sleep(570); // release tail; not a precise visual timing assertion

            down=SystemClock.uptimeMillis();
            send(device,button[0],down,MotionEvent.ACTION_DOWN,0);
            send(device,button[0],down,MotionEvent.ACTION_MOVE,1); // parent scroll/move outside
            send(device,button[0],down,MotionEvent.ACTION_CANCEL,1);
            SystemClock.sleep(180);
            assertEquals(1,clicks.get());

            device.runOnMainSync(()->button[0].setEnabled(false));
            down=SystemClock.uptimeMillis();
            send(device,button[0],down,MotionEvent.ACTION_DOWN,0);
            send(device,button[0],down,MotionEvent.ACTION_UP,0);
            SystemClock.sleep(180);
            assertEquals(1,clicks.get());

            device.runOnMainSync(()->{
                button[0].setEnabled(true);
                prefs.edit().putBoolean("ambient",false).commit();
                assertFalse(Motion.ambientAllowed(button[0]));
            });
            down=SystemClock.uptimeMillis();
            send(device,button[0],down,MotionEvent.ACTION_DOWN,0);
            send(device,button[0],down,MotionEvent.ACTION_UP,0);
            awaitCount(clicks,2);
            SystemClock.sleep(160);
            device.runOnMainSync(()->{
                assertEquals(original[0],layoutBounds(button[0]));
                assertEquals(2,clicks.get());
            });
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",oldAmbient);else e.remove("ambient");
                e.commit();
            });
        }
    }

    @Test public void allSixOpticalLayersDrawBoundedIntoSyntheticCanvas(){
        Instrumentation device=stagingDevice();
        device.runOnMainSync(()->{
            Bitmap frame=Bitmap.createBitmap(320,480,Bitmap.Config.ARGB_8888);
            try{
                Canvas canvas=new Canvas(frame);
                Rect bounds=new Rect(12,12,308,468);
                EnvironmentOptics optics=new EnvironmentOptics();
                EnvironmentVisuals.Profile banner=EnvironmentVisuals.bannerProfile();
                for(EnvironmentTheme theme:EnvironmentTheme.values()){
                    int kind=EnvironmentVisuals.profile(theme).pattern();
                    for(float time:new float[]{0f,1.1f,7.3f,19.5f}){
                        frame.eraseColor(0xfff4f9f9);
                        optics.draw(canvas,bounds,kind,time,255);
                        // Drawing to an offset background rect must not leak into its margins.
                        assertEquals(0xfff4f9f9,frame.getPixel(0,0));
                        assertEquals(0xfff4f9f9,frame.getPixel(319,479));
                        assertSame(banner,EnvironmentVisuals.bannerProfile());
                    }
                }
            }finally{frame.recycle();}
        });
    }

    @Test public void allSixThemeMotifsAreDistinctAndBounded(){
        Instrumentation device=stagingDevice();
        device.runOnMainSync(()->{
            Bitmap frame=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
            try{
                Canvas canvas=new Canvas(frame);android.graphics.Paint paint=new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                java.util.Set<Integer> signatures=new java.util.HashSet<>();
                int[] pixels=new int[96*96];
                for(EnvironmentTheme theme:EnvironmentTheme.values()){
                    int k=EnvironmentVisuals.profile(theme).pattern();
                    frame.eraseColor(0xff354745);
                    // Same tint, angle and energy for all six: the geometry itself must differ.
                    ThemeEnergyMotif.draw(canvas,paint,k,48,48,17,0,0xffb4d8c2,.9f);
                    frame.getPixels(pixels,0,96,0,0,96,96);
                    signatures.add(java.util.Arrays.hashCode(pixels));
                    assertEquals(0xff354745,frame.getPixel(0,0));
                    assertEquals(0xff354745,frame.getPixel(17,48));
                    assertEquals(255,paint.getAlpha());
                }
                assertEquals(6,signatures.size());
                frame.eraseColor(0xff354745);
                ThemeEnergyMotif.draw(canvas,paint,0,48,48,17,0,0xffffffff,0);
                assertEquals(0xff354745,frame.getPixel(48,48));
            }finally{frame.recycle();}
        });
    }

    private static Rect layoutBounds(View v){return new Rect(v.getLeft(),v.getTop(),v.getRight(),v.getBottom());}
    private static void send(Instrumentation device,View button,long down,int action,int outside){
        device.runOnMainSync(()->{
            float x=outside==0?button.getWidth()*.5f:button.getWidth()+100f;
            float y=button.getHeight()*.5f;
            MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
            try{button.dispatchTouchEvent(event);}finally{event.recycle();}
        });
    }
    private static void awaitCount(AtomicInteger clicks,int count){
        long end=SystemClock.uptimeMillis()+2000;
        while(clicks.get()<count&&SystemClock.uptimeMillis()<end)SystemClock.sleep(20);
        assertEquals(count,clicks.get());
    }
}