package com.greensteps.mobile.util;

import android.Manifest;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.AtomicFile;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripTodayActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public final class TripSmartReminderDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private static String dateAfter(int days){
        Calendar calendar=Calendar.getInstance(TripReminderRules.VIETNAM);
        calendar.add(Calendar.DAY_OF_MONTH,days);
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        fmt.setTimeZone(TripReminderRules.VIETNAM);
        return fmt.format(calendar.getTime());
    }
    private static Map<String,Object> stop(String id,String time,boolean mapped){
        Map<String,Object> row=new LinkedHashMap<>();
        row.put("stopId",id);row.put("name",mapped?"QA mapped stop":"QA unmapped stop");row.put("time",time);row.put("address","QA synthetic address");
        if(mapped){row.put("lat",11.94);row.put("lng",108.44);}
        return row;
    }
    /** Read only the uniquely named test source; never ascribe another trip's reminders to the fixture. */
    private static JsonObject source(Context c,String id)throws Exception{
        File path=new File(c.getNoBackupFilesDir(),"trip_reminders.json");
        if(!path.exists()&&!new File(path.getPath()+".bak").exists())return null;
        var root=JsonParser.parseString(new String(new AtomicFile(path).readFully(),StandardCharsets.UTF_8)).getAsJsonObject();
        for(var item:root.getAsJsonArray("sources")){
            var obj=item.getAsJsonObject();
            if(id.equals(obj.get("id").getAsString())&&"trip".equals(obj.get("kind").getAsString()))return obj;
        }
        return null;
    }
    private static View find(View view,String target,boolean substring){
        if(view instanceof TextView && view.isShown()){
            String text=((TextView)view).getText().toString();
            if(substring?text.contains(target):text.equals(target))return view;
        }
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View result=find(group.getChildAt(i),target,substring);
                if(result!=null)return result;
            }
        }
        return null;
    }
    private static View shown(String text,boolean substring){
        List<View> roots=WindowInspector.getGlobalWindowViews();
        for(int i=roots.size()-1;i>=0;i--){
            View result=find(roots.get(i),text,substring);
            if(result!=null)return result;
        }
        return null;
    }
    private void assertText(String text,boolean substring){
        device.waitForIdleSync();
        device.runOnMainSync(()->assertNotNull("Missing visible text: "+text,shown(text,substring)));
    }
    private void tap(String text){
        device.waitForIdleSync();
        device.runOnMainSync(()->{
            View target=shown(text,false);assertNotNull("Missing control: "+text,target);
            for(ViewParent p=target.getParent();p!=null;p=p.getParent()){
                if(p instanceof ListView){
                    ListView list=(ListView)p;int index=list.getPositionForView(target);
                    assertTrue(index>=0);assertTrue(list.performItemClick(target,index,list.getItemIdAtPosition(index)));return;
                }
            }
            assertTrue("Not clickable: "+text,target.performClick());
        });
        device.waitForIdleSync();
    }
    private static List<Integer> permissions(Context c){
        List<Integer> snapshot=new ArrayList<>();
        snapshot.add(c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION));
        snapshot.add(c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION));
        if(Build.VERSION.SDK_INT>=29)snapshot.add(c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION));
        if(Build.VERSION.SDK_INT>=33)snapshot.add(c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS));
        return snapshot;
    }

    @Test public void futureGuestTripKeepsTimeAlarmAndLocationIsExplicit() throws Exception {
        Context c=device.getTargetContext();
        assumeTrue("Run on isolated staging app only",BuildConfig.STAGING);
        assumeTrue("Never sign out an existing account for fixture",!new SessionManager(c).isLoggedIn());
        List<Integer> before=permissions(c);
        String id="qa_smart_reminder_"+UUID.randomUUID();
        var store=new LocalTourDraftStore(c);
        var draft=new FullApiModels.SaveItineraryRequest(id,"QA reminder fixture","Đà Lạt",1,0,0,
                List.of(List.of(stop("mapped-qa","09:00",true),stop("unmapped-qa","11:00",false))));
        // Always >24h ahead: scheduling never produces a notification during this test.
        draft.startDate=dateAfter(2);draft.endDate=draft.startDate;
        var trip=new TripHubData.Trip(id,draft.name,draft.destination,"1",true);
        Activity screen=null;
        assertTrue(store.save(draft));
        try{
            assertEquals(-1,TripReminders.tripChoice(c,trip,null));
            assertFalse(TripReminders.nearbyChoice(c,trip,null));
            assertTrue(TripReminders.setTrip(c,trip,TripHubData.local(draft),null,30));
            assertEquals(30,TripReminders.tripChoice(c,trip,null));
            var stored=source(c,id);assertNotNull(stored);
            assertEquals(2,stored.getAsJsonArray("events").size());
            assertEquals("mapped-qa",stored.getAsJsonArray("events").get(0).getAsJsonObject().get("stopId").getAsString());
            assertTrue(stored.getAsJsonArray("events").get(0).getAsJsonObject().has("lat"));
            assertFalse(stored.getAsJsonArray("events").get(1).getAsJsonObject().has("lat"));

            screen=device.startActivitySync(TripWorkspace.intent(c,TripTodayActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            assertText("Nhắc lịch theo giờ / vị trí",false);
            tap("Nhắc lịch theo giờ / vị trí");
            assertText("Đang nhắc trước 30 phút",true);
            assertText("Nhắc gần điểm đến: đang tắt",true);
            tap("Tùy chọn");
            assertText("Bật nhắc gần điểm đến",false);

            // Don't cause a system permission prompt or modify device permission. If already allowed,
            // exercise the actual opt-in button; otherwise use the persistence API to represent a
            // prior opt-in whose permissions were later revoked. No location request is due.
            if(c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==android.content.pm.PackageManager.PERMISSION_GRANTED
                    &&TripReminders.canNotify(c)){
                tap("Bật nhắc gần điểm đến");
                assertTrue(TripReminders.nearbyChoice(c,trip,null));
            }else{
                tap("Đóng");
                assertTrue(TripReminders.setNearby(c,trip,null,true));
            }
            assertEquals(30,TripReminders.tripChoice(c,trip,null));
            assertEquals(2,source(c,id).getAsJsonArray("events").size());
            var ws=TripWorkspace.open(c,TripWorkspace.intent(c,TripTodayActivity.class,id,true));
            assertNotNull(ws);
            assertFalse("No GPS near-window for a future fixture",TripReminders.hasNearbyWindow(c,ws,System.currentTimeMillis()));
            assertEquals(before,permissions(c));

            tap("Nhắc lịch theo giờ / vị trí");
            assertText("Nhắc gần điểm đến: đã bật",true);
            tap("Tùy chọn");tap("Tắt nhắc gần điểm đến");
            assertFalse(TripReminders.nearbyChoice(c,trip,null));
            assertEquals("Turning off location must preserve time fallback",30,TripReminders.tripChoice(c,trip,null));
            assertEquals(2,source(c,id).getAsJsonArray("events").size());

            // Change the mapped time and remove the other stop. The existing draft save path must
            // replace reminders, rather than leave a stale alarm alongside the new one.
            long oldDue=source(c,id).getAsJsonArray("events").get(0).getAsJsonObject().get("due").getAsLong();
            draft.daysData=List.of(List.of(stop("mapped-qa","10:15",true)));
            assertTrue(store.save(draft));
            var changed=source(c,id).getAsJsonArray("events");assertEquals(1,changed.size());
            assertEquals(oldDue+75*60_000L,changed.get(0).getAsJsonObject().get("due").getAsLong());
            assertEquals(before,permissions(c));
        }finally{
            if(screen!=null){Activity active=screen;device.runOnMainSync(active::finish);device.waitForIdleSync();}
            assertTrue(store.delete(id));
            assertNull("Deleting fixture must cancel only its reminder source",source(c,id));
        }
    }
}
