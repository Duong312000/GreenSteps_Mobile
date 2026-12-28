package com.greensteps.mobile.domain;

import org.junit.Test;
import java.util.*;
import com.greensteps.mobile.domain.TripTodayLogic.*;
import com.greensteps.mobile.domain.TripWidgetLogic.*;
import static org.junit.Assert.*;

public class TripWidgetLogicTest {
    private final long day=TripTodayLogic.date("2026-12-27"),now=day+8*3600000;
    Visit visit(String id,int day,String time){return new Visit(id,day,time,"Private place","Private address");}
    Snapshot project(String from,String to,List<Visit> visits,Progress progress,long time,boolean readable){return TripWidgetLogic.project(from,to,2,visits,progress,time,readable);}
    @Test public void nextTimedAcrossDaysAndAbsoluteTime(){
        var s=project("2026-12-27","2026-12-28",List.of(visit("a",1,"09:30"),visit("b",2,"07:00")),new Progress(),now,true);
        assertEquals(Kind.TIMED,s.kind());assertEquals(day+9*3600000+30*60000,s.targetAt());assertEquals(now,s.updatedAt());
        assertFalse(s.toString().contains("Private"));
        assertEquals(Kind.TIMED,project("2026-12-27","2026-12-28",List.of(visit("a",2,"07:00")),new Progress(),now,true).kind());
    }
    @Test public void showOverdueRatherThanQuietlySkipping(){
        var s=project("2026-12-27","2026-12-28",List.of(visit("a",1,"07:30"),visit("b",1,"09:00")),new Progress(),now,true);
        assertEquals(Kind.OVERDUE,s.kind());assertEquals(0,s.targetAt());
    }
    @Test public void completedSkippedAndArrivedAreHonest(){
        Progress p=new Progress();Entry complete=new Entry();complete.status=Status.COMPLETED;p.entries.put("a",complete);
        Entry skip=new Entry();skip.status=Status.SKIPPED;p.entries.put("b",skip);
        List<Visit> visits=List.of(visit("a",1,"06:00"),visit("b",1,"07:00"),visit("c",1,"10:00"));
        assertEquals(day+10*3600000,project("2026-12-27","2026-12-28",visits,p,now,true).targetAt());
        Entry arrived=new Entry();arrived.status=Status.ARRIVED;p.entries.put("c",arrived);
        assertEquals(Kind.IN_PROGRESS,project("2026-12-27","2026-12-28",visits,p,now,true).kind());
        p.finishedAt=now;assertEquals(Kind.FINISHED,project("2026-12-27","2026-12-28",visits,p,now,true).kind());
    }
    @Test public void missingDatesPastAndCorruption(){
        List<Visit> v=List.of(visit("a",1,"99:90"));Progress p=new Progress();
        assertEquals(Kind.UNDATED,project(null,null,v,p,now,true).kind());assertEquals(Kind.INVALID,project("bad","2026-12-28",v,p,now,true).kind());
        assertEquals(Kind.NO_TIME,project("2026-12-27","2026-12-28",v,p,now,true).kind());
        assertEquals(Kind.PAST,project("2026-12-25","2026-12-26",v,p,now,true).kind());
        assertEquals(Kind.UNAVAILABLE,project("2026-12-27","2026-12-28",v,p,now,false).kind());
    }
    @Test public void duplicateStopIdsDoNotTrustCompletedState(){
        Progress p=new Progress();Entry e=new Entry();e.status=Status.COMPLETED;p.entries.put("same",e);
        assertEquals(Kind.TIMED,project("2026-12-27","2026-12-28",List.of(visit("same",1,"09:00"),visit("same",2,"08:00")),p,now,true).kind());
    }
}