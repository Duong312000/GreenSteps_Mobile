package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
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
import com.greensteps.mobile.data.local.SavedSearchLogic;
import com.greensteps.mobile.data.local.SavedSearchStore;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.GlobalSearchActivity;
import okhttp3.*;
import org.junit.*;
import org.junit.runner.RunWith;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Source-only isolated staging integration: real search UI, local recipe, no account or live network. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class SavedSearchDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private final AtomicInteger searches=new AtomicInteger();private final AtomicReference<String> lastQuery=new AtomicReference<>("");
    private SavedSearchStore store;private String scope,fixtureId,fixtureName,renamed;private List<SavedSearchLogic.Recipe> baseline;
    private Field api;private Object previous;private Activity activity;
    private final String compactPrefix="qa-compact-"+UUID.randomUUID();
    private final String sortPrefix="qa-sort-"+UUID.randomUUID();
    private static final String REVIEW_QUERY="L\u01b0u tr\u00fa \u00b7 M\u1eabu";
    private static final String[] REVIEW_NAMES={
        "V\u01b0\u1eddn nh\u1ecf \u0110\u00e0 L\u1ea1t","Nh\u00e0 b\u00ean bi\u1ec3n Ph\u00fa Y\u00ean","G\u00f3c ph\u1ed1 H\u1ed9i An","C\u0103n nh\u00e0 \u0110\u00e0 N\u1eb5ng","Hi\u00ean xanh gi\u1eefa r\u1eebng","Nh\u00e0 b\u00ean \u0111\u1ed3ng l\u00faa",
        "Homestay \u0111\u1ed3i th\u00f4ng","Nh\u00e0 ngh\u1ec9 ven bi\u1ec3n","Ph\u1ed1 c\u1ed5 b\u00ecnh y\u00ean","Ngh\u1ec9 d\u01b0\u1ee1ng b\u00ean v\u1ecbnh","V\u01b0\u1eddn hoa cu\u1ed1i tu\u1ea7n","C\u0103n nh\u00e0 gi\u1eefa \u0111\u1ed3ng"
    };
    private static final String[] REVIEW_PLACES={"\u0110\u00e0 L\u1ea1t","Ph\u00fa Y\u00ean","H\u1ed9i An","\u0110\u00e0 N\u1eb5ng","R\u1eebng xanh","\u0110\u1ed3ng qu\u00ea","\u0110\u00e0 L\u1ea1t","Ph\u00fa Y\u00ean","H\u1ed9i An","\u0110\u00e0 N\u1eb5ng","M\u00f9a hoa","\u0110\u1ed3ng qu\u00ea"};
    private static final int[] REVIEW_PHOTOS={R.drawable.gs_dalat,R.drawable.gs_phuyen,R.drawable.gs_hoian,R.drawable.gs_danang,R.drawable.gs_theme_forest,R.drawable.gs_theme_fields,R.drawable.gs_dalat,R.drawable.gs_coast,R.drawable.gs_hoian,R.drawable.gs_danang,R.drawable.gs_theme_flowers,R.drawable.gs_theme_fields};
    // Capture-only illustrative thumbnails from the packaged assets, not an assertion of production photo fetching.
    private void illustrativePhotos(androidx.recyclerview.widget.RecyclerView rv){
        device.runOnMainSync(()->{
            for(int child=0;child<rv.getChildCount();child++){
                View row=rv.getChildAt(child);int position=rv.getChildAdapterPosition(row);
                if(position<0||position>=REVIEW_PHOTOS.length)continue;
                android.widget.ImageView photo=row.findViewById(R.id.ivThumb);
                if(photo==null)continue;
                com.bumptech.glide.Glide.with(activity).clear(photo);photo.setImageResource(REVIEW_PHOTOS[position]);
            }
        });
        device.waitForIdleSync();
    }

    private static final String ORIGINAL="QA saved test",EDITED="QA edited test";
    @Before public void isolate() throws Exception {
        assumeTrue("Only isolated staging",BuildConfig.STAGING);assumeFalse("No signed-in account",new SessionManager(context).isLoggedIn());
        store=new SavedSearchStore(context);scope=store.currentScope();baseline=store.list(scope);assumeTrue("Do not evict any existing recipes",baseline.size()<SavedSearchLogic.LIMIT);
        fixtureName="QA search "+UUID.randomUUID();renamed="Edited "+fixtureName;
        api=ApiClient.class.getDeclaredField("instance");api.setAccessible(true);previous=api.get(null);
        OkHttpClient client=new OkHttpClient.Builder().addInterceptor(chain->{Request r=chain.request();String path=r.url().encodedPath(),json="[]";int status=200;
            if(path.endsWith("/tours/search")||path.endsWith("/services/search")){String q=r.url().queryParameter("q");lastQuery.set(q);searches.incrementAndGet();if(sortPrefix.equals(q)){
                List<Map<String,Object>> rows=new ArrayList<>();
                rows.add(Map.of("id","qa_unknown","title","QA unknown","type","lodging","cost",0));
                rows.add(Map.of("id","qa_high","title","QA high","type","lodging","cost",2400000,"rating",4.2));
                rows.add(Map.of("id","qa_low","title","QA low","type","lodging","cost",500000,"rating",4.9));
                rows.add(Map.of("id","qa_invalid","title","QA invalid","type","attraction","cost",700000,"rating",6.0));
                rows.add(Map.of("id","qa_mid","title","QA mid","type","lodging","cost",1200000));
                json=path.endsWith("/tours/search")?"[]":new com.google.gson.Gson().toJson(rows);
            }else if(EDITED.equals(q)){status=503;json="{\"success\":false}";}else if(compactPrefix.equals(q)||REVIEW_QUERY.equals(q)){boolean illustrative=REVIEW_QUERY.equals(q);List<java.util.Map<String,Object>> rows=new ArrayList<>();for(int n=0;n<12;n++)rows.add(java.util.Map.of("id",compactPrefix+"-"+n,"title",illustrative?REVIEW_NAMES[n]:"QA compact "+n,"destination",illustrative?REVIEW_PLACES[n]+" \u00b7 \u1ea2nh minh h\u1ecda":"QA","type","lodging","rating",illustrative?4.2+(n%7)*.1:4.5,"cost",illustrative?420000+85000*n:400000+n));json=path.endsWith("/tours/search")?"[]":new com.google.gson.Gson().toJson(rows);}}
            return new okhttp3.Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(status).message("Synthetic fixture").body(ResponseBody.create(MediaType.get("application/json"),json)).build();
        }).build();
        api.set(null,new Retrofit.Builder().baseUrl("https://offline-search-fixture.invalid/").client(client).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
    }
    @After public void cleanup() throws Exception {
        try{if(activity!=null){device.runOnMainSync(activity::finish);device.waitForIdleSync();}
            if(store!=null&&scope!=null&&fixtureName!=null)for(var row:store.list(scope))if(row.id().equals(fixtureId)||row.name().equals(fixtureName)||row.name().equals(renamed))store.delete(scope,row.id());
        }finally{var guest=new com.greensteps.mobile.data.local.GuestFavorites(context);for(int n=0;n<12;n++)guest.remove("service",compactPrefix+"-"+n);if(api!=null)api.set(null,previous);}
    }
    private void await(BooleanSupplier condition){long end=SystemClock.elapsedRealtime()+25000;boolean[] yes={false};do{device.runOnMainSync(()->yes[0]=condition.getAsBoolean());if(yes[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<end);fail("Saved search UI not reached");}
    private static View find(View view,java.util.function.Predicate<View> check){if(view.isShown()&&check.test(view))return view;if(view instanceof ViewGroup){var group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),check);if(hit!=null)return hit;}}return null;}
    private View shown(java.util.function.Predicate<View> check){for(View root:WindowInspector.getGlobalWindowViews()){View result=find(root,check);if(result!=null)return result;}return null;}
    private View tagged(String tag){return shown(v->tag.equals(v.getTag()));}
    private View text(String value){return shown(v->v instanceof TextView&&value.equals(((TextView)v).getText().toString()));}
    private void tapTag(String tag){await(()->tagged(tag)!=null);device.runOnMainSync(()->assertTrue(tagged(tag).performClick()));device.waitForIdleSync();}
    private void tapText(String value){await(()->text(value)!=null);device.runOnMainSync(()->assertTrue(text(value).performClick()));device.waitForIdleSync();}
    private ListView list(String label){return (ListView)shown(v->{if(!(v instanceof ListView))return false;var adapter=((ListView)v).getAdapter();if(adapter==null)return false;for(int i=0;i<adapter.getCount();i++)if(String.valueOf(adapter.getItem(i)).startsWith(label))return true;return false;});}
    private int itemIndex(ListView list,String label){var adapter=list.getAdapter();for(int i=0;i<adapter.getCount();i++)if(String.valueOf(adapter.getItem(i)).startsWith(label))return i;return -1;}
    private void choose(String label){await(()->list(label)!=null);device.runOnMainSync(()->{ListView list=list(label);int index=itemIndex(list,label);assertTrue(index>=0);list.setSelection(index);});device.waitForIdleSync();await(()->{ListView list=list(label);if(list==null)return false;int i=itemIndex(list,label)-list.getFirstVisiblePosition();return i>=0&&i<list.getChildCount();});device.runOnMainSync(()->{ListView list=list(label);int index=itemIndex(list,label);assertTrue(list.performItemClick(list.getChildAt(index-list.getFirstVisiblePosition()),index,list.getAdapter().getItemId(index)));});device.waitForIdleSync();}
    private void edit(String tag,String value){await(()->tagged(tag) instanceof EditText);device.runOnMainSync(()->((EditText)tagged(tag)).setText(value));}
    private void select(String tag,int position){await(()->tagged(tag) instanceof Spinner);device.runOnMainSync(()->((Spinner)tagged(tag)).setSelection(position));}
    private SavedSearchLogic.Recipe recipe(String name){return store.list(scope).stream().filter(r->name.equals(r.name())).findFirst().orElse(null);}
    @Test public void explicitSaveEditApplyAndDeleteDoesNotCreateSearchHistory(){
        Intent intent=new Intent(context,GlobalSearchActivity.class).putExtra("query",ORIGINAL).putExtra("catalog_type",1).putExtra("catalog_price",2).putExtra("catalog_sort",3).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity=device.startActivitySync(intent);device.waitForIdleSync();await(()->searches.get()==2&&!activity.findViewById(R.id.pbSearch).isShown());assertEquals(baseline,store.list(scope));
        tapTag("save_search_action");await(()->tagged("saved_search_query") instanceof EditText);device.runOnMainSync(()->assertEquals(ORIGINAL,((EditText)tagged("saved_search_query")).getText().toString()));
        edit("saved_search_name",fixtureName);tapText("L\u01b0u tr\u00ean m\u00e1y");await(()->recipe(fixtureName)!=null);var saved=recipe(fixtureName);fixtureId=saved.id();
        assertEquals(ORIGINAL,saved.query());assertEquals(1,saved.type());assertEquals(2,saved.price());assertEquals(3,saved.sort());assertFalse(saved.browseAll());assertEquals(2,searches.get());
        tapTag("saved_search_list_action");choose(fixtureName);choose("S\u1eeda b\u1ed9 l\u1ecdc / \u0111\u1ed5i t\u00ean");edit("saved_search_name",renamed);edit("saved_search_query",EDITED);select("saved_search_type",3);select("saved_search_price",1);select("saved_search_sort",2);tapText("L\u01b0u tr\u00ean m\u00e1y");
        await(()->recipe(renamed)!=null);var changed=recipe(renamed);assertEquals(fixtureId,changed.id());assertEquals(EDITED,changed.query());assertEquals(3,changed.type());assertEquals(1,changed.price());assertEquals(2,changed.sort());assertEquals(2,searches.get());
        tapTag("saved_search_list_action");choose(renamed);choose("T\u00ecm ki\u1ebfm ngay");await(()->searches.get()==4&&activity.findViewById(R.id.searchWarning).isShown());
        assertEquals(EDITED,lastQuery.get());device.runOnMainSync(()->{assertEquals(EDITED,((EditText)activity.findViewById(R.id.etGlobalSearch)).getText().toString());assertEquals("L\u01b0u tr\u00fa",((TextView)activity.findViewById(R.id.filterType)).getText().toString());assertEquals("D\u01b0\u1edbi 1 tri\u1ec7u",((TextView)activity.findViewById(R.id.filterPrice)).getText().toString());try{Field sort=GlobalSearchActivity.class.getDeclaredField("sort");sort.setAccessible(true);assertEquals(2,sort.getInt(activity));}catch(ReflectiveOperationException failure){throw new AssertionError(failure);}});
        tapTag("saved_search_list_action");choose(renamed);choose("X\u00f3a kh\u1ecfi m\u00e1y");tapText("H\u1ee7y");assertNotNull(recipe(renamed));
        tapTag("saved_search_list_action");choose(renamed);choose("X\u00f3a kh\u1ecfi m\u00e1y");tapText("X\u00f3a");await(()->recipe(renamed)==null);assertEquals(baseline,store.list(scope));assertEquals(4,searches.get());
    }
    @Test public void compactCatalogReusesLoadedItemsAndFavoriteTransition(){
        String run=InstrumentationRegistry.getArguments().getString("reviewRun","");boolean review=run.matches("[A-Za-z0-9_-]{1,64}");
        String query=review?REVIEW_QUERY:compactPrefix;
        activity=device.startActivitySync(new Intent(context,GlobalSearchActivity.class).putExtra("query",query).putExtra("catalog_type",3).putExtra("catalog_sort",1).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        var rv=(androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvSearchResults);
        await(()->searches.get()==2&&rv.getAdapter().getItemCount()==12&&rv.getChildCount()>0&&!activity.findViewById(R.id.pbSearch).isShown());
        device.runOnMainSync(()->{
            assertTrue(rv.getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager);
            ((androidx.recyclerview.widget.LinearLayoutManager)rv.getLayoutManager()).scrollToPositionWithOffset(6,0);
        });
        await(()->((androidx.recyclerview.widget.LinearLayoutManager)rv.getLayoutManager()).findFirstVisibleItemPosition()==6);
        if(review){illustrativePhotos(rv);android.util.Log.i("GSReviewCatalog","READY-"+run);SystemClock.sleep(2300);}
        tapTag("catalog_view_mode");
        await(()->!(rv.getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager)&&rv.findViewHolderForAdapterPosition(6)!=null);
        device.runOnMainSync(()->{
            assertEquals(12,rv.getAdapter().getItemCount());assertEquals(query,((EditText)activity.findViewById(R.id.etGlobalSearch)).getText().toString());
            var row=rv.findViewHolderForAdapterPosition(6).itemView;
            assertEquals(review?REVIEW_NAMES[6]:"QA compact 6",((TextView)row.findViewById(R.id.tvTitle)).getText().toString());
            assertEquals("catalog:service:"+compactPrefix+"-6",row.findViewById(R.id.ivThumb).getTransitionName());
            assertTrue(row.findViewById(R.id.heart).performClick());
        });
        assertTrue(new com.greensteps.mobile.data.local.GuestFavorites(context).list().stream().anyMatch(x->(compactPrefix+"-6").equals(x.targetId)));
        if(review){illustrativePhotos(rv);SystemClock.sleep(3000);}
        tapTag("catalog_view_mode");
        await(()->rv.getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager&&rv.findViewHolderForAdapterPosition(6)!=null);
        device.runOnMainSync(()->{
            var row=rv.findViewHolderForAdapterPosition(6).itemView;
            assertTrue(row.findViewById(R.id.heart).getContentDescription().toString().startsWith("B\u1ecf l\u01b0u"));
            assertEquals("catalog:service:"+compactPrefix+"-6",row.findViewById(R.id.ivThumb).getTransitionName());
        });
        if(review){illustrativePhotos(rv);SystemClock.sleep(2000);}
        assertEquals(2,searches.get());
    }
    @Test public void helpSearchFindsOriginalAndNativeGuidesOffline(){
        activity=device.startActivitySync(new Intent(context,com.greensteps.mobile.ui.HelpCenterActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        String hint="T\u00ecm h\u01b0\u1edbng d\u1eabn";
        await(()->shown(v->v instanceof EditText&&hint.contentEquals(((EditText)v).getHint()))!=null);
        device.runOnMainSync(()->((EditText)shown(v->v instanceof EditText&&hint.contentEquals(((EditText)v).getHint()))).setText("toi uu hoan tac"));
        await(()->shown(v->v instanceof TextView&&((TextView)v).getText().toString().startsWith("T\u1ed1i \u01b0u tuy\u1ebfn v\u00e0 ho\u00e0n t\u00e1c\n"))!=null);
        device.runOnMainSync(()->((EditText)shown(v->v instanceof EditText&&hint.contentEquals(((EditText)v).getHint()))).setText("tra cuu booking"));
        await(()->shown(v->v instanceof TextView&&((TextView)v).getText().toString().startsWith("C\u00e1ch tra c\u1ee9u booking\n"))!=null);
        assertEquals(0,searches.get());
    }

    private List<String> titles(androidx.recyclerview.widget.RecyclerView rv){
        try{
            Field field=rv.getAdapter().getClass().getDeclaredField("items");field.setAccessible(true);
            List<?> items=(List<?>)field.get(rv.getAdapter());List<String> out=new ArrayList<>();
            for(Object item:items)out.add(((com.greensteps.mobile.data.model.CatalogItem)item).getDisplayTitle());
            return out;
        }catch(ReflectiveOperationException e){throw new AssertionError(e);}
    }
    private static boolean opaqueCatalogSurface(View view){
        if(view==null)return false;
        var bg=view.getBackground();
        if(bg instanceof android.graphics.drawable.ColorDrawable c)return android.graphics.Color.alpha(c.getColor())==255;
        if(bg instanceof android.graphics.drawable.GradientDrawable g&&g.getColor()!=null)return android.graphics.Color.alpha(g.getColor().getDefaultColor())==255;
        return false;
    }
    @Test public void sortIsLocalAndKeepsFiltersModesAndSavedRecipe(){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(GlobalSearchActivity.class.getName(),null,false);
        try{
            context.startActivity(new Intent(context,GlobalSearchActivity.class).putExtra("query",sortPrefix).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            activity=monitor.waitForActivityWithTimeout(20000);assertNotNull(activity);
        }finally{device.removeMonitor(monitor);}
        var rv=(androidx.recyclerview.widget.RecyclerView)activity.findViewById(R.id.rvSearchResults);
        await(()->rv.getAdapter()!=null&&rv.getAdapter().getItemCount()==5&&!activity.findViewById(R.id.pbSearch).isShown()&&activity.findViewById(R.id.filterSort).getWidth()>0);
        device.runOnMainSync(()->{
            var config=activity.getResources().getConfiguration();
            boolean compact=config.screenWidthDp<390||config.fontScale>=1.3f;
            if("true".equals(InstrumentationRegistry.getArguments().getString("qaCompactSearch")))assertTrue("Run on compact width or large font",compact);
            View count=activity.findViewById(R.id.tvResultCount);
            assertTrue(count.isShown()&&count.getWidth()>0&&count.getHeight()>0);
            assertTrue("Opaque theme paper behind filters",opaqueCatalogSurface(activity.findViewById(R.id.catalogFilterSurface)));
            assertTrue("Opaque theme paper behind saved actions",opaqueCatalogSurface(activity.findViewById(R.id.catalogSavedActionsSurface)));
            if(compact)assertTrue("Opaque count row",opaqueCatalogSurface(activity.findViewById(R.id.catalogCountSurface)));
            int min=Math.round(activity.getResources().getDisplayMetrics().density*48);
            int previousRight=-1;
            for(int id:new int[]{R.id.filterType,R.id.filterPrice,R.id.filterSort}){
                View button=activity.findViewById(id);assertTrue(button.isShown()&&button.getWidth()>=min&&button.getHeight()>=min);
                int[] loc=new int[2];button.getLocationOnScreen(loc);assertTrue(loc[0]>=previousRight);previousRight=loc[0]+button.getWidth();
                if(compact)assertNotSame(count.getParent(),button.getParent());
            }
        });
        assertEquals(2,searches.get());
        tapTag("catalog_sort_action");choose("Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb t\u0103ng");
        await(()->titles(rv).equals(List.of("QA low","QA invalid","QA mid","QA high","QA unknown")));
        assertEquals(2,searches.get());
        tapTag("catalog_view_mode");await(()->!(rv.getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager));
        tapTag("catalog_sort_action");choose("Gi\u00e1 ni\u00eam y\u1ebft/t\u1eeb gi\u1ea3m");
        await(()->titles(rv).equals(List.of("QA high","QA mid","QA invalid","QA low","QA unknown")));
        tapTag("catalog_sort_action");choose("\u0110\u00e1nh gi\u00e1 cao");
        await(()->titles(rv).equals(List.of("QA low","QA high","QA unknown","QA invalid","QA mid")));
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.filterType).performClick()));
        choose("L\u01b0u tr\u00fa");
        await(()->titles(rv).equals(List.of("QA low","QA high","QA unknown","QA mid")));
        device.runOnMainSync(()->assertTrue(activity.findViewById(R.id.filterPrice).performClick()));
        choose("D\u01b0\u1edbi 1 tri\u1ec7u");
        await(()->titles(rv).equals(List.of("QA low")));
        assertEquals(2,searches.get());
        tapTag("save_search_action");edit("saved_search_name",fixtureName);
        tapText("L\u01b0u tr\u00ean m\u00e1y");await(()->recipe(fixtureName)!=null);
        var saved=recipe(fixtureName);fixtureId=saved.id();
        assertEquals(3,saved.sort());assertEquals(3,saved.type());assertEquals(1,saved.price());
        assertEquals(sortPrefix,saved.query());assertEquals(2,searches.get());
        tapTag("catalog_view_mode");
        await(()->rv.getLayoutManager() instanceof androidx.recyclerview.widget.GridLayoutManager&&titles(rv).equals(List.of("QA low")));
        assertEquals(2,searches.get());
    }
}