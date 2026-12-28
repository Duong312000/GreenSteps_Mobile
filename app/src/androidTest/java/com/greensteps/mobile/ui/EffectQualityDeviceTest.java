package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Actual local Profile toggle and six theme backdrops. Does not edit normal app. */
@RunWith(AndroidJUnit4.class)
public final class EffectQualityDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    @Test public void balancedIsOptInAndKeepsThemeAndNavigation() {
        Context c=device.getTargetContext();
        Assume.assumeTrue("Explicit staging QA only",BuildConfig.STAGING&&c.getPackageName().endsWith(".staging")
                &&"true".equals(InstrumentationRegistry.getArguments().getString("qaEffectQuality")));
        Assume.assumeFalse("Offline guest only",NetworkMonitorReceiver.isConnected(c));
        assertFalse(new SessionManager(c).isLoggedIn());
        SharedPreferences prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        String quality=prefs.getString("effect_quality",null);
        String mode=prefs.getString("landscape_mode",null),theme=prefs.getString("landscape_theme",null);
        Activity activity=null;
        try{
            device.runOnMainSync(()->{prefs.edit().remove("effect_quality").putBoolean("ambient",true).commit();EnvironmentVisuals.choose(c,EnvironmentTheme.FOREST);});
            Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
            try{
                c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",R.id.nav_profile));
                activity=monitor.waitForActivityWithTimeout(20000);assertNotNull(activity);
            }finally{device.removeMonitor(monitor);}
            final Activity screen=activity;
            MaterialSwitch balanced=(MaterialSwitch)waitView(screen,R.id.balancedEffectsSwitch);
            MaterialSwitch effects=(MaterialSwitch)waitView(screen,R.id.ambientSwitch);
            View backdrop=waitView(screen,R.id.mainWorldBackdrop);
            device.runOnMainSync(()->{
                balanced.requestRectangleOnScreen(new Rect(0,0,balanced.getWidth(),balanced.getHeight()),true);
                assertFalse("Default remains full",balanced.isChecked());
                assertTrue(balanced.isEnabled()&&balanced.isClickable());
                assertFalse(Motion.balanced(backdrop));
                balanced.performClick();
                assertTrue(balanced.isChecked());
                assertTrue(Motion.balanced(backdrop));
                assertEquals("balanced",prefs.getString("effect_quality",null));
                Log.i("GSEffectQuality","balanced checked="+balanced.isChecked()+" preference="+prefs.getString("effect_quality",null));
            });
            SystemClock.sleep(5200);
            // Actual animated theme backdrop remains attached and visible across palettes.
            for(EnvironmentTheme value:EnvironmentTheme.values()){
                device.runOnMainSync(()->EnvironmentVisuals.choose(c,value));
                SystemClock.sleep(850);
                device.runOnMainSync(()->{
                    assertEquals(value,EnvironmentVisuals.last(c));
                    assertTrue(backdrop.isShown()&&backdrop.getWidth()>0);
                    assertTrue(Motion.balanced(backdrop));
                });
            }
            device.runOnMainSync(()->{
                assertTrue(effects.isEnabled()&&effects.isClickable());effects.performClick();
                assertFalse(effects.isChecked());
                assertFalse(balanced.isEnabled());
                assertTrue(balanced.isChecked());
                assertFalse(Motion.ambientAllowed(backdrop));
                assertFalse(prefs.getBoolean("ambient",true));
                assertEquals("balanced",prefs.getString("effect_quality",null));
                Log.i("GSEffectQuality","ambient off preserves balanced choice");
                assertTrue(effects.isEnabled()&&effects.isClickable());effects.performClick();
                assertTrue(effects.isChecked());
                assertTrue(prefs.getBoolean("ambient",false));
                assertTrue(balanced.isEnabled()&&balanced.isClickable());
                assertTrue(balanced.isChecked());
                assertEquals("balanced",prefs.getString("effect_quality",null));
                Log.i("GSEffectQuality","ambient on restores balanced choice");
            });
            assertFalse(NetworkMonitorReceiver.isConnected(c));
            device.runOnMainSync(()->assertTrue(screen.findViewById(R.id.nav_explore).performClick()));
            waitView(screen,R.id.homeWorldRoot);
            SystemClock.sleep(1100);
            device.runOnMainSync(()->assertFalse(WavePageContainer.windowRevealing(backdrop)));
            device.runOnMainSync(()->assertTrue(screen.findViewById(R.id.nav_profile).performClick()));
            waitView(screen,R.id.profileWorldRoot);
            SystemClock.sleep(1100);
            device.runOnMainSync(()->{
                assertFalse(WavePageContainer.windowRevealing(backdrop));
                assertTrue(balanced.isChecked());
                assertTrue(balanced.isEnabled()&&balanced.isClickable());
                balanced.performClick();
                assertFalse(balanced.isChecked());
                assertFalse(Motion.balanced(backdrop));
                assertEquals("full",prefs.getString("effect_quality",null));
                Log.i("GSEffectQuality","returned to full quality");
            });
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(quality==null)e.remove("effect_quality");else e.putString("effect_quality",quality);
                if(mode==null)e.remove("landscape_mode");else e.putString("landscape_mode",mode);
                if(theme==null)e.remove("landscape_theme");else e.putString("landscape_theme",theme);
                e.commit();
            });
        }
    }
    private View waitView(Activity a,int id){
        View[] found={null};long end=SystemClock.uptimeMillis()+12000;
        do{device.runOnMainSync(()->{View v=a.findViewById(id);if(v!=null&&v.isShown()&&v.getWidth()>0)found[0]=v;});if(found[0]!=null)return found[0];SystemClock.sleep(120);}while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Missing view: "+id);
    }
}