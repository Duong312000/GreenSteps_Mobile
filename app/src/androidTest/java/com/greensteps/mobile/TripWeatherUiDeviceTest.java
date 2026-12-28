package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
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
import com.greensteps.mobile.data.network.WeatherTransport;
import com.greensteps.mobile.domain.TripWeatherForecast;
import com.greensteps.mobile.ui.TripTodayActivity;
import com.greensteps.mobile.ui.TripWeatherActivity;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Predicate;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Staging only; installs synthetic transport before opening the screen. No real HTTP request. */
@RunWith(AndroidJUnit4.class)
public class TripWeatherUiDeviceTest {
    private static final String FIXTURE="{\"latitude\":11.94,\"longitude\":108.45,\"timezone\":\"Asia/Ho_Chi_Minh\",\"utc_offset_seconds\":25200,\"current_units\":{\"time\":\"iso8601\",\"interval\":\"seconds\",\"temperature_2m\":\"°C\",\"precipitation\":\"mm\",\"weather_code\":\"wmo code\",\"wind_speed_10m\":\"km/h\"},\"daily_units\":{\"time\":\"iso8601\",\"weather_code\":\"wmo code\",\"temperature_2m_max\":\"°C\",\"temperature_2m_min\":\"°C\",\"precipitation_probability_max\":\"%\",\"precipitation_sum\":\"mm\",\"wind_speed_10m_max\":\"km/h\"},\"current\":{\"time\":\"2030-01-02T10:15\",\"interval\":900,\"temperature_2m\":23.5,\"precipitation\":null,\"weather_code\":2,\"wind_speed_10m\":8.2},\"daily\":{\"time\":[\"2030-01-02\",\"2030-01-03\",\"2030-01-04\"],\"weather_code\":[2,61,999],\"temperature_2m_max\":[25,24,null],\"temperature_2m_min\":[15,14,null],\"precipitation_probability_max\":[20,80,null],\"precipitation_sum\":[0,3.1,null],\"wind_speed_10m_max\":[10,15,null]}}";
    private static View find(View root,Predicate<View> p){
        if(p.test(root))return root;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View f=find(((ViewGroup)root).getChildAt(i),p);if(f!=null)return f;
        }return null;
    }
    private static Predicate<View> text(String s,boolean exact){return v->v instanceof TextView&&(exact?s.contentEquals(((TextView)v).getText()):((TextView)v).getText().toString().contains(s));}
    private static View await(Instrumentation inst,Activity a,Predicate<View> p){
        AtomicReference<View> f=new AtomicReference<>();long end=SystemClock.uptimeMillis()+10000;
        while(SystemClock.uptimeMillis()<end){inst.runOnMainSync(()->f.set(find(a.getWindow().getDecorView(),p)));if(f.get()!=null)return f.get();SystemClock.sleep(60);}throw new AssertionError("Missing forecast control");
    }
    private static View window(Instrumentation inst,Predicate<View> p){
        AtomicReference<View> f=new AtomicReference<>();long end=SystemClock.uptimeMillis()+5000;
        while(SystemClock.uptimeMillis()<end){inst.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View v=find(root,p);if(v!=null){f.set(v);break;}}});if(f.get()!=null)return f.get();SystemClock.sleep(60);}throw new AssertionError("Missing forecast dialog control");
    }
    private static void tap(Instrumentation inst,View v){inst.runOnMainSync(()->{assertTrue(v.isEnabled());assertTrue(v.performClick());});inst.waitForIdleSync();}
    private static void menuItem(Instrumentation inst,View item){
        inst.runOnMainSync(()->{
            android.view.ViewParent parent=item.getParent();
            while(parent!=null&&!(parent instanceof android.widget.AdapterView))parent=parent.getParent();
            assertTrue("Forecast action must be an alert list item",parent instanceof android.widget.AdapterView);
            android.widget.AdapterView<?> list=(android.widget.AdapterView<?>)parent;
            int position=list.getPositionForView(item);assertTrue(position>=0);
            assertTrue(list.performItemClick(item,position,list.getItemIdAtPosition(position)));
        });inst.waitForIdleSync();
    }
    @Test public void explicitConsentThenSyntheticForecastAndCancelStale()throws Exception{
        Assume.assumeTrue(BuildConfig.STAGING&&BuildConfig.DEBUG&&BuildConfig.LOCAL_DIAGNOSTICS);
        var inst=InstrumentationRegistry.getInstrumentation();var c=inst.getTargetContext();
        var drafts=new LocalTourDraftStore(c);String id="qa_weather_"+UUID.randomUUID(),stop="qa_weather_"+UUID.randomUUID();
        Map<String,Object> row=new HashMap<>();row.put("stopId",stop);row.put("name","QA weather stop");row.put("time","09:00");row.put("lat",11.9404);row.put("lng",108.4504);
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA weather trip","VN",1,0,0,Collections.singletonList(Collections.singletonList(row)))));
        AtomicInteger calls=new AtomicInteger(),cancels=new AtomicInteger();AtomicReference<WeatherTransport.Listener> listener=new AtomicReference<>();AtomicReference<TripWeatherForecast.Point> chosen=new AtomicReference<>();
        TripWeatherActivity.installStagingFixture((p,cb)->{calls.incrementAndGet();chosen.set(p);listener.set(cb);return cancels::incrementAndGet;});
        Activity today=null,weather=null;Instrumentation.ActivityMonitor monitor=null;
        try{
            today=inst.startActivitySync(TripWorkspace.intent(c,TripTodayActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));inst.waitForIdleSync();
            monitor=inst.addMonitor(TripWeatherActivity.class.getName(),null,false);
            tap(inst,await(inst,today,text("Công cụ điểm",false)));menuItem(inst,window(inst,text("Xem thời tiết tại điểm",true)));
            weather=inst.waitForMonitorWithTimeout(monitor,10000);assertNotNull(weather);
            await(inst,weather,text("QA weather stop",true));assertEquals(0,calls.get());
            tap(inst,await(inst,weather,text("Xem dự báo",true)));window(inst,text("Gửi tọa độ để xem thời tiết?",true));
            tap(inst,window(inst,v->v.getId()==android.R.id.button2));assertEquals(0,calls.get());
            tap(inst,await(inst,weather,text("Xem dự báo",true)));tap(inst,window(inst,v->v.getId()==android.R.id.button1));assertEquals(1,calls.get());
            assertEquals("11.940",chosen.get().lat);assertEquals("108.450",chosen.get().lng);assertNotNull(listener.get());
            listener.get().success(TripWeatherForecast.parse(FIXTURE,chosen.get()));
            await(inst,weather,text("Asia/Ho_Chi_Minh",false));await(inst,weather,text("2030-01-02 10:15",false));await(inst,weather,text("°C",false));await(inst,weather,text("Chưa có dữ liệu",false));await(inst,weather,text("2030-01-03",false));
            // New explicit request, then exit before the fake response. No stale UI.
            SystemClock.sleep(3200);tap(inst,await(inst,weather,text("Cập nhật dự báo",true)));tap(inst,window(inst,v->v.getId()==android.R.id.button1));assertEquals(2,calls.get());
            final Activity finished=weather;inst.runOnMainSync(finished::finish);inst.waitForIdleSync();long limit=SystemClock.uptimeMillis()+5000;while(cancels.get()==0&&SystemClock.uptimeMillis()<limit)SystemClock.sleep(60);
            assertTrue("Leaving cancels in-flight weather request",cancels.get()>0);
            listener.get().error(WeatherTransport.ErrorKind.NETWORK);
        }finally{
            if(monitor!=null)inst.removeMonitor(monitor);if(weather!=null){final Activity a=weather;inst.runOnMainSync(a::finish);}if(today!=null){final Activity a=today;inst.runOnMainSync(a::finish);}
            inst.waitForIdleSync();TripWeatherActivity.installStagingFixture(null);drafts.delete(id);
        }
    }
}
