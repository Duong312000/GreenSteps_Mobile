package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.ProviderDashboardActivity;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.*;
import java.util.function.Predicate;
import okhttp3.*;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import org.junit.Test;
import org.junit.Assume;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** No real server or mutation: two pages of deterministic provider-only records. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class ProviderWorkQueueDeviceTest {
    private final android.app.Instrumentation inst=InstrumentationRegistry.getInstrumentation();
    private View find(View root,Predicate<View> p){
        if(root.isShown()&&p.test(root))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View f=find(((ViewGroup)root).getChildAt(i),p);if(f!=null)return f;
        }return null;
    }
    private Predicate<View> text(String value,boolean exact){return v->v instanceof TextView&&!(v instanceof EditText)&&(exact?value.contentEquals(((TextView)v).getText()):((TextView)v).getText().toString().contains(value));}
    private Predicate<View> desc(String value){return v->v.getContentDescription()!=null&&value.contentEquals(v.getContentDescription());}
    private Predicate<View> hint(String value){return v->v instanceof EditText&&value.contentEquals(((EditText)v).getHint());}
    private View await(Predicate<View> p,String label){
        AtomicReference<View> match=new AtomicReference<>();long limit=SystemClock.uptimeMillis()+12000;
        while(SystemClock.uptimeMillis()<limit){
            inst.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View f=find(root,p);if(f!=null){match.set(f);break;}}});
            if(match.get()!=null)return match.get();SystemClock.sleep(80);
        }throw new AssertionError("Missing queue UI: "+label);
    }
    private static boolean visibleOnScreen(View v){
        return v!=null&&v.isAttachedToWindow()&&v.isShown()&&v.getGlobalVisibleRect(new android.graphics.Rect());
    }
    private static String details(View v){
        if(v==null)return "none";
        String text=v instanceof TextView?String.valueOf(((TextView)v).getText()):"";
        return v.getClass().getSimpleName()+"{text="+text+", desc="+v.getContentDescription()+", enabled="+v.isEnabled()+", clickable="+v.isClickable()+", listener="+v.hasOnClickListeners()+", attached="+v.isAttachedToWindow()+", shown="+v.isShown()+", onScreen="+visibleOnScreen(v)+"}";
    }
    private static void collectMatches(View root,Predicate<View> predicate,java.util.List<View> out){
        if(root.isShown()&&!(root instanceof EditText)&&predicate.test(root))out.add(root);
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)
            collectMatches(((ViewGroup)root).getChildAt(i),predicate,out);
    }
    private static View actionTarget(View matched){
        // Row title TextViews are intentionally not actions. Choose the nearest
        // real listener, not an arbitrary clickable parent with no listener.
        View target=matched;
        while(target!=null){
            if(target.isClickable()&&target.hasOnClickListeners())return target;
            if(!(target.getParent() instanceof View))return null;
            target=(View)target.getParent();
        }
        return null;
    }
    private void click(Predicate<View> p,String label){
        AtomicBoolean clicked=new AtomicBoolean();
        AtomicReference<String> last=new AtomicReference<>("no matching control");
        long limit=SystemClock.uptimeMillis()+12000;
        while(SystemClock.uptimeMillis()<limit){
            inst.runOnMainSync(()->{
                // Lookup, readiness check and click happen in one UI transaction.
                // Recycled rows / async page reload cannot invalidate the matched
                // View between await() returning and a later runOnMainSync().
                java.util.List<View> matches=new java.util.ArrayList<>();
                for(View root:WindowInspector.getGlobalWindowViews())collectMatches(root,p,matches);
                for(View matched:matches){
                    View target=actionTarget(matched);
                    last.set("matched="+details(matched)+"; target="+details(target));
                    if(target==null||!matched.isEnabled()||!target.isEnabled()||!target.isClickable()||!target.hasOnClickListeners())continue;
                    if(!visibleOnScreen(matched)||!visibleOnScreen(target)){
                        matched.requestRectangleOnScreen(new android.graphics.Rect(0,0,matched.getWidth(),matched.getHeight()),true);
                        continue;
                    }
                    System.out.println("Provider queue click: "+label+" "+last.get());
                    assertTrue("performClick returned false for "+label+": "+last.get(),target.performClick());
                    clicked.set(true);return;
                }
            });
            if(clicked.get()){inst.waitForIdleSync();return;}
            SystemClock.sleep(80);
        }
        throw new AssertionError("No enabled visible click target for "+label+": "+last.get());
    }
    private void absent(Predicate<View> p){inst.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews())assertNull(find(root,p));});}
    private static String order(int n,String title,String day,boolean a,boolean b,boolean c){
        return "{\"id\":\""+(c?"BKT-G-":"BKS-G-")+String.format(java.util.Locale.ROOT,"%032d",n)+"\",\"type\":\""+(c?"tour":"service")+"\",\"serviceName\":\""+title+"\",\"bookingDate\":\""+day+"\",\"guests\":2,\"status\":\"deposit\",\"bookingStatus\":\""+(a?"deposit":"accepted")+"\",\"paymentStatus\":\"deposit_paid\",\"escrowStatus\":\""+(a?"none":"holding")+"\",\"operationStatus\":\""+(c?"ongoing":"preparing")+"\",\"canAccept\":"+a+",\"canCheckIn\":"+b+",\"canComplete\":"+c+"}";
    }
    @Test public void loadedCountersFilterAndPageWithoutMutationThenFailClosed()throws Exception{
        Assume.assumeTrue(BuildConfig.STAGING&&BuildConfig.LOCAL_DIAGNOSTICS);
        var context=inst.getTargetContext();var session=new SessionManager(context);
        assertFalse("Never overwrite a QA or real session",session.isLoggedIn());
        Field apiField=ApiClient.class.getDeclaredField("instance");apiField.setAccessible(true);Object previous=apiField.get(null);
        AtomicInteger reads=new AtomicInteger(),writes=new AtomicInteger();
        AtomicBoolean fail=new AtomicBoolean();
        String late=order(1,"QA Late Confirmation","2030-01-03",true,false,false);
        String check=order(2,"QA Check Arrival","2030-01-02",false,true,false);
        String complete=order(3,"QA Complete Tour","2030-01-01",false,false,true);
        String conflict=order(4,"QA Conflict","2030-01-05",true,true,false);
        String early=order(5,"QA Early Confirmation","2030-01-01",true,false,false);
        OkHttpClient mock=new OkHttpClient.Builder().addInterceptor(chain->{
            Request req=chain.request();String path=req.url().encodedPath(),body;int code=200;
            if(!"GET".equals(req.method())){writes.incrementAndGet();code=409;body="{\"success\":false}";}
            else if(path.endsWith("/auth/profile"))body="{\"success\":true,\"user\":{\"id\":\"qa_provider_queue\",\"role\":\"provider\",\"fullname\":\"QA fixture\"}}";
            else if(path.endsWith("/partner/mobile/orders")){
                reads.incrementAndGet();
                if(fail.get()){code=503;body="{\"success\":false}";}
                else if("2".equals(req.url().queryParameter("page")))body="{\"success\":true,\"hasMore\":false,\"truncated\":true,\"orders\":["+late+","+early+"]}";
                else body="{\"success\":true,\"hasMore\":true,\"orders\":["+late+","+check+","+complete+","+conflict+"]}";
            }else{code=404;body="{\"success\":false}";}
            return new okhttp3.Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("isolated fixture").body(ResponseBody.create(body,MediaType.get("application/json"))).build();
        }).build();
        GreenStepsApi api=new Retrofit.Builder().baseUrl("https://qa.invalid/api/").client(mock).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        Activity screen=null;
        try{
            session.saveSession("qa_queue_token","qa_provider_queue","QA fixture","qa@example.invalid");session.setRole("provider");apiField.set(null,api);
            screen=inst.startActivitySync(new Intent(context,ProviderDashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await(text("H\u00e0ng ch\u1edd t\u00e1c nghi\u1ec7p",true),"queue title");
            await(desc("X\u00e1c nh\u1eadn: 1"),"accept count");await(desc("Check-in: 1"),"checkin count");await(desc("Ho\u00e0n t\u1ea5t: 1"),"complete count");
            await(text("C\u00f2n \u0111\u01a1n ch\u01b0a t\u1ea3i",false),"partial disclaimer");await(text("tr\u1ea1ng th\u00e1i m\u00e2u thu\u1eabn",false),"conflict disclaimer");
            click(desc("X\u00e1c nh\u1eadn: 1"),"accept queue");await(text("QA Late Confirmation",true),"accept row");absent(text("QA Check Arrival",true));assertEquals(0,writes.get());
            click(text("T\u1ea3i th\u00eam",true),"next page");
            await(desc("X\u00e1c nh\u1eadn: 2 (\u0111ang l\u1ecdc)"),"second-page count");await(text("QA Early Confirmation",true),"earliest row after pagination");
            await(text("Danh s\u00e1ch b\u1ecb gi\u1edbi h\u1ea1n",false),"truncation disclaimer");
            click(desc("Check-in: 1"),"checkin queue");await(text("QA Check Arrival",true),"checkin row");absent(text("QA Early Confirmation",true));
            click(desc("Ho\u00e0n t\u1ea5t: 1"),"complete queue");await(text("QA Complete Tour",true),"completion row");absent(text("QA Check Arrival",true));
            click(desc("Ho\u00e0n t\u1ea5t: 1 (\u0111ang l\u1ecdc)"),"toggle all");
            View query=await(hint("T\u00ecm m\u00e3 \u0111\u01a1n ho\u1eb7c t\u00ean d\u1ecbch v\u1ee5"),"search");
            inst.runOnMainSync(()->((EditText)query).setText("QA Conflict"));
            View conflictRow=await(text("QA Conflict",true),"contradictory order row (not search input)");
            inst.runOnMainSync(()->{assertFalse(conflictRow instanceof EditText);assertNotNull("Visible order row has card click listener",actionTarget(conflictRow));});await(desc("X\u00e1c nh\u1eadn: 0"),"search count");await(desc("Check-in: 0"),"search checkin zero");
            click(text("QA Conflict",true),"conflict detail");await(text("M\u00e1y ch\u1ee7 tr\u1ea3 tr\u1ea1ng th\u00e1i m\u00e2u thu\u1eabn",false),"no-action warning");absent(text("X\u00e1c nh\u1eadn \u0111\u01a1n",true));
            click(text("\u0110\u00f3ng",true),"close detail");assertEquals(0,writes.get());
            fail.set(true);click(text("T\u1ea3i l\u1ea1i",true),"refresh failure");
            View unavailable=await(desc("X\u00e1c nh\u1eadn: \u2014"),"unknown count after failure");
            inst.runOnMainSync(()->assertFalse(unavailable.isEnabled()));await(text("Ch\u01b0a x\u00e1c minh l\u1ea1i \u0111\u01a1n",false),"stale warning");
            assertTrue(reads.get()>=3);assertEquals("Queue never calls mutation endpoint",0,writes.get());
        }finally{
            if(screen!=null){final Activity a=screen;inst.runOnMainSync(a::finish);inst.waitForIdleSync();}
            session.clearSession();apiField.set(null,previous);mock.dispatcher().cancelAll();mock.connectionPool().evictAll();
        }
    }
}
