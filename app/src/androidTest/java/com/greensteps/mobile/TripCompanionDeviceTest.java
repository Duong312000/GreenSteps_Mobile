package com.greensteps.mobile;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.*;
import android.os.SystemClock;
import android.view.*;
import android.view.inspector.WindowInspector;
import android.widget.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.ui.AiChatActivity;
import com.greensteps.mobile.ui.TripOverviewActivity;
import okhttp3.*;
import okio.Buffer;
import org.junit.*;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.lang.reflect.Field;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.junit.Assume.*;
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class TripCompanionDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private final AtomicInteger requests=new AtomicInteger();
    private final AtomicReference<String> payload=new AtomicReference<>();
    private Activity overview,companion;
    private Field api;private Object previous;
    private LocalTourDraftStore store;private String id;
    private SharedPreferences motion;
    private boolean hadAmbient,oldAmbient;
    private String oldQuality;
    @Before public void isolate() throws Exception {
        assumeTrue(BuildConfig.STAGING);assumeFalse(new SessionManager(context).isLoggedIn());
        motion=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        hadAmbient=motion.contains("ambient");oldAmbient=motion.getBoolean("ambient",true);oldQuality=motion.getString("effect_quality",null);
        assertTrue(motion.edit().putBoolean("ambient",false).putString("effect_quality","balanced").commit());
        api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);previous=api.get(null);
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            Request request=chain.request();
            if(!request.url().encodedPath().endsWith("/support/chat"))throw new IOException("No live API in companion fixture");
            Buffer buffer=new Buffer();if(request.body()!=null)request.body().writeTo(buffer);payload.set(buffer.readUtf8());requests.incrementAndGet();
            String result="{\"success\":true,\"reply\":\"QA contextual answer. This fixture contains a deliberately detailed travel suggestion. Review each schedule entry, compare the actual opening times, check local transport and avoid assuming a route is available. Always confirm the plan with the traveler. QA END OF FULL RESPONSE\",\"contextUsed\":true,\"appActions\":[{\"type\":\"open_trip_today\",\"label\":\"QA label\",\"mode\":\"navigate\",\"requiresConfirmation\":false,\"args\":{}},{\"type\":\"delete_trip\",\"label\":\"UNSAFE ACTION\",\"mode\":\"navigate\",\"requiresConfirmation\":true,\"args\":{}}]}";
            return new okhttp3.Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Offline fixture").body(ResponseBody.create(MediaType.get("application/json"),result)).build();
        }).build();
        api.set(null,new Retrofit.Builder().baseUrl("https://companion-fixture.invalid/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
        store=new LocalTourDraftStore(context);id="qa_companion_"+UUID.randomUUID();assertTrue(store.save(draft("QA Museum")));
    }
    private FullApiModels.SaveItineraryRequest draft(String name){
        Map<String,Object> row=new LinkedHashMap<>();row.put("stopId","qa_private_stop");row.put("name",name);row.put("title",name);row.put("time","09:30");row.put("address","PRIVATE_ADDRESS");row.put("note","PRIVATE_NOTE");row.put("lat",11.94);row.put("lng",108.42);row.put("cost",123456);
        return new FullApiModels.SaveItineraryRequest(id,"PRIVATE_TITLE","QA Destination",1,123456,0,Collections.singletonList(Collections.singletonList(row)));
    }
    @After public void cleanup() throws Exception{
        try{if(companion!=null)device.runOnMainSync(companion::finish);if(overview!=null)device.runOnMainSync(overview::finish);await(()->(companion==null||!companion.getWindow().getDecorView().isAttachedToWindow())&&(overview==null||!overview.getWindow().getDecorView().isAttachedToWindow()));if(store!=null&&id!=null)assertTrue(store.delete(id));}
        finally{
            if(api!=null)api.set(null,previous);
            if(motion!=null){
                var edit=motion.edit();
                if(hadAmbient)edit.putBoolean("ambient",oldAmbient);else edit.remove("ambient");
                if(oldQuality==null)edit.remove("effect_quality");else edit.putString("effect_quality",oldQuality);
                assertTrue(edit.commit());
            }
        }
    }
    private void await(BooleanSupplier condition){long deadline=SystemClock.elapsedRealtime()+20000;boolean[] yes={false};do{device.runOnMainSync(()->yes[0]=condition.getAsBoolean());if(yes[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);fail("Companion UI not reached");}
    private View find(View v,java.util.function.Predicate<View> test){if(v.isShown()&&test.test(v))return v;if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),test);if(hit!=null)return hit;}return null;}
    private View shown(java.util.function.Predicate<View> test){for(View root:WindowInspector.getGlobalWindowViews()){View v=find(root,test);if(v!=null)return v;}return null;}
    private View tag(String tag){return shown(v->tag.equals(v.getTag()));}
    private View label(String text){return shown(v->v instanceof TextView&&text.equals(((TextView)v).getText().toString()));}
    private void clickTag(String tag){android.util.Log.i("GSFriendlyQA","click tag: "+tag);await(()->tag(tag)!=null&&tag(tag).isEnabled());device.runOnMainSync(()->assertTrue(tag(tag).performClick()));}
    private void clickText(String value){android.util.Log.i("GSFriendlyQA","click label: "+value);await(()->label(value)!=null&&label(value).isEnabled());device.runOnMainSync(()->assertTrue(label(value).performClick()));}
    @Test public void selectedTripConsentMinimalPayloadAndExplicitRefresh(){
        var overviewMonitor=device.addMonitor(TripOverviewActivity.class.getName(),null,false);
        try{context.startActivity(TripWorkspace.intent(context,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));overview=device.waitForMonitorWithTimeout(overviewMonitor,12000);assertNotNull(overview);}finally{device.removeMonitor(overviewMonitor);}
        var monitor=device.addMonitor(AiChatActivity.class.getName(),null,false);
        try{clickTag("trip_overview_companion");companion=device.waitForMonitorWithTimeout(monitor,12000);assertNotNull(companion);}finally{device.removeMonitor(monitor);}
        await(()->tag("companion_send")!=null&&tag("companion_mic")!=null);
        device.runOnMainSync(()->{assertFalse(tag("companion_send").isEnabled());assertNotNull(tag("companion_back"));assertNull(tag("companion_previous_day"));assertNull(tag("companion_next_day"));});assertEquals(0,requests.get());
                clickTag("companion_quick_today");
        device.runOnMainSync(()->assertTrue(((EditText)tag("companion_input")).length()>0));
        clickTag("companion_send");clickText("Kh\u00f4ng g\u1eedi");assertEquals(0,requests.get());
        device.runOnMainSync(()->assertTrue(((EditText)tag("companion_input")).length()>0));
        clickTag("companion_context");clickText("Cho ph\u00e9p");
        assertEquals(0,requests.get());await(()->tag("companion_send").isEnabled());
        device.runOnMainSync(()->((EditText)tag("companion_input")).setText("QA question"));clickTag("companion_send");
        await(()->requests.get()==1&&shown(v->v instanceof TextView&&((TextView)v).getText().toString().contains("QA contextual answer"))!=null);
        await(()->tag("agent_reply_expand")!=null);
        java.util.function.Supplier<TextView> fullReply=()->(TextView)shown(v->v instanceof TextView&&((TextView)v).getText().toString().contains("QA END OF FULL RESPONSE"));
        device.runOnMainSync(()->{assertNotNull(fullReply.get());assertEquals(4,fullReply.get().getMaxLines());});
        clickTag("agent_reply_expand");device.runOnMainSync(()->assertEquals(Integer.MAX_VALUE,fullReply.get().getMaxLines()));
        clickTag("agent_reply_expand");device.runOnMainSync(()->assertEquals(4,fullReply.get().getMaxLines()));
        var json=com.google.gson.JsonParser.parseString(payload.get()).getAsJsonObject();var ctx=json.getAsJsonObject("companionContext");
        assertTrue(json.get("agentMode").getAsBoolean());assertTrue(ctx.get("consent").getAsBoolean());assertEquals("QA Destination",ctx.get("destination").getAsString());
        var first=ctx.getAsJsonArray("days").get(0).getAsJsonArray().get(0).getAsJsonObject();assertEquals("QA Museum",first.get("name").getAsString());assertEquals("pending",first.get("status").getAsString());assertEquals("09:30",first.get("time").getAsString());
        assertFalse(payload.get().contains("PRIVATE"));assertFalse(payload.get().contains("qa_private_stop"));assertFalse(payload.get().contains(id));assertFalse(payload.get().contains("123456"));assertFalse(payload.get().contains("108.42"));
        await(()->tag("agent_action_open_trip_today")!=null);device.runOnMainSync(()->{assertNull(label("UNSAFE ACTION"));assertNull(tag("agent_action_delete_trip"));});
        assertTrue(store.save(draft("QA Updated Museum")));
        device.runOnMainSync(()->((EditText)tag("companion_input")).setText("QA new question"));clickTag("companion_send");await(()->label("Cho phép và gửi")!=null);assertEquals(1,requests.get());
        clickText("Cho phép và gửi");
        await(()->requests.get()==2);assertTrue(payload.get().contains("QA Updated Museum"));assertFalse(payload.get().contains("PRIVATE_NOTE"));
    }
}
