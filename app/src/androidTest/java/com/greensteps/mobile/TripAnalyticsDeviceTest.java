package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripAnalytics;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import com.greensteps.mobile.ui.TripExpensesActivity;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion=29)
public class TripAnalyticsDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View root,String value,boolean hint){
        if(root instanceof TextView && root.isShown()){
            CharSequence candidate=hint&&root instanceof EditText?((EditText)root).getHint():hint?null:((TextView)root).getText();
            if(candidate!=null&&candidate.toString().equals(value))return root;
        }
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View child=find(g.getChildAt(i),value,hint);if(child!=null)return child;}}
        return null;
    }
    private View waitText(Activity a,String value,boolean hint,boolean dialog){
        View[] found={null};long until=SystemClock.elapsedRealtime()+10000;
        do{
            device.runOnMainSync(()->{
                if(dialog){
                    List<View> roots=WindowInspector.getGlobalWindowViews();
                    for(int i=roots.size()-1;i>=0;i--){View root=roots.get(i);if(root==a.getWindow().getDecorView())continue;View v=find(root,value,hint);if(v!=null){found[0]=v;break;}}
                }else found[0]=find(a.getWindow().getDecorView(),value,hint);
            });
            if(found[0]!=null)return found[0];SystemClock.sleep(120);
        }while(SystemClock.elapsedRealtime()<until);
        throw new AssertionError("Analytics UI missing: "+value);
    }
    private void tap(Activity a,String label,boolean dialog){
        View v=waitText(a,label,false,dialog);
        device.runOnMainSync(()->{assertTrue(v.isEnabled());v.requestRectangleOnScreen(new android.graphics.Rect(0,0,v.getWidth(),v.getHeight()));assertTrue("Click "+label,v.performClick());});
        SystemClock.sleep(150);
    }
    private void fill(Activity a,String hint,String value){
        View v=waitText(a,hint,true,true);
        device.runOnMainSync(()->{assertTrue(v instanceof EditText);((EditText)v).setText(value);});
    }
    private void row(Activity a,String label,String value){
        View v=waitText(a,label,false,false);
        device.runOnMainSync(()->{
            assertTrue(v.getParent() instanceof ViewGroup);ViewGroup r=(ViewGroup)v.getParent();
            boolean present=false;for(int i=0;i<r.getChildCount();i++)if(r.getChildAt(i) instanceof TextView&&value.equals(((TextView)r.getChildAt(i)).getText().toString()))present=true;
            assertTrue("Wrong row value: "+label+" expected "+value,present);
        });
    }
    private Activity open(Intent intent){var monitor=device.addMonitor(TripExpensesActivity.class.getName(),null,false);try{device.getTargetContext().startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));Activity a=monitor.waitForActivityWithTimeout(20000);assertNotNull("Expense Activity launch",a);return a;}finally{device.removeMonitor(monitor);}}
    private void close(Activity a){if(a!=null){device.runOnMainSync(a::finish);SystemClock.sleep(250);}}
    private String money(long amount){return java.text.NumberFormat.getIntegerInstance(new Locale("vi","VN")).format(amount)+" đ";}
    @Test public void analyticsTabReadsSqliteAndStoresPrivateScenarioSeparately(){
        var c=device.getTargetContext();org.junit.Assume.assumeTrue("Staging build only",c.getPackageName().endsWith(".staging"));
        org.junit.Assume.assumeFalse("Guest QA device only",new SessionManager(c).isLoggedIn());
        var drafts=new LocalTourDraftStore(c);String id="qa_analytics_"+UUID.randomUUID();
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA analytics","VN",1,1000000,0,List.of(List.of()))));
        Activity a=null;TripWorkspace ws=null;File ownWorkspace=null;
        try{
            Intent intent=TripWorkspace.intent(c,TripExpensesActivity.class,id,true);ws=TripWorkspace.open(c,intent);assertNotNull(ws);
            var state=TripExpenseSqlite.load(c,ws);Expense e=new Expense();e.id="qa_expense";e.title="QA fixture";
            e.category=TripExpenseLedger.CATEGORIES.get(0);e.payer=TripExpenseLedger.SELF;e.personal=true;e.amount=400000;e.date="2026-12-27";e.time="09:00";
            e.shares.add(new Share(TripExpenseLedger.SELF,e.amount));state.book.addExpense(e);
            Refund r=new Refund();r.id="qa_refund";r.expenseId=e.id;r.amount=100000;r.date="2026-12-28";state.book.addRefund(r);
            assertTrue(TripExpenseSqlite.save(c,ws,state.revision,state.book));long revision=TripExpenseSqlite.load(c,ws).revision;
            File sqlDir=ws.mediaDirectory("expense-sqlite-v1");assertNotNull(sqlDir);ownWorkspace=sqlDir.getParentFile();
            a=open(intent);tap(a,"Phân tích",false);waitText(a,"Chi tiêu và ngân sách",false,false);
            row(a,"Ngân sách dự kiến",money(1000000));row(a,"Thực chi ròng",money(300000));row(a,"Đã ghi hoàn",money(100000));
            waitText(a,"Ước tính CO₂e vận chuyển",false,false);waitText(a,TripAnalytics.SOURCE,false,false);
            tap(a,"+ Nhập chặng ước tính",false);fill(a,"Tên chặng","QA estimate");fill(a,"Khoảng cách km (ví dụ 12,5)","10");
            tap(a,"Lưu",true);
            row(a,"Tổng CO₂e ước tính","1.920 kg");waitText(a,"QA estimate",false,false);
            close(a);a=null;
            var stored=ws.read("trip-carbon-scenario-v1",TripAnalytics.Scenario.class);assertNotNull(stored);assertEquals(1920,stored.grams());
            var ledger=TripExpenseSqlite.load(c,ws);assertEquals(revision,ledger.revision);assertEquals(300000,ledger.book.actual());
            a=open(intent);tap(a,"Phân tích",false);row(a,"Tổng CO₂e ước tính","1.920 kg");row(a,"Thực chi ròng",money(300000));
        }finally{
            close(a);
            // Remove only files belonging to this newly generated synthetic test workspace.
            if(ownWorkspace!=null&&ownWorkspace.getParentFile()!=null&&"trip_workspace_v1".equals(ownWorkspace.getParentFile().getName())){
                File directory=new File(ownWorkspace,"expense-sqlite-v1");SQLiteDatabase.deleteDatabase(new File(directory,"ledger.sqlite"));directory.delete();
                for(String name:List.of("expense-sqlite-marker-v1.json","trip-carbon-scenario-v1.json"))
                    for(String suffix:List.of("",".bak",".new"))new File(ownWorkspace,name+suffix).delete();
                ownWorkspace.delete();
            }
            drafts.delete(id);
        }
    }
}
