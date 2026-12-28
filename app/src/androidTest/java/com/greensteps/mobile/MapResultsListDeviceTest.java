package com.greensteps.mobile;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.Gson;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.InteractiveMapActivity;
import okhttp3.*;
import org.junit.*;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Synthetic guest staging map UI: all requests intercepted before any socket opens. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class MapResultsListDeviceTest {
    private static final String PARK="\u0110\u1ed3i QA Park",CAFE="\u0110\u1ed3i QA Caf\u00e9",BEACH="QA Beach";
    private static final String QUERY_DESC="L\u1ecdc \u0111\u1ecba \u0111i\u1ec3m theo t\u00ean ho\u1eb7c \u0111\u1ecba ch\u1ec9";
    private static final String CATEGORY_DESC="L\u1ecdc theo lo\u1ea1i \u0111\u1ecba \u0111i\u1ec3m";
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private final AtomicInteger loads=new AtomicInteger(),details=new AtomicInteger(),directions=new AtomicInteger();
    private final java.util.concurrent.atomic.AtomicReference<String> routePayload=new java.util.concurrent.atomic.AtomicReference<>("");
    private Field api;private Object previous;private Activity activity;
    private Map<String,Object> place(String id,String name,double lat,double lng,String type){
        Map<String,Object> out=new LinkedHashMap<>();out.put("id",id);out.put("title",name);out.put("address","QA address "+id);out.put("lat",lat);out.put("lng",lng);out.put("types",List.of(type));return out;
    }
    @Before public void isolate() throws Exception {
        assumeTrue("Run only in isolated staging",BuildConfig.STAGING);
        assumeFalse("Never use a signed-in account",new SessionManager(context).isLoggedIn());
        var meta=context.getPackageManager().getApplicationInfo(context.getPackageName(),PackageManager.GET_META_DATA).metaData;
        String key=meta==null?"":meta.getString("com.google.android.geo.API_KEY","");
        assumeTrue("Use blank Maps SDK key for this offline fixture",key==null||key.trim().isEmpty());
        api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);previous=api.get(null);
        var park=place("qa_park",PARK,11.94,108.42,"park");var cafe=place("qa_cafe",CAFE,11.95,108.43,"coffee_shop");var beach=place("qa_beach",BEACH,11.96,108.44,"beach");
        List<Map<String,Object>> payload=List.of(park,cafe,beach,place("qa_cafe","Duplicate",11.97,108.45,"coffee_shop"),place("qa_invalid","Invalid",99,108.42,"park"));
        String listJson=new Gson().toJson(Map.of("success",true,"places",payload));
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            Request request=chain.request();String path=request.url().encodedPath();String json;int code=200;
            if(path.endsWith("/maps/popular-places")||path.endsWith("/maps/places/search")){loads.incrementAndGet();json=listJson;}
            else if(path.contains("/maps/places/details/")){details.incrementAndGet();var row=path.endsWith("qa_cafe")?cafe:path.endsWith("qa_beach")?beach:park;json=new Gson().toJson(Map.of("success",true,"place",row));}
            else if(path.endsWith("/maps/routes")){okio.Buffer body=new okio.Buffer();if(request.body()!=null)request.body().writeTo(body);routePayload.set(body.readUtf8());directions.incrementAndGet();code=503;json="{\"success\":false}";}
            else {code=503;json="{\"success\":false}";}
            return new okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(code).message("Synthetic fixture").body(ResponseBody.create(MediaType.get("application/json"),json)).build();
        }).build();
        api.set(null,new Retrofit.Builder().baseUrl("https://offline-map-fixture.invalid/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
    }
    @After public void cleanup() throws Exception {
        try{if(activity!=null){device.runOnMainSync(activity::finish);await(()->!activity.getWindow().getDecorView().isAttachedToWindow());}}finally{if(api!=null)api.set(null,previous);}
    }
    private void openMapActivity(){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(InteractiveMapActivity.class.getName(),null,false);
        try{
            context.startActivity(new Intent(context,InteractiveMapActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activity=monitor.waitForActivityWithTimeout(25000);
            assertNotNull("Map activity not launched",activity);
        }finally{device.removeMonitor(monitor);}
    }
    private void await(BooleanSupplier check){long deadline=SystemClock.elapsedRealtime()+25000;boolean[] result={false};do{device.runOnMainSync(()->result[0]=check.getAsBoolean());if(result[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);fail("Expected map-list UI not reached");}
    private static View find(View view,java.util.function.Predicate<View> predicate){if(view.isShown()&&predicate.test(view))return view;if(view instanceof ViewGroup){var group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),predicate);if(hit!=null)return hit;}}return null;}
    private View shown(java.util.function.Predicate<View> predicate){for(View root:WindowInspector.getGlobalWindowViews()){View hit=find(root,predicate);if(hit!=null)return hit;}return null;}
    private TextView text(String value){return (TextView)shown(v->v instanceof TextView&&((TextView)v).getText().toString().equals(value));}
    private View action(){return shown(v->"map_results_action".equals(v.getTag()));}
    private View exportAction(){return shown(v->"map_route_export".equals(v.getTag()));}
    private boolean hasTextFragment(String value){return shown(v->v instanceof TextView&&((TextView)v).getText().toString().contains(value))!=null;}
    private View described(String desc){return shown(v->desc.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()));}
    private ListView choices(String name){return (ListView)shown(v->{if(!(v instanceof ListView))return false;var adapter=((ListView)v).getAdapter();if(adapter==null)return false;for(int i=0;i<adapter.getCount();i++)if(name.equals(String.valueOf(adapter.getItem(i))))return true;return false;});}
    private void choose(String name){await(()->choices(name)!=null);device.runOnMainSync(()->{ListView list=choices(name);var adapter=list.getAdapter();int index=-1;for(int i=0;i<adapter.getCount();i++)if(name.equals(String.valueOf(adapter.getItem(i)))){index=i;break;}assertTrue(index>=0);int child=index-list.getFirstVisiblePosition();assertTrue(child>=0&&child<list.getChildCount());assertTrue(list.performItemClick(list.getChildAt(child),index,adapter.getItemId(index)));});}
    private void openSheet(){await(()->action()!=null);device.runOnMainSync(()->assertTrue(action().performClick()));await(()->described(QUERY_DESC) instanceof EditText);}
    private void tapText(String value){await(()->text(value)!=null);device.runOnMainSync(()->{View target=text(value);while(target!=null&&!target.isClickable()){var parent=target.getParent();target=parent instanceof View?(View)parent:null;}assertNotNull(target);assertTrue(target.performClick());});}
    private void selectFood(){device.runOnMainSync(()->{Spinner spinner=(Spinner)described(CATEGORY_DESC);assertNotNull(spinner);var adapter=spinner.getAdapter();int index=-1;for(int i=0;i<adapter.getCount();i++)if("\u0102n u\u1ed1ng".equals(String.valueOf(adapter.getItem(i)))){index=i;break;}assertTrue("API type supplies food filter",index>=0);spinner.setSelection(index);});}
    @Test public void localResultSheetFiltersAndReturnsToPreviewAndRouteControls(){
        openMapActivity();
        await(()->action() instanceof TextView&&((TextView)action()).getText().toString().equals("Danh s\u00e1ch 3 \u0111i\u1ec3m"));
        assertEquals(1,loads.get());int before=loads.get();device.runOnMainSync(()->assertNull("No export before selecting a route",exportAction()));
        openSheet();await(()->text("3 / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i")!=null);
        device.runOnMainSync(()->((EditText)described(QUERY_DESC)).setText("DOI QA"));
        await(()->text("2 / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i")!=null);selectFood();await(()->text("1 / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i")!=null);
        assertEquals("Local filter does not request fresh data",before,loads.get());assertEquals(0,details.get());assertEquals(0,directions.get());
        device.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await(()->described(QUERY_DESC)==null&&action()!=null);
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.mapCards).isShown()));
        openSheet();await(()->text("3 / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i")!=null);
        device.runOnMainSync(()->((EditText)described(QUERY_DESC)).setText("DOI QA CAFE"));await(()->text("1 / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i")!=null);
        // Existing card rail may be visible underneath the sheet; select the actual result row.
        await(()->sheetRow(CAFE)!=null);device.runOnMainSync(()->assertTrue(sheetRow(CAFE).performClick()));
        await(()->described(QUERY_DESC)==null&&activity.findViewById(R.id.panelPlacePreview).isShown()&&CAFE.contentEquals(((TextView)activity.findViewById(R.id.tvMapPlaceTitle)).getText()));
        assertEquals(before,loads.get());assertEquals(0,directions.get());await(()->details.get()==1);
        device.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await(()->!activity.findViewById(R.id.panelPlacePreview).isShown()&&activity.findViewById(R.id.mapCards).isShown()&&action()!=null);
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnDrawRoute).performClick()));choose(PARK);choose(BEACH);tapText(context.getString(R.string.route_count,2));
        await(()->action()==null&&activity.findViewById(R.id.travelModes).isShown());await(()->directions.get()==1);
        verifyRouteExportCancelled();
        verifyCompassReturnsToRoute();
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnDrawRoute).performClick()));await(()->action()!=null&&!activity.findViewById(R.id.travelModes).isShown()&&exportAction()==null);
        device.runOnMainSync(()->assertEquals("Danh s\u00e1ch 3 \u0111i\u1ec3m",((TextView)action()).getText().toString()));assertEquals(before,loads.get());
    }
    private void verifyRouteExportCancelled(){
        var payload=com.google.gson.JsonParser.parseString(routePayload.get()).getAsJsonObject();
        var origin=payload.getAsJsonObject("origin");var destination=payload.getAsJsonObject("destination");
        assertEquals(11.94,origin.get("lat").getAsDouble(),0.00001);assertEquals(108.42,origin.get("lng").getAsDouble(),0.00001);
        assertEquals(11.96,destination.get("lat").getAsDouble(),0.00001);assertEquals(108.44,destination.get("lng").getAsDouble(),0.00001);
        assertEquals("DRIVE",payload.get("travelMode").getAsString());
        // Block external view/chooser starts even if this test catches a regression. No coordinates leave staging.
        IntentFilter externalView=new IntentFilter(Intent.ACTION_VIEW);externalView.addCategory(Intent.CATEGORY_BROWSABLE);externalView.addDataScheme("https");
        Instrumentation.ActivityMonitor nativeAttempt=device.addMonitor(externalView,null,true);
        Instrumentation.ActivityMonitor chooserAttempt=device.addMonitor(new IntentFilter(Intent.ACTION_CHOOSER),null,true);
        try{
            await(()->exportAction()!=null);device.runOnMainSync(()->assertTrue(exportAction().performClick()));
            await(()->hasTextFragment("To\u00e0n b\u1ed9 2 \u0111i\u1ec3m \u0111\u00e3 ch\u1ecdn")&&hasTextFragment("\u00d4 t\u00f4")&&hasTextFragment("theo \u0111\u00fang th\u1ee9 t\u1ef1")&&hasTextFragment("Google Maps s\u1ebd t\u1ef1 t\u00ednh tuy\u1ebfn m\u1edbi"));
            tapText("H\u1ee7y");await(()->!hasTextFragment("Google Maps s\u1ebd t\u1ef1 t\u00ednh tuy\u1ebfn m\u1edbi")&&exportAction()!=null&&activity.findViewById(R.id.travelModes).isShown());
            assertEquals("No native external launch",0,nativeAttempt.getHits());assertEquals("No chooser launch",0,chooserAttempt.getHits());
            assertEquals("Export confirmation/cancel does not request a new route",1,directions.get());
            device.runOnMainSync(()->assertFalse(activity.isFinishing()));
        }finally{device.removeMonitor(nativeAttempt);device.removeMonitor(chooserAttempt);}
    }
    private void verifyCompassReturnsToRoute(){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(com.greensteps.mobile.ui.CompassActivity.class.getName(),null,false);Activity compass=null;
        try{
            await(()->shown(v->"map_compass_action".equals(v.getTag()))!=null);device.runOnMainSync(()->assertTrue(shown(v->"map_compass_action".equals(v.getTag())).performClick()));
            compass=monitor.waitForActivityWithTimeout(8000);assertNotNull("Native compass opens from map",compass);Activity shownCompass=compass;
            await(()->shownCompass.findViewById(R.id.compassStatus)!=null&&!((TextView)shownCompass.findViewById(R.id.compassStatus)).getText().toString().isEmpty());
            device.runOnMainSync(()->shownCompass.findViewById(R.id.compassBack).performClick());
            await(()->activity.hasWindowFocus()&&exportAction()!=null&&activity.findViewById(R.id.travelModes).isShown());assertEquals(1,directions.get());
        }finally{if(compass!=null){Activity opened=compass;device.runOnMainSync(opened::finish);}device.removeMonitor(monitor);}
    }
    private Spinner radiusSpinner(){return (Spinner)shown(v->v instanceof Spinner&&"map_radius_filter".equals(v.getTag()));}
    private double rendererRadius(){
        try{Field renderer=InteractiveMapActivity.class.getDeclaredField("googleMaps");renderer.setAccessible(true);Object value=renderer.get(activity);Field meters=value.getClass().getDeclaredField("resultRadiusMeters");meters.setAccessible(true);return meters.getDouble(value);}catch(ReflectiveOperationException error){throw new AssertionError(error);}
    }
    private void closeResults(){device.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);await(()->described(QUERY_DESC)==null&&action()!=null);}
    private void pinFromSheet(String title){
        await(()->sheetRow(title)!=null);device.runOnMainSync(()->assertTrue(sheetRow(title).performClick()));await(()->activity.findViewById(R.id.panelPlacePreview).isShown());
        device.runOnMainSync(()->{assertTrue(activity.findViewById(R.id.startHere).performClick());View search=activity.findViewById(R.id.etMapSearch);search.clearFocus();androidx.core.view.WindowCompat.getInsetsController(activity.getWindow(),search).hide(androidx.core.view.WindowInsetsCompat.Type.ime());});
        await(()->activity.findViewById(R.id.fromPlace).isShown()&&action()!=null);
    }
    private void selectRadius(int index,int count,int km){
        await(()->radiusSpinner()!=null);device.runOnMainSync(()->radiusSpinner().setSelection(index));
        String label=count+" / 3 \u0111i\u1ec3m \u0111\u00e3 t\u1ea3i"+(km>0?" \u00b7 B\u00e1n k\u00ednh "+km+" km":"");
        await(()->text(label)!=null&&Math.abs(rendererRadius()-km*1000d)<.01);
    }
    @Test public void explicitRadiusUsesLoadedSetAndResetsOnOriginChange(){
        openMapActivity();await(()->action()!=null);assertEquals(1,loads.get());
        openSheet();device.runOnMainSync(()->assertNull("No invented origin or radius",radiusSpinner()));pinFromSheet(PARK);
        openSheet();selectRadius(1,1,1);closeResults();device.runOnMainSync(()->{assertEquals(3,((ViewGroup)activity.findViewById(R.id.mapRow)).getChildCount());assertEquals(1000d,rendererRadius(),.01);});
        openSheet();await(()->radiusSpinner()!=null&&radiusSpinner().getSelectedItemPosition()==1);selectRadius(2,2,3);selectRadius(3,3,5);selectRadius(1,1,1);closeResults();assertEquals(1,loads.get());assertEquals(0,directions.get());
        // A native route suspends the independent circle; clearing the route restores the same radius.
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnDrawRoute).performClick()));choose(PARK);choose(BEACH);tapText(context.getString(R.string.route_count,2));await(()->action()==null&&rendererRadius()==0);await(()->directions.get()==1);
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.btnDrawRoute).performClick()));await(()->action()!=null&&rendererRadius()==1000);
        openSheet();selectRadius(3,3,5);pinFromSheet(CAFE);openSheet();await(()->radiusSpinner()!=null&&radiusSpinner().getSelectedItemPosition()==0&&rendererRadius()==0);selectRadius(2,3,3);closeResults();
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.fromPlace).performClick()));await(()->rendererRadius()==0&&action()!=null);openSheet();device.runOnMainSync(()->assertNull(radiusSpinner()));closeResults();
        assertEquals("No radius query goes to server",1,loads.get());assertEquals("Only explicitly chosen route requests directions",1,directions.get());
    }
    private View sheetRow(String name){
        for(View root:WindowInspector.getGlobalWindowViews()){
            if(find(root,v->v instanceof EditText&&QUERY_DESC.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))==null)continue;
            View found=find(root,v->v instanceof TextView&&name.equals(((TextView)v).getText().toString()));
            while(found!=null&&!found.isClickable()){var parent=found.getParent();found=parent instanceof View?(View)parent:null;}if(found!=null)return found;
        }return null;
    }

    @Test public void mapHeaderKeepsStatusAndActionTargetsSeparate(){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(InteractiveMapActivity.class.getName(),null,false);
        try{
            context.startActivity(new Intent(context,InteractiveMapActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activity=monitor.waitForActivityWithTimeout(25000);assertNotNull(activity);
        }finally{device.removeMonitor(monitor);}
        await(()->action()!=null&&action().getWidth()>0);
        device.runOnMainSync(()->{
            var config=activity.getResources().getConfiguration();
            boolean compact=config.screenWidthDp<360||config.fontScale>=1.3f;
            if("true".equals(InstrumentationRegistry.getArguments().getString("qaCompactMap")))assertTrue("Run fixture on compact width or large font",compact);
            TextView status=activity.findViewById(R.id.searchStatus);
            // Exercise long status without issuing a search or changing map state.
            status.setText("QA status: synthetic long location search result");
            status.setVisibility(View.VISIBLE);
        });
        await(()->activity.findViewById(R.id.searchStatus).getWidth()>0&&activity.findViewById(R.id.searchStatus).getHeight()>0);
        device.runOnMainSync(()->{
            var config=activity.getResources().getConfiguration();
            boolean compact=config.screenWidthDp<360||config.fontScale>=1.3f;
            View status=activity.findViewById(R.id.searchStatus),result=action();
            View compass=shown(v->"map_compass_action".equals(v.getTag()));
            assertNotNull(compass);
            int min=Math.round(activity.getResources().getDisplayMetrics().density*48);
            assertTrue(result.getHeight()>=min&&result.getWidth()>=min);
            assertTrue(compass.getHeight()>=min&&compass.getWidth()>=min);
            int[] s=new int[2],r=new int[2],c=new int[2];status.getLocationOnScreen(s);result.getLocationOnScreen(r);compass.getLocationOnScreen(c);
            assertTrue(r[0]+result.getWidth()<=c[0]);
            if(compact){
                assertTrue("Status own row above actions",s[1]+status.getHeight()<=r[1]);
                assertTrue(status.getWidth()>result.getWidth());
            }else assertSame(status.getParent(),result.getParent());
        });
    }
}
