package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.SystemClock;
import android.util.Log;
import android.view.FrameMetrics;
import android.view.View;
import android.view.Window;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.util.Arrays;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Opt-in, offline staging baseline with optional decorative motion disabled.
 * report the measured window timings and assert only actual navigation/responsiveness. */
@RunWith(AndroidJUnit4.class)
public final class ReducedMotionPerformanceDeviceTest {
    private static final String TAG="GSReducedPerf";

    @Test public void measureReducedMotionNavigation() throws Exception {
        Instrumentation device=InstrumentationRegistry.getInstrumentation();
        Context context=device.getTargetContext();
        Assume.assumeTrue("Explicit qaPerfBaseline=true on isolated staging required",
                BuildConfig.STAGING&&context.getPackageName().endsWith(".staging")
                        &&"true".equals(InstrumentationRegistry.getArguments().getString("qaPerfBaseline")));
        Assume.assumeFalse("Offline emulator only",NetworkMonitorReceiver.isConnected(context));
        assertFalse("Guest staging only",new SessionManager(context).isLoggedIn());
        String name=InstrumentationRegistry.getArguments().getString("reviewTheme","FOREST");
        EnvironmentTheme theme=EnvironmentTheme.valueOf(name);
        SharedPreferences prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        String oldMode=prefs.getString("landscape_mode",null),oldTheme=prefs.getString("landscape_theme",null);
        Activity activity=null;
        HandlerThread callbackThread=null;
        Window.OnFrameMetricsAvailableListener listener=null;
        final Samples samples=new Samples();
        try{
            device.runOnMainSync(()->{
                prefs.edit().putBoolean("ambient",false).commit();
                EnvironmentVisuals.choose(context,theme);
            });
            Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
            try{
                context.startActivity(new Intent(context,MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",R.id.nav_profile));
                activity=monitor.waitForActivityWithTimeout(20000);
                assertNotNull("MainActivity not started",activity);
            }finally{device.removeMonitor(monitor);}
            final Activity app=activity;
            View world=waitVisible(device,app,R.id.mainWorldBackdrop);
            waitVisible(device,app,R.id.profileWorldRoot);
            // Let startup boot gate and decoded art settle. No screen recording concurrently.
            SystemClock.sleep(5200);
            boolean[] policy={false};
            device.runOnMainSync(()->policy[0]=Motion.ambientAllowed(world));
            assertFalse("Decorative motion should be disabled in baseline",policy[0]);
            callbackThread=new HandlerThread("qa-reduced-frame-metrics");
            callbackThread.start();
            Handler handler=new Handler(callbackThread.getLooper());
            listener=(window,metrics,dropped)->samples.add(
                    metrics.getMetric(FrameMetrics.TOTAL_DURATION),dropped);
            Window.OnFrameMetricsAvailableListener activeListener=listener;
            device.runOnMainSync(()->app.getWindow().addOnFrameMetricsAvailableListener(activeListener,handler));

            samples.begin(1);
            SystemClock.sleep(3400);
            samples.begin(0);
            // Wait briefly for callback queue to drain before naming the measured sample.
            SystemClock.sleep(150);
            log("idle",theme,samples.snapshot(1));

            // Actual navigation items, not direct transition calls or fabricated pages.
            int[] tabs={R.id.nav_explore,R.id.nav_itinerary,R.id.nav_community,
                    R.id.nav_profile,R.id.nav_itinerary,R.id.nav_explore};
            int[] pages={R.id.homeWorldRoot,R.id.itineraryWorldRoot,R.id.communityWorldRoot,
                    R.id.profileWorldRoot,R.id.itineraryWorldRoot,R.id.homeWorldRoot};
            for(int i=0;i<tabs.length;i++){
                assertFalse("Device went online during performance test",NetworkMonitorReceiver.isConnected(context));
                final View item=waitVisible(device,app,tabs[i]);
                samples.begin(2);
                long start=SystemClock.elapsedRealtime();
                device.runOnMainSync(()->assertTrue("Real tab click not accepted",item.performClick()));
                waitVisible(device,app,pages[i]);
                device.runOnMainSync(()->assertFalse(WavePageContainer.windowRevealing(app.getWindow().getDecorView())));
                long uiReady=SystemClock.elapsedRealtime()-start;
                // Include full transition and its near-after frames, not unrelated idle rest.
                SystemClock.sleep(950);
                samples.begin(0);
                Log.i(TAG,"tap="+(i+1)+" visiblePageMs="+uiReady);
                SystemClock.sleep(180);
            }
            SystemClock.sleep(150);
            log("transitions",theme,samples.snapshot(2));
            // A static backdrop can legitimately submit zero idle frames. A baseline
            // should only require enough navigation measurements to describe it.
            
            assertTrue("Insufficient transition frame measurements",samples.snapshot(2).length()>=6);
        }finally{
            samples.begin(0);
            if(activity!=null){
                final Activity app=activity;
                final Window.OnFrameMetricsAvailableListener registered=listener;
                device.runOnMainSync(()->{
                    if(registered!=null)app.getWindow().removeOnFrameMetricsAvailableListener(registered);
                    app.finish();
                });
            }
            if(callbackThread!=null){callbackThread.quitSafely();callbackThread.join(1500);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(oldMode==null)e.remove("landscape_mode");else e.putString("landscape_mode",oldMode);
                if(oldTheme==null)e.remove("landscape_theme");else e.putString("landscape_theme",oldTheme);
                e.commit();
            });
        }
    }
    private static View waitVisible(Instrumentation device,Activity activity,int id){
        View[] found={null};long end=SystemClock.uptimeMillis()+12000;
        do{
            device.runOnMainSync(()->{
                View v=activity.findViewById(id);
                if(v!=null&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0)found[0]=v;
            });
            if(found[0]!=null)return found[0];
            SystemClock.sleep(120);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Page did not become visible: "+id);
    }
    private static void log(String phase,EnvironmentTheme theme,Sample sample){
        long[] data=sample.durations;
        Arrays.sort(data);
        long gt16=0,gt33=0,gt50=0;
        for(long n:data){if(n>16_700_000L)gt16++;if(n>33_300_000L)gt33++;if(n>50_000_000L)gt50++;}
        Log.i(TAG,"theme="+theme+" phase="+phase+" frames="+data.length+
                " p50Ms="+percentile(data,.50)+" p95Ms="+percentile(data,.95)+
                " gt16_7="+gt16+" gt33_3="+gt33+" gt50="+gt50+
                " callbackDropped="+sample.dropped+" overflow="+sample.overflow);
    }
    private static double percentile(long[] sorted,double p){
        if(sorted.length==0)return Double.NaN;
        return sorted[Math.max(0,(int)Math.ceil(sorted.length*p)-1)]/1_000_000d;
    }
    private static final class Sample {
        final long[] durations;
        final long dropped,overflow;
        Sample(long[] data,long dropped,long overflow){durations=data;this.dropped=dropped;this.overflow=overflow;}
        int length(){return durations.length;}
    }
    private static final class Samples {
        // Recording callback does not allocate per measured frame.
        final long[][] data={new long[0],new long[4096],new long[4096]};
        final int[] counts=new int[3];
        final long[] dropped=new long[3],overflow=new long[3];
        int phase;
        synchronized void begin(int phase){this.phase=phase;}
        synchronized void add(long duration,int callbackDropped){
            int i=phase;
            if(i==0)return;
            dropped[i]+=Math.max(0,callbackDropped);
            if(duration<=0)return;
            if(counts[i]<data[i].length)data[i][counts[i]++]=duration;
            else overflow[i]++;
        }
        synchronized Sample snapshot(int i){
            return new Sample(Arrays.copyOf(data[i],counts[i]),dropped[i],overflow[i]);
        }
    }
}