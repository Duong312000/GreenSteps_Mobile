package com.greensteps.mobile.domain;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class TripExpenseCsvTest {
    private Expense expense(String id,long amount,String day,int category){
        Expense e=new Expense();e.id=id;e.title="PRIVATE title";e.note="PRIVATE note";e.date=day;e.time="08:00";
        e.category=TripExpenseLedger.CATEGORIES.get(category);e.payer=TripExpenseLedger.SELF;e.personal=true;e.amount=amount;
        e.shares.add(new Share(TripExpenseLedger.SELF,amount));return e;
    }
    @Test public void preciseAggregateByOriginalDateAndCategory(){
        Book b=Book.fresh();b.addExpense(expense("x",100,"2026-12-27",0));b.addExpense(expense("y",200,"2026-12-27",0));b.addExpense(expense("z",400,"2026-12-28",1));b.addExpense(expense("deleted",900,"2026-12-27",0));b.setExpenseDeleted("deleted",1,true);
        Refund r=new Refund();r.id="r";r.expenseId="x";r.amount=30;r.date="2026-12-30";b.addRefund(r);
        Refund v=new Refund();v.id="v";v.expenseId="z";v.amount=20;v.date="2026-12-30";b.addRefund(v);b.voidRefund("v",1);
        var p=TripExpenseCsv.preview(b);assertEquals(2,p.rows().size());assertEquals(700,p.gross());assertEquals(30,p.refunded());assertEquals(670,p.net());
        var row=p.rows().get(0);assertEquals("2026-12-27",row.date());assertEquals(300,row.gross());assertEquals(30,row.refunded());assertEquals(270,row.net());
    }
    @Test public void utf8BomCrlfIntegerAndNoFreeText(){
        Book b=Book.fresh();b.addExpense(expense("privateID",1234567,"2026-12-27",0));
        byte[] bytes=TripExpenseCsv.encode(TripExpenseCsv.preview(b));assertArrayEquals(new byte[]{(byte)0xef,(byte)0xbb,(byte)0xbf},Arrays.copyOf(bytes,3));
        String file=new String(bytes,StandardCharsets.UTF_8);assertTrue(file.startsWith("\uFEFFngay,nhom_chi,gross_vnd,refund_vnd,net_vnd\r\n"));
        assertTrue(file.contains("2026-12-27,"+TripExpenseLedger.CATEGORIES.get(0)+",1234567,0,1234567\r\n"));
        assertFalse(file.contains("PRIVATE"));assertFalse(file.contains("privateID"));assertFalse(file.contains("self"));assertEquals(2,file.split("\r\n").length);
    }
    @Test public void formulaAndCsvEscaping(){
        assertEquals("'=1+1",TripExpenseCsv.textCell("=1+1"));assertEquals("'  @cmd",TripExpenseCsv.textCell("  @cmd"));
        assertEquals("'\tSUM",TripExpenseCsv.textCell("\tSUM"));assertEquals("'\uFEFF-1",TripExpenseCsv.textCell("\uFEFF-1"));
        assertEquals("\"a,b\"",TripExpenseCsv.textCell("a,b"));assertEquals("\"a\"\"b\"",TripExpenseCsv.textCell("a\"b"));
        assertEquals("\"a\nb\"",TripExpenseCsv.textCell("a\nb"));
    }
    @Test public void noEmptyOrForgedRows(){
        try{TripExpenseCsv.encode(TripExpenseCsv.preview(Book.fresh()));fail();}catch(IllegalArgumentException expected){}
        var bad=new TripExpenseCsv.Preview(List.of(new TripExpenseCsv.Row("2026-12-27","=cmd",1,0,1)),1,0,1);
        try{TripExpenseCsv.encode(bad);fail();}catch(IllegalArgumentException expected){}
        var mismatch=new TripExpenseCsv.Preview(List.of(new TripExpenseCsv.Row("2026-12-27",TripExpenseLedger.CATEGORIES.get(0),10,2,8)),10,2,9);
        try{TripExpenseCsv.encode(mismatch);fail();}catch(IllegalArgumentException expected){}
    }
    @Test public void largeExactAmountsRemainIntegerAndRowsBounded(){
        Book b=Book.fresh();b.addExpense(expense("a",TripExpenseLedger.MAX_AMOUNT,"2026-12-27",0));b.addExpense(expense("b",TripExpenseLedger.MAX_AMOUNT,"2026-12-27",0));
        assertTrue(new String(TripExpenseCsv.encode(TripExpenseCsv.preview(b)),StandardCharsets.UTF_8).contains("2000000000000,0,2000000000000"));
        List<TripExpenseCsv.Row> tooMany=new ArrayList<>();for(int i=0;i<=TripExpenseCsv.MAX_ROWS;i++)tooMany.add(new TripExpenseCsv.Row("2026-12-27",TripExpenseLedger.CATEGORIES.get(0),1,0,1));
        try{TripExpenseCsv.encode(new TripExpenseCsv.Preview(tooMany,tooMany.size(),0,tooMany.size()));fail();}catch(IllegalArgumentException expected){}
    }
}