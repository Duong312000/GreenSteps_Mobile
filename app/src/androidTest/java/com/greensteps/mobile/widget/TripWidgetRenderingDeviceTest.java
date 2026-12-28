package com.greensteps.mobile.widget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripTodayLogic;
import com.greensteps.mobile.domain.TripWidgetLogic.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.lang.reflect.Method;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripWidgetRenderingDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private Context context(){
        Context c=device.getTargetContext();
        org.junit.Assume.assumeTrue("Staging app only",c.getPackageName().endsWith(".staging"));
        org.junit.Assume.assumeFalse("Guest QA only",new SessionManager(c).isLoggedIn());
        return c;
    }
    private static final String TITLE="QA private trip title",DEST="QA private destination",STOP="QA private stop",ADDRESS="QA private address",NOTE="QA private note";
    private static class Fixture implements AutoCloseable {
        final Context c;final LocalTourDraftStore drafts;final String id="qa_widget_render_"+UUID.randomUUID();final long now;
        File ownWorkspace;
        Fixture(Context c,boolean relativeToCurrent){
            this.c=c;drafts=new LocalTourDraftStore(c);
            String date="2026-12-27";
            if(relativeToCurrent){
                java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);f.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
                date=f.format(new Date(System.currentTimeMillis()+86400000L));
            }
            now=TripTodayLogic.date(date)+8*3600000;
            var draft=new FullApiModels.SaveItineraryRequest(id,TITLE,DEST,1,0,0,List.of(List.of(Map.of("name",STOP,"time","09:00","address",ADDRESS))));
            draft.startDate=date;draft.endDate=date;
            assertTrue(drafts.save(draft));
            TripWorkspace ws=TripWorkspace.openWidgetGuest(c,id);assertNotNull(ws);assertEquals(1,ws.stops.size());
            File marker=ws.mediaDirectory("qa_widget_render_cleanup");assertNotNull(marker);ownWorkspace=marker.getParentFile();
            var p=new TripTodayLogic.Progress();var entry=new TripTodayLogic.Entry();entry.note=NOTE;p.entries.put(ws.stops.get(0).id(),entry);
            assertTrue(ws.write("today_progress_v1",p));
        }
        @Override public void close(){
            if(ownWorkspace!=null&&ownWorkspace.getParentFile()!=null&&"trip_workspace_v1".equals(ownWorkspace.getParentFile().getName())){
                for(String suffix:List.of("",".bak",".new"))new File(ownWorkspace,"today_progress_v1.json"+suffix).delete();
                new File(ownWorkspace,"qa_widget_render_cleanup").delete();ownWorkspace.delete();
            }
            drafts.delete(id);
        }
    }
    private static String value(View root,int id){TextView tv=root.findViewById(id);assertNotNull("Missing widget view "+id,tv);return tv.getText().toString();}
    private static void gather(View v,StringBuilder out){
        if(v instanceof TextView tv)out.append(tv.getText()).append('\n');
        if(v.getContentDescription()!=null)out.append(v.getContentDescription()).append('\n');
        if(v instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++)gather(g.getChildAt(i),out);
    }
    private static void assertRedacted(View root){
        StringBuilder all=new StringBuilder();gather(root,all);
        for(String secret:List.of(TITLE,DEST,STOP,ADDRESS,NOTE))assertFalse("Widget exposed synthetic private field",all.toString().contains(secret));
    }
    private static void assertControls(View root,String open){
        assertEquals(open,value(root,R.id.widget_trip_open));assertNotNull(root.findViewById(R.id.widget_trip_refresh));
        View openView=root.findViewById(R.id.widget_trip_open),refresh=root.findViewById(R.id.widget_trip_refresh);
        assertTrue(openView.isClickable());assertTrue(refresh.isClickable());
        assertNotNull(refresh.getContentDescription());assertFalse(refresh.getContentDescription().toString().isBlank());
    }
    private static Method helper(String name,Class<?>... args)throws Exception{
        Method m=TripWidgetProvider.class.getDeclaredMethod(name,args);m.setAccessible(true);return m;
    }
    /** Applies the real XML and the provider's existing label, stamp and PendingIntent helpers.
        It needs no host permission; the optional second test verifies actual binder wiring if permitted. */
    private RemoteViews remote(Context c,int widget,Snapshot snapshot)throws Exception{
        Method label=helper("label",Snapshot.class),stamp=helper("stamp",long.class),action=helper("action",Context.class,int.class,boolean.class,boolean.class);
        boolean configured=snapshot.kind()!=Kind.SELECT&&snapshot.kind()!=Kind.UNAVAILABLE;
        RemoteViews views=new RemoteViews(c.getPackageName(),R.layout.widget_trip_today);
        views.setTextViewText(R.id.widget_trip_title,"GreenSteps \u2022 L\u1ecbch \u0111i");
        views.setTextViewText(R.id.widget_trip_value,(String)label.invoke(null,snapshot));
        views.setTextViewText(R.id.widget_trip_stamp,configured?"T\u00ednh l\u00fac "+stamp.invoke(null,snapshot.updatedAt())+" (gi\u1edd VN)":"Ch\u1ec9 hi\u1ec7n m\u1ed1c gi\u1edd, kh\u00f4ng hi\u1ec7n \u0111\u1ecba \u0111i\u1ec3m.");
        views.setTextViewText(R.id.widget_trip_open,configured?"M\u1edf l\u1ecbch":"Ch\u1ecdn l\u1ecbch");
        PendingIntent open=(PendingIntent)action.invoke(null,c,widget,false,!configured);
        PendingIntent refresh=(PendingIntent)action.invoke(null,c,widget,true,false);
        assertEquals(c.getPackageName(),open.getCreatorPackage());assertEquals(c.getPackageName(),refresh.getCreatorPackage());
        assertTrue(open.isActivity());assertFalse(open.equals(refresh));
        if(Build.VERSION.SDK_INT>=31){assertTrue(open.isImmutable());assertTrue(refresh.isImmutable());assertTrue(refresh.isBroadcast());}
        views.setOnClickPendingIntent(R.id.widget_trip_open,open);views.setOnClickPendingIntent(R.id.widget_trip_refresh,refresh);
        return views;
    }
    @Test public void realRemoteViewsLayoutShowsAbsoluteTimesAndNoPrivateFields()throws Exception{
        Context c=context();int fakeId=Integer.MAX_VALUE-200000-new Random().nextInt(100000);
        assertFalse(TripWidgetProvider.validId(c,fakeId));
        try(Fixture f=new Fixture(c,false)){
            assertTrue(TripWidgetStore.write(c,fakeId,f.id));
            Snapshot selected=TripWidgetProvider.projection(c,fakeId,f.now);
            assertEquals(Kind.TIMED,selected.kind());
            RemoteViews configured=remote(c,fakeId,selected);
            device.runOnMainSync(()->{
                View root=configured.apply(c,new FrameLayout(c));
                assertEquals("M\u1ed1c l\u1ecbch: 09:00 27/12/2026",value(root,R.id.widget_trip_value));
                assertEquals("T\u00ednh l\u00fac 08:00 27/12/2026 (gi\u1edd VN)",value(root,R.id.widget_trip_stamp));
                assertControls(root,"M\u1edf l\u1ecbch");assertRedacted(root);
            });
            TripWidgetStore.remove(c,fakeId);
            Snapshot blank=TripWidgetProvider.projection(c,fakeId,f.now);assertEquals(Kind.SELECT,blank.kind());
            RemoteViews unselected=remote(c,fakeId,blank);
            device.runOnMainSync(()->{
                View root=unselected.apply(c,new FrameLayout(c));
                assertEquals("Ch\u1ecdn chuy\u1ebfn \u0111i tr\u00ean m\u00e1y",value(root,R.id.widget_trip_value));
                assertEquals("Ch\u1ec9 hi\u1ec7n m\u1ed1c gi\u1edd, kh\u00f4ng hi\u1ec7n \u0111\u1ecba \u0111i\u1ec3m.",value(root,R.id.widget_trip_stamp));
                assertControls(root,"Ch\u1ecdn l\u1ecbch");assertRedacted(root);
            });
        }finally{TripWidgetStore.remove(c,fakeId);}
    }
    @Test public void actualProviderPublishesToTemporaryHostIfPlatformAllowsBinding()throws Exception{
        Context c=context();AppWidgetManager manager=AppWidgetManager.getInstance(c);
        ComponentName provider=new ComponentName(c,TripWidgetProvider.class);
        // This is NOT the user's launcher host. Allocate only our synthetic host/widget.
        AppWidgetHost host=new AppWidgetHost(c,1000000000+new Random().nextInt(100000000));
        int widget=host.allocateAppWidgetId();
        try(Fixture f=new Fixture(c,true)){
            boolean permitted=manager.bindAppWidgetIdIfAllowed(widget,provider);
            org.junit.Assume.assumeTrue("Platform denied binding; do not use shell grants or bypass user consent",permitted);
            assertTrue(TripWidgetProvider.validId(c,widget));assertEquals(provider,manager.getAppWidgetInfo(widget).provider);
            AppWidgetHostView[] view={null};device.runOnMainSync(()->{host.startListening();view[0]=host.createView(c,widget,manager.getAppWidgetInfo(widget));});
            TripWidgetProvider.update(c,widget);
            awaitValue(view[0],"Ch\u1ecdn chuy\u1ebfn \u0111i tr\u00ean m\u00e1y");
            assertTrue(TripWidgetProvider.configure(c,widget,f.id));
            java.text.SimpleDateFormat d=new java.text.SimpleDateFormat("dd/MM/yyyy",Locale.ROOT);d.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
            awaitValue(view[0],"M\u1ed1c l\u1ecbch: 09:00 "+d.format(new Date(f.now)));
            device.runOnMainSync(()->{
                assertTrue(value(view[0],R.id.widget_trip_stamp).startsWith("T\u00ednh l\u00fac "));
                assertControls(view[0],"M\u1edf l\u1ecbch");assertRedacted(view[0]);
            });
        }finally{
            TripWidgetStore.remove(c,widget);device.runOnMainSync(host::stopListening);host.deleteAppWidgetId(widget);
        }
    }
    private void awaitValue(View root,String expected){
        long deadline=SystemClock.elapsedRealtime()+10000;boolean[] found={false};
        do{device.runOnMainSync(()->{TextView v=root.findViewById(R.id.widget_trip_value);found[0]=v!=null&&expected.equals(v.getText().toString());});if(found[0])return;SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);
        fail("Actual temporary widget host did not receive expected label: "+expected);
    }
}
