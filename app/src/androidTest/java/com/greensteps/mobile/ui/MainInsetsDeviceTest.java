package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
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

/** Actual staging MainActivity chrome with real system insets, no online network. */
@RunWith(AndroidJUnit4.class)
public final class MainInsetsDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    @Test public void offlineAndOnlineChromeRespectSafeTopAndIme() {
        Context context=device.getTargetContext();
        Assume.assumeTrue("Explicit staging QA only",BuildConfig.STAGING&&context.getPackageName().endsWith(".staging")
                &&"true".equals(InstrumentationRegistry.getArguments().getString("qaMainInsets")));
        Assume.assumeFalse("Offline guest staging only",NetworkMonitorReceiver.isConnected(context));
        assertFalse(new SessionManager(context).isLoggedIn());
        Activity activity=null;
        try{
            Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
            try{
                context.startActivity(new Intent(context,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra("tab",R.id.nav_profile));
                activity=monitor.waitForActivityWithTimeout(20000);assertNotNull(activity);
            }finally{device.removeMonitor(monitor);}
            final MainActivity screen=(MainActivity)activity;
            View banner=waitVisible(screen,R.id.tvOfflineBanner);
            View viewport=waitVisible(screen,R.id.worldViewport);
            View nav=waitVisible(screen,R.id.bottomNav);
            View root=(View)banner.getParent();
            int safeType=WindowInsetsCompat.Type.systemBars()|WindowInsetsCompat.Type.displayCutout();
            WindowInsetsCompat[] actual={null};
            device.runOnMainSync(()->actual[0]=ViewCompat.getRootWindowInsets(root));
            assertNotNull("System insets not available",actual[0]);
            Insets safe=actual[0].getInsets(safeType);
            // A device hiding the status bar cannot demonstrate this specific regression.
            Assume.assumeTrue("Visible status bar/cutout inset required",safe.top>0);
            device.runOnMainSync(()->{
                int baseY=y(root),bannerY=y(banner),viewportY=y(viewport);
                assertTrue("Offline notice overlaps status bar",bannerY>=baseY+safe.top);
                assertEquals("Top must be applied once at common root",safe.top,root.getPaddingTop());
                assertEquals("Viewport must not inset its top again",0,viewport.getPaddingTop());
                assertTrue("Viewport must follow offline notice",viewportY>=bannerY+banner.getHeight());
                assertEquals(safe.left,viewport.getPaddingLeft());assertEquals(safe.right,viewport.getPaddingRight());
                int dp16=Math.round(16*root.getResources().getDisplayMetrics().density);
                int dp8=Math.round(8*root.getResources().getDisplayMetrics().density);
                assertEquals(dp16+safe.left,banner.getPaddingLeft());assertEquals(dp16+safe.right,banner.getPaddingRight());
                assertEquals(dp8,banner.getPaddingTop());assertEquals(dp8,banner.getPaddingBottom());
                Log.i("GSMainInsets","offline bannerY="+bannerY+" viewportY="+viewportY+" safeTop="+safe.top);
                // Only the visual callback is invoked, the actual network remains disconnected.
                screen.onNetworkChanged(true);
            });
            waitViewportPosition(root,banner,viewport,false,safe.top);
            device.runOnMainSync(()->{
                assertEquals(View.GONE,banner.getVisibility());
                assertEquals("No double status inset on online page",y(root)+safe.top,y(viewport));
                Log.i("GSMainInsets","online viewportY="+y(viewport)+" safeTop="+safe.top);
            });
            assertFalse(NetworkMonitorReceiver.isConnected(context));

            // Exercise the exact IME listener branch without opening a real
            // keyboard, logging in, or changing Android settings.
            device.runOnMainSync(()->{
                int navL=nav.getPaddingLeft(),navR=nav.getPaddingRight(),navB=nav.getPaddingBottom();
                int imeBottom=Math.round(180*root.getResources().getDisplayMetrics().density);
                WindowInsetsCompat typing=new WindowInsetsCompat.Builder(actual[0])
                        .setInsets(WindowInsetsCompat.Type.ime(),Insets.of(0,0,0,imeBottom))
                        .setVisible(WindowInsetsCompat.Type.ime(),true).build();
                ViewCompat.dispatchApplyWindowInsets(root,typing);
                assertEquals("IME must not clear status protection",safe.top,root.getPaddingTop());
                assertEquals(imeBottom,root.getPaddingBottom());
                assertEquals(View.GONE,nav.getVisibility());
                ViewCompat.dispatchApplyWindowInsets(root,actual[0]);
                assertEquals(safe.top,root.getPaddingTop());
                assertEquals(0,root.getPaddingBottom());
                assertEquals(View.VISIBLE,nav.getVisibility());
                assertEquals(navL,nav.getPaddingLeft());assertEquals(navR,nav.getPaddingRight());assertEquals(navB,nav.getPaddingBottom());
                Log.i("GSMainInsets","IME preserves safe top and nav bottom/side padding");
                screen.onNetworkChanged(false);
            });
            waitViewportPosition(root,banner,viewport,true,safe.top);
            device.runOnMainSync(()->assertTrue(y(banner)>=y(root)+safe.top));
        }finally{
            if(activity!=null){final MainActivity screen=(MainActivity)activity;device.runOnMainSync(()->{screen.onNetworkChanged(false);screen.finish();});}
        }
    }
    private static int y(View v){int[] xy=new int[2];v.getLocationOnScreen(xy);return xy[1];}
    private View waitVisible(Activity a,int id){
        View[] found={null};long end=SystemClock.uptimeMillis()+12000;
        do{device.runOnMainSync(()->{View v=a.findViewById(id);if(v!=null&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0)found[0]=v;});if(found[0]!=null)return found[0];SystemClock.sleep(120);}while(SystemClock.uptimeMillis()<end);
        throw new AssertionError("View missing: "+id);
    }
    private void waitViewportPosition(View root,View banner,View viewport,boolean offline,int safeTop){
        boolean[] ready={false};long end=SystemClock.uptimeMillis()+5000;
        do{
            device.runOnMainSync(()->ready[0]=offline?(banner.isShown()&&y(viewport)>=y(banner)+banner.getHeight()):
                    (!banner.isShown()&&y(viewport)==y(root)+safeTop));
            if(ready[0])return;
            SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<end);
        fail("Viewport did not align with notice visibility");
    }
}