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
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.ProviderDashboardActivity;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;
import okhttp3.*;
import okio.Buffer;
import org.junit.Test;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class ProviderDashboardDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final AtomicInteger accepted=new AtomicInteger(),checked=new AtomicInteger(),reads=new AtomicInteger();
    private String role="provider";
    private static final String ID="BKS-G-00000000000000000000000000000001";
    private static final String CODE="EV-aaaaaaaaaaaaaaaaaaaaaaaa";
    private View find(View r,String s,boolean hint){
        if(r.isShown()&&r instanceof TextView){TextView tv=(TextView)r;CharSequence a=hint?tv.getHint():tv.getText();if(a!=null&&a.toString().equals(s))return r;}
        if(r instanceof ViewGroup){ViewGroup g=(ViewGroup)r;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),s,hint);if(f!=null)return f;}}return null;
    }
    private View waitFor(String text,boolean hint){
        View[] m={null};for(int i=0;i<100;i++){device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View f=find(root,text,hint);if(f!=null){m[0]=f;break;}}});if(m[0]!=null)return m[0];SystemClock.sleep(150);}
        throw new AssertionError("Missing provider UI: "+text);
    }
    private void click(String text){View v=waitFor(text,false);device.runOnMainSync(()->{View target=v;while(target!=null&&!target.isClickable()&&target.getParent() instanceof View)target=(View)target.getParent();assertTrue(target!=null&&target.performClick());});}
    private String order(){return "{\"id\":\""+ID+"\",\"type\":\"service\",\"serviceName\":\"QA Provider Museum\",\"bookingDate\":\"2030-01-02\",\"guests\":2,\"bookingValue\":200000,\"status\":\""+(checked.get()>0?"completed":"deposit")+"\",\"bookingStatus\":\""+(accepted.get()>0?"accepted":"deposit")+"\",\"paymentStatus\":\"deposit_paid\",\"canAccept\":"+(accepted.get()==0)+",\"canCheckIn\":"+(accepted.get()>0&&checked.get()==0)+",\"canComplete\":false}";}
    @Test public void providerScreenOwnOrdersAndExplicitActionsWithIsolatedFixtures()throws Exception{
        org.junit.Assume.assumeTrue("Explicit staging fixture only",BuildConfig.STAGING&&BuildConfig.STAGING_ALLOW_WRITES&&!BuildConfig.STAGING_CONFIGURED&&"https://staging-not-configured.invalid/".equals(BuildConfig.API_ORIGIN));
        var context=device.getTargetContext();var session=new SessionManager(context);
        assertFalse("Never overwrite an existing QA or real account",session.isLoggedIn());assertNull(session.getPendingBookingId());assertNull(session.getPendingCapability());
        Field field=ApiClient.class.getDeclaredField("instance");field.setAccessible(true);Object previous=field.get(null);
        var mock=new OkHttpClient.Builder().addInterceptor(chain->{Request req=chain.request();String p=req.url().encodedPath();String json;int status=200;
            if(p.endsWith("/auth/profile"))json="{\"success\":true,\"user\":{\"id\":\"qa_provider_ui\",\"role\":\""+role+"\",\"fullname\":\"QA fixture\"}}";
            else if(p.endsWith("/partner/mobile/orders")){reads.incrementAndGet();json="{\"success\":true,\"hasMore\":false,\"orders\":["+order()+"]}";}
            else if(p.endsWith("/accept")){accepted.incrementAndGet();json="{\"success\":true,\"order\":"+order()+"}";}
            else if(p.endsWith("/checkin")){Buffer buf=new Buffer();req.body().writeTo(buf);assertTrue(buf.readUtf8().contains(CODE));checked.incrementAndGet();json="{\"success\":true,\"order\":"+order()+"}";}
            else{status=404;json="{\"success\":false}";}
            return new okhttp3.Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(status).message("QA only").body(ResponseBody.create(json,MediaType.get("application/json"))).build();
        }).build();
        var api=new Retrofit.Builder().baseUrl("https://qa.invalid/api/").client(mock).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        Activity a=null;try{
            session.saveSession("qa_test_token","qa_provider_ui","QA fixture","qa@example.invalid");session.setRole("provider");field.set(null,api);
            a=device.startActivitySync(new Intent(context,ProviderDashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor("QA Provider Museum",false);click("QA Provider Museum");click("Xác nhận đơn");
            assertEquals("No mutation before confirmation",0,accepted.get());click("Xác nhận");waitFor("Sẵn sàng check-in",false);assertEquals(1,accepted.get());
            click("QA Provider Museum");click("Quét hoặc nhập E‑Voucher");
            View edit=waitFor("EV-…",true);device.runOnMainSync(()->((EditText)edit).setText("wrong"));click("Tiếp tục");assertEquals(0,checked.get());
            device.runOnMainSync(()->((EditText)edit).setText(CODE));click("Tiếp tục");assertEquals(0,checked.get());click("Xác nhận");waitFor("Hoàn thành",false);assertEquals(1,checked.get());
            Activity done=a;device.runOnMainSync(done::finish);device.waitForIdleSync();a=null;
            int before=reads.get();role="traveler";a=device.startActivitySync(new Intent(context,ProviderDashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor("Chỉ tài khoản Provider đã được cấp quyền mới dùng được khu vực này.",false);assertEquals("Wrong role must not query provider orders",before,reads.get());
        }finally{if(a!=null){Activity done=a;device.runOnMainSync(done::finish);}if(session.isLoggedIn()&&"qa_provider_ui".equals(session.getUserId())&&"qa_test_token".equals(session.getToken()))session.clearSession();assertFalse("Synthetic session cleared",session.isLoggedIn());assertTrue(context.getSharedPreferences("greensteps_session",android.content.Context.MODE_PRIVATE).edit().commit());field.set(null,previous);mock.dispatcher().cancelAll();mock.connectionPool().evictAll();}
    }
}
