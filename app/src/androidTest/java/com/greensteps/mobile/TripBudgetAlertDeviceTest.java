package com.greensteps.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import com.greensteps.mobile.ui.TripExpensesActivity;
import java.io.File;
import java.util.*;
import java.util.function.Consumer;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripBudgetAlertDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private static final class Fake implements TripBudgetAlerts.StageSink {
        boolean allowed=true; int canceled;
        List<Integer> hits=new ArrayList<>();
        @Override public boolean canNotify(){return allowed;}
        @Override public void notifyCrossing(int value){hits.add(value);}
        @Override public void cancel(String tag){canceled++;}
    }
    private boolean captureMode;
    private Expense expense(String id,long amount){
        Expense e=new Expense();e.id=id;e.title="QA expense";e.category=TripExpenseLedger.CATEGORIES.get(captureMode?Math.floorMod(id.hashCode(),TripExpenseLedger.CATEGORIES.size()):0);
        e.payer=TripExpenseLedger.SELF;e.personal=true;e.amount=amount;e.date=captureMode&&id.hashCode()%2==0?"2026-12-28":"2026-12-27";e.time="09:00";e.shares.add(new Share(TripExpenseLedger.SELF,amount));return e;
    }
    private long mutate(Context c,TripWorkspace ws,String epoch,Consumer<Book> change){
        var old=TripExpenseSqlite.load(c,ws);long before=old.book.actual();change.accept(old.book);
        assertTrue(TripExpenseSqlite.save(c,ws,old.revision,old.book));
        TripBudgetAlerts.committed(c,ws,epoch,old.revision+1,before,old.book.actual());return old.revision+1;
    }
    private View find(View root,String text){
        if(root instanceof TextView&&root.isShown()&&text.equals(((TextView)root).getText().toString()))return root;
        if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),text);if(v!=null)return v;}}
        return null;
    }
    private View waitText(Activity a,String text){
        View[] found={null};long deadline=SystemClock.elapsedRealtime()+10000;
        do{device.runOnMainSync(()->found[0]=find(a.getWindow().getDecorView(),text));if(found[0]!=null)return found[0];SystemClock.sleep(100);}while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError("Missing budget UI: "+text);
    }
    private void close(Activity a){if(a!=null){device.runOnMainSync(a::finish);SystemClock.sleep(250);}}
    @Test public void committedNetCrossingsAndScopedConsentRemainLocal(){
        Context c=device.getTargetContext();org.junit.Assume.assumeTrue(BuildConfig.STAGING&&BuildConfig.LOCAL_DIAGNOSTICS&&!BuildConfig.STAGING_CONFIGURED);
        boolean capture="true".equals(InstrumentationRegistry.getArguments().getString("qaBudgetCapture"));captureMode=capture;SessionManager session=new SessionManager(c);org.junit.Assume.assumeFalse(session.isLoggedIn());org.junit.Assume.assumeTrue(session.getPendingBookingId()==null&&session.getPendingCapability()==null);
        LocalTourDraftStore drafts=new LocalTourDraftStore(c);String id="qa_budget_"+UUID.randomUUID(),account="qa_budget_alternate_"+UUID.randomUUID();Fake sink=new Fake();
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,capture?"\u0110\u00e0 L\u1ea1t \u2022 chuy\u1ebfn m\u1eabu":"QA estimate trip",capture?"\u0110\u00e0 L\u1ea1t":"QA destination",1,1000000,0,List.of(List.of()))));
        Activity a=null;File own=null;
        try{
            TripBudgetAlerts.setStagingFixture(sink);
            Intent intent=TripWorkspace.intent(c,TripExpensesActivity.class,id,true);TripWorkspace ws=TripWorkspace.open(c,intent);assertNotNull(ws);
            String epoch=session.widgetGuestEpoch();TripExpenseSqlite.load(c,ws);own=ws.mediaDirectory("expense-sqlite-v1").getParentFile();
            assertEquals(TripBudgetAlerts.Status.OFF,TripBudgetAlerts.status(c,ws));
            mutate(c,ws,epoch,b->b.addExpense(expense("fixture1",790000)));assertTrue(sink.hits.isEmpty());
            assertTrue(TripBudgetAlerts.enable(c,ws,epoch));assertTrue(sink.hits.isEmpty());
            long r=mutate(c,ws,epoch,b->b.addExpense(expense("fixture2",10000)));assertEquals(List.of(80),sink.hits);
            TripBudgetAlerts.committed(c,ws,epoch,r,790000,800000);assertEquals(List.of(80),sink.hits);
            mutate(c,ws,epoch,b->b.addExpense(expense("fixture3",100000)));assertEquals(List.of(80),sink.hits);
            mutate(c,ws,epoch,b->b.addExpense(expense("fixture4",100000)));assertEquals(List.of(80,100),sink.hits);
            mutate(c,ws,epoch,b->{Refund refund=new Refund();refund.id="fixture_refund";refund.expenseId="fixture1";refund.amount=250000;refund.date="2026-12-28";b.addRefund(refund);});
            assertEquals(List.of(80,100),sink.hits);assertTrue(sink.canceled>0);
            mutate(c,ws,epoch,b->b.addExpense(expense("fixture5",60000)));assertEquals(List.of(80,100,80),sink.hits);
                        var monitor=device.addMonitor(TripExpensesActivity.class.getName(),null,false);
            try{c.startActivity(new Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));a=monitor.waitForActivityWithTimeout(20000);assertNotNull("Expense Activity launch",a);}
            finally{device.removeMonitor(monitor);}
            Activity current=a;View analytics=waitText(a,"Ph\u00e2n t\u00edch");device.runOnMainSync(()->assertTrue(analytics.performClick()));
            waitText(current,"T\u1eaft nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n");assertEquals(List.of(80,100,80),sink.hits);            device.runOnMainSync(()->{
                View chrome=current.findViewById(R.id.tripExpensesChrome);assertNotNull(chrome);
                android.graphics.drawable.Drawable bg=chrome.getBackground();boolean opacity=bg instanceof android.graphics.drawable.ColorDrawable c0&&android.graphics.Color.alpha(c0.getColor())==255
                    ||bg instanceof android.graphics.drawable.GradientDrawable g&&g.getColor()!=null&&android.graphics.Color.alpha(g.getColor().getDefaultColor())==255;
                assertTrue("Opaque header and tabs behind text",opacity);
            });
            if(capture){android.util.Log.i("GreenStepsReview","BUDGET_READY");SystemClock.sleep(3400);
                View chart=waitText(current,"C\u01a1 c\u1ea5u th\u1ef1c chi");
                device.runOnMainSync(()->{View card=(View)chart.getParent();card.requestRectangleOnScreen(new android.graphics.Rect(0,0,card.getWidth(),card.getHeight()),true);});
                SystemClock.sleep(6500);
            }
            close(a);a=null;assertEquals(TripBudgetAlerts.Status.ON,TripBudgetAlerts.status(c,TripWorkspace.open(c,intent)));
            sink.allowed=false;mutate(c,ws,epoch,b->b.addExpense(expense("fixture6",250000)));assertEquals(List.of(80,100,80),sink.hits);
            assertEquals(TripBudgetAlerts.Status.OFF,TripBudgetAlerts.status(c,ws));assertFalse(TripBudgetAlerts.enable(c,ws,epoch));sink.allowed=true;
            assertTrue(TripBudgetAlerts.enable(c,ws,epoch));assertTrue(TripBudgetAlerts.disable(c,ws));assertEquals(TripBudgetAlerts.Status.OFF,TripBudgetAlerts.status(c,ws));
            assertTrue(TripBudgetAlerts.enable(c,ws,epoch));
            session.saveSession("qa_token_"+account,account,"QA", "qa@example.invalid");
            assertEquals(TripBudgetAlerts.Status.OFF,TripBudgetAlerts.status(c,ws));assertFalse(TripBudgetAlerts.enable(c,ws,epoch));
            session.clearSession();assertEquals(TripBudgetAlerts.Status.OFF,TripBudgetAlerts.status(c,TripWorkspace.open(c,intent)));
            assertEquals(List.of(80,100,80),sink.hits);
        }finally{
            close(a);if(session.isLoggedIn()&&account.equals(session.getUserId()))session.clearSession();assertFalse(session.isLoggedIn());assertTrue(c.getSharedPreferences("greensteps_session",Context.MODE_PRIVATE).edit().commit());TripBudgetAlerts.setStagingFixture(null);
            if(own!=null&&own.getParentFile()!=null&&"trip_workspace_v1".equals(own.getParentFile().getName())){
                File dir=new File(own,"expense-sqlite-v1");SQLiteDatabase.deleteDatabase(new File(dir,"ledger.sqlite"));dir.delete();
                File[] files=own.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&(f.getName().matches("budget-alert-[0-9a-f]{64}\\.json(\\.bak|\\.new)?")||f.getName().matches("expense-sqlite-marker-v1\\.json(\\.bak|\\.new)?")))f.delete();own.delete();
            }
            drafts.delete(id);
        }
    }
}