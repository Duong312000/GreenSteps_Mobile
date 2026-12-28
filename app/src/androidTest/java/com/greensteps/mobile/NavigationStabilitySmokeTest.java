
package com.greensteps.mobile;
import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.greensteps.mobile.ui.MainActivity;
import com.greensteps.mobile.ui.SplashActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class NavigationStabilitySmokeTest {
    @Test public void splashAndRepeatedTabNavigationRemainResponsive(){
        var device=InstrumentationRegistry.getInstrumentation();
        var monitor=device.addMonitor(MainActivity.class.getName(),null,false);
        Activity main=null;
        try{
            long start=SystemClock.elapsedRealtime();
            device.getTargetContext().startActivity(new Intent(device.getTargetContext(),SplashActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            main=monitor.waitForActivityWithTimeout(60000);
            assertNotNull("Home never launched",main);
            android.util.Log.i("GreenStepsStability","MainActivity launched in "+(SystemClock.elapsedRealtime()-start)+"ms");
            final Activity screen=main;
            int[] tabs={R.id.nav_profile,R.id.nav_itinerary,R.id.nav_community,R.id.nav_explore,R.id.nav_profile};
            int[] views={R.id.rowTrips,R.id.togglePlans,R.id.rvCommFeed,R.id.homeScroll,R.id.rowTrips};
            for(int i=0;i<tabs.length;i++){
                final int tab=tabs[i],viewId=views[i];long begin=SystemClock.elapsedRealtime();
                device.runOnMainSync(()->((BottomNavigationView)screen.findViewById(R.id.bottomNav)).setSelectedItemId(tab));
                boolean[] ready={false};long end=SystemClock.elapsedRealtime()+30000;
                do{
                    device.runOnMainSync(()->{View v=screen.findViewById(viewId);ready[0]=v!=null&&v.isShown();});
                    if(ready[0])break;
                    SystemClock.sleep(150);
                }while(SystemClock.elapsedRealtime()<end);
                assertTrue("Tab not responsive: "+tab,ready[0]);
                android.util.Log.i("GreenStepsStability","Tab "+tab+" visible in "+(SystemClock.elapsedRealtime()-begin)+"ms");
            }
        }finally{device.removeMonitor(monitor);if(main!=null){final Activity a=main;device.runOnMainSync(a::finish);}}
    }
}
