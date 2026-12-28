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
import com.greensteps.mobile.data.network.AuthInterceptor;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.ProviderDashboardActivity;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import javax.net.ssl.*;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class) @SdkSuppress(minSdkVersion=29)
public class ProviderLiveDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View r,String s,boolean hint,boolean exact){
        if(r.isShown()&&r instanceof TextView){TextView tv=(TextView)r;CharSequence a=hint?tv.getHint():tv.getText();if(a!=null&&(exact?a.toString().equals(s):a.toString().contains(s)))return r;}
        if(r instanceof ViewGroup){ViewGroup g=(ViewGroup)r;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),s,hint,exact);if(f!=null)return f;}}return null;
    }
    private View waitFor(String s,boolean hint,boolean exact){View[] m={null};for(int i=0;i<120;i++){device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View f=find(root,s,hint,exact);if(f!=null){m[0]=f;break;}}});if(m[0]!=null)return m[0];SystemClock.sleep(150);}throw new AssertionError("Missing UI marker "+s);}
    private void click(String s,boolean exact){View v=waitFor(s,false,exact);device.runOnMainSync(()->{View target=v;while(target!=null&&!target.isClickable()&&target.getParent() instanceof View)target=(View)target.getParent();assertTrue(target!=null&&target.performClick());});}
    @Test public void realProviderUiCheckinAgainstLocalTlsFixture()throws Exception{
        var args=InstrumentationRegistry.getArguments();
        String actor=args.getString("providerQaActor"),token=args.getString("providerQaToken"),id=args.getString("providerQaOrder"),voucher=args.getString("providerQaVoucher"),cert64=args.getString("providerQaCert");
        org.junit.Assume.assumeTrue("Explicit isolated QA only",BuildConfig.STAGING&&BuildConfig.STAGING_ALLOW_WRITES&&actor!=null&&token!=null&&id!=null&&voucher!=null&&cert64!=null);
        assertEquals("QA_PROVIDER",actor);assertTrue(id.startsWith("BKS-G-"));var context=device.getTargetContext();assertTrue(context.getPackageName().endsWith(".staging"));
        var session=new SessionManager(context);assertFalse("Do not overwrite existing session",session.isLoggedIn());
        var cert=CertificateFactory.getInstance("X.509").generateCertificate(new ByteArrayInputStream(android.util.Base64.decode(cert64,android.util.Base64.DEFAULT)));
        var ks=KeyStore.getInstance(KeyStore.getDefaultType());ks.load(null);ks.setCertificateEntry("qa",cert);var tmf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tmf.init(ks);
        X509TrustManager tm=(X509TrustManager)tmf.getTrustManagers()[0];SSLContext sc=SSLContext.getInstance("TLS");sc.init(null,new TrustManager[]{tm},null);
        var http=new OkHttpClient.Builder().sslSocketFactory(sc.getSocketFactory(),tm).addInterceptor(new AuthInterceptor(context)).build();
        var api=new Retrofit.Builder().baseUrl("https://127.0.0.1:18443/api/").client(http).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        Field field=ApiClient.class.getDeclaredField("instance");field.setAccessible(true);Object previous=field.get(null);
        Activity a=null;
        try{
            session.saveSession(token,actor,"QA synthetic partner","qa_provider@example.invalid");session.setRole("provider");field.set(null,api);
            var before=api.providerMobileOrders(1,50,null,null,null).execute();assertTrue(before.isSuccessful());
            assertTrue(before.body().orders.stream().anyMatch(o->id.equals(o.id)&&Boolean.TRUE.equals(o.canCheckIn)));
            a=device.startActivitySync(new Intent(context,ProviderDashboardActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor("Sẵn sàng check-in",false,true);click(id,false);click("Quét hoặc nhập E‑Voucher",true);
            View edit=waitFor("EV-…",true,true);device.runOnMainSync(()->((EditText)edit).setText(voucher));
            click("Tiếp tục",true);var pending=api.providerMobileOrders(1,50,null,null,null).execute();assertTrue(pending.body().orders.stream().anyMatch(o->id.equals(o.id)&&Boolean.TRUE.equals(o.canCheckIn)));
            click("Xác nhận",true);waitFor("Hoàn thành",false,true);
            var after=api.providerMobileOrders(1,50,null,null,null).execute();assertTrue(after.isSuccessful());assertTrue(after.body().orders.stream().anyMatch(o->id.equals(o.id)&&"completed".equals(o.status)&&"released".equals(o.escrowStatus)&&!o.actionable()));
        }finally{if(a!=null){Activity done=a;device.runOnMainSync(done::finish);}session.clearSession();field.set(null,previous);http.dispatcher().cancelAll();http.connectionPool().evictAll();}
    }
}
