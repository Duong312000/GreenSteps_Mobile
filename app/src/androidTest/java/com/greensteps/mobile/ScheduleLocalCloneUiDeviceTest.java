package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.CheckBox;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.greensteps.mobile.data.local.LocalTourDraftStore;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.network.ApiClient;
import com.greensteps.mobile.data.network.GreenStepsApi;
import com.greensteps.mobile.ui.ScheduleEditorActivity;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.Predicate;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Explicit consent through the existing local clone button; never reaches a real API. */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class ScheduleLocalCloneUiDeviceTest {
    private final Instrumentation inst=InstrumentationRegistry.getInstrumentation();
    private View find(View root,Predicate<View> predicate){
        if(root.isShown()&&predicate.test(root))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View match=find(((ViewGroup)root).getChildAt(i),predicate);if(match!=null)return match;
        }
        return null;
    }
    private Predicate<View> text(String value,boolean exact){
        return v->v instanceof TextView&&(exact?value.contentEquals(((TextView)v).getText()):((TextView)v).getText().toString().contains(value));
    }
    private View dialog(Predicate<View> predicate,String label){
        AtomicReference<View> found=new AtomicReference<>();long end=SystemClock.uptimeMillis()+10000;
        while(SystemClock.uptimeMillis()<end){
            inst.runOnMainSync(()->{
                for(View root:WindowInspector.getGlobalWindowViews())if(find(root,text("T\u1ea1o b\u1ea3n sao l\u1ecbch tr\u00ecnh?",true))!=null){
                    View match=find(root,predicate);if(match!=null){found.set(match);break;}
                }
            });
            if(found.get()!=null)return found.get();SystemClock.sleep(80);
        }throw new AssertionError("Missing clone preview: "+label);
    }
    private void tap(View view,String label){
        inst.runOnMainSync(()->assertTrue("Cannot tap "+label,view.isEnabled()&&view.isClickable()&&view.performClick()));inst.waitForIdleSync();
    }
    private int sheetState(Activity a){
        AtomicInteger value=new AtomicInteger(-1);inst.runOnMainSync(()->value.set(BottomSheetBehavior.from(a.findViewById(R.id.scheduleSheet)).getState()));return value.get();
    }
    private void expandSheet(Activity a){
        for(int i=0;i<3;i++){
            long deadline=SystemClock.uptimeMillis()+5000;int state=sheetState(a);
            while((state==BottomSheetBehavior.STATE_SETTLING||state==BottomSheetBehavior.STATE_DRAGGING)&&SystemClock.uptimeMillis()<deadline){SystemClock.sleep(80);state=sheetState(a);}
            if(state==BottomSheetBehavior.STATE_EXPANDED)return;
            View handle=a.findViewById(R.id.scheduleDragHandle);assertNotNull(handle);tap(handle,"schedule drag handle");SystemClock.sleep(250);
        }
        assertEquals("Schedule sheet must expand",BottomSheetBehavior.STATE_EXPANDED,sheetState(a));
    }
    private void cloneButton(Activity a){
        expandSheet(a);
        AtomicBoolean clicked=new AtomicBoolean();AtomicReference<String> state=new AtomicReference<>("missing");long end=SystemClock.uptimeMillis()+12000;
        while(SystemClock.uptimeMillis()<end){
            inst.runOnMainSync(()->{
                View b=a.findViewById(R.id.btnCloneSched),loaded=a.findViewById(R.id.btnAddStop);
                if(b==null||loaded==null){state.set("missing");return;}
                state.set("clone enabled="+b.isEnabled()+", loaded="+loaded.isEnabled()+", shown="+b.isShown());
                if(!b.isEnabled()||!loaded.isEnabled()||!b.isShown())return;
                if(!b.getGlobalVisibleRect(new Rect())){
                    View scroll=a.findViewById(R.id.panelScheduleList);
                    if(scroll instanceof androidx.core.widget.NestedScrollView){
                        Rect r=new Rect();b.getDrawingRect(r);((androidx.core.widget.NestedScrollView)scroll).offsetDescendantRectToMyCoords(b,r);
                        ((androidx.core.widget.NestedScrollView)scroll).scrollTo(0,Math.max(0,r.top-scroll.getHeight()/2));
                    }
                    b.requestRectangleOnScreen(new Rect(0,0,b.getWidth(),b.getHeight()),true);return;
                }
                assertTrue("Actual clone button must be clickable",b.isClickable()&&b.hasOnClickListeners()&&b.performClick());clicked.set(true);
            });
            if(clicked.get()){inst.waitForIdleSync();return;}SystemClock.sleep(80);
        }
        throw new AssertionError("Existing clone button not ready: "+state.get());
    }
    private Set<String> ids(SharedPreferences prefs){
        Set<String> result=new HashSet<>();for(String k:prefs.getAll().keySet())if(k.startsWith("draft:"))result.add(k.substring(6));return result;
    }
    private Map<String,Object> planned(String id,String title,String time){
        Map<String,Object> row=new LinkedHashMap<>();row.put("stopId",id);row.put("name",title);row.put("time",time);
        row.put("lat",11.94);row.put("lng",108.45);row.put("address","QA only");row.put("note","QA plan note");row.put("serviceId","QA_ONLY_SERVICE");row.put("cost",25000);
        row.put("type","attraction");row.put("bookingId","QA_OLD_BOOKING");row.put("paymentStatus","paid");row.put("operation_status","completed");return row;
    }
    @Test public void previewCancelThenConfirmCreatesExactUnlinkedLocalEditorCopy() throws Exception {
        Assume.assumeTrue("Isolated staging only",BuildConfig.STAGING);
        Context c=inst.getTargetContext();Assume.assumeFalse("Do not use signed-in account",new SessionManager(c).isLoggedIn());
        var meta=c.getPackageManager().getApplicationInfo(c.getPackageName(),PackageManager.GET_META_DATA).metaData;
        String mapKey=meta==null?"":meta.getString("com.google.android.geo.API_KEY","");
        Assume.assumeTrue("No authenticated map tiles in offline fixture",mapKey==null||mapKey.trim().isEmpty());
        Field apiField=ApiClient.class.getDeclaredField("instance");apiField.setAccessible(true);Object previous=apiField.get(null);
        AtomicInteger writes=new AtomicInteger();OkHttpClient mock=new OkHttpClient.Builder().addInterceptor(chain->{
            if(!"GET".equals(chain.request().method()))writes.incrementAndGet();
            throw new IOException("Synthetic offline clone fixture: no socket opened");
        }).build();
        apiField.set(null,new Retrofit.Builder().baseUrl("https://offline-fixture.invalid/").client(mock).addConverterFactory(GsonConverterFactory.create()).build().create(GreenStepsApi.class));
        LocalTourDraftStore store=new LocalTourDraftStore(c);SharedPreferences prefs=c.getSharedPreferences("greensteps_local_tour_drafts",Context.MODE_PRIVATE);
        String sourceId="qa_clone_ui_"+UUID.randomUUID(),sourceTitle="QA clone UI "+UUID.randomUUID();
        var source=new FullApiModels.SaveItineraryRequest(sourceId,sourceTitle,"QA destination",2,50000,0,Arrays.asList(
            Collections.singletonList(planned("qa_old_stop_a","QA stop A","09:00")),Collections.singletonList(planned("qa_old_stop_b","QA stop B","10:30"))));
        source.startDate="2030-01-02";source.endDate="2030-01-03";source.baseRevision=7L;source.opId="qa_legacy_op";
        Activity original=null,copyScreen=null;Instrumentation.ActivityMonitor monitor=null;String copyId=null;
        Set<String> before=new HashSet<>();
        try{
            assertTrue(store.save(source));before=ids(prefs);String sourceRaw=prefs.getString("draft:"+sourceId,null);assertNotNull(sourceRaw);
            original=inst.startActivitySync(new Intent(c,ScheduleEditorActivity.class).putExtra("id",sourceId).putExtra("local_draft",true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            inst.waitForIdleSync();cloneButton(original);
            CheckBox defaultDates=(CheckBox)dialog(v->v instanceof CheckBox,"default date option");
            inst.runOnMainSync(()->{assertTrue(defaultDates.isEnabled()&&defaultDates.isChecked());assertTrue(defaultDates.getText().toString().contains("2030-01-02"));assertTrue(defaultDates.getText().toString().contains("2030-01-03"));});
            dialog(text("Kh\u00f4ng sao ch\u00e9p \u0111\u01a1n \u0111\u1eb7t ch\u1ed7",false),"preview exclusions");tap(dialog(v->v.getId()==android.R.id.button2,"cancel"),"cancel preview");
            assertEquals("Cancel must not create another draft",before,ids(prefs));assertEquals(sourceRaw,prefs.getString("draft:"+sourceId,null));
            cloneButton(original);
            CheckBox second=(CheckBox)dialog(v->v instanceof CheckBox,"reopened date option");inst.runOnMainSync(()->assertTrue(second.isChecked()));
            monitor=inst.addMonitor(ScheduleEditorActivity.class.getName(),null,false);
            tap(dialog(v->v.getId()==android.R.id.button1,"create"),"confirm clone");
            copyScreen=inst.waitForMonitorWithTimeout(monitor,12000);assertNotNull("Existing clone navigates to the new local editor",copyScreen);assertNotSame(original,copyScreen);
            copyId=copyScreen.getIntent().getStringExtra("id");assertNotNull(copyId);assertNotEquals(sourceId,copyId);assertTrue(copyScreen.getIntent().getBooleanExtra("local_draft",false));
            final Activity previousEditor=original,newEditor=copyScreen;AtomicBoolean editable=new AtomicBoolean();long loadEnd=SystemClock.uptimeMillis()+10000;
            while(SystemClock.uptimeMillis()<loadEnd&&!editable.get()){
                inst.runOnMainSync(()->{View add=newEditor.findViewById(R.id.btnAddStop);editable.set(add!=null&&add.isEnabled()&&!newEditor.isFinishing());});
                if(!editable.get())SystemClock.sleep(80);
            }
            assertTrue("The exact clone editor must finish loading and remain editable",editable.get());
            inst.runOnMainSync(()->assertFalse("Original editor remains in the back stack",previousEditor.isFinishing()));
            Set<String> delta=ids(prefs);delta.removeAll(before);assertEquals(Collections.singleton(copyId),delta);
            var copy=store.load(copyId);assertNotNull(copy);assertEquals(copyId,copy.id);assertEquals(sourceTitle+" (B\u1ea3n sao)",copy.name);
            assertEquals(source.startDate,copy.startDate);assertEquals(source.endDate,copy.endDate);assertNull(copy.baseRevision);assertNull(copy.opId);assertNull(store.privateOwner(copyId));assertNull(store.sourceTourFor(copyId));
            assertEquals(2,copy.daysData.size());
            for(int d=0;d<2;d++){
                Map<String,Object> old=source.daysData.get(d).get(0),fresh=copy.daysData.get(d).get(0);
                assertNotEquals(old.get("stopId"),fresh.get("stopId"));assertEquals(old.get("time"),fresh.get("time"));assertEquals(old.get("note"),fresh.get("note"));
                assertEquals(old.get("serviceId"),fresh.get("serviceId"));for(String k:new String[]{"bookingId","paymentStatus","operation_status"})assertFalse(k,fresh.containsKey(k));
            }
            assertNotEquals(copy.daysData.get(0).get(0).get("stopId"),copy.daysData.get(1).get(0).get("stopId"));
            assertEquals("Original draft raw bytes unchanged",sourceRaw,prefs.getString("draft:"+sourceId,null));assertEquals("No local clone POST",0,writes.get());
        }finally{
            if(monitor!=null)inst.removeMonitor(monitor);
            if(copyScreen!=null){final Activity a=copyScreen;inst.runOnMainSync(a::finish);}
            if(original!=null){final Activity a=original;inst.runOnMainSync(a::finish);}
            inst.waitForIdleSync();
            try{
                // If confirmation committed but navigation timed out, remove only
                // this unique synthetic title, not arbitrary new user drafts.
                for(String id:ids(prefs))if(!before.contains(id)&&!id.equals(sourceId)&&id.startsWith("iti_")){
                    var candidate=store.load(id);if(candidate!=null&&(sourceTitle+" (B\u1ea3n sao)").equals(candidate.name))store.delete(id);
                }
                store.delete(sourceId);
            }finally{apiField.set(null,previous);mock.dispatcher().cancelAll();mock.connectionPool().evictAll();}
        }
    }
}
