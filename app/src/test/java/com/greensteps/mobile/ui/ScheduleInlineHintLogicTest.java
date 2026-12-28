package com.greensteps.mobile.ui;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ScheduleInlineHintLogicTest {
    private ScheduleHealthLogic.Stop s(String id,int day,String time,String duration,boolean locked,boolean located){
        return new ScheduleHealthLogic.Stop(id,day,id,time,duration,"",located,locked,105,90);
    }
    @Test public void factualGapRequiresKnownEndAndFlexibleLocatedAnchors(){
        var a=s("a",1,"08:00","60",false,true);var b=s("b",1,"11:00","60",false,true);
        var hint=ScheduleInlineHintLogic.choose(Arrays.asList(a,b),1,true);
        assertEquals(ScheduleInlineHintLogic.Kind.GAP,hint.kind());assertEquals(120,hint.minutes());
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(a,b),1,false));
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(s("a",1,"08:00","",false,true),b),1,true));
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(a,s("b",1,"11:00","60",true,true)),1,true));
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(a,s("b",1,"11:00","60",false,false)),1,true));
    }
    @Test public void overlapHigherPriorityAndScopeRespectsDay(){
        var a=s("a",1,"08:00","120",false,true);var b=s("b",1,"09:00","20",true,true);var c=s("c",1,"14:00","20",false,true);
        var hint=ScheduleInlineHintLogic.choose(Arrays.asList(a,b,c),1,false);assertEquals(ScheduleInlineHintLogic.Kind.CHECK_HOURS,hint.kind());
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(a,b,c),0,true));
        assertNull(ScheduleInlineHintLogic.choose(Arrays.asList(a,s("b",2,"09:00","20",false,true)),1,true));
    }
    @Test public void reorderedAndEditedDataRecomputesKeyWithoutMutation(){
        var a=s("a",1,"08:00","60",false,true);var b=s("b",1,"11:00","60",false,true);
        var first=ScheduleInlineHintLogic.choose(Arrays.asList(a,b),1,true);
        var rerender=ScheduleInlineHintLogic.choose(Arrays.asList(a,b),1,true);assertEquals(first.key(),rerender.key());
        var edit=ScheduleInlineHintLogic.choose(Arrays.asList(a,s("b",1,"12:00","60",false,true)),1,true);assertNotEquals(first.key(),edit.key());
        var reorder=ScheduleInlineHintLogic.choose(Arrays.asList(b,a),1,true);assertEquals(ScheduleInlineHintLogic.Kind.CHECK_HOURS,reorder.kind());assertEquals("08:00",a.time());
    }
}