package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Capture actual app frames externally with adb screenrecord. This test only
 * drives harmless real controls and leaves staging display preferences intact. */
@RunWith(AndroidJUnit4.class)
public final class ReviewVfxClipDeviceTest {
    private static final String TAG="GSReviewVfx";
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();

    private String reviewRun(){
        String run=InstrumentationRegistry.getArguments().getString("reviewRun");
        Context context=device.getTargetContext();
        Assume.assumeTrue("Explicit review run on staging required",
                BuildConfig.STAGING&&context.getPackageName().endsWith(".staging")
                &&run!=null&&run.matches("[A-Za-z0-9_-]{1,64}"));
        assertFalse("Guest staging account only",new SessionManager(context).isLoggedIn());
        return run;
    }

    private EnvironmentTheme requestedTheme(boolean required){
        String name=InstrumentationRegistry.getArguments().getString("reviewTheme");
        if(name==null){
            Assume.assumeFalse("reviewTheme required for background recording",required);
            return null;
        }
        try{return EnvironmentTheme.valueOf(name);}catch(IllegalArgumentException e){
            throw new AssertionError("Unknown reviewTheme",e);
        }
    }

    @Test public void recordPress() {
        String run=reviewRun();
        Context context=device.getTargetContext();
        EnvironmentTheme theme=requestedTheme(false);
        DisplayState state=new DisplayState(context);
        Activity activity=null;
        try{
            state.set(theme);
            activity=launch(AuthActivity.class,new Intent(context,AuthActivity.class));
            View control=awaitVisible(activity,R.id.btnAuthSubmit);
            assertTrue(control instanceof CinematicButton);
            CinematicButton button=(CinematicButton)control;
            AtomicInteger clicks=new AtomicInteger();
            device.runOnMainSync(()->{
                // Normal MaterialButton click dispatch still happens, but no call
                // to AuthActivity.handleSubmit or network navigation is allowed.
                button.setOnClickListener(v->clicks.incrementAndGet());
                button.requestRectangleOnScreen(new Rect(0,0,button.getWidth(),button.getHeight()),true);
            });
            SystemClock.sleep(800);
            awaitVisible(activity,R.id.btnAuthSubmit);
            Log.i(TAG,"READY-"+run);
            long start=SystemClock.elapsedRealtime();
            SystemClock.sleep(2300);
            for(int i=0;i<7;i++){
                long down=SystemClock.uptimeMillis();
                // Different natural touch locations, within the actual button bounds.
                float fraction=i%3==0?.27f:i%3==1?.53f:.76f;
                touch(button,down,MotionEvent.ACTION_DOWN,fraction);
                SystemClock.sleep(200);
                touch(button,down,MotionEvent.ACTION_UP,fraction);
                SystemClock.sleep(900);
                assertEquals("Click dispatch count",i+1,clicks.get());
            }
            SystemClock.sleep(Math.max(1800,14000-(SystemClock.elapsedRealtime()-start)));
            Log.i(TAG,"DONE-"+run);
        }finally{
            finish(activity);
            state.restore();
        }
    }

    /** Records an actual guest Profile tab with its continuous app backdrop.
     * Offline only, one named theme/activity per clip. No fake screenshot or
     * UI modifications, and no actual login or online calls. */
    @Test public void recordBackground() {
        String run=reviewRun();
        Context context=device.getTargetContext();
        EnvironmentTheme theme=requestedTheme(true);
        Assume.assumeFalse("Offline staging emulator required for profile clip",
                NetworkMonitorReceiver.isConnected(context));
        DisplayState state=new DisplayState(context);
        Activity activity=null;
        try{
            state.set(theme);
            activity=launch(MainActivity.class,new Intent(context,MainActivity.class).putExtra("tab",R.id.nav_profile));
            awaitVisible(activity,R.id.profileWorldRoot);
            View world=awaitVisible(activity,R.id.mainWorldBackdrop);
            assertTrue(world instanceof ThemeBackdropView);
            // Let responsive-boot gate and texture decode settle before recording.
            SystemClock.sleep(5200);
            Log.i(TAG,"READY-"+run);
            SystemClock.sleep(14000);
            Log.i(TAG,"DONE-"+run);
        }finally{
            finish(activity);
            state.restore();
        }
    }

