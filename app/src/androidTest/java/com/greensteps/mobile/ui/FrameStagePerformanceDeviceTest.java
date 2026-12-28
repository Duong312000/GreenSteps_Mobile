package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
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

/** Detailed real Window timing, paired mode runs under an idle host.
 * Metrics are descriptive (not emulator speed grades or a physical handset claim). */
@RunWith(AndroidJUnit4.class)
public final class FrameStagePerformanceDeviceTest {
    private static final String TAG="GSFrameStages";
    private static final int[] METRICS={
            FrameMetrics.LAYOUT_MEASURE_DURATION,FrameMetrics.DRAW_DURATION,
            FrameMetrics.SYNC_DURATION,FrameMetrics.COMMAND_ISSUE_DURATION,
            FrameMetrics.SWAP_BUFFERS_DURATION,FrameMetrics.GPU_DURATION,FrameMetrics.TOTAL_DURATION
    };
    private static final String[] NAMES={"layout_measure","draw","sync","command_issue","swap","gpu","total"};

    @Test public void measureRealWindowStages() throws Exception {
        Instrumentation device=InstrumentationRegistry.getInstrumentation();
        Context c=device.getTargetContext();
        var args=InstrumentationRegistry.getArguments();
        Assume.assumeTrue("Opt in to isolated stage diagnostics",BuildConfig.STAGING
                &&c.getPackageName().endsWith(".staging")&&"true".equals(args.getString("qaPerfStages")));
        Assume.assumeFalse("Offline guest staging only",NetworkMonitorReceiver.isConnected(c));
        assertFalse(new SessionManager(c).isLoggedIn());
        String mode=args.getString("perfMode");
        assertTrue("perfMode must be animated, balanced or reduced","animated".equals(mode)||"balanced".equals(mode)||"reduced".equals(mode));
        final boolean animated=!"reduced".equals(mode);
        final boolean balanced="balanced".equals(mode);
        final String selectedQuality=balanced?"balanced":"full";
        EnvironmentTheme theme=EnvironmentTheme.valueOf(args.getString("reviewTheme","FOREST"));
        SharedPreferences prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        String oldMode=prefs.getString("landscape_mode",null),oldTheme=prefs.getString("landscape_theme",null);
        String oldQuality=prefs.getString("effect_quality",null);
        Activity activity=null;
        HandlerThread callbackThread=null;
        Window.OnFrameMetricsAvailableListener listener=null;
        final Samples samples=new Samples();
        try{
            device.runOnMainSync(()->{
                prefs.edit().putBoolean("ambient",animated).putString("effect_quality",selectedQuality).commit();
                EnvironmentVisuals.choose(c,theme);
            });
            Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
            try{
                c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("tab",R.id.nav_profile));
                activity=monitor.waitForActivityWithTimeout(20000);
                assertNotNull("MainActivity not started",activity);
            }finally{device.removeMonitor(monitor);}
            final Activity app=activity;
            View world=waitVisible(device,app,R.id.mainWorldBackdrop);
            waitVisible(device,app,R.id.profileWorldRoot);
            SystemClock.sleep(5200);
            boolean[] policy={false};
            device.runOnMainSync(()->{
                policy[0]=Motion.ambientAllowed(world);
                assertEquals(balanced,Motion.balanced(world));
                assertEquals(selectedQuality,prefs.getString("effect_quality",null));
            });
            if(animated)Assume.assumeTrue("System has motion disabled",policy[0]);
            else assertFalse("Reduced mode must disable decoration",policy[0]);
            callbackThread=new HandlerThread("qa-window-frame-stages");callbackThread.start();
            Handler handler=new Handler(callbackThread.getLooper());
            listener=(window,metrics,dropped)->samples.add(metrics,dropped);
            Window.OnFrameMetricsAvailableListener active=listener;
            device.runOnMainSync(()->app.getWindow().addOnFrameMetricsAvailableListener(active,handler));

            samples.begin(0);SystemClock.sleep(3400);samples.end();
            SystemClock.sleep(150);
            int[] tabs={R.id.nav_explore,R.id.nav_itinerary,R.id.nav_community,
                    R.id.nav_profile,R.id.nav_itinerary,R.id.nav_explore};
            int[] pages={R.id.homeWorldRoot,R.id.itineraryWorldRoot,R.id.communityWorldRoot,
                    R.id.profileWorldRoot,R.id.itineraryWorldRoot,R.id.homeWorldRoot};
            for(int i=0;i<tabs.length;i++){
                assertFalse("Device went online during capture",NetworkMonitorReceiver.isConnected(c));
                View item=waitVisible(device,app,tabs[i]);
                samples.begin(i+1);
                long start=SystemClock.elapsedRealtime();
                final boolean[] reveal={false};
                device.runOnMainSync(()->{
                    assertTrue("Navigation item did not accept click",item.performClick());
                    reveal[0]=WavePageContainer.windowRevealing(app.getWindow().getDecorView());
                });
                waitVisible(device,app,pages[i]);
                long ready=SystemClock.elapsedRealtime()-start;
                assertEquals("Reveal must match requested mode",animated,reveal[0]);
                SystemClock.sleep(950);samples.end();
                Log.i(TAG,"mode="+mode+" theme="+theme+" tap="+(i+1)+" temperature="+(i<3?"cold":"warm")
                        +" visiblePageMs="+ready+" revealObserved="+reveal[0]);
                SystemClock.sleep(180);
            }
            // Timestamp-based assignment also admits metrics callbacks that arrive
            // after a window closed; bounded delay only to drain the callback queue.
            SystemClock.sleep(300);
            report(mode,theme,"idle",samples,0,0);
            report(mode,theme,"cold",samples,1,3);
            report(mode,theme,"warm",samples,4,6);
            report(mode,theme,"transitions",samples,1,6);
        }finally{
            samples.end();
            if(activity!=null){
                final Activity app=activity;final Window.OnFrameMetricsAvailableListener registered=listener;
                device.runOnMainSync(()->{if(registered!=null)app.getWindow().removeOnFrameMetricsAvailableListener(registered);app.finish();});
            }
            if(callbackThread!=null){callbackThread.quitSafely();callbackThread.join(1500);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(oldQuality==null)e.remove("effect_quality");else e.putString("effect_quality",oldQuality);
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
            if(found[0]!=null)return found[0];SystemClock.sleep(120);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Page did not become visible: "+id);
    }

    private static void report(String mode,EnvironmentTheme theme,String group,Samples samples,int from,int through){
        Log.i(TAG,"mode="+mode+" theme="+theme+" group="+group+" callbackDropped="+samples.dropped(from,through)
                +" overflow="+samples.overflow(from,through));
        for(int metric=0;metric<NAMES.length;metric++){
            if(metric==5&&Build.VERSION.SDK_INT<31){
                Log.i(TAG,"mode="+mode+" group="+group+" metric=gpu unavailableApi="+Build.VERSION.SDK_INT);continue;
            }
            long[] values=samples.combine(metric,from,through);Arrays.sort(values);
            long gt16=0,gt33=0,gt50=0;
            for(long n:values){if(n>16_700_000L)gt16++;if(n>33_300_000L)gt33++;if(n>50_000_000L)gt50++;}
            Log.i(TAG,"mode="+mode+" theme="+theme+" group="+group+" metric="+NAMES[metric]+
                    " n="+values.length+" p50Ms="+percentile(values,.50)+" p95Ms="+percentile(values,.95)+
                    " gt16_7="+gt16+" gt33_3="+gt33+" gt50="+gt50);
        }
    }
    private static double percentile(long[] sorted,double p){
        if(sorted.length==0)return Double.NaN;
        return sorted[Math.max(0,(int)Math.ceil(sorted.length*p)-1)]/1_000_000d;
    }

    private static final class Samples {
        private static final int WINDOWS=7,LIMIT=1024;
        // Preallocated, no Java array creation on measured frame callback.
        final long[][][] values=new long[WINDOWS][METRICS.length][LIMIT];
        final int[][] counts=new int[WINDOWS][METRICS.length];
        final long[] starts=new long[WINDOWS],ends=new long[WINDOWS],drops=new long[WINDOWS],overflows=new long[WINDOWS];
        int active=-1;
        synchronized void begin(int i){end();starts[i]=System.nanoTime();ends[i]=Long.MAX_VALUE;active=i;}
        synchronized void end(){if(active>=0){ends[active]=System.nanoTime();active=-1;}}
        synchronized void add(FrameMetrics metrics,int dropped){
            int i=active;
            if(Build.VERSION.SDK_INT>=26){
                long stamp=metrics.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP);
                if(stamp>0){
                    i=-1;
                    for(int w=0;w<WINDOWS;w++)if(starts[w]>0&&stamp>=starts[w]&&stamp<ends[w]){i=w;break;}
                }
            }
            if(i<0)return;
            drops[i]+=Math.max(0,dropped);
            for(int metric=0;metric<METRICS.length;metric++){
                if(metric==5&&Build.VERSION.SDK_INT<31)continue;
                long duration=metrics.getMetric(METRICS[metric]);
                // 0ns is meaningful for skipped stages. -1 means unavailable.
                if(duration<0||(metric==6&&duration==0))continue;
                int index=counts[i][metric];
                if(index<LIMIT){values[i][metric][index]=duration;counts[i][metric]++;}
                else overflows[i]++;
            }
        }
        synchronized long dropped(int from,int through){long n=0;for(int i=from;i<=through;i++)n+=drops[i];return n;}
        synchronized long overflow(int from,int through){long n=0;for(int i=from;i<=through;i++)n+=overflows[i];return n;}
        synchronized long[] combine(int metric,int from,int through){
            int size=0;for(int i=from;i<=through;i++)size+=counts[i][metric];
            long[] merged=new long[size];int at=0;
            for(int i=from;i<=through;i++){int n=counts[i][metric];System.arraycopy(values[i][metric],0,merged,at,n);at+=n;}
            return merged;
        }
    }
}