package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import com.google.gson.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.*;
import okhttp3.*;
import okio.Buffer;
import org.junit.Test;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Real staged Android review, zero live sockets, labeled synthetic data and captured response replay. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public final class AiAgentReviewDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private final AtomicInteger companionCalls=new AtomicInteger(),generalCalls=new AtomicInteger();
    private final AtomicReference<JsonObject> companionPayload=new AtomicReference<>(),generalPayload=new AtomicReference<>();
    private final List<Activity> opened=new ArrayList<>();
    private String run;
    private static final String TITLE="\u0110\u00e0 L\u1ea1t \u00b7 D\u1eef li\u1ec7u m\u00f4 ph\u1ecfng";
    private static final String DEST="\u0110\u00e0 L\u1ea1t";
    private static final String FIRST="H\u1ed3 Xu\u00e2n H\u01b0\u01a1ng",SECOND="V\u01b0\u1eddn hoa \u0110\u00e0 L\u1ea1t",THIRD="Ch\u1ee3 \u0110\u00e0 L\u1ea1t";
    private static final String QUESTION="L\u1ecbch bu\u1ed5i s\u00e1ng c\u1ee7a t\u00f4i c\u00f3 tr\u00f9ng gi\u1edd kh\u00f4ng? M\u1edf m\u00e0n h\u00ecnh h\u00f4m nay \u0111\u1ec3 t\u00f4i xem l\u1ea1i.";
    // Exact earlier live Gemini synthetic input (no account/trip attached).
    private static final String GENERAL="Mo cac dia diem yeu thich roi Chuyen di cua toi";
    private static final String LOCAL_LABEL="Ph\u1ea3n h\u1ed3i backend \u0111\u00e3 thu tr\u01b0\u1edbc \u00b7 Ki\u1ec3m tra c\u1ee5c b\u1ed9, kh\u00f4ng g\u1ecdi Gemini.";
    private static final String REPLAY_LABEL="Ph\u1ea3n h\u1ed3i Gemini \u0111\u00e3 thu tr\u01b0\u1edbc \u00b7 Ph\u00e1t l\u1ea1i giao di\u1ec7n.";
    private static Map<String,Object> stop(String id,String name,String time,int minutes,double lat,double lng){
        Map<String,Object> row=new LinkedHashMap<>();
        row.put("stopId",id);row.put("name",name);row.put("title",name);row.put("time",time);
        row.put("durationMinutes",minutes);row.put("type","attraction");row.put("lat",lat);row.put("lng",lng);
        row.put("address","D\u1eef li\u1ec7u m\u00f4 ph\u1ecfng");return row;
    }
    private FullApiModels.SaveItineraryRequest draft(String id){
        var stops=Arrays.asList(stop("qa_a",FIRST,"08:00",120,11.945,108.444),
            stop("qa_b",SECOND,"09:00",45,11.951,108.453),stop("qa_c",THIRD,"13:30",60,11.943,108.438));
        return new FullApiModels.SaveItineraryRequest(id,TITLE,DEST,1,0,0,Collections.singletonList(stops));
    }
    private static JsonObject action(String type,String label){
        JsonObject a=new JsonObject();a.addProperty("type",type);a.addProperty("label",label);a.addProperty("mode","navigate");
        a.addProperty("requiresConfirmation",false);a.add("args",new JsonObject());return a;
    }
    private static JsonObject plan(String source,String reason){
        JsonObject p=new JsonObject();p.addProperty("status","ready");p.addProperty("source",source);p.addProperty("reason",reason);return p;
    }
    private JsonObject companionResponse(){
        // Exact captured backend deterministic response for our named stops.
        // This context does NOT include duration, unlike the local editor health check.
        JsonObject root=new JsonObject();root.addProperty("success",true);root.addProperty("contextUsed",true);
        root.addProperty("reply",LOCAL_LABEL+"\n\nNg\u00e0y 1 (bu\u1ed5i s\u00e1ng): C\u00e1c m\u1ed1c 08:00 - H\u1ed3 Xu\u00e2n H\u01b0\u01a1ng; 09:00 - V\u01b0\u1eddn hoa \u0110\u00e0 L\u1ea1t. Kh\u00f4ng th\u1ea5y m\u1ed1c b\u1eaft \u0111\u1ea7u tr\u00f9ng gi\u1edd. Ch\u01b0a c\u00f3 th\u1eddi l\u01b0\u1ee3ng ho\u1ea1t \u0111\u1ed9ng ho\u1eb7c th\u1eddi gian di chuy\u1ec3n, v\u00ec v\u1eady kh\u00f4ng th\u1ec3 kh\u1eb3ng \u0111\u1ecbnh l\u1ecbch kh\u00f4ng b\u1ecb ch\u1ed3ng l\u1ea5n. H\u00e3y ki\u1ec3m tra t\u1eebng ch\u1eb7ng tr\u01b0\u1edbc khi ch\u1ec9nh l\u1ecbch.");
        JsonArray questions=new JsonArray();questions.add("Ki\u1ec3m tra \u0111i\u1ec3m ti\u1ebfp theo");questions.add("S\u1eafp x\u1ebfp l\u1ea1i l\u1ecbch tr\u00ecnh");root.add("suggestedQuestions",questions);
        JsonArray actions=new JsonArray();actions.add(action("open_trip_today","M\u1edf \u0110ang du l\u1ecbch"));actions.add(action("open_trip_editor","M\u1edf ch\u1ec9nh s\u1eeda l\u1ecbch tr\u00ecnh"));
        root.add("appActions",actions);root.add("agentPlan",plan("local","explicit_navigation"));return root;
    }
    private JsonObject generalResponse(){
        // Exact response from verified real Gemini action classification,
        // with a visible provenance prefix only. No fresh invocation here.
        JsonObject root=new JsonObject();root.addProperty("success",true);root.addProperty("type","text");
        root.addProperty("reply",REPLAY_LABEL+"\n\nM\u00ecnh \u0111\u00e3 x\u00e1c \u0111\u1ecbnh c\u00e1c m\u00e0n h\u00ecnh ph\u00f9 h\u1ee3p. H\u00e3y ch\u1ecdn t\u00e1c v\u1ee5 b\u00ean d\u01b0\u1edbi \u0111\u1ec3 ti\u1ebfp t\u1ee5c.");
        root.add("tours",new JsonArray());root.add("itinerary",JsonNull.INSTANCE);root.add("suggestedQuestions",new JsonArray());
        root.add("agentPlan",plan("gemini","model_intent"));
        JsonArray actions=new JsonArray();actions.add(action("open_favorites","M\u1edf Y\u00eau th\u00edch"));actions.add(action("open_trip_hub","M\u1edf Chuy\u1ebfn \u0111i c\u1ee7a t\u00f4i"));root.add("appActions",actions);return root;
    }
    @Test public void recordSyntheticTripAgent() throws Exception {recordTripSetup(false);}
    @Test public void recordTripAgentOnly() throws Exception {recordTripSetup(true);}
    private boolean shortTrip;
    private void recordTripSetup(boolean onlyTrip) throws Exception {
        requireReview();shortTrip=onlyTrip;
        var meta=context.getPackageManager().getApplicationInfo(context.getPackageName(),android.content.pm.PackageManager.GET_META_DATA).metaData;
        String key=meta==null?"":meta.getString("com.google.android.geo.API_KEY","");
        assumeTrue("No Google Maps authentication",key==null||key.trim().isEmpty());
        JsonObject companionResult=companionResponse(),generalResult=generalResponse();
        Field api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);Object originalApi=api.get(null);
        LocalTourDraftStore store=new LocalTourDraftStore(context);cleanupReviewDrafts(store);String id="qa_agent_video_"+UUID.randomUUID();
        try(ReviewMotion ignored=new ReviewMotion()){
            assertTrue(store.save(draft(id)));
            OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
                Request r=chain.request();if(!r.url().encodedPath().endsWith("/support/chat"))throw new IOException("Offline visual fixture, no socket");
                Buffer body=new Buffer();if(r.body()!=null)r.body().writeTo(body);
                JsonObject parsed=JsonParser.parseString(body.readUtf8()).getAsJsonObject();
                boolean trip=parsed.has("companionContext")&&!parsed.get("companionContext").isJsonNull();
                if(!(trip?QUESTION:GENERAL).equals(parsed.get("message").getAsString()))throw new IOException("Unexpected review prompt");
                if(trip){companionPayload.set(parsed);companionCalls.incrementAndGet();}
                else{generalPayload.set(parsed);generalCalls.incrementAndGet();}
                return new Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(200).message("Offline review")
                    .body(ResponseBody.create(MediaType.get("application/json"),(trip?companionResult:generalResult).toString())).build();
            }).build();
            api.set(null,new Retrofit.Builder().baseUrl("https://agent-review.invalid/").client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
            recordFlow(id,store,onlyTrip);
        }finally{
            for(int i=opened.size()-1;i>=0;i--){Activity a=opened.get(i);device.runOnMainSync(()->{if(!a.isFinishing())a.finish();});}
            try{cleanupReviewDrafts(store);}finally{api.set(null,originalApi);}
        }
    }

    private void requireReview(){
        run=InstrumentationRegistry.getArguments().getString("reviewRun","");
        assumeTrue("Explicit offline staging review",BuildConfig.STAGING&&context.getPackageName().endsWith(".staging")&&run.matches("[A-Za-z0-9_-]{1,64}"));
        assumeFalse("Guest fixture only",new SessionManager(context).isLoggedIn());
        assumeFalse("Offline replay",NetworkMonitorReceiver.isConnected(context));
    }
    /** Recovery for interrupted reviews only. Exact generated UUID, guest-local
     * eligibility, fixture title/destination and three known stop ids required. */
    private int cleanupReviewDrafts(LocalTourDraftStore store){
        assertTrue(BuildConfig.STAGING&&context.getPackageName().endsWith(".staging"));
        assertFalse(new SessionManager(context).isLoggedIn());
        int removed=0;
        for(var item:store.listWidgetGuest()){
            String id=item.id;
            if(id==null||!id.matches("qa_agent_video_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))continue;
            var row=store.loadWidgetGuest(id);
            if(row==null||!TITLE.equals(row.name)||!DEST.equals(row.destination)||row.days!=1||row.daysData==null||row.daysData.size()!=1)continue;
            var day=row.daysData.get(0);
            if(day==null||day.size()!=3)continue;
            String[] ids={"qa_a","qa_b","qa_c"};String[] names={FIRST,SECOND,THIRD};String[] times={"08:00","09:00","13:30"};
            boolean same=true;
            for(int n=0;n<3;n++){
                var stop=day.get(n);
                if(stop==null||!ids[n].equals(String.valueOf(stop.get("stopId")))||!names[n].equals(String.valueOf(stop.get("name")))||!times[n].equals(String.valueOf(stop.get("time")))){same=false;break;}
            }
            if(same&&store.privateOwner(id)==null){assertTrue("Remove only verified staging review fixture",store.delete(id));removed++;}
        }
        Log.i("GSReviewAgent","Synthetic review drafts removed="+removed);return removed;
    }
    @Test public void cleanupInterruptedAgentReviewOnly(){
        requireReview();
        assumeTrue("Explicit synthetic cleanup request","true".equals(InstrumentationRegistry.getArguments().getString("qaCleanupAgentReview")));
        cleanupReviewDrafts(new LocalTourDraftStore(context));
    }
    @Test public void recordGeneralAgentOnly() throws Exception {
        requireReview();
        LocalTourDraftStore store=new LocalTourDraftStore(context);cleanupReviewDrafts(store);
        String id="qa_agent_video_"+UUID.randomUUID();
        Field api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);Object originalApi=api.get(null);
        JsonObject response=generalResponse();
        try(ReviewMotion ignored=new ReviewMotion()){
            assertTrue(store.save(draft(id)));
            OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
                Request request=chain.request();
                if(!request.url().encodedPath().endsWith("/support/chat"))throw new IOException("Offline general review, no socket");
                Buffer body=new Buffer();if(request.body()!=null)request.body().writeTo(body);
                JsonObject parsed=JsonParser.parseString(body.readUtf8()).getAsJsonObject();
                if(!GENERAL.equals(parsed.get("message").getAsString())||(parsed.has("companionContext")&&!parsed.get("companionContext").isJsonNull()))throw new IOException("Unexpected review input");
                generalPayload.set(parsed);generalCalls.incrementAndGet();
                return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(200).message("Captured Gemini replay")
                    .body(ResponseBody.create(MediaType.get("application/json"),response.toString())).build();
            }).build();
            api.set(null,new Retrofit.Builder().baseUrl("https://agent-review.invalid/").client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
            Activity general=launch(AiChatActivity.class,()->context.startActivity(new Intent(context,AiChatActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            EditText input=(EditText)waitView(()->general.findViewById(R.id.etChatInput));
                        View welcome=waitView(()->general.findViewById(R.id.chatWelcome));
            device.runOnMainSync(()->assertTrue(welcome.isShown()));
            click(waitView(()->general.findViewById(R.id.quickTrips)));
            device.runOnMainSync(()->assertTrue(input.length()>0));
            assertEquals(0,generalCalls.get());
            click(waitView(()->general.findViewById(R.id.editJourney)));
            device.runOnMainSync(()->assertTrue(general.findViewById(R.id.tripBuilder).isShown()));
            click(waitView(()->general.findViewById(R.id.editJourney)));
            device.runOnMainSync(()->{assertTrue(welcome.isShown());assertTrue(input.length()>0);});
            assertEquals(0,generalCalls.get());
            marker("WELCOME");SystemClock.sleep(4500);
            device.runOnMainSync(()->input.setText(GENERAL));marker("READY");SystemClock.sleep(4500);
            click(waitView(()->general.findViewById(R.id.btnSendChat)));
            View favorites=waitView(()->tag("agent_action_open_favorites"));View hub=waitView(()->tag("agent_action_open_trip_hub"));
            assertNotNull(favorites);expose(hub);hold("GENERAL_REPLY",5000);
            assertEquals(1,generalCalls.get());assertEquals(0,companionCalls.get());
            assertTrue(generalPayload.get().get("agentMode").getAsBoolean());
            launch(TripHubActivity.class,()->click(hub));waitView(()->textContains(TITLE));
            hold("GENERAL_ACTION",4400);assertEquals(1,generalCalls.get());marker("DONE");
        }finally{
            for(int i=opened.size()-1;i>=0;i--){Activity a=opened.get(i);device.runOnMainSync(()->{if(!a.isFinishing())a.finish();});}
            try{cleanupReviewDrafts(store);}finally{api.set(null,originalApi);}
        }
    }
    /** Temporary staging-only recording quality flags. Defaults never changed. */
    private final class ReviewMotion implements AutoCloseable {
        private final android.content.SharedPreferences prefs=context.getSharedPreferences("display",Context.MODE_PRIVATE);
        private final boolean reduce="true".equals(InstrumentationRegistry.getArguments().getString("qaReducedMotion"));
        private final boolean balanced="true".equals(InstrumentationRegistry.getArguments().getString("qaBalancedMotion"));
        private final boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        private final String quality=prefs.getString("effect_quality",null);
        ReviewMotion(){
            device.runOnMainSync(()->{
                var edit=prefs.edit();if(reduce)edit.putBoolean("ambient",false);if(balanced)edit.putString("effect_quality","balanced");
                if(reduce||balanced)assertTrue(edit.commit());
            });
        }
        @Override public void close(){
            if(!reduce&&!balanced)return;
            device.runOnMainSync(()->{
                var edit=prefs.edit();
                if(reduce){if(hadAmbient)edit.putBoolean("ambient",ambient);else edit.remove("ambient");}
                if(balanced){if(quality==null)edit.remove("effect_quality");else edit.putString("effect_quality",quality);}
                assertTrue(edit.commit());
            });
        }
    }
    private void unchanged(String id,LocalTourDraftStore store){
        assertEquals("08:00",String.valueOf(store.load(id).daysData.get(0).get(0).get("time")));
        assertEquals("09:00",String.valueOf(store.load(id).daysData.get(0).get(1).get("time")));
        assertEquals("13:30",String.valueOf(store.load(id).daysData.get(0).get(2).get("time")));
    }
    private void recordFlow(String id,LocalTourDraftStore store,boolean onlyTrip){
        Activity overview=launch(TripOverviewActivity.class,()->context.startActivity(TripWorkspace.intent(context,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        waitView(()->tag("trip_overview_companion"));marker("READY");SystemClock.sleep(onlyTrip?4000:5000);
        expose(waitView(()->tag("trip_tool_schedule")));
        Activity editor=launch(ScheduleEditorActivity.class,()->tapTag("trip_tool_schedule"));
        View hint=waitView(()->tag("schedule_inline_hint"));
        device.runOnMainSync(()->{
            View sheet=editor.findViewById(R.id.scheduleSheet);
            com.google.android.material.bottomsheet.BottomSheetBehavior.from(sheet).setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        });
        expose(hint);hold("INLINE_HINT",5000);
        assertEquals(0,companionCalls.get());assertEquals(0,generalCalls.get());
        tapTag("schedule_inline_open");waitView(()->textContains("Tr\u00f9ng gi\u1edd \u0111\u00e3 x\u00e1c minh"));hold("TIME_CHECK",4800);
        if(exists(()->exact("Xem \u0111\u1ec1 xu\u1ea5t"))){
            tapText("Xem \u0111\u1ec1 xu\u1ea5t");waitView(()->exact("Gi\u1eef l\u1ecbch c\u0169"));
            hold("PREVIEW",4800);tapText("Gi\u1eef l\u1ecbch c\u0169");
        }else tapText("\u0110\u00f3ng");
        finish(editor);waitView(()->overview.hasWindowFocus()?tag("trip_overview_companion"):null);
        expose(waitView(()->tag("trip_overview_companion")));
        Activity companion=launch(AiChatActivity.class,()->tapTag("trip_overview_companion"));
        View send=waitView(()->tag("companion_send"));device.runOnMainSync(()->assertFalse(send.isEnabled()));
        assertEquals(0,companionCalls.get());hold("COMPANION",3800);
        tapTag("companion_context");waitView(()->exact("D\u00f9ng l\u1ecbch tr\u00ecnh cho AI?"));hold("CONSENT",6300);
        tapText("Cho ph\u00e9p");waitEnabled("companion_send");
        assertEquals(0,companionCalls.get());
        EditText input=(EditText)waitView(()->tag("companion_input"));
        device.runOnMainSync(()->input.setText(QUESTION));hold("QUESTION",2500);tapTag("companion_send");
        View action=waitView(()->tag("agent_action_open_trip_today"));expose(action);hold("COMPANION_REPLY",6800);
        assertEquals(1,companionCalls.get());assertEquals(0,generalCalls.get());
        JsonObject payload=companionPayload.get().getAsJsonObject("companionContext");
        assertTrue(payload.get("consent").getAsBoolean());assertEquals(DEST,payload.get("destination").getAsString());
        assertFalse(companionPayload.get().toString().contains(id));
        Activity today=launch(TripTodayActivity.class,()->click(action));waitView(()->tag("trip_today_companion"));hold("TRIP_ACTION",4800);
        if(onlyTrip){unchanged(id,store);marker("DONE");return;}
        // General agent's exact earlier Gemini response, visibly labeled as replay.
        finish(today);finish(companion);finish(overview);
        Activity general=launch(AiChatActivity.class,()->context.startActivity(new Intent(context,AiChatActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        EditText generalInput=(EditText)waitView(()->general.findViewById(R.id.etChatInput));
        device.runOnMainSync(()->generalInput.setText(GENERAL));hold("GENERAL_COMMAND",2600);
        click(waitView(()->general.findViewById(R.id.btnSendChat)));
        View hub=waitView(()->tag("agent_action_open_trip_hub"));
        waitView(()->tag("agent_action_open_favorites"));expose(hub);hold("GENERAL_REPLY",7500);
        launch(TripHubActivity.class,()->click(hub));waitView(()->textContains(TITLE));
        hold("GENERAL_ACTION",5000);assertEquals(1,generalCalls.get());assertTrue(generalPayload.get().get("agentMode").getAsBoolean());
        unchanged(id,store);marker("DONE");
    }
    private void marker(String step){Log.i("GSReviewAgent",step+"-"+run);}
    private void hold(String step,long ms){marker(step);boolean screenshot="true".equals(InstrumentationRegistry.getArguments().getString("qaScreenshot"));boolean key=Arrays.asList("INLINE_HINT","COMPANION","CONSENT","COMPANION_REPLY","GENERAL_REPLY").contains(step);SystemClock.sleep(screenshot&&key?10000L:shortTrip?Math.min(ms,3500L):ms);}
    private Activity launch(Class<?> target,Runnable action){
        var monitor=device.addMonitor(target.getName(),null,false);
        try{action.run();Activity screen=monitor.waitForActivityWithTimeout(20000);assertNotNull("Missing activity "+target.getSimpleName(),screen);opened.add(screen);return screen;}
        finally{device.removeMonitor(monitor);}
    }
    private void finish(Activity a){device.runOnMainSync(a::finish);}
    private View find(View v,java.util.function.Predicate<View> check){
        if(v.isShown()&&check.test(v))return v;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),check);if(hit!=null)return hit;}
        return null;
    }
    private View shown(java.util.function.Predicate<View> check){
        for(View root:WindowInspector.getGlobalWindowViews()){View hit=find(root,check);if(hit!=null)return hit;}return null;
    }
    private View tag(String key){return shown(v->key.equals(v.getTag()));}
    private View exact(String value){return shown(v->v instanceof TextView&&value.contentEquals(((TextView)v).getText()));}
    private View textContains(String value){return shown(v->v instanceof TextView&&((TextView)v).getText().toString().contains(value));}
    private View waitView(java.util.function.Supplier<View> finder){
        View[] target={null};long deadline=SystemClock.elapsedRealtime()+22000;
        do{
            device.runOnMainSync(()->{View v=finder.get();if(v!=null&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0)target[0]=v;});
            if(target[0]!=null)return target[0];SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Review control not laid out, run="+run);
    }
    private boolean exists(java.util.function.Supplier<View> supplier){boolean[] result={false};device.runOnMainSync(()->result[0]=supplier.get()!=null);return result[0];}
    private void waitEnabled(String key){waitView(()->{View v=tag(key);return v!=null&&v.isEnabled()?v:null;});}
    private void tapTag(String key){click(waitView(()->tag(key)));}
    private void tapText(String value){click(waitView(()->exact(value)));}
    private void click(View v){
        assertNotNull(v);device.runOnMainSync(()->{assertTrue("Control not enabled "+v.getTag(),v.isEnabled());assertTrue("Control did not accept click: "+v.getTag(),v.performClick());});
    }
    private void expose(View v){
        device.runOnMainSync(()->v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()),true));
        SystemClock.sleep(400);
    }
}