    /** Real bottom-tab transitions only: no fabricated layouts or calls to the
     * animation classes. Network must remain offline for the guest recording. */
    @Test public void recordTransitions() {
        String run=reviewRun();
        Context context=device.getTargetContext();
        EnvironmentTheme theme=requestedTheme(true);
        Assume.assumeFalse("Offline staging emulator required for tab clip",
                NetworkMonitorReceiver.isConnected(context));
        DisplayState state=new DisplayState(context);
        Activity activity=null;
        try{
            state.set(theme);
            activity=launch(MainActivity.class,new Intent(context,MainActivity.class)
                    .putExtra("tab",R.id.nav_profile));
            awaitVisible(activity,R.id.profileWorldRoot);
            awaitVisible(activity,R.id.bottomNav);
            // The startup frame gate settles before the first recorded transition.
            SystemClock.sleep(5200);
            Log.i(TAG,"READY-"+run);
            long start=SystemClock.elapsedRealtime();
            SystemClock.sleep(2300);
            int[] tabs={R.id.nav_explore,R.id.nav_itinerary,R.id.nav_community,R.id.nav_profile,R.id.nav_explore};
            int[] pages={R.id.homeWorldRoot,R.id.itineraryWorldRoot,R.id.communityWorldRoot,
                    R.id.profileWorldRoot,R.id.homeWorldRoot};
            for(int i=0;i<tabs.length;i++){
                assertFalse("Device went online during isolated capture",
                        NetworkMonitorReceiver.isConnected(context));
                View item=awaitVisible(activity,tabs[i]);
                // Click the actual navigation item; do not invoke setSelectedItemId
                // or the transition implementation directly.
                device.runOnMainSync(()->assertTrue("Navigation click not accepted",item.performClick()));
                awaitVisible(activity,pages[i]);
                SystemClock.sleep(1850);
            }
            SystemClock.sleep(Math.max(1600,14000-(SystemClock.elapsedRealtime()-start)));
            Log.i(TAG,"DONE-"+run);
        }finally{
            finish(activity);
            state.restore();
        }
    }
    private Activity launch(Class<? extends Activity> kind,Intent intent){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(kind.getName(),null,false);
        try{
            // ActivityMonitor is not tied to global idle. Ambient VFX may keep
            // the main queue busy; startActivitySync needlessly waits for idle.
            device.getTargetContext().startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Activity result=monitor.waitForActivityWithTimeout(20000);
            assertNotNull("Activity did not start",result);
            return result;
        }finally{device.removeMonitor(monitor);}
    }

    private View awaitVisible(Activity activity,int id){
        View[] found={null};
        long end=SystemClock.uptimeMillis()+12000;
        do{
            device.runOnMainSync(()->{
                View view=activity.findViewById(id);
                if(view!=null&&view.isShown()&&view.getWidth()>0&&view.getHeight()>0)found[0]=view;
            });
            if(found[0]!=null)return found[0];
            SystemClock.sleep(150);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("View not ready: "+id);
    }

    private void touch(View control,long down,int action,float fraction){
        device.runOnMainSync(()->{
            MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,
                    control.getWidth()*fraction,control.getHeight()*.53f,0);
            try{assertTrue("Control did not accept touch",control.dispatchTouchEvent(event));}
            finally{event.recycle();}
        });
    }

    private void finish(Activity activity){
        if(activity!=null)device.runOnMainSync(activity::finish);
    }
    private final class DisplayState {
        final Context context;
        final SharedPreferences prefs;
        final boolean hadAmbient,ambient;
        final String mode,theme;
        DisplayState(Context context){
            this.context=context;
            prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
            hadAmbient=prefs.contains("ambient");
            ambient=prefs.getBoolean("ambient",true);
            mode=prefs.getString("landscape_mode",null);
            theme=prefs.getString("landscape_theme",null);
        }
        void set(EnvironmentTheme chosen){
            device.runOnMainSync(()->{
                prefs.edit().putBoolean("ambient",true).commit();
                if(chosen!=null)EnvironmentVisuals.choose(context,chosen);
            });
        }
        void restore(){
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(mode==null)e.remove("landscape_mode");else e.putString("landscape_mode",mode);
                if(theme==null)e.remove("landscape_theme");else e.putString("landscape_theme",theme);
                e.commit();
            });
        }
    }
}