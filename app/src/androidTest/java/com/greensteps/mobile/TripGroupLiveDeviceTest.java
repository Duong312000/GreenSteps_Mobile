package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.JsonObject;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.ui.*;
import java.io.ByteArrayInputStream;
import java.lang.reflect.Field;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.util.*;
import javax.net.ssl.*;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class TripGroupLiveDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View root,String text){
        if(root.isShown() && root.getContentDescription()!=null && root.getContentDescription().toString().contains(text))return root;
        if(root instanceof TextView && root.isShown() && ((TextView)root).getText().toString().contains(text))return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View got=find(g.getChildAt(i),text);if(got!=null)return got;}}
        return null;
    }
    private View waitText(String text){
        final View[] found={null};
        for(int i=0;i<100;i++){device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View v=find(root,text);if(v!=null){found[0]=v;break;}}});if(found[0]!=null)return found[0];SystemClock.sleep(200);}
        throw new AssertionError("Missing live UI text: "+text);
    }
    private void screen(Class<?> cls,String id,String open,String marker){
        Activity a=device.startActivitySync(TripWorkspace.intent(device.getTargetContext(),cls,id,false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{device.waitForIdleSync();if(open!=null){View b=waitText(open);device.runOnMainSync(()->assertTrue("Open group action",b.performClick()));}waitText(marker);if(cls==TripGroupChecklistActivity.class){View toggle=waitText("Ho\u00e0n t\u1ea5t QA shared checklist marker");device.runOnMainSync(()->assertTrue("Checklist UI toggled",toggle.performClick()));waitText("2/2");}}
        finally{device.runOnMainSync(a::finish);device.waitForIdleSync();}
    }
    @Test public void threeGroupScreensReadRealAuthorizedHttpsFixtures()throws Exception{
        var args=InstrumentationRegistry.getArguments();String id=args.getString("qaTrip"),actor=args.getString("qaActor"),token=args.getString("qaToken"),cert64=args.getString("qaCert");
        org.junit.Assume.assumeTrue("Explicit isolated QA run only", id!=null&&actor!=null&&token!=null&&cert64!=null);
        assertTrue("Staging application only",device.getTargetContext().getPackageName().endsWith(".staging"));
        assertNotNull(id);assertTrue(id.startsWith("iti_"));assertNotNull(actor);assertTrue(actor.startsWith("qa_"));assertNotNull(token);assertNotNull(cert64);
        var context=device.getTargetContext();var session=new SessionManager(context);assertFalse("Only run on guest QA emulator",session.isLoggedIn());
        var cf=CertificateFactory.getInstance("X.509");var cert=cf.generateCertificate(new ByteArrayInputStream(android.util.Base64.decode(cert64,android.util.Base64.DEFAULT)));
        KeyStore ks=KeyStore.getInstance(KeyStore.getDefaultType());ks.load(null);ks.setCertificateEntry("qa",cert);
        TrustManagerFactory tmf=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());tmf.init(ks);
        X509TrustManager tm=(X509TrustManager)tmf.getTrustManagers()[0];SSLContext sc=SSLContext.getInstance("TLS");sc.init(null,new TrustManager[]{tm},null);
        // Test-only injection; exact loopback URL and certificate, no production trust or endpoint changes.
        var client=new OkHttpClient.Builder().sslSocketFactory(sc.getSocketFactory(),tm).addInterceptor(new AuthInterceptor(context)).build();
        var api=new Retrofit.Builder().baseUrl("https://127.0.0.1:18443/api/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        Field field=ApiClient.class.getDeclaredField("instance");field.setAccessible(true);Object previous=field.get(null);
        var cache=new TripHubCache(context);String scope="account:"+actor;
        try{
            session.saveSession(token,actor,"QA fixture",actor+"@example.invalid");field.set(null,api);
            cache.save(scope,"itineraries",List.of(new TripHubData.Trip(id,"QA group trip","Da Lat","1",false)));
            for(String kind:List.of("checklist","expense","journal")){var response=api.groupList(id,kind).execute();assertTrue("Real server "+kind,response.isSuccessful());assertNotNull(response.body());assertEquals(1,response.body().getAsJsonArray("items").size());}
            screen(TripGroupChecklistActivity.class,id,null,"QA shared checklist marker");
            screen(TripExpensesActivity.class,id,"S\u1ed5 chi chung tr\u1ef1c tuy\u1ebfn","QA shared expense marker");
            screen(TripJournalActivity.class,id,"Album nh\u00f3m","QA shared journal marker");
            JsonObject op=new JsonObject();op.addProperty("id","qa_checklist");op.addProperty("opId",UUID.randomUUID().toString());op.addProperty("baseRevision",2);op.addProperty("action","update");
            var row=api.groupList(id,"checklist").execute().body().getAsJsonArray("items").get(0).getAsJsonObject();
            assertEquals("UI wrote to server",2,row.getAsJsonObject("payload").get("completedQuantity").getAsInt());
            JsonObject payload=row.getAsJsonObject("payload").deepCopy();payload.remove("formerAssignee");payload.addProperty("completedQuantity",1);op.add("payload",payload);
            var updated=api.groupOp(id,"checklist",op).execute();assertTrue("Editor updates via real Android client",updated.isSuccessful());assertEquals(1,updated.body().getAsJsonObject("item").getAsJsonObject("payload").get("completedQuantity").getAsInt());
            assertTrue(api.groupOp(id,"checklist",op).execute().body().get("duplicate").getAsBoolean());
            var detail=api.getItineraryDetail(id).execute();assertTrue(detail.isSuccessful());assertEquals(Long.valueOf(1),detail.body().revision);
            var schedule=new com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest(id,"QA group trip","Da Lat",1,1000,0,List.of(List.of(Map.of("stopId","qa-stop","title","Lake","time","10:30","cost",1000,"lat",11.94,"lng",108.45,"note","QA original note"))));
            schedule.baseRevision=1L;schedule.opId=UUID.randomUUID().toString();
            var saved=api.saveItinerary(schedule).execute();assertTrue("Android schedule write",saved.isSuccessful());assertEquals(Long.valueOf(2),api.getItineraryDetail(id).execute().body().revision);

        } finally {cache.invalidateTrip(scope,id);session.clearSession();field.set(null,previous);client.dispatcher().cancelAll();client.connectionPool().evictAll();}
    }
}
