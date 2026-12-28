
package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripHubActivity;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripHubOfflineFlowTest {
    private View find(View root,String text) {
        if(root instanceof TextView && ((TextView)root).getText().toString().contains(text)) return root;
        if(root instanceof ViewGroup) for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View hit=find(((ViewGroup)root).getChildAt(i),text);if(hit!=null)return hit;
        }
        return null;
    }
    @Test public void offlineGuestSeesSavedTripAndAddress() {
        var device=InstrumentationRegistry.getInstrumentation();
        var context=device.getTargetContext();
        assertFalse("Guest test requires existing signed-out session",new SessionManager(context).isLoggedIn());
        assertFalse("Run with emulator network disabled",NetworkMonitorReceiver.isConnected(context));
        var store=new LocalTourDraftStore(context);
        String id="qa_trip_hub_"+UUID.randomUUID();
        String name="QA offline trip "+id.substring(id.length()-12);
        var draft=new FullApiModels.SaveItineraryRequest(id,name,"Da Lat",1,0,0,List.of(List.of(Map.of("name","QA stop","time","08:30","address","QA address"))));
        assertTrue(store.save(draft));
        Activity activity=null,overview=null;
        var monitor=device.addMonitor(com.greensteps.mobile.ui.TripOverviewActivity.class.getName(),null,false);
        try {
            activity=device.startActivitySync(new Intent(context,TripHubActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity screen=activity;
            device.waitForIdleSync();
            device.runOnMainSync(()->{
                View root=screen.getWindow().getDecorView();
                assertNotNull(find(root,"Ngoại tuyến"));
                assertNotNull(find(root,"Đơn đặt chỗ và mã xác nhận"));
                assertNotNull(find(root,"Thông báo chuyến đi"));
                View title=find(root,name);assertNotNull(title);
                View card=(View)title.getParent();assertTrue("Trip card clickable",card.isClickable());assertTrue("Trip card launches overview",card.performClick());
            });
            overview=monitor.waitForActivityWithTimeout(15000);
            assertNotNull("Exact TripOverviewActivity did not launch",overview);
            final Activity trip=overview;
            assertEquals("Clicked fixture must open its own trip",id,trip.getIntent().getStringExtra("id"));
            assertTrue("Expected local guest itinerary",trip.getIntent().getBooleanExtra("local_draft",false));
            long deadline=SystemClock.elapsedRealtime()+15000;boolean[] found={false};
            do{
                device.waitForIdleSync();
                device.runOnMainSync(()->{
                    boolean resumed=androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED).contains(trip);
                    View root=trip.getWindow().getDecorView();
                    found[0]=resumed&&find(root,"08:30 \u00b7 QA stop")!=null&&find(root,"QA address")!=null;
                });
                if(found[0])break;SystemClock.sleep(120);
            }while(SystemClock.elapsedRealtime()<deadline);
            assertTrue("Offline trip overview contains time and address",found[0]);
        } finally {
            device.removeMonitor(monitor);
            if(overview!=null){final Activity trip=overview;device.runOnMainSync(trip::finish);device.waitForIdleSync();}
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);device.waitForIdleSync();}
            assertTrue(store.delete(id));
        }
    }
}
