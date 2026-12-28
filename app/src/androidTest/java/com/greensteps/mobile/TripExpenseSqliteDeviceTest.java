package com.greensteps.mobile;

import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripExpenseLedger;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import com.greensteps.mobile.ui.TripExpensesActivity;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripExpenseSqliteDeviceTest {
    private Expense expense(String id,long amount){
        Expense e=new Expense();e.id=id;e.title="QA expense";e.date="2026-12-27";e.time="12:00";
        e.category=TripExpenseLedger.CATEGORIES.get(0);e.payer=TripExpenseLedger.SELF;e.personal=true;e.amount=amount;e.shares.add(new Share(TripExpenseLedger.SELF,amount));
        return e;
    }
    @Test public void migrationCrudReopenIsolationAndStaleRevision(){
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var drafts=new LocalTourDraftStore(c);
        String id="qa_sqlite_"+UUID.randomUUID(),other=id+"_other";
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,"QA SQLite","VN",1,0,0,List.of(List.of()))));
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(other,"QA private","VN",1,0,0,List.of(List.of()))));
        try{
            var intent=TripWorkspace.intent(c,TripExpensesActivity.class,id,true);
            var ws=TripWorkspace.open(c,intent);assertNotNull(ws);
            Book legacy=Book.fresh();legacy.addExpense(expense("legacy",100));legacy.setReceipt("legacy",1,"qa_image");
            assertTrue(ws.write(TripExpenseSqlite.LEGACY,legacy));
            var a=TripExpenseSqlite.load(c,ws);assertEquals(100,a.book.actual());assertEquals("qa_image",a.book.findExpense("legacy").receiptId);
            a.book.addExpense(expense("new_item",200));
            assertTrue(TripExpenseSqlite.save(c,ws,a.revision,a.book));
            assertFalse(TripExpenseSqlite.save(c,ws,a.revision,a.book));
            var b=TripExpenseSqlite.load(c,TripWorkspace.open(c,intent));assertEquals(300,b.book.actual());
            var old=b.book.findExpense("new_item");Expense replacement=expense("new_item",250);
            b.book.editExpense(replacement,old.version);assertTrue(TripExpenseSqlite.save(c,ws,b.revision,b.book));
            var d=TripExpenseSqlite.load(c,ws);assertEquals(350,d.book.actual());d.book.setExpenseDeleted("new_item",d.book.findExpense("new_item").version,true);
            assertTrue(TripExpenseSqlite.save(c,ws,d.revision,d.book));
            var e=TripExpenseSqlite.load(c,ws);assertEquals(100,e.book.actual());assertTrue(e.book.findExpense("new_item").deleted);
            assertEquals(100,ws.read(TripExpenseSqlite.LEGACY,Book.class).actual());
            assertNull(ws.read(TripExpenseSqlite.LEGACY,Book.class).findExpense("new_item"));
            var otherWs=TripWorkspace.open(c,TripWorkspace.intent(c,TripExpensesActivity.class,other,true));
            assertEquals(0,TripExpenseSqlite.load(c,otherWs).book.actual());
            File sql=new File(ws.mediaDirectory("expense-sqlite-v1"),"ledger.sqlite");
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(sql.getAbsolutePath(),null,SQLiteDatabase.OPEN_READONLY);
                Cursor rows=db.rawQuery("SELECT COUNT(*) FROM expenses",null)){assertTrue(rows.moveToFirst());assertEquals(2,rows.getInt(0));}
            // Intentionally damage a dedicated test DB row. Fail closed instead of remigrating stale JSON.
            try(SQLiteDatabase db=SQLiteDatabase.openDatabase(sql.getAbsolutePath(),null,SQLiteDatabase.OPEN_READWRITE)){
                assertEquals(1,db.delete("expenses","id=?",new String[]{"legacy"}));
            }
            try{TripExpenseSqlite.load(c,ws);fail("missing SQL row must fail closed");}catch(IllegalStateException expected){}
            assertEquals(100,ws.read(TripExpenseSqlite.LEGACY,Book.class).actual());
        }finally{drafts.delete(id);drafts.delete(other);}
    }
}