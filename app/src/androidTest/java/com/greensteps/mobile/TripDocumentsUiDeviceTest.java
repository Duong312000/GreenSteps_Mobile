package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import com.greensteps.mobile.ui.TripDocumentsActivity;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Local controls only. Never invokes SAF, opens a real document, or launches a viewer. */
@RunWith(AndroidJUnit4.class)
public class TripDocumentsUiDeviceTest {
    private static View find(View root,Predicate<View> predicate){
        if(predicate.test(root))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View found=find(((ViewGroup)root).getChildAt(i),predicate);if(found!=null)return found;
        }
        return null;
    }
    private static Predicate<View> text(String value,boolean exact){
        return v->v instanceof TextView&&(exact?value.contentEquals(((TextView)v).getText()):((TextView)v).getText().toString().contains(value));
    }
    private static Predicate<View> description(String value){return v->value.contentEquals(v.getContentDescription()==null?"":v.getContentDescription());}
    private static View await(Instrumentation inst,Activity a,Predicate<View> predicate,String label){
        AtomicReference<View> found=new AtomicReference<>();long end=SystemClock.uptimeMillis()+10000;
        while(SystemClock.uptimeMillis()<end){
            inst.runOnMainSync(()->found.set(find(a.getWindow().getDecorView(),predicate)));
            if(found.get()!=null)return found.get();
            SystemClock.sleep(60);
        }
        throw new AssertionError("Missing local UI: "+label);
    }
    private static void tap(Instrumentation inst,View v){
        inst.runOnMainSync(()->{assertTrue(v.isEnabled());assertTrue(v.performClick());});
        inst.waitForIdleSync();
    }
    private static View dialogButton(Instrumentation inst,int buttonId){
        AtomicReference<View> result=new AtomicReference<>();long end=SystemClock.uptimeMillis()+5000;
        while(SystemClock.uptimeMillis()<end){
            inst.runOnMainSync(()->{
                for(View window:WindowInspector.getGlobalWindowViews()){
                    if(find(window,text("Xóa tài liệu này?",true))!=null){
                        View button=window.findViewById(buttonId);if(button!=null){result.set(button);break;}
                    }
                }
            });
            if(result.get()!=null)return result.get();SystemClock.sleep(60);
        }
        throw new AssertionError("Delete must show an explicit confirmation dialog");
    }
    @Test public void overviewNavigatesToPrivateDocumentsAndDeleteRequiresConfirmation() throws Exception {
        var inst=InstrumentationRegistry.getInstrumentation();var c=inst.getTargetContext();var drafts=new LocalTourDraftStore(c);
        String id="qa_docs_ui_"+UUID.randomUUID();
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA documents local","VN",1,0,0,List.of(List.of()))));
        TripDocumentStore store=null;TripDocumentStore.Entry first=null,second=null;
        Activity overview=null,documents=null;Instrumentation.ActivityMonitor monitor=null;
        try{
            var workspace=TripWorkspace.open(c,TripWorkspace.intent(c,TripDocumentsActivity.class,id,true));assertNotNull(workspace);
            store=new TripDocumentStore(c,workspace);
            byte[] synthetic=("%PDF-1.4\n%"+"x".repeat(2048)+"\n%%EOF").getBytes(StandardCharsets.US_ASCII);
            first=store.add(new ByteArrayInputStream(synthetic),"QA remove.pdf","application/pdf",()->true);
            second=store.add(new ByteArrayInputStream(synthetic),"QA keep.pdf","application/pdf",()->true);
            overview=inst.startActivitySync(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            inst.waitForIdleSync();
            monitor=inst.addMonitor(TripDocumentsActivity.class.getName(),null,false);
            tap(inst,await(inst,overview,text("Tài liệu chuyến đi",true),"overview document action"));
            documents=inst.waitForMonitorWithTimeout(monitor,10000);
            assertNotNull("Overview action must navigate to TripDocumentsActivity",documents);
            assertTrue(documents instanceof TripDocumentsActivity);
            await(inst,documents,text("Chỉ lưu trên thiết bị này",false),"local-only notice");
            await(inst,documents,text("Bạn đồng hành không xem được",false),"private collaboration notice");
            await(inst,documents,text("QA remove.pdf",true),"fixture filename");
            await(inst,documents,text("PDF • 2 KB",false),"type and size");
            await(inst,documents,text("2/12 tài liệu",false),"bounded count");
            await(inst,documents,text("Thêm tài liệu",true),"explicit import action");
            await(inst,documents,description("Mở QA remove.pdf"),"explicit open action");
            tap(inst,await(inst,documents,description("Xóa QA remove.pdf"),"first delete action"));
            tap(inst,dialogButton(inst,android.R.id.button2));
            await(inst,documents,text("QA remove.pdf",true),"cancellation keeps UI row");
            assertEquals("Cancel must not delete",2,store.list(()->true).size());
            tap(inst,await(inst,documents,description("Xóa QA remove.pdf"),"reopen delete action"));
            tap(inst,dialogButton(inst,android.R.id.button1));
            await(inst,documents,text("1/12 tài liệu",false),"only one remaining document");
            await(inst,documents,text("QA keep.pdf",true),"other document retained");
            List<TripDocumentStore.Entry> remaining=store.list(()->true);
            assertEquals(1,remaining.size());assertEquals(second.id,remaining.get(0).id);
            final Activity screen=documents;
            inst.runOnMainSync(()->assertNull(find(screen.getWindow().getDecorView(),text("QA remove.pdf",true))));
        }finally{
            if(monitor!=null)inst.removeMonitor(monitor);
            if(documents!=null){final Activity a=documents;inst.runOnMainSync(a::finish);}
            if(overview!=null){final Activity a=overview;inst.runOnMainSync(a::finish);}
            inst.waitForIdleSync();
            if(store!=null){
                if(first!=null)try{store.remove(first.id,()->true);}catch(IOException ignored){}
                if(second!=null)try{store.remove(second.id,()->true);}catch(IOException ignored){}
            }
            drafts.delete(id);
        }
    }
}
