package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.Button;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class TripExpenseCsvDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View root,String value,boolean action,boolean contains){
        if(root instanceof TextView t&&root.isShown()){
            String text=t.getText().toString();
            if((contains?text.contains(value):text.equals(value))&&(!action||root instanceof Button&&root.isClickable()&&root.isEnabled()))return root;
        }
        if(root instanceof ViewGroup g)for(int i=0;i<g.getChildCount();i++){View got=find(g.getChildAt(i),value,action,contains);if(got!=null)return got;}
        return null;
    }
    private View waitText(String value,boolean action,boolean contains){
        View[] found={null};long until=SystemClock.elapsedRealtime()+10000;
        do{device.runOnMainSync(()->{List<View> roots=WindowInspector.getGlobalWindowViews();for(int i=roots.size()-1;i>=0;i--){View v=find(roots.get(i),value,action,contains);if(v!=null){found[0]=v;break;}}});
            if(found[0]!=null)return found[0];SystemClock.sleep(100);
        }while(SystemClock.elapsedRealtime()<until);throw new AssertionError("Missing CSV UI: "+value);
    }
    private void tap(String label){View v=waitText(label,true,false);device.runOnMainSync(()->assertTrue("Action "+label,v.performClick()));device.waitForIdleSync();}
    @Test public void privateAggregatePreviewAndCanceledPickerKeepLedger()throws Exception{
        var c=device.getTargetContext();org.junit.Assume.assumeTrue(c.getPackageName().endsWith(".staging"));org.junit.Assume.assumeFalse(new SessionManager(c).isLoggedIn());
        String id="qa_csv_"+UUID.randomUUID();var drafts=new LocalTourDraftStore(c);
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA_PRIVATE_TRIP","QA_PRIVATE_DEST",1,1000000,0,List.of(List.of()))));
        IntentFilter pick=new IntentFilter(Intent.ACTION_CREATE_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.addDataType("text/csv");
        Instrumentation.ActivityMonitor monitor=device.addMonitor(pick,new Instrumentation.ActivityResult(Activity.RESULT_CANCELED,null),true);
        Activity activity=null;File ownWorkspace=null;
        try{
            Intent intent=TripWorkspace.intent(c,TripExpensesActivity.class,id,true);TripWorkspace ws=TripWorkspace.open(c,intent);assertNotNull(ws);
            var snap=TripExpenseSqlite.load(c,ws);snap.book.addPerson("qa_private_member","QA_PRIVATE_MEMBER");
            Expense e=new Expense();e.id="qa_private_expense";e.title="QA_PRIVATE_TITLE";e.note="QA_PRIVATE_NOTE";e.date="2026-12-27";e.time="09:00";e.category=TripExpenseLedger.CATEGORIES.get(0);
            e.payer=TripExpenseLedger.SELF;e.amount=400000;e.personal=false;e.shares=List.of(new Share(TripExpenseLedger.SELF,200000),new Share("qa_private_member",200000));
            e.orderRef="QA_PRIVATE_ORDER";e.orderStage=OrderStage.FULL;e.orderManuallyConfirmed=true;snap.book.addExpense(e);snap.book.setReceipt(e.id,1,"qa_private_receipt");
            Refund r=new Refund();r.id="qa_refund";r.expenseId=e.id;r.amount=100000;r.date="2026-12-28";snap.book.addRefund(r);
            assertTrue(TripExpenseSqlite.save(c,ws,snap.revision,snap.book));
            long revision=TripExpenseSqlite.load(c,ws).revision;
            File dir=ws.mediaDirectory("expense-sqlite-v1");assertNotNull(dir);ownWorkspace=dir.getParentFile();
            activity=device.startActivitySync(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            tap("Ph\u00e2n t\u00edch");tap("Xu\u1ea5t CSV");waitText("Xem tr\u01b0\u1edbc CSV chi ti\u00eau",false,false);
            View body=waitText("Chi g\u1ed1c: 400.000",false,true);
            device.runOnMainSync(()->{String preview=((TextView)body).getText().toString();assertTrue(preview.contains("300.000"));assertTrue(preview.contains("100.000"));assertFalse(preview.contains("QA_PRIVATE"));assertFalse(preview.contains("qa_private"));});
            assertEquals(0,monitor.getHits());tap("H\u1ee7y");assertEquals(0,monitor.getHits());
            // Explicit positive action invokes the document picker; fixture returns cancellation, not a real URI.
            tap("Xu\u1ea5t CSV");tap("L\u01b0u CSV\u2026");
            long deadline=SystemClock.elapsedRealtime()+5000;while(monitor.getHits()==0&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals(1,monitor.getHits());device.waitForIdleSync();
            byte[] bytes=TripExpenseCsvExport.buildConfirmed(c,ws,revision);
            assertArrayEquals(new byte[]{(byte)0xef,(byte)0xbb,(byte)0xbf},Arrays.copyOf(bytes,3));
            String csv=new String(bytes,StandardCharsets.UTF_8);assertTrue(csv.contains("2026-12-27,"+TripExpenseLedger.CATEGORIES.get(0)+",400000,100000,300000\r\n"));
            assertFalse(csv.contains("QA_PRIVATE"));assertFalse(csv.contains("qa_private"));assertFalse(csv.contains("2026-12-28"));
            var current=TripExpenseSqlite.load(c,ws);assertEquals(revision,current.revision);assertEquals(300000,current.book.actual());
            current.book.addPerson("qa_changed","QA changed");assertTrue(TripExpenseSqlite.save(c,ws,current.revision,current.book));
            try{TripExpenseCsvExport.buildConfirmed(c,ws,revision);fail("Old consent must not export changed revision");}catch(IOException expected){}
        }finally{
            device.removeMonitor(monitor);if(activity!=null){final Activity a=activity;device.runOnMainSync(a::finish);device.waitForIdleSync();}
            if(ownWorkspace!=null&&ownWorkspace.getParentFile()!=null&&"trip_workspace_v1".equals(ownWorkspace.getParentFile().getName())){
                File directory=new File(ownWorkspace,"expense-sqlite-v1");SQLiteDatabase.deleteDatabase(new File(directory,"ledger.sqlite"));directory.delete();
                for(String suffix:List.of("",".bak",".new"))new File(ownWorkspace,"expense-sqlite-marker-v1.json"+suffix).delete();ownWorkspace.delete();
            }
            drafts.delete(id);
        }
    }
    @Test public void explicitMockedSafResultWritesExactPrivateCsv()throws Exception{
        var c=device.getTargetContext();org.junit.Assume.assumeTrue(c.getPackageName().endsWith(".staging"));org.junit.Assume.assumeFalse(new SessionManager(c).isLoggedIn());
        String id="qa_csv_write_"+UUID.randomUUID();var drafts=new LocalTourDraftStore(c);
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA_PRIVATE_TRIP","QA_PRIVATE_DEST",1,1000000,0,List.of(List.of()))));
        File directory=new File(c.getCacheDir(),"qa-csv-fixture");assertTrue(directory.isDirectory()||directory.mkdirs());
        File fixture=new File(directory,"qa_csv_"+UUID.randomUUID()+".csv");assertTrue(fixture.createNewFile());
        android.net.Uri uri=android.provider.DocumentsContract.buildDocumentUri(c.getPackageName()+".qa.csv.documents",fixture.getName());
        assertTrue("Fixture must satisfy real production document URI validation",android.provider.DocumentsContract.isDocumentUri(c,uri));
        IntentFilter pick=new IntentFilter(Intent.ACTION_CREATE_DOCUMENT);pick.addCategory(Intent.CATEGORY_OPENABLE);pick.addDataType("text/csv");
        Intent result=new Intent().setData(uri).addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        Instrumentation.ActivityMonitor monitor=device.addMonitor(pick,new Instrumentation.ActivityResult(Activity.RESULT_OK,result),true);
        Activity activity=null;File ownWorkspace=null;
        try{
            Intent intent=TripWorkspace.intent(c,TripExpensesActivity.class,id,true);TripWorkspace ws=TripWorkspace.open(c,intent);assertNotNull(ws);
            var snap=TripExpenseSqlite.load(c,ws);
            Expense e=new Expense();e.id="qa_private_expense";e.title="QA_PRIVATE_TITLE";e.note="QA_PRIVATE_NOTE";e.date="2026-12-27";e.time="09:00";e.category=TripExpenseLedger.CATEGORIES.get(0);e.payer=TripExpenseLedger.SELF;e.amount=250000;e.personal=true;e.shares=List.of(new Share(TripExpenseLedger.SELF,250000));snap.book.addExpense(e);
            Refund r=new Refund();r.id="qa_refund";r.expenseId=e.id;r.amount=100000;r.date="2026-12-28";snap.book.addRefund(r);
            assertTrue(TripExpenseSqlite.save(c,ws,snap.revision,snap.book));
            long revision=TripExpenseSqlite.load(c,ws).revision;byte[] expected=TripExpenseCsvExport.buildConfirmed(c,ws,revision);
            File dir=ws.mediaDirectory("expense-sqlite-v1");assertNotNull(dir);ownWorkspace=dir.getParentFile();
            activity=device.startActivitySync(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));device.waitForIdleSync();
            tap("Ph\u00e2n t\u00edch");tap("Xu\u1ea5t CSV");waitText("Xem tr\u01b0\u1edbc CSV chi ti\u00eau",false,false);
            assertEquals("No destination writes before consent",0,fixture.length());assertEquals(0,monitor.getHits());
            tap("L\u01b0u CSV\u2026");
            long deadline=SystemClock.elapsedRealtime()+15000;while((monitor.getHits()==0||fixture.length()!=expected.length)&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(100);
            assertEquals("Explicit SAF result delivered once",1,monitor.getHits());
            assertArrayEquals("Actual controller wrote exact UTF-8 CSV",expected,java.nio.file.Files.readAllBytes(fixture.toPath()));
            String csv=new String(expected,StandardCharsets.UTF_8);assertTrue(csv.contains("2026-12-27,"+TripExpenseLedger.CATEGORIES.get(0)+",250000,100000,150000\r\n"));assertFalse(csv.contains("QA_PRIVATE"));assertFalse(csv.contains("qa_private"));
            var current=TripExpenseSqlite.load(c,ws);assertEquals("CSV does not mutate ledger",revision,current.revision);assertEquals(150000,current.book.actual());
        }finally{
            device.removeMonitor(monitor);if(activity!=null){final Activity a=activity;device.runOnMainSync(a::finish);device.waitForIdleSync();}
            assertTrue("Remove only this synthetic CSV fixture",fixture.delete()||!fixture.exists());
            if(ownWorkspace!=null&&ownWorkspace.getParentFile()!=null&&"trip_workspace_v1".equals(ownWorkspace.getParentFile().getName())){
                File sql=new File(ownWorkspace,"expense-sqlite-v1");SQLiteDatabase.deleteDatabase(new File(sql,"ledger.sqlite"));sql.delete();
                for(String suffix:List.of("",".bak",".new"))new File(ownWorkspace,"expense-sqlite-marker-v1.json"+suffix).delete();ownWorkspace.delete();
            }
            drafts.delete(id);
        }
    }

}