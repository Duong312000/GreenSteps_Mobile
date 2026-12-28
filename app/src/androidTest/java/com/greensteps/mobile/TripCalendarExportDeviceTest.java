package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.core.content.FileProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import com.greensteps.mobile.util.TripCalendarExporter;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripCalendarExportDeviceTest {
    private FullApiModels.SaveItineraryRequest fixture(String id){
        List<Map<String,Object>> day1=List.of(
                Map.of("name","Hồ Xuân Hương","time","08:30","address","Đà Lạt","note","PRIVATE_QA_NOTE","cost",87654321,"evoucherCode","PRIVATE_QA_VOUCHER"),
                Map.of("name","Chưa có giờ","time","","address","Không xuất địa chỉ này"));
        List<Map<String,Object>> day2=List.of(Map.of("name","Điểm đêm","time","00:15","address","Lâm Đồng"));
        var draft=new FullApiModels.SaveItineraryRequest(id,"Chuyến thử lịch","Đà Lạt",2,87654321,0,List.of(day1,day2));
        draft.startDate="2028-02-28";draft.endDate="2028-02-29";return draft;
    }

    @Test public void createsPortablePrivateSnapshotAndOnlyReadGrant()throws Exception{
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var store=new LocalTourDraftStore(c);String id="qa_ics_"+UUID.randomUUID();File file=null;
        assertTrue(store.save(fixture(id)));
        try{
            TripWorkspace ws=TripWorkspace.open(c,TripWorkspace.intent(c,TripOverviewActivity.class,id,true));assertNotNull(ws);
            var preview=TripCalendarExporter.preview(ws);
            assertEquals(2,preview.events().size());assertEquals(1,preview.skipped());
            file=TripCalendarExporter.create(c,ws,preview);
            assertTrue(file.isFile());assertTrue(file.getName().endsWith(".ics"));
            assertEquals(new File(c.getCacheDir(),"trip_exports").getCanonicalFile(),file.getCanonicalFile().getParentFile());
            Intent share=TripCalendarExporter.shareIntent(c,file);
            assertEquals(Intent.ACTION_SEND,share.getAction());assertEquals("text/calendar",share.getType());
            assertTrue((share.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0);
            assertEquals(0,share.getFlags()&Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            assertEquals(0,share.getFlags()&Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            var uri=share.getClipData().getItemAt(0).getUri();
            assertEquals("content",uri.getScheme());assertEquals(c.getPackageName()+".trip.exports",uri.getAuthority());
            var provider=c.getPackageManager().resolveContentProvider(uri.getAuthority(),0);
            assertNotNull(provider);assertFalse(provider.exported);assertTrue(provider.grantUriPermissions);
            String raw;
            try(InputStream in=c.getContentResolver().openInputStream(uri);ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                assertNotNull(in);byte[] buffer=new byte[4096];int n;while((n=in.read(buffer))!=-1)bytes.write(buffer,0,n);
                raw=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
            }
            String content=raw.replace("\r\n ","");
            assertTrue(content.startsWith("BEGIN:VCALENDAR\r\n"));
            assertTrue(content.endsWith("END:VCALENDAR\r\n"));
            assertTrue(content.contains("DTSTART:20280228T013000Z"));
            assertTrue(content.contains("DTSTART:20280228T171500Z"));
            assertTrue(content.contains("Hồ Xuân Hương"));assertTrue(content.contains("LOCATION:Đà Lạt"));
            assertFalse(content.contains("Không xuất địa chỉ này"));
            assertFalse(content.contains("PRIVATE_QA_NOTE"));assertFalse(content.contains("PRIVATE_QA_VOUCHER"));assertFalse(content.contains("87654321"));
            assertFalse(content.contains(id));assertFalse(content.contains("DTEND:"));assertFalse(content.contains("DURATION:"));
            for(String line:raw.split("\r\n"))assertTrue(line.getBytes(StandardCharsets.UTF_8).length<=75);
            try{FileProvider.getUriForFile(c,uri.getAuthority(),new File(c.getCacheDir(),"unrelated-"+UUID.randomUUID()+".dat"));fail("Unrelated cache path must be blocked");}
            catch(IllegalArgumentException expected){}
            assertTrue(store.delete(id));assertFalse(ws.isCurrent(c));
            try{TripCalendarExporter.create(c,ws,preview);fail("Deleted workspace cannot export");}catch(IOException expected){}
        }finally{TripCalendarExporter.discard(c,file);store.delete(id);}
    }

    private View find(View root,String exact){
        if(root instanceof TextView&&exact.contentEquals(((TextView)root).getText()))return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View result=find(((ViewGroup)root).getChildAt(i),exact);if(result!=null)return result;
        }
        return null;
    }
    // Tap only local controls; cancel preview without creating or sharing a file.
    @Test public void localOverviewOffersExportAndConsentCanBeCancelled(){
        var device=InstrumentationRegistry.getInstrumentation();var c=device.getTargetContext();
        var store=new LocalTourDraftStore(c);String id="qa_ics_ui_"+UUID.randomUUID();assertTrue(store.save(fixture(id)));
        Activity activity=null;
        try{
            activity=device.startActivitySync(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            final Activity screen=activity;device.waitForIdleSync();
            device.runOnMainSync(()->{
                View button=find(screen.getWindow().getDecorView(),"Xuất lịch (.ics)");
                assertNotNull(button);assertTrue(button.isEnabled());assertTrue(button.performClick());
            });
            device.waitForIdleSync();
            device.runOnMainSync(()->{
                View cancel=null;
                for(View window:WindowInspector.getGlobalWindowViews()){
                    if(find(window,"Xuất lịch sang ứng dụng lịch")!=null){cancel=window.findViewById(android.R.id.button2);break;}
                }
                assertNotNull("Consent dialog must be visible",cancel);assertTrue(cancel.performClick());
            });
            device.waitForIdleSync();
            device.runOnMainSync(()->{
                assertFalse(screen.isFinishing());
                for(View window:WindowInspector.getGlobalWindowViews())assertNull(find(window,"Xuất lịch sang ứng dụng lịch"));
            });
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            store.delete(id);
        }
    }
}