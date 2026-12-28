package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripDocumentsActivity;
import com.greensteps.mobile.ui.TripExternalBookingsActivity;
import com.greensteps.mobile.domain.TripExternalBooking;
import com.greensteps.mobile.domain.TripExternalBooking.Record;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripExternalBookingsUiDeviceTest {
    private static View find(View root,Predicate<View> p){
        if(p.test(root))return root;if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View f=find(((ViewGroup)root).getChildAt(i),p);if(f!=null)return f;
        }return null;
    }
    private static Predicate<View> text(String s,boolean exact){return v->v instanceof TextView&&(exact?s.contentEquals(((TextView)v).getText()):((TextView)v).getText().toString().contains(s));}
    private static Predicate<View> desc(String s){return v->v.getContentDescription()!=null&&s.contentEquals(v.getContentDescription());}
    private static Predicate<View> hint(String s){return v->v instanceof EditText&&s.contentEquals(((EditText)v).getHint());}
    private static View await(Instrumentation inst,Activity a,Predicate<View> p){
        AtomicReference<View> f=new AtomicReference<>();long deadline=SystemClock.uptimeMillis()+10000;
        while(SystemClock.uptimeMillis()<deadline){inst.runOnMainSync(()->f.set(find(a.getWindow().getDecorView(),p)));if(f.get()!=null)return f.get();SystemClock.sleep(60);}
        throw new AssertionError("Local screen control not found");
    }
    private static View dialog(Instrumentation inst,String title,Predicate<View> p){
        AtomicReference<View> f=new AtomicReference<>();long deadline=SystemClock.uptimeMillis()+5000;
        while(SystemClock.uptimeMillis()<deadline){
            inst.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews())if(find(root,text(title,true))!=null){View v=find(root,p);if(v!=null){f.set(v);break;}}});
            if(f.get()!=null)return f.get();SystemClock.sleep(60);
        }throw new AssertionError("Expected dialog control: "+title);
    }
    private static void click(Instrumentation inst,View v){inst.runOnMainSync(()->{assertTrue(v.isEnabled());assertTrue(v.performClick());});inst.waitForIdleSync();}
    private static void set(Instrumentation inst,View v,String s){inst.runOnMainSync(()->((EditText)v).setText(s));}
    @Test public void privateManualRecordCanAddEditRevealAndDeleteWithoutOfficialOrder() throws Exception {
        var inst=InstrumentationRegistry.getInstrumentation();var c=inst.getTargetContext();var drafts=new LocalTourDraftStore(c);
        String id="qa_external_ui_"+UUID.randomUUID();String other=id+"_other";
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA external trip","VN",1,0,0,List.of(List.of()))));
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(other,"QA other trip","VN",1,0,0,List.of(List.of()))));
        Activity docs=null,screen=null;Instrumentation.ActivityMonitor monitor=null;TripExternalBookingStore store=null;
        try{
            var w=TripWorkspace.open(c,TripWorkspace.intent(c,TripExternalBookingsActivity.class,id,true));
            var otherW=TripWorkspace.open(c,TripWorkspace.intent(c,TripExternalBookingsActivity.class,other,true));assertNotNull(w);assertNotNull(otherW);
            store=new TripExternalBookingStore(c,w);var otherStore=new TripExternalBookingStore(c,otherW);
            docs=inst.startActivitySync(TripWorkspace.intent(c,TripDocumentsActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));inst.waitForIdleSync();
            await(inst,docs,text("0/12 tài liệu",false));monitor=inst.addMonitor(TripExternalBookingsActivity.class.getName(),null,false);
            click(inst,await(inst,docs,text("Đặt chỗ bên ngoài",true)));screen=inst.waitForMonitorWithTimeout(monitor,10000);assertNotNull(screen);
            await(inst,screen,text("Không phải đơn GreenSteps",false));await(inst,screen,text("Riêng bạn trên thiết bị này",false));await(inst,screen,text("0/25 mục",false));
            click(inst,await(inst,screen,text("Thêm đặt chỗ",true)));
            String addTitle="Thêm đặt chỗ bên ngoài";
            set(inst,dialog(inst,addTitle,hint("Tên đặt chỗ (bắt buộc)")),"QA manual booking");
            set(inst,dialog(inst,addTitle,hint("Nhà cung cấp (nếu biết)")),"QA provider");
            View ref=dialog(inst,addTitle,hint("Mã đặt chỗ (không bắt buộc)"));set(inst,ref,"QA-REF-ONLY");
            inst.runOnMainSync(()->assertTrue(((EditText)ref).getTransformationMethod() instanceof android.text.method.PasswordTransformationMethod));
            click(inst,dialog(inst,addTitle,v->v.getId()==android.R.id.button1));
            await(inst,screen,text("QA manual booking",true));await(inst,screen,text("Ngày chưa xác định",false));await(inst,screen,text("Giờ chưa xác định",false));
            await(inst,screen,text("Mã đặt chỗ: ••••••",true));
            final Activity a=screen;inst.runOnMainSync(()->assertNull(find(a.getWindow().getDecorView(),text("QA-REF-ONLY",false))));
            assertEquals(1,store.list(()->true).size());assertTrue(otherStore.list(()->true).isEmpty());
            click(inst,await(inst,screen,desc("Hiện mã QA manual booking")));await(inst,screen,text("Mã đặt chỗ: QA-REF-ONLY",true));
            click(inst,await(inst,screen,desc("Ẩn mã QA manual booking")));await(inst,screen,text("Mã đặt chỗ: ••••••",true));
            click(inst,await(inst,screen,desc("Sửa QA manual booking")));
            String editTitle="Sửa đặt chỗ bên ngoài";
            set(inst,dialog(inst,editTitle,hint("Tên đặt chỗ (bắt buộc)")),"QA edited booking");
            click(inst,dialog(inst,editTitle,v->v.getId()==android.R.id.button1));await(inst,screen,text("QA edited booking",true));
            assertEquals("QA-REF-ONLY",store.list(()->true).get(0).reference);
            click(inst,await(inst,screen,desc("Xóa QA edited booking")));click(inst,dialog(inst,"Xóa đặt chỗ tự nhập?",v->v.getId()==android.R.id.button2));
            assertEquals(1,store.list(()->true).size());click(inst,await(inst,screen,desc("Xóa QA edited booking")));
            click(inst,dialog(inst,"Xóa đặt chỗ tự nhập?",v->v.getId()==android.R.id.button1));await(inst,screen,text("0/25 mục",false));assertTrue(store.list(()->true).isEmpty());
        }finally{
            if(monitor!=null)inst.removeMonitor(monitor);
            if(screen!=null){final Activity a=screen;inst.runOnMainSync(a::finish);}
            if(docs!=null){final Activity a=docs;inst.runOnMainSync(a::finish);}
            inst.waitForIdleSync();
            if(store!=null)try{for(Record r:store.list(()->true))store.remove(r.id,r.updatedAt,()->true);}catch(IOException ignored){}
            drafts.delete(id);drafts.delete(other);
        }
    }
}
