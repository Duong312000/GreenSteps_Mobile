package com.greensteps.mobile.domain;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import com.greensteps.mobile.data.model.ProviderModels.Order;
import com.greensteps.mobile.domain.ProviderQueueRules.Kind;

public class ProviderQueueRulesTest {
    private Order row(String id,String name,String date,Boolean a,Boolean b,Boolean c){Order o=new Order();o.id=id;o.serviceName=name;o.bookingDate=date;o.canAccept=a;o.canCheckIn=b;o.canComplete=c;return o;}
    @Test public void countsOnlyUniqueServerFlagsNeverInferFromStatus(){
        Order accept=row("a","Stay","2030-01-03",true,false,null);
        Order check=row("b","Stay","2030-01-04",false,true,false);
        Order complete=row("c","Tour","2030-01-02",null,false,true);
        Order neutral=row("n","Stay",null,null,false,false);neutral.status="deposit";neutral.bookingStatus="accepted";
        Order invalid=row("m","Tour","2030-01-01",true,true,false);
        var v=ProviderQueueRules.analyze(Arrays.asList(accept,check,complete,neutral,invalid,accept,null),null,Kind.NONE,false);
        assertEquals(5,v.loaded);assertEquals(5,v.matching);assertEquals(1,v.accept);assertEquals(1,v.checkIn);assertEquals(1,v.complete);assertEquals(1,v.conflicts);assertEquals(3,v.actionable());
        assertEquals(Kind.NONE,ProviderQueueRules.classify(neutral));assertEquals(Kind.CONTRADICTORY,ProviderQueueRules.classify(invalid));assertFalse(ProviderQueueRules.allows(invalid,"accept"));assertFalse(ProviderQueueRules.allows(invalid,"checkin"));
    }
    @Test public void queueDatesEarliestFirstUnknownLastAndStableIdTie(){
        var unknown=row("z","Stay","2030-02-30",true,null,null);var a=row("a","Stay","2030-01-01",true,null,null);
        var b=row("b","Stay","2030-01-01",true,null,null);var future=row("f","Stay","2030-01-09",true,null,null);
        var input=Arrays.asList(future,unknown,b,a);
        var v=ProviderQueueRules.analyze(input,"stay",Kind.ACCEPT,false);
        assertEquals(Arrays.asList(a,b,future,unknown),v.rows);
        assertEquals(input,ProviderQueueRules.analyze(input,"",Kind.NONE,false).rows);
    }
    @Test public void searchAndSpecificQueueFilterCountsRemainForLoadedMatchingRows(){
        var a=row("a","Hotel","2030-01-01",true,false,false);var b=row("b","Hotel","2030-01-02",false,true,false);
        var c=row("c","Tour","2030-01-01",false,false,true);var d=row("d","Hotel","2030-01-01",true,false,true);
        var v=ProviderQueueRules.analyze(Arrays.asList(a,b,c,d),"HoTeL",Kind.CHECK_IN,false);
        assertEquals(4,v.loaded);assertEquals(3,v.matching);assertEquals(1,v.accept);assertEquals(1,v.checkIn);assertEquals(0,v.complete);assertEquals(1,v.conflicts);assertEquals(Collections.singletonList(b),v.rows);
        assertEquals(Arrays.asList(a,c,b),ProviderQueueRules.analyze(Arrays.asList(a,b,c,d),"",Kind.NONE,true).rows);
    }
}
