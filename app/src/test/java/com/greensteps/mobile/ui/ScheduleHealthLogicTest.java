package com.greensteps.mobile.ui;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
public class ScheduleHealthLogicTest {
    private ScheduleHealthLogic.Stop s(String id,int day,String time,String duration,String end,boolean loc,boolean locked){
        return new ScheduleHealthLogic.Stop(id,day,id,time,duration,end,loc,locked,105,90);
    }
    private long count(ScheduleHealthLogic.Audit audit,ScheduleHealthLogic.Kind kind){return audit.findings().stream().filter(f->f.kind()==kind).count();}
    @Test public void knownOverlapTouchingIntervalsAndDayScope(){
        var audit=ScheduleHealthLogic.audit(List.of(s("a",1,"08:00","60","",true,false),s("b",1,"08:30","","09:00",true,true),s("c",1,"09:00","30","",true,false),s("d",2,"08:00","240","",true,false)),0);
        assertEquals(1,count(audit,ScheduleHealthLogic.Kind.OVERLAP));assertEquals(1,count(audit,ScheduleHealthLogic.Kind.PROTECTED));
        assertEquals(0,count(ScheduleHealthLogic.audit(List.of(s("a",1,"08:00","60","",true,false),s("b",2,"08:30","60","",true,false)),0),ScheduleHealthLogic.Kind.OVERLAP));
        assertEquals(0,count(ScheduleHealthLogic.audit(List.of(s("a",1,"08:00","60","",true,false),s("b",1,"08:30","120","",true,false)),2),ScheduleHealthLogic.Kind.OVERLAP));
    }
    @Test public void unknownAndMalformedNeverConfirmed(){
        var a=ScheduleHealthLogic.audit(List.of(s("a",1,"8:00","","",true,false),s("b",1,"08:00","60","",true,false),s("c",1,"24:00","20","",false,false),s("d",1,"","0","",true,false),s("e",1,"10:00","60","10:30",true,false)),0);
        assertEquals(0,count(a,ScheduleHealthLogic.Kind.OVERLAP));assertEquals(1,count(a,ScheduleHealthLogic.Kind.SIMULTANEOUS_UNKNOWN));
        assertEquals(1,count(a,ScheduleHealthLogic.Kind.TIME_MISSING));assertEquals(1,count(a,ScheduleHealthLogic.Kind.TIME_INVALID));assertEquals(1,count(a,ScheduleHealthLogic.Kind.LOCATION_MISSING));assertEquals(1,count(a,ScheduleHealthLogic.Kind.DURATION_INVALID));
        assertTrue(a.changes().isEmpty());
    }
    @Test public void flexiblePreviewMovesOnlyRequiredHoursWithKnownDuration(){
        var a=s("a",1,"08:00","120","",true,false);var b=s("b",1,"08:30","30","",true,false);var c=s("c",1,"14:00","30","",true,true);
        var audit=ScheduleHealthLogic.audit(List.of(a,b,c),1);
        assertEquals(ScheduleHealthLogic.Block.NONE,audit.block());assertEquals(1,audit.changes().size());
        assertEquals("b",audit.changes().get(0).id());assertEquals("10:15",audit.changes().get(0).after());assertEquals("08:30",b.time());assertEquals("14:00",c.time());
    }
    @Test public void neverMoveProtectedOrSuggestAcrossUnknownAnchor(){
        var a=ScheduleHealthLogic.audit(List.of(s("a",1,"08:00","30","",true,false),s("fixed",1,"08:30","30","",true,true)),1);
        assertEquals(ScheduleHealthLogic.Block.PROTECTED,a.block());assertTrue(a.changes().isEmpty());
        var b=ScheduleHealthLogic.audit(List.of(s("a",1,"08:00","","",true,false),s("b",1,"08:30","30","",true,false),s("fixed",1,"20:00","30","",true,true)),1);
        assertEquals(ScheduleHealthLogic.Block.PROTECTED,b.block());assertTrue(b.changes().isEmpty());
    }
    @Test public void overflowAndDuplicateIdentityBlocked(){
        var a=ScheduleHealthLogic.audit(List.of(s("a",1,"23:30","90","",true,false)),1);
        assertEquals(1,count(a,ScheduleHealthLogic.Kind.DAY_OVERFLOW));assertEquals(ScheduleHealthLogic.Block.OVERFLOW,a.block());
        var b=ScheduleHealthLogic.audit(List.of(s("a",1,"22:00","","",true,false),s("b",1,"22:15","","",true,false)),1);
        assertEquals(ScheduleHealthLogic.Block.OVERFLOW,b.block());assertTrue(b.changes().isEmpty());
        var c=ScheduleHealthLogic.audit(List.of(s("same",1,"08:00","30","",true,false),s("same",1,"08:10","30","",true,false)),1);
        assertEquals(ScheduleHealthLogic.Block.INVALID_ID,c.block());assertTrue(c.changes().isEmpty());
    }
}