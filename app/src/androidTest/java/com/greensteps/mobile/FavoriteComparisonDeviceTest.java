package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.*;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.gson.*;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.network.*;
import com.greensteps.mobile.ui.FavoritesActivity;
import okhttp3.*;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class FavoriteComparisonDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View root,String text){
        if(root instanceof TextView && root.isShown() && ((TextView)root).getText().toString().equals(text))return root;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),text);if(v!=null)return v;}
        return null;
    }
    private View waitText(String text){
        View[] found={null};long until=SystemClock.elapsedRealtime()+15000;
        do{device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View v=find(root,text);if(v!=null){found[0]=v;break;}}});
            if(found[0]!=null)return found[0];SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);throw new AssertionError("Missing "+text);
    }
    private void tap(String text){View v=waitText(text);device.runOnMainSync(()->assertTrue(v.performClick()));device.waitForIdleSync();}
    private ListView list(View root){
        if(root instanceof ListView v && v.isShown())return v;
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){ListView l=list(g.getChildAt(i));if(l!=null)return l;}
        return null;
    }
    private void choose(String name){
        device.runOnMainSync(()->{
            ListView found=null;for(View root:WindowInspector.getGlobalWindowViews()){ListView l=list(root);if(l!=null){found=l;break;}}
            assertNotNull(found);int position=-1;
            for(int i=0;i<found.getAdapter().getCount();i++)if(String.valueOf(found.getAdapter().getItem(i)).equals(name)){position=i;break;}
            assertTrue("Synthetic item present",position>=0);found.setSelection(position);found.layout(found.getLeft(),found.getTop(),found.getRight(),found.getBottom());
            View row=found.getChildAt(position-found.getFirstVisiblePosition());assertNotNull(row);assertTrue(found.performItemClick(row,position,found.getAdapter().getItemId(position)));
        });device.waitForIdleSync();
    }
    private CatalogItem fixture(String id,String title,long amount){CatalogItem item=new CatalogItem();item.id=id;item.title=title;item.isTour=true;item.type="tour";item.cost=new JsonPrimitive(amount);return item;}
    @Test public void comparisonConsentAndOfflineSnapshot()throws Exception{
        var c=device.getTargetContext();org.junit.Assume.assumeTrue("Staging only",c.getPackageName().endsWith(".staging"));org.junit.Assume.assumeFalse(new SessionManager(c).isLoggedIn());
        String suffix=UUID.randomUUID().toString(),id1="qa_compare_a_"+suffix,id2="qa_compare_b_"+suffix;
        String t1="QA comparison A "+suffix,t2="QA comparison B "+suffix;
        GuestFavorites store=new GuestFavorites(c);assertTrue(store.save(fixture(id1,t1,100000)));assertTrue(store.save(fixture(id2,t2,200000)));
        AtomicInteger requests=new AtomicInteger();AtomicInteger other=new AtomicInteger();
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{
            Request req=chain.request();String path=req.url().encodedPath();
            boolean a=path.endsWith("/tours/"+id1),b=path.endsWith("/tours/"+id2);
            if(a||b)requests.incrementAndGet();else other.incrementAndGet();
            JsonObject data=new JsonObject();data.addProperty("id",id1);data.addProperty("title",t1);data.addProperty("type","tour");data.addProperty("cost",300000);data.addProperty("bookingEnabled",true);
            return new Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(a?200:503).message(a?"OK":"QA offline")
                .body(ResponseBody.create(MediaType.get("application/json"),a?data.toString():"{}")).build();
        }).build();
        var api=new Retrofit.Builder().baseUrl("https://example.invalid/api/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class);
        Field field=ApiClient.class.getDeclaredField("instance");field.setAccessible(true);Object prior=field.get(null);Activity a=null;
        try{
            field.set(null,api);a=device.startActivitySync(new Intent(c,FavoritesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            tap("So sánh");waitText("Chọn 2–3 mục để so sánh");assertEquals(0,requests.get());choose(t1);choose(t2);assertEquals(0,requests.get());
            tap("Tải và so sánh");waitText("Bản đã lưu");waitText("Vừa tải danh mục");waitText("Giá tham khảo");assertEquals(2,requests.get());assertEquals(0,other.get());
            assertTrue(store.contains(fixture(id1,t1,100000)));assertTrue(store.contains(fixture(id2,t2,200000)));
        }finally{if(a!=null){final Activity screen=a;device.runOnMainSync(screen::finish);device.waitForIdleSync();}field.set(null,prior);store.remove("tour",id1);store.remove("tour",id2);}
    }
}