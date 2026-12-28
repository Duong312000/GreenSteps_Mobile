package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.ListView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.LocalTourDraftStore;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.ScheduleEditorActivity;
import org.junit.*;
import org.junit.runner.RunWith;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Real editor entry, deliberately offline. No account, credentials, Directions call, or user trip. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class ScheduleRouteOptimizerDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private final AtomicInteger mockedRouteCalls=new AtomicInteger();
    private final AtomicInteger discoveryCatalogCalls=new AtomicInteger();private volatile boolean discoveryFixture;
    private Field api;
    private Object previous;
    private Activity activity;
    private LocalTourDraftStore store;
    private String fixtureId;

    @Before public void isolate() throws Exception {
        assumeTrue("Run route fixture only on isolated staging",BuildConfig.STAGING);
        assumeFalse("Do not use a signed-in account",new SessionManager(context).isLoggedIn());
        var metadata=context.getPackageManager().getApplicationInfo(context.getPackageName(),PackageManager.GET_META_DATA).metaData;
        String key=metadata==null?"":metadata.getString("com.google.android.geo.API_KEY","");
        assumeTrue("No authenticated Google Maps tiles in this offline fixture",key==null||key.trim().isEmpty());
        api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);previous=api.get(null);
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            if(chain.request().url().encodedPath().endsWith("/maps/routes"))mockedRouteCalls.incrementAndGet();
            if(discoveryFixture&&chain.request().url().encodedPath().endsWith("/services")){
                discoveryCatalogCalls.incrementAndGet();String json="[{\"id\":\"qa_service_discovery\",\"name\":\"QA Affordable cafe\",\"type\":\"food\",\"lat\":11.94,\"lng\":108.43,\"cost\":120000},{\"id\":\"qa_service_expensive\",\"name\":\"QA Expensive cafe\",\"type\":\"food\",\"lat\":11.94,\"lng\":108.435,\"cost\":900000},{\"id\":\"qa_service_unknown\",\"name\":\"QA Unknown cafe\",\"type\":\"food\",\"lat\":11.94,\"lng\":108.44}]";
                return new okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).message("Offline catalog fixture").code(200).body(okhttp3.ResponseBody.create(okhttp3.MediaType.get("application/json"),json)).build();
            }
            throw new IOException("Synthetic offline route fixture: no socket opened");
        }).build();
        api.set(null,new Retrofit.Builder().baseUrl("https://offline-fixture.invalid/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
        store=new LocalTourDraftStore(context);
    }
    @After public void cleanup() throws Exception {
        try{if(activity!=null){device.runOnMainSync(activity::finish);device.waitForIdleSync();}
            if(store!=null&&fixtureId!=null)assertTrue(store.delete(fixtureId));
        }finally{if(api!=null)api.set(null,previous);}
    }

    private Map<String,Object> stop(String id,String title,String time,double lng){
        Map<String,Object> row=new LinkedHashMap<>();row.put("stopId",id);row.put("name",title);row.put("title",title);row.put("time",time);row.put("lat",11.94);row.put("lng",lng);row.put("type","attraction");row.put("address","QA only");return row;
    }
    private void open(List<Map<String,Object>> day1){open(day1,true);}
    private void open(List<Map<String,Object>> day1,boolean requireOptimizer){
        fixtureId="qa_route_"+UUID.randomUUID();
        var draft=new FullApiModels.SaveItineraryRequest(fixtureId,"QA isolated optimizer","QA destination",2,0,0,List.of(day1,List.of(stop("qa_day2","QA other day","09:00",108.42))));
        assertTrue(store.save(draft));
        Intent intent=new Intent(context,ScheduleEditorActivity.class).putExtra("id",fixtureId).putExtra("local_draft",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Instrumentation.ActivityMonitor monitor=device.addMonitor(ScheduleEditorActivity.class.getName(),null,false);
        try{
            context.startActivity(intent);
            activity=monitor.waitForActivityWithTimeout(25000);
            assertNotNull("Schedule editor not launched",activity);
        }finally{device.removeMonitor(monitor);}
        if(requireOptimizer)await(()->{View button=activity.findViewById(R.id.btnOptimizeDay);return button!=null&&button.isEnabled();});
        else await(()->{
            View list=activity.findViewById(R.id.rvScheduleStops);
            if(!(list instanceof androidx.recyclerview.widget.RecyclerView)||!list.isShown())return false;
            var holder=((androidx.recyclerview.widget.RecyclerView)list).findViewHolderForAdapterPosition(0);
            if(holder==null)return false;
            View handle=holder.itemView.findViewById(R.id.btnStopDrag);
            return handle!=null&&handle.isShown()&&handle.isEnabled()&&handle.getWidth()>0;
        });
    }
    private List<String> field(int day,String key){List<String> result=new ArrayList<>();for(var row:store.load(fixtureId).daysData.get(day))result.add(String.valueOf(row.get(key)));return result;}
    private List<String> ids(int day){List<String> result=new ArrayList<>();for(var row:store.load(fixtureId).daysData.get(day))result.add(String.valueOf(row.get("stopId")));return result;}
    private void await(BooleanSupplier condition){
        long deadline=SystemClock.elapsedRealtime()+25000;boolean[] ready={false};
        do{device.runOnMainSync(()->ready[0]=condition.getAsBoolean());if(ready[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);
        fail("Expected optimizer UI not reached");
    }
    private static TextView text(View view,String needle){
        if(view instanceof TextView&&view.isShown()&&((TextView)view).getText().toString().contains(needle))return (TextView)view;
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){TextView hit=text(group.getChildAt(i),needle);if(hit!=null)return hit;}}
        return null;
    }
    private TextView shown(String needle){for(View root:WindowInspector.getGlobalWindowViews()){TextView hit=text(root,needle);if(hit!=null)return hit;}return null;}
    private ListView listContaining(View view,String needle){
        if(view instanceof ListView&&view.isShown()){
            ListView list=(ListView)view;var adapter=list.getAdapter();if(adapter!=null)for(int i=0;i<adapter.getCount();i++)if(String.valueOf(adapter.getItem(i)).contains(needle))return list;
        }
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){ListView hit=listContaining(group.getChildAt(i),needle);if(hit!=null)return hit;}}
        return null;
    }
    private ListView list(String needle){for(View root:WindowInspector.getGlobalWindowViews()){ListView hit=listContaining(root,needle);if(hit!=null)return hit;}return null;}
    private void choose(String needle){
        await(()->list(needle)!=null);
        device.runOnMainSync(()->{
            ListView list=list(needle);var adapter=list.getAdapter();int index=-1;for(int i=0;i<adapter.getCount();i++)if(String.valueOf(adapter.getItem(i)).contains(needle)){index=i;break;}
            assertTrue(index>=0);int child=index-list.getFirstVisiblePosition();assertTrue(child>=0&&child<list.getChildCount());
            assertTrue(list.performItemClick(list.getChildAt(child),index,adapter.getItemId(index)));
        });device.waitForIdleSync();
    }
    private void clickText(String needle){await(()->shown(needle)!=null&&shown(needle).isEnabled());device.runOnMainSync(()->assertTrue(shown(needle).performClick()));device.waitForIdleSync();}
    private void select(String objective){
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnOptimizeDay).performClick()));
        choose(objective);choose("\u00d4 t\u00f4");choose("QA far");choose("QA near");
        clickText("T\u00ecm tuy\u1ebfn t\u1ed1t h\u01a1n");
        await(()->shown("\u01af\u1edbc t\u00ednh \u0111\u01b0\u1eddng chim bay")!=null);
    }

    @Test public void timeObjectiveLocalPreviewRequiresConfirmationAndUndoRestoresOrder(){
        open(List.of(stop("qa_start","QA start","08:00",108.42),stop("qa_far","QA far","10:00",108.46),stop("qa_near","QA near","12:00",108.43),stop("qa_end","QA end","14:00",108.47)));
        List<String> initial=List.of("qa_start","qa_far","qa_near","qa_end");assertEquals(initial,ids(0));
        select("th\u1eddi gian di chuy\u1ec3n");
        assertTrue("No change before explicit confirmation",ids(0).equals(initial));
        assertTrue(mockedRouteCalls.get()>0);assertEquals(List.of("qa_day2"),ids(1));
        clickText("Ch\u1ea5p nh\u1eadn \u01b0\u1edbc t\u00ednh");
        assertEquals(List.of("qa_start","qa_near","qa_far","qa_end"),ids(0));
        assertEquals(List.of("QA start","QA near","QA far","QA end"),field(0,"name"));
        assertEquals(List.of("08:00","10:00","12:00","14:00"),field(0,"time"));
        assertEquals(List.of("qa_day2"),ids(1));
        clickText("Ho\u00e0n t\u00e1c");assertEquals(initial,ids(0));
        assertEquals(List.of("QA start","QA far","QA near","QA end"),field(0,"name"));assertEquals(List.of("08:00","10:00","12:00","14:00"),field(0,"time"));assertEquals(List.of("qa_day2"),ids(1));
    }
    @Test public void hardBookingAndItsApproachesCannotBeChangedByOfflinePreview(){
        Map<String,Object> booking=stop("qa_booking","QA fixed booking","16:00",108.48);booking.put("bookingId","QA-only-booking");booking.put("is_partner",false);
        open(List.of(stop("qa_start","QA start","08:00",108.42),stop("qa_far","QA far","10:00",108.46),stop("qa_near","QA near","12:00",108.43),stop("qa_approach","QA fixed approach","14:00",108.47),booking,stop("qa_depart","QA fixed departure","18:00",108.49),stop("qa_end","QA end","20:00",108.50)));
        List<String> initial=ids(0);
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnOptimizeDay).performClick()));choose("qu\u00e3ng \u0111\u01b0\u1eddng ng\u1eafn");choose("\u00d4 t\u00f4");
        await(()->list("QA far")!=null);device.runOnMainSync(()->{assertNull(list("QA fixed booking"));assertNull(list("QA fixed approach"));assertNull(list("QA fixed departure"));});
        choose("QA far");choose("QA near");clickText("T\u00ecm tuy\u1ebfn t\u1ed1t h\u01a1n");
        await(()->shown("ch\u1ec9 xem tham kh\u1ea3o")!=null);
        device.runOnMainSync(()->{assertNull(shown("Ch\u1ea5p nh\u1eadn \u01b0\u1edbc t\u00ednh"));assertNull(shown("\u00c1p d\u1ee5ng \u0111\u1ec1 xu\u1ea5t"));});
        assertEquals(initial,ids(0));clickText("Gi\u1eef l\u1ecbch c\u0169");assertEquals(initial,ids(0));assertEquals(List.of("qa_day2"),ids(1));
    }
    private void checkHours(){
        clickText("C\u00f4ng c\u1ee5");
        choose("Ki\u1ec3m tra gi\u1edd");
        await(()->shown("Tr\u00f9ng gi\u1edd \u0111\u00e3 x\u00e1c minh")!=null);
    }
    private Map<String,Object> timed(String id,String time,double lng,int duration){
        Map<String,Object> row=stop(id,id,time,lng);row.put("durationMinutes",duration);return row;
    }
    @Test public void timeHealthPreviewAndUndoAreExplicit(){
        String run=InstrumentationRegistry.getArguments().getString("reviewRun","");boolean review=run.matches("[A-Za-z0-9_-]{1,64}");
        open(List.of(timed("qa_first","08:00",108.42,120),timed("qa_overlap","08:30",108.43,30),timed("qa_later","14:00",108.44,30),timed("qa_last","18:00",108.45,30)));
        // Editor loads the current day geometry once. Time-only health operations must not add a route request.
        await(()->mockedRouteCalls.get()>=1);final int baseline=mockedRouteCalls.get();assertEquals(1,baseline);
        List<String> original=field(0,"time");checkHours();assertEquals(baseline,mockedRouteCalls.get());
        if(review){android.util.Log.i("GSReviewTimeHealth","READY-"+run);SystemClock.sleep(2300);}
        clickText("Xem \u0111\u1ec1 xu\u1ea5t");await(()->shown("Xem tr\u01b0\u1edbc gi\u1edd \u01b0\u1edbc t\u00ednh")!=null);
        if(review)SystemClock.sleep(2400);
        assertEquals(original,field(0,"time"));assertEquals(baseline,mockedRouteCalls.get());clickText("Gi\u1eef l\u1ecbch c\u0169");assertEquals(original,field(0,"time"));assertEquals(baseline,mockedRouteCalls.get());
        checkHours();if(review)SystemClock.sleep(850);clickText("Xem \u0111\u1ec1 xu\u1ea5t");if(review)SystemClock.sleep(1000);clickText("\u00c1p d\u1ee5ng \u01b0\u1edbc t\u00ednh");
        assertNotEquals(original.get(1),field(0,"time").get(1));assertEquals(original.get(0),field(0,"time").get(0));assertEquals(original.get(2),field(0,"time").get(2));
        assertEquals(baseline,mockedRouteCalls.get());assertEquals(List.of("qa_first","qa_overlap","qa_later","qa_last"),ids(0));
        if(review)SystemClock.sleep(1300);clickText("Ho\u00e0n t\u00e1c");assertEquals(original,field(0,"time"));assertEquals(List.of("09:00"),field(1,"time"));assertEquals(baseline,mockedRouteCalls.get());if(review)SystemClock.sleep(1800);
    }
    @Test public void timeHealthProtectsBookedStop(){
        var booked=timed("qa_booked","08:30",108.43,30);booked.put("bookingId","QA-fixed");
        open(List.of(timed("qa_first","08:00",108.42,120),booked,timed("qa_later","14:00",108.44,30),timed("qa_last","18:00",108.45,30)));
        // Editor loads the current day geometry once. Time-only health operations must not add a route request.
        await(()->mockedRouteCalls.get()>=1);final int baseline=mockedRouteCalls.get();assertEquals(1,baseline);
        List<String> original=field(0,"time");checkHours();assertEquals(baseline,mockedRouteCalls.get());
        device.runOnMainSync(()->assertNull(shown("Xem \u0111\u1ec1 xu\u1ea5t")));
        clickText("\u0110\u00f3ng");assertEquals(original,field(0,"time"));assertEquals(baseline,mockedRouteCalls.get());
    }

    private void handleEvent(View target,int action,long down,float x,float y){
        int[] screen=new int[2];target.getLocationOnScreen(screen);
        android.view.MotionEvent e=android.view.MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x+screen[0],y+screen[1],0);
        e.offsetLocation(-screen[0],-screen[1]);
        try{assertTrue("Handle consumes its gesture",target.dispatchTouchEvent(e));}finally{e.recycle();}
    }
    @Test public void dragHandleDistinguishesSwipeCancelAndVerticalAndTargetsDoNotOverlap(){
        open(List.of(stop("qa_first","QA first","08:00",108.42),stop("qa_second","QA second","10:00",108.43)),false);
        List<String> original=ids(0);
        var sheet=com.google.android.material.bottomsheet.BottomSheetBehavior.from(activity.findViewById(R.id.scheduleSheet));
        device.runOnMainSync(()->sheet.setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED));
        await(()->sheet.getState()==com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED
                &&activity.findViewById(R.id.rvScheduleStops).getHeight()>0
                &&((androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvScheduleStops)).findViewHolderForAdapterPosition(1)!=null);
        device.runOnMainSync(()->{
            var rv=(androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvScheduleStops);
            var first=rv.findViewHolderForAdapterPosition(0);assertNotNull(first);
            View row=first.itemView,handle=row.findViewById(R.id.btnStopDrag);
            float density=activity.getResources().getDisplayMetrics().density;
            View meta=row.findViewById(R.id.tvStopMeta),price=row.findViewById(R.id.tvStopPrice),note=row.findViewById(R.id.tvStopNote);
            assertTrue(meta.isClickable());assertTrue(price.isClickable());assertTrue(note.isClickable());
            for(View target:new View[]{meta,price,note})assertTrue(target.getHeight()>=Math.round(48*density));
            android.graphics.Rect m=new android.graphics.Rect(),p=new android.graphics.Rect(),n=new android.graphics.Rect();
            meta.getHitRect(m);price.getHitRect(p);note.getHitRect(n);
            assertFalse(android.graphics.Rect.intersects(m,p));assertFalse(android.graphics.Rect.intersects(p,n));
            assertTrue(activity.findViewById(R.id.scheduleDragHandle).getHeight()>=Math.round(44*density));
            long down=SystemClock.uptimeMillis();float x=handle.getWidth()/2f,y=handle.getHeight()/2f;
            float move=android.view.ViewConfiguration.get(activity).getScaledTouchSlop()*3f;
            handleEvent(handle,android.view.MotionEvent.ACTION_DOWN,down,x,y);assertFalse(sheet.isDraggable());
            handleEvent(handle,android.view.MotionEvent.ACTION_MOVE,down,x+move,y);
            assertTrue("Horizontal intent releases sheet immediately",sheet.isDraggable());
            handleEvent(handle,android.view.MotionEvent.ACTION_UP,down,x+move,y);
            assertTrue(sheet.isDraggable());
        });
        SystemClock.sleep(250);assertEquals(original,ids(0));
        device.runOnMainSync(()->assertNull("No action dialog on horizontal swipe",list("Đổi tên hoạt động")));
        device.runOnMainSync(()->{
            var rv=(androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvScheduleStops);
            View handle=rv.findViewHolderForAdapterPosition(0).itemView.findViewById(R.id.btnStopDrag);
            long down=SystemClock.uptimeMillis();float x=handle.getWidth()/2f,y=handle.getHeight()/2f;
            handleEvent(handle,android.view.MotionEvent.ACTION_DOWN,down,x,y);
            handleEvent(handle,android.view.MotionEvent.ACTION_CANCEL,down,x,y);
            assertTrue(sheet.isDraggable());
        });
        assertEquals(original,ids(0));
        device.runOnMainSync(()->{
            var rv=(androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvScheduleStops);
            var first=rv.findViewHolderForAdapterPosition(0);var second=rv.findViewHolderForAdapterPosition(1);
            assertNotNull(first);assertNotNull(second);
            View handle=first.itemView.findViewById(R.id.btnStopDrag);
            int[] target=new int[2],source=new int[2];second.itemView.getLocationOnScreen(target);handle.getLocationOnScreen(source);
            long down=SystemClock.uptimeMillis();float x=handle.getWidth()/2f,y=handle.getHeight()/2f;
            float endY=target[1]+second.itemView.getHeight()/2f+12-source[1];
            handleEvent(handle,android.view.MotionEvent.ACTION_DOWN,down,x,y);
            handleEvent(handle,android.view.MotionEvent.ACTION_MOVE,down,x,endY);
            handleEvent(handle,android.view.MotionEvent.ACTION_UP,down,x,endY);
            assertTrue(sheet.isDraggable());
        });
        await(()->ids(0).equals(List.of("qa_second","qa_first")));assertEquals(List.of("qa_day2"),ids(1));
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.scheduleDragHandle).performClick()));
        await(()->sheet.getState()==com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_COLLAPSED);
    }
    private static View findTag(View v,String tag){if(v.isShown()&&tag.equals(v.getTag()))return v;if(v instanceof ViewGroup g)for(int n=0;n<g.getChildCount();n++){View hit=findTag(g.getChildAt(n),tag);if(hit!=null)return hit;}return null;}
    private View tag(String tag){for(View root:WindowInspector.getGlobalWindowViews()){View hit=findTag(root,tag);if(hit!=null)return hit;}return null;}
    private void clickTag(String tag){await(()->tag(tag)!=null);device.runOnMainSync(()->assertTrue(tag(tag).performClick()));device.waitForIdleSync();}
    private View fieldInWindow(int id){for(View root:WindowInspector.getGlobalWindowViews()){View v=root.findViewById(id);if(v!=null&&v.isShown())return v;}return null;}
    @Test public void routeDiscoveryFiltersKnownBudgetAndAddsOnlyAfterExplicitSave(){
        discoveryFixture=true;
        open(List.of(stop("qa_start","QA start","08:00",108.42),stop("qa_second","QA second","10:00",108.45),stop("qa_third","QA third","13:00",108.47),stop("qa_end","QA end","16:00",108.49)));
        List<String> original=ids(0);await(()->mockedRouteCalls.get()>=1);int baseline=mockedRouteCalls.get();
        clickText("C\u00f4ng c\u1ee5");choose("G\u1ee3i \u00fd d\u1ecdc tuy\u1ebfn");await(()->tag("discovery_load_catalog")!=null);assertEquals(0,discoveryCatalogCalls.get());
        clickTag("discovery_load_catalog");await(()->discoveryCatalogCalls.get()==1&&shown("QA Affordable cafe")!=null);
        device.runOnMainSync(()->{((android.widget.Spinner)tag("discovery_interest")).setSelection(2);((android.widget.Spinner)tag("discovery_budget")).setSelection(2);});
        clickTag("discovery_apply");await(()->shown("1 \u0111i\u1ec3m ph\u00f9 h\u1ee3p")!=null);
        device.runOnMainSync(()->{assertNotNull(shown("QA Affordable cafe"));assertNull(shown("QA Expensive cafe"));assertNull(shown("QA Unknown cafe"));});
        assertEquals(original,ids(0));assertEquals(baseline,mockedRouteCalls.get());
        clickTag("discovery_preview_add");await(()->fieldInWindow(R.id.etStopName)!=null);
        device.runOnMainSync(()->assertEquals("QA Affordable cafe",((android.widget.EditText)fieldInWindow(R.id.etStopName)).getText().toString()));
        assertEquals(original,ids(0));
        device.runOnMainSync(()->{((android.widget.EditText)fieldInWindow(R.id.etStopTime)).setText("09:00");((android.widget.EditText)fieldInWindow(R.id.etStopCost)).setText("120000");assertTrue(fieldInWindow(R.id.btnSaveNewStop).performClick());});
        await(()->ids(0).size()==5);assertEquals("QA Affordable cafe",field(0,"name").get(1));assertEquals("09:00",field(0,"time").get(1));
        assertEquals(original,Arrays.asList(ids(0).get(0),ids(0).get(2),ids(0).get(3),ids(0).get(4)));assertEquals(List.of("qa_day2"),ids(1));assertEquals(1,discoveryCatalogCalls.get());
        assertEquals("qa_service_discovery",String.valueOf(store.load(fixtureId).daysData.get(0).get(1).get("serviceId")));
    }
}