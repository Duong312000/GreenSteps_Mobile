package com.greensteps.mobile.data.local;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.domain.TripExternalBooking;
import com.greensteps.mobile.ui.*;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import com.google.gson.JsonObject;
import okhttp3.*;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.io.*;
import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class FormerGuestRecoveryDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private void login(SessionManager session,String id){session.saveSession("qa_token_"+id,id,"QA synthetic","qa@example.invalid");}
    private byte[] png()throws IOException{
        Bitmap image=Bitmap.createBitmap(40,30,Bitmap.Config.ARGB_8888);image.eraseColor(android.graphics.Color.BLUE);
        try(ByteArrayOutputStream output=new ByteArrayOutputStream()){assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,output));return output.toByteArray();}
        finally{image.recycle();}
    }
    private TripExternalBooking.Record booking(String title,String ref){
        var r=new TripExternalBooking.Record();r.category="lodging";r.title=title;r.provider="QA provider";r.date="2026-12-27";r.time="09:00";r.reference=ref;r.address="QA address";r.notes="QA note";return r;
    }
    private Map<String,String> files(File root)throws Exception{Map<String,String> out=new TreeMap<>();collect(root,root,out);return out;}
    private void collect(File root,File current,Map<String,String> out)throws Exception{
        File[] children=current.listFiles();if(children==null)return;
        for(File f:children){
            if(f.isDirectory()){out.put(root.toPath().relativize(f.toPath()).toString()+"/","directory");collect(root,f,out);}
            else {byte[] raw=java.nio.file.Files.readAllBytes(f.toPath());out.put(root.toPath().relativize(f.toPath()).toString(),f.length()+":"+f.lastModified()+":"+Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(raw)));}
        }
    }
    private View find(View root,String text,boolean action){
        if(root instanceof TextView v&&v.isShown()&&v.getText().toString().equals(text)&&(!action||root instanceof Button&&root.isClickable()&&root.isEnabled()))return root;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),text,action);if(found!=null)return found;}return null;
    }
    private View waitText(Activity a,String text,boolean action){
        View[] found={null};long until=SystemClock.elapsedRealtime()+12000;
        do{device.runOnMainSync(()->found[0]=find(a.getWindow().getDecorView(),text,action));if(found[0]!=null)return found[0];SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<until);throw new AssertionError("Missing recovery UI: "+text);
    }
    private void tap(Activity a,String text){View v=waitText(a,text,true);device.runOnMainSync(()->assertTrue(text,v.performClick()));device.waitForIdleSync();}
    private void noText(Activity a,String text){device.runOnMainSync(()->assertNull("Sensitive or wrong section visible",find(a.getWindow().getDecorView(),text,false)));}
    private void close(Activity a){if(a!=null){device.runOnMainSync(a::finish);device.waitForIdleSync();}}
    @Test public void exactFormerGuestOwnerReadOnlyRecoveryAndNoFileChanges()throws Exception{
        var c=device.getTargetContext();Assume.assumeTrue(BuildConfig.STAGING&&!BuildConfig.STAGING_CONFIGURED);Assume.assumeTrue("Fresh mocked owner verification requires connected UI",NetworkMonitorReceiver.isConnected(c));
        var session=new SessionManager(c);Assume.assumeFalse(session.isLoggedIn());Assume.assumeTrue(session.getPendingBookingId()==null);
        var drafts=new LocalTourDraftStore(c);String local="qa_recovery_"+UUID.randomUUID(),cloud="iti_qa_recovery_"+UUID.randomUUID(),owner="qa_recovery_A_"+UUID.randomUUID(),other="qa_recovery_B_"+UUID.randomUUID();
        var cache=new TripHubCache(c);File root=new File(new File(c.getNoBackupFilesDir(),"trip_workspace_v1"),TripHubCache.cacheKey("local-device","trip:"+local));
        Activity docsActivity=null,recoveryActivity=null;Field apiField=ApiClient.class.getDeclaredField("instance");apiField.setAccessible(true);Object previous=apiField.get(null);
        AtomicInteger ownerChecks=new AtomicInteger();AtomicInteger unexpected=new AtomicInteger();
        JsonObject body=new JsonObject();body.addProperty("id",cloud);body.addProperty("user_id",owner);body.addProperty("collaborationRole","owner");body.addProperty("title","QA linked cloud");
        OkHttpClient mock=new OkHttpClient.Builder().addInterceptor(chain->{Request req=chain.request();boolean known="GET".equals(req.method())&&req.url().encodedPath().endsWith("/"+cloud);
            if(known)ownerChecks.incrementAndGet();else unexpected.incrementAndGet();return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(known?200:400).message("QA mock").body(ResponseBody.create(MediaType.get("application/json"),known?body.toString():"{}")).build();
        }).build();
        try{
            assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(local,"QA guest trip","VN",1,0,0,List.of(List.of()))));
            TripWorkspace guest=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,local,true));assertNotNull(guest);
            new TripDocumentStore(c,guest).add(new ByteArrayInputStream(png()),"QA_GUEST_DOCUMENT.png","image/png",()->true);
            new TripExternalBookingStore(c,guest).add(booking("QA_GUEST_BOOKING","QA-GUEST-REF"),()->true);
            login(session,owner);assertTrue(drafts.markCheckoutSynced(local,cloud,owner));
            cache.save("account:"+owner,"itineraries",List.of(new TripHubData.Trip(cloud,"QA linked cloud","VN","1",false)));
            TripWorkspace a=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,cloud,false));assertNotNull(a);assertTrue(a.formerGuestAuthorized(c));
            TripDocumentStore aDocs=new TripDocumentStore(c,a);TripExternalBookingStore aBookings=new TripExternalBookingStore(c,a);
            aDocs.add(new ByteArrayInputStream(png()),"QA_ACCOUNT_DOCUMENT.png","image/png",()->true);aBookings.add(booking("QA_ACCOUNT_BOOKING","QA-ACCOUNT-REF"),()->true);
            assertEquals("QA_ACCOUNT_DOCUMENT.png",aDocs.list(()->true).get(0).title);assertEquals("QA_ACCOUNT_BOOKING",aBookings.list(()->true).get(0).title);
            Map<String,String> originals=files(root);
            var detail=new FullApiModels.ItineraryDetailResponse();detail.id=cloud;detail.userId=owner;detail.collaborationRole="owner";
            var access=FormerGuestRecoveryStore.authorize(c,a,detail,session.widgetGuestEpoch());assertNotNull(access);
            FormerGuestRecoveryStore store=new FormerGuestRecoveryStore(c,a);var records=store.list(access,()->true);
            assertEquals("QA_GUEST_DOCUMENT.png",records.documents().get(0).title());assertEquals("QA_GUEST_BOOKING",records.bookings().get(0).title());assertFalse(records.bookings().toString().contains("QA-GUEST-REF"));
            assertThrows(IOException.class,()->store.reveal(access,records.bookings().get(0),()->true));assertEquals("QA-GUEST-REF",store.reveal(FormerGuestRecoveryStore.authorize(c,a,detail,session.widgetGuestEpoch()),records.bookings().get(0),()->true));var preview=store.preview(FormerGuestRecoveryStore.authorize(c,a,detail,session.widgetGuestEpoch()),records.documents().get(0),0,()->true);assertEquals(40,preview.image().getWidth());preview.image().recycle();
            detail.userId=other;assertNull(FormerGuestRecoveryStore.authorize(c,a,detail,session.widgetGuestEpoch()));detail.userId=owner;detail.collaborationRole="viewer";assertNull(FormerGuestRecoveryStore.authorize(c,a,detail,session.widgetGuestEpoch()));
            assertEquals(originals,files(root));
            apiField.set(null,new Retrofit.Builder().baseUrl("https://staging-not-configured.invalid/api/").client(mock).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
            docsActivity=device.startActivitySync(TripWorkspace.intent(c,TripDocumentsActivity.class,cloud,false).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            waitText(docsActivity,"QA_ACCOUNT_DOCUMENT.png",false);
            var monitor=device.addMonitor(FormerGuestRecoveryActivity.class.getName(),null,false);
            try{tap(docsActivity,"D\u1eef li\u1ec7u \u0111\u00e3 l\u01b0u khi l\u00e0 kh\u00e1ch");recoveryActivity=monitor.waitForActivityWithTimeout(15000);}finally{device.removeMonitor(monitor);}
            assertNotNull(recoveryActivity);waitText(recoveryActivity,"QA_GUEST_DOCUMENT.png",false);waitText(recoveryActivity,"QA_GUEST_BOOKING",false);noText(recoveryActivity,"QA_ACCOUNT_DOCUMENT.png");noText(recoveryActivity,"QA-GUEST-REF");
            int beforeReveal=ownerChecks.get();tap(recoveryActivity,"Hi\u1ec7n m\u00e3");waitText(recoveryActivity,"QA-GUEST-REF",false);assertTrue(ownerChecks.get()>beforeReveal);
            tap(recoveryActivity,"\u1ea8n m\u00e3 v\u00e0 quay l\u1ea1i");waitText(recoveryActivity,"QA_GUEST_DOCUMENT.png",false);
            int beforeView=ownerChecks.get();tap(recoveryActivity,"Xem t\u00e0i li\u1ec7u");waitText(recoveryActivity,"B\u1ea3n xem trong \u1ee9ng d\u1ee5ng \u00b7 Trang 1/1",false);assertTrue(ownerChecks.get()>beforeView);
            close(recoveryActivity);recoveryActivity=null;close(docsActivity);docsActivity=null;assertEquals(0,unexpected.get());assertEquals(originals,files(root));
            detail.collaborationRole="owner";String staleEpoch=session.widgetGuestEpoch();var staleAccess=FormerGuestRecoveryStore.authorize(c,a,detail,staleEpoch);assertNotNull(staleAccess);
            session.clearSession();assertFalse(a.formerGuestAuthorized(c));assertThrows(IOException.class,()->store.list(access,()->true));
            login(session,owner);assertTrue(a.formerGuestAuthorized(c));assertNull(FormerGuestRecoveryStore.authorize(c,a,detail,staleEpoch));assertThrows(IOException.class,()->store.list(staleAccess,()->true));session.clearSession();
            login(session,other);cache.save("account:"+other,"itineraries",List.of(new TripHubData.Trip(cloud,"QA other cache","VN","1",false)));
            TripWorkspace b=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,cloud,false));assertNotNull(b);assertFalse(b.formerGuestAuthorized(c));assertThrows(IOException.class,()->store.list(access,()->true));
            session.clearSession();login(session,owner);assertEquals(originals,files(root));
        }finally{
            close(recoveryActivity);close(docsActivity);apiField.set(null,previous);
            if(!session.isLoggedIn()||!owner.equals(session.getUserId())){session.clearSession();login(session,owner);}
            drafts.delete(local);cache.invalidateTrip("account:"+owner,cloud);cache.invalidateTrip("account:"+other,cloud);
            // This exact uniquely named synthetic workspace was created only by this fixture.
            if(root.getParentFile()!=null&&"trip_workspace_v1".equals(root.getParentFile().getName()))deleteOwn(root);
            session.clearSession();
        }
    }
    private void deleteOwn(File file){File[] children=file.listFiles();if(children!=null)for(File child:children)deleteOwn(child);file.delete();}
}
