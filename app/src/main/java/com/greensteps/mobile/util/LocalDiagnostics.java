package com.greensteps.mobile.util;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Process;
import android.os.SystemClock;
import android.util.Log;
import android.view.FrameMetrics;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** Local startup, render and prior process-exit measurements. No user or network data. */
public final class LocalDiagnostics implements Application.ActivityLifecycleCallbacks {
    private static final String TAG="LeVietPerf";
    private static final long NANOS_PER_MS=1000000L;
    private final Application app;
    private final Handler worker;
    private final Map<Activity,Tracker> trackers=new IdentityHashMap<>();
    private boolean mainFrameScheduled;
    private LocalDiagnostics(Application app){
        this.app=app;
        HandlerThread thread=new HandlerThread("leviet-local-metrics",Process.THREAD_PRIORITY_BACKGROUND);
        thread.start();worker=new Handler(thread.getLooper());
    }
    public static void install(Application app){
        LocalDiagnostics diagnostics=new LocalDiagnostics(app);
        app.registerActivityLifecycleCallbacks(diagnostics);
        if(Build.VERSION.SDK_INT>=30)diagnostics.worker.post(diagnostics::reportPreviousExits);
    }
    private void reportPreviousExits(){
        if(Build.VERSION.SDK_INT<30)return;
        try{
            ActivityManager manager=app.getSystemService(ActivityManager.class);
            if(manager==null)return;
            int anr=0,crash=0,nativeCrash=0,lowMemory=0;
            // Query only this application's records; do not read traces or exit descriptions.
            for(ApplicationExitInfo info:manager.getHistoricalProcessExitReasons(null,0,10)){
                switch(info.getReason()){
                    case ApplicationExitInfo.REASON_ANR: anr++;break;
                    case ApplicationExitInfo.REASON_CRASH: crash++;break;
                    case ApplicationExitInfo.REASON_CRASH_NATIVE: nativeCrash++;break;
                    case ApplicationExitInfo.REASON_LOW_MEMORY: lowMemory++;break;
                    default:break;
                }
            }
            Log.i(TAG,"last_process_exits anr="+anr+" crash="+crash+" native_crash="+nativeCrash+" low_memory="+lowMemory+" window=last10");
        }catch(RuntimeException e){Log.w(TAG,"last_process_exits unavailable");}
    }
    @Override public void onActivityCreated(Activity activity,Bundle state){}
    @Override public void onActivityStarted(Activity activity){
        if(trackers.containsKey(activity))return;
        Tracker tracker=new Tracker(activity);
        try{
            activity.getWindow().addOnFrameMetricsAvailableListener(tracker,worker);
            trackers.put(activity,tracker);
        }catch(RuntimeException ignored){Log.w(TAG,"frame_metrics unavailable");}
    }
    @Override public void onActivityResumed(Activity activity){
        if(mainFrameScheduled||!activity.getClass().getSimpleName().equals("MainActivity"))return;
        mainFrameScheduled=true;
        View decor=activity.getWindow().getDecorView();
        final long processStart=Process.getStartElapsedRealtime();
        final Runnable report=()->Log.i(TAG,"startup_main_first_frame_ms="+(SystemClock.elapsedRealtime()-processStart)+" source=process_start");
        if(Build.VERSION.SDK_INT>=29&&decor.isHardwareAccelerated()){
            decor.getViewTreeObserver().registerFrameCommitCallback(report);
        }else{
            // Fallback reports the first draw submitted, rather than claiming display completion.
            final ViewTreeObserver.OnDrawListener listener=new ViewTreeObserver.OnDrawListener(){
                private boolean posted;
                @Override public void onDraw(){
                    if(posted)return;posted=true;
                    decor.post(()->{if(decor.getViewTreeObserver().isAlive())decor.getViewTreeObserver().removeOnDrawListener(this);
                        Log.i(TAG,"startup_main_first_draw_ms="+(SystemClock.elapsedRealtime()-processStart)+" source=process_start");});
                }
            };
            decor.getViewTreeObserver().addOnDrawListener(listener);
        }
    }
    @Override public void onActivityPaused(Activity activity){}
    @Override public void onActivityStopped(Activity activity){
        Tracker tracker=trackers.remove(activity);if(tracker==null)return;
        try{activity.getWindow().removeOnFrameMetricsAvailableListener(tracker);}catch(RuntimeException ignored){}
        worker.post(tracker::report);
    }
    @Override public void onActivitySaveInstanceState(Activity activity,Bundle state){}
    @Override public void onActivityDestroyed(Activity activity){onActivityStopped(activity);}
    private static final class Tracker implements Window.OnFrameMetricsAvailableListener{
        private final String screen;
        private final AtomicLong count=new AtomicLong(),slow=new AtomicLong(),frozen=new AtomicLong(),maximumMs=new AtomicLong(),lost=new AtomicLong();
        Tracker(Activity activity){screen=activity.getClass().getSimpleName();}
        @Override public void onFrameMetricsAvailable(Window window,FrameMetrics frame,int dropped){
            long duration=frame.getMetric(FrameMetrics.TOTAL_DURATION);
            if(duration<0)return;
            count.incrementAndGet();lost.addAndGet(Math.max(0,dropped));
            // 50ms is a visible hitch across common refresh rates; 700ms follows Android frozen-frame guidance.
            if(duration>50*NANOS_PER_MS)slow.incrementAndGet();
            if(duration>=700*NANOS_PER_MS)frozen.incrementAndGet();
            long ms=duration/NANOS_PER_MS;maximumMs.accumulateAndGet(ms,Math::max);
        }
        void report(){
            Log.i(TAG,"frames screen="+screen+" count="+count.get()+" over50ms="+slow.get()
                    +" frozen700ms="+frozen.get()+" max_ms="+maximumMs.get()+" metrics_dropped="+lost.get());
        }
    }
}
