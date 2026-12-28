package com.greensteps.mobile.domain;
import org.junit.Test;
import static org.junit.Assert.*;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import com.greensteps.mobile.domain.TripAnalytics.*;

public class TripAnalyticsTest {
    Expense e(String id,long amount,String day,boolean personal){
       Expense e=new Expense();e.id=id;e.title="QA";e.date=day;e.time="09:00";e.category=TripExpenseLedger.CATEGORIES.get(0);e.payer=TripExpenseLedger.SELF;e.amount=amount;e.personal=personal;e.shares.add(new Share(TripExpenseLedger.SELF,amount));return e;
    }
    @Test public void spendingNetAndRecordedDayNotBankingDay(){
        Book b=Book.fresh();b.addExpense(e("a",100,"2026-12-26",true));b.addExpense(e("b",90,"2026-12-27",false));b.addExpense(e("c",500,"2026-12-27",true));b.setExpenseDeleted("c",1,true);
        Refund r=new Refund();r.id="r";r.expenseId="a";r.amount=20;r.date="2026-12-30";b.addRefund(r);
        Spending a=TripAnalytics.spending(b,200);assertEquals(190,a.gross);assertEquals(20,a.refunds);assertEquals(170,a.net);assertEquals(80,a.personal);assertEquals(90,a.group);assertEquals(30,a.remaining());assertEquals(85,a.budgetProgress());assertEquals(Long.valueOf(80),a.days.get("2026-12-26"));assertFalse(a.days.containsKey("2026-12-30"));
    }
    @Test public void budgetUnknownZeroAndOverrun(){
        Book b=Book.fresh();b.addExpense(e("a",300,"2026-12-26",true));
        assertFalse(TripAnalytics.spending(b,-1).budgetKnown());assertEquals(-300,TripAnalytics.spending(b,0).remaining());assertEquals(100,TripAnalytics.spending(b,100).budgetProgress());
    }
    @Test public void scenarioUsesExactInternalFactors(){
        Scenario s=new Scenario();s.put(new Leg("x","Electric",Fuel.ELECTRIC,10_000));s.put(new Leg("y","Petrol",Fuel.PETROL,1_250));assertEquals(11_250,s.metres());assertEquals(1_060,s.grams());assertEquals(Long.valueOf(820),s.gramsByFuel().get(Fuel.ELECTRIC));s.put(new Leg("y","Edited",Fuel.HUMAN,1_250));assertEquals(830,s.grams());s.remove("x");assertEquals(10,s.grams());
    }
    @Test public void parseDistanceAndBounds(){
        assertEquals(12500,TripAnalytics.parseKm("12,5"));assertEquals(1,TripAnalytics.parseKm("0.001"));assertEquals(5000000,TripAnalytics.parseKm("5000"));for(String bad:new String[]{"0","-1","5001","1.0001","NaN","1e2"})try{TripAnalytics.parseKm(bad);fail("invalid "+bad);}catch(IllegalArgumentException expected){}
    }
    @Test public void gramsNoInventedSavings(){
        assertEquals(192,TripAnalytics.grams(new Leg("a","X",Fuel.PETROL,1000)));assertEquals(780,TripAnalytics.grams(new Leg("a","X",Fuel.DIESEL,1000)));assertEquals(82,TripAnalytics.grams(new Leg("a","X",Fuel.ELECTRIC,1000)));assertEquals(8,TripAnalytics.grams(new Leg("a","X",Fuel.HUMAN,1000)));assertEquals("0.082",TripAnalytics.kg(82));
    }
}
