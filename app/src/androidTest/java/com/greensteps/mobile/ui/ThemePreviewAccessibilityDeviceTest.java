package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.os.SystemClock;
import android.view.ContextThemeWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.card.MaterialCardView;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Actual picker on a staging Activity with dialog-local compact/large-font
 * configuration. No change to the system's font size or normal app settings. */
@RunWith(AndroidJUnit4.class) @SdkSuppress(minSdkVersion=29)
public final class ThemePreviewAccessibilityDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    @Test public void compactLargeFontPickerKeepsAllThemesAndSelectionSemantics(){
        Context c=device.getTargetContext();
        Assume.assumeTrue("Explicit staging QA only",BuildConfig.STAGING&&c.getPackageName().endsWith(".staging")
                &&"true".equals(InstrumentationRegistry.getArguments().getString("qaThemePreview")));
        Assume.assumeFalse("Offline staging guest",NetworkMonitorReceiver.isConnected(c));
        assertFalse(new SessionManager(c).isLoggedIn());
        assertEquals(1,ThemePreviewPicker.columns(320,1f));
        assertEquals(1,ThemePreviewPicker.columns(420,1.4f));
        assertEquals(2,ThemePreviewPicker.columns(420,1f));
        SharedPreferences prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        String oldMode=prefs.getString("landscape_mode",null),oldTheme=prefs.getString("landscape_theme",null);
        Activity activity=null;
        try{
            device.runOnMainSync(()->EnvironmentVisuals.choose(c,EnvironmentTheme.FOREST));
            Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
            try{
                c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",R.id.nav_profile));
                activity=monitor.waitForActivityWithTimeout(20000);assertNotNull(activity);
            }finally{device.removeMonitor(monitor);}
            final Activity screen=activity;
            waitProfile(screen);
            AtomicInteger selections=new AtomicInteger();
            ContextThemeWrapper[] dialogContext={null};
            device.runOnMainSync(()->{
                Configuration compact=new Configuration();
                compact.screenWidthDp=320;compact.fontScale=1.4f;
                dialogContext[0]=new ContextThemeWrapper(screen,R.style.Theme_GreenSteps);
                dialogContext[0].applyOverrideConfiguration(compact);
                ThemePreviewPicker.show(dialogContext[0],selections::incrementAndGet);
            });
            Map<String,MaterialCardView> cards=waitCards();
            device.runOnMainSync(()->{
                HashSet<Object> rows=new HashSet<>();
                for(EnvironmentTheme theme:EnvironmentTheme.values()){
                    MaterialCardView card=cards.get(theme.label);assertNotNull(card);
                    rows.add(card.getParent());
                    assertTrue(card.isCheckable());
                    assertEquals(theme==EnvironmentTheme.FOREST,card.isChecked());
                    AccessibilityNodeInfo node=card.createAccessibilityNodeInfo();
                    assertTrue(node.isCheckable());assertEquals(card.isChecked(),node.isChecked());
                    TextView title=findTitle(card,theme.label);
                    assertNotNull(title);assertEquals(2,title.getMaxLines());
                }
                assertEquals("Compact/large font must use one column",6,rows.size());
                MaterialCardView auto=cards.get("AUTO");assertNotNull(auto);assertTrue(auto.isCheckable());assertFalse(auto.isChecked());
                assertTrue(cards.get(EnvironmentTheme.SEA.label).performClick());
                assertEquals(1,selections.get());
                assertFalse(EnvironmentVisuals.autoEnabled(c));
                assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.last(c));
            });
            SystemClock.sleep(350);
            device.runOnMainSync(()->ThemePreviewPicker.show(dialogContext[0],selections::incrementAndGet));
            Map<String,MaterialCardView> reopened=waitCards();
            device.runOnMainSync(()->{
                assertTrue(reopened.get(EnvironmentTheme.SEA.label).isChecked());
                MaterialCardView auto=reopened.get("AUTO");assertFalse(auto.isChecked());
                assertTrue(auto.performClick());assertEquals(2,selections.get());
                assertTrue(EnvironmentVisuals.autoEnabled(c));assertEquals(EnvironmentTheme.SEA,EnvironmentVisuals.last(c));
            });
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(oldMode==null)e.remove("landscape_mode");else e.putString("landscape_mode",oldMode);
                if(oldTheme==null)e.remove("landscape_theme");else e.putString("landscape_theme",oldTheme);
                e.commit();
            });
        }
    }
    private void waitProfile(Activity a){
        boolean[] shown={false};long end=SystemClock.uptimeMillis()+12000;
        do{device.runOnMainSync(()->{View v=a.findViewById(R.id.profileWorldRoot);shown[0]=v!=null&&v.isShown()&&v.getWidth()>0;});if(shown[0])return;SystemClock.sleep(150);}while(SystemClock.uptimeMillis()<end);
        fail("Profile not visible");
    }
    private Map<String,MaterialCardView> waitCards(){
        Map<String,MaterialCardView> found=new LinkedHashMap<>();long end=SystemClock.uptimeMillis()+12000;
        do{
            device.runOnMainSync(()->{found.clear();for(View root:WindowInspector.getGlobalWindowViews())collect(root,found);});
            if(found.size()==7)return found;
            SystemClock.sleep(150);
        }while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("Expected seven picker options; found "+found.keySet());
    }
    private static void collect(View view,Map<String,MaterialCardView> found){
        if(view instanceof MaterialCardView card&&card.isCheckable()&&card.getContentDescription()!=null){
            String label=card.getContentDescription().toString();
            for(EnvironmentTheme theme:EnvironmentTheme.values())if(theme.label.equals(label))found.put(label,card);
            if(label.startsWith("T\u1ef1 \u0111\u1ed9ng theo chuy\u1ebfn \u0111i"))found.put("AUTO",card);
        }
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)collect(g.getChildAt(i),found);
    }
    private static TextView findTitle(View view,String label){
        if(view instanceof TextView t&&label.contentEquals(t.getText()))return t;
        if(view instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){
            TextView match=findTitle(g.getChildAt(i),label);if(match!=null)return match;
        }
        return null;
    }
}