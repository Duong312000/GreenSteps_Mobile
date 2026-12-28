package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.view.View;
import android.util.Log;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Interruption and teardown regression on actual navigation, not a fake view hierarchy. */
@RunWith(AndroidJUnit4.class)
public class RevealInterruptionDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();

    @Test public void rapidSwitchReselectAndDetachRestoreLayersAndAccessibility(){
        Context context=device.getTargetContext();
        Assume.assumeTrue("Isolated staging required",BuildConfig.STAGING
                &&context.getPackageName().endsWith(".staging")
                &&"true".equals(InstrumentationRegistry.getArguments().getString("qaReveal")));
        Assume.assumeFalse("Offline staging only",NetworkMonitorReceiver.isConnected(context));
        assertFalse(new SessionManager(context).isLoggedIn());
        SharedPreferences prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        String oldMode=prefs.getString("landscape_mode",null),oldTheme=prefs.getString("landscape_theme",null);
        Activity activity=null;
        try{
            device.runOnMainSync(()->{
                prefs.edit().putBoolean("ambient",true).commit();
                EnvironmentVisuals.choose(context,EnvironmentTheme.FOREST);
            });
            activity=launch(context);
            final MainActivity screen=(MainActivity)activity;
            final View root=screen.getWindow().getDecorView();
            awaitPage(screen,R.id.profileWorldRoot,ProfileFragment.class);
            SystemClock.sleep(5200);
            boolean[] enabled={false};
            device.runOnMainSync(()->enabled[0]=Motion.interactionAllowed(root));
            Assume.assumeTrue("Enable system animation to exercise reveal",enabled[0]);

            // Prewarm actual fragments so exact baseline states can be sampled
            // while each is idle, before interrupted reveal layers are acquired.
            View profile=screen.findViewById(R.id.profileWorldRoot);
            State profileBefore=state(profile);
            tap(screen,R.id.nav_explore);
            View explore=awaitPage(screen,R.id.homeWorldRoot,HomeFragment.class);
            waitEnded(root);
            State exploreBefore=state(explore);
            tap(screen,R.id.nav_itinerary);
            View itinerary=awaitPage(screen,R.id.itineraryWorldRoot,ItineraryFragment.class);
            waitEnded(root);
            State itineraryBefore=state(itinerary);

            // Each tap has real time for the temporary hardware layer callback,
            // but the next tap arrives well before the reveal duration.
            assertTrue("Animated tap did not enter reveal",tap(screen,R.id.nav_profile));
            SystemClock.sleep(90);
            assertTrue("Animated tap did not enter reveal",tap(screen,R.id.nav_explore));
            SystemClock.sleep(90);
            tap(screen,R.id.nav_explore); // current-tab reselect during reveal
            SystemClock.sleep(80);
            assertTrue("Animated tap did not enter reveal",tap(screen,R.id.nav_itinerary));
            awaitPage(screen,R.id.itineraryWorldRoot,ItineraryFragment.class);
            waitEnded(root);
            assertRestored(profile,profileBefore);
            assertRestored(explore,exploreBefore);
            assertRestored(itinerary,itineraryBefore);

            // Reduced-motion tab selection still works and never creates reveal
            // state; keep the user's ordinary package/settings isolated.
            device.runOnMainSync(()->prefs.edit().putBoolean("ambient",false).commit());
            tap(screen,R.id.nav_profile);
            awaitPage(screen,R.id.profileWorldRoot,ProfileFragment.class);
            waitEnded(root);
            assertRestored(explore,exploreBefore);
            assertRestored(itinerary,itineraryBefore);

            // Detach immediately after a real animated tab switch. A lingering
            // root marker or accessibility/layer mutation indicates cleanup failed.
            device.runOnMainSync(()->prefs.edit().putBoolean("ambient",true).commit());
            assertTrue("Animated tap did not enter reveal",tap(screen,R.id.nav_explore));
            SystemClock.sleep(70);
            finishAndWaitDetached(screen,root);
            device.runOnMainSync(()->assertNull(root.getTag(R.id.fragmentContainer)));
            assertRestored(profile,profileBefore);
            assertRestored(explore,exploreBefore);
            assertRestored(itinerary,itineraryBefore);
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(oldMode==null)e.remove("landscape_mode");else e.putString("landscape_mode",oldMode);
                if(oldTheme==null)e.remove("landscape_theme");else e.putString("landscape_theme",oldTheme);
                e.commit();
            });
        }
    }

    private Activity launch(Context c){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
        try{
            c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("tab",R.id.nav_profile));
            Activity opened=monitor.waitForActivityWithTimeout(20000);
            assertNotNull(opened);return opened;
        }finally{device.removeMonitor(monitor);}
    }
    private boolean tap(MainActivity screen,int id){
        assertFalse(NetworkMonitorReceiver.isConnected(device.getTargetContext()));
        boolean[] entered={false};
        device.runOnMainSync(()->{
            View item=screen.findViewById(id);
            assertNotNull(item);
            assertTrue(item.performClick());
            entered[0]=WavePageContainer.windowRevealing(screen.getWindow().getDecorView());
        });
        return entered[0];
    }
    private View awaitPage(MainActivity screen,int id,Class<?> fragment){
        View[] found={null};long deadline=SystemClock.uptimeMillis()+9000;
        do{
            device.runOnMainSync(()->{
                View v=screen.findViewById(id);
                if(v!=null&&v.isShown()&&v.getWidth()>0&&fragment.isInstance(
                        screen.getSupportFragmentManager().getPrimaryNavigationFragment()))found[0]=v;
            });
            if(found[0]!=null)return found[0];
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Requested page not active: "+id);
    }
    private void waitEnded(View root){
        boolean[] ended={false};long deadline=SystemClock.uptimeMillis()+8000;
        do{
            device.runOnMainSync(()->ended[0]=!WavePageContainer.windowRevealing(root));
            if(ended[0])return;
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<deadline);
        fail("Reveal marker did not clear");
    }
    private void finishAndWaitDetached(MainActivity screen,View root){
        java.util.concurrent.CountDownLatch detached=new java.util.concurrent.CountDownLatch(1);
        View.OnAttachStateChangeListener listener=new View.OnAttachStateChangeListener(){
            @Override public void onViewAttachedToWindow(View v){}
            @Override public void onViewDetachedFromWindow(View v){detached.countDown();}
        };
        device.runOnMainSync(()->{
            root.addOnAttachStateChangeListener(listener);
            if(!root.isAttachedToWindow())detached.countDown();
            screen.finish();
        });
        try{
            // Real WM/Activity lifecycle completion is asynchronous. Wait for
            // detach itself, not a fixed host-speed-dependent polling window.
            boolean called=detached.await(30,java.util.concurrent.TimeUnit.SECONDS);
            device.runOnMainSync(()->{
                assertTrue("Decor did not detach: callback="+called+" finishing="+screen.isFinishing()
                        +" destroyed="+screen.isDestroyed()+" attached="+root.isAttachedToWindow()
                        +" marker="+WavePageContainer.windowRevealing(root),called&&!root.isAttachedToWindow());
            });
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new AssertionError("Detach wait interrupted",e);}
        finally{device.runOnMainSync(()->root.removeOnAttachStateChangeListener(listener));}
    }
    private State state(View view){
        State[] result={null};
        device.runOnMainSync(()->result[0]=new State(view.getLayerType(),view.getImportantForAccessibility()));
        return result[0];
    }
    private void assertRestored(View view,State expected){
        State actual=state(view);
        assertEquals("Layer type not restored",expected.layer,actual.layer);
        assertEquals("Accessibility state not restored",expected.accessibility,actual.accessibility);
    }
    private static final class State {
        final int layer,accessibility;
        State(int layer,int accessibility){this.layer=layer;this.accessibility=accessibility;}
    }
}