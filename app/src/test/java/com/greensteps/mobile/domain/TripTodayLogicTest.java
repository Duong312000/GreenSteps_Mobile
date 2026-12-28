package com.greensteps.mobile.domain;

import com.greensteps.mobile.domain.TripTodayLogic.*;
import java.util.Arrays;
import java.util.List;
import java.util.TimeZone;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.greensteps.mobile.domain.TripTodayLogic.*;

public class TripTodayLogicTest {
    private static Visit stop(String id,int day,String time){return new Visit(id,day,time,"Điểm "+id,"Địa chỉ");}
    private static long at(String date,int hour,int minute){return TripTodayLogic.date(date)+hour*3600000L+minute*60000L;}
    private static VisitRow track(String id){return new VisitRow(stop(id,1,"08:00"),true);}
    @Test public void dateWindowUsesVietnamNotPhoneTimezone(){
        TimeZone previous=TimeZone.getDefault();
        try{
            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            long midnightVietnam=at("2026-12-27",0,1);
            Window w=window("2026-12-26","2026-12-28",3,List.of(stop("a",1,"8:00")),midnightVietnam);
            assertEquals(Relative.TODAY,w.relation());assertEquals(2,w.recommendedDay());assertEquals("Ngày 2 · 27/12/2026",dayLabel(w,2));
        }finally{TimeZone.setDefault(previous);}
    }
    @Test public void beforeDuringAfterAndBlankDays(){
        List<Visit> visits=List.of(stop("a",1,"08:00"),stop("b",3,"09:00"));
        Window before=window("2026-12-27","2026-12-30",4,visits,at("2026-12-26",23,59));
        Window today=window("2026-12-27","2026-12-30",4,visits,at("2026-12-28",2,0));
        Window after=window("2026-12-27","2026-12-30",4,visits,at("2026-12-31",0,0));
        assertEquals(Relative.BEFORE,before.relation());assertEquals(1,before.recommendedDay());
        assertEquals(Relative.TODAY,today.relation());assertEquals(2,today.recommendedDay());assertTrue(rows(visits,2).isEmpty());
        assertEquals(Relative.AFTER,after.relation());assertEquals(4,after.recommendedDay());assertTrue(rows(visits,4).isEmpty());
    }
    @Test public void missingDatesDoNotGuessSelectedDayOrLabels(){
        Window w=window(null,null,5,List.of(stop("a",3,"08:00")),at("2026-12-28",12,0));
        assertEquals(Relative.UNDATED,w.relation());assertEquals(1,w.recommendedDay());assertEquals(5,w.days());assertNull(dayDate(w,1));assertEquals("Ngày 1",dayLabel(w,1));
        assertEquals(Relative.UNDATED,window("2026-12-27",null,2,List.of(),at("2026-12-27",12,0)).relation());
    }
    @Test public void invalidDatesAndMismatchedSpanNeverFakeCalendar(){
        assertNull(date("2026-02-30"));assertNull(date("2026-12"));
        assertEquals(Relative.INVALID,window("2026-02-30","2026-03-03",2,List.of(),at("2026-03-01",1,0)).relation());
        Window w=window("2026-12-28","2026-12-27",2,List.of(),at("2026-12-27",10,0));assertEquals(Relative.INVALID,w.relation());assertNull(dayDate(w,1));
        assertEquals(Relative.INVALID,window("2026-12-27","2026-12-28",3,List.of(),at("2026-12-27",10,0)).relation());
        assertEquals(date("2026-12-27"),date("27/12/2026"));
    }
    @Test public void stableTimeOrderingAndOverdueDoesNotSkip(){
        List<Visit> stops=List.of(stop("unknown",1,"25:00"),stop("later",1,"11:00"),stop("early",1,"8:05"),stop("tie",1,"08:05"));
        List<VisitRow> rows=rows(stops,1);assertEquals("early",rows.get(0).visit().id());assertEquals("tie",rows.get(1).visit().id());assertEquals("later",rows.get(2).visit().id());assertEquals("unknown",rows.get(3).visit().id());
        long now=at("2026-12-27",8,6);Window w=window("2026-12-27","2026-12-27",1,stops,now);
        assertTrue(overdue(w,rows.get(0).visit(),now));assertFalse(overdue(w,rows.get(3).visit(),now));assertFalse(overdue(w,rows.get(2).visit(),now));
        assertEquals(Status.PENDING,entry(new Progress(),"early").status);
        assertEquals(-1,minutes("08:60"));assertEquals(-1,minutes("8:5"));
    }
    @Test public void missingAndDuplicateIdsDisplayButCannotTrack(){
        List<Visit> stops=Arrays.asList(stop(null,1,"07:00"),stop("same",1,"08:00"),stop("same",2,"09:00"),stop("good",1,"10:00"));
        List<VisitRow> first=rows(stops,1);assertEquals(3,first.size());assertFalse(first.get(0).trackable());assertFalse(first.get(1).trackable());assertTrue(first.get(2).trackable());
        assertFalse(rows(stops,2).get(0).trackable());assertNull(change(new Progress(),first.get(0),Status.ARRIVED,null,100));
        assertNull(change(new Progress(),first.get(1),Status.ARRIVED,null,100));assertSame(first.get(0),next(first,new Progress()));
    }
    @Test public void arrivalCompletionKeepActualTimestampsAndUndo(){
        Progress empty=new Progress();VisitRow row=track("a");
        Progress arrived=change(empty,row,Status.ARRIVED,"nhắc",1000);
        assertEquals(Status.PENDING,entry(empty,"a").status);assertEquals(1000,entry(arrived,"a").arrivedAt);
        Progress complete=change(arrived,row,Status.COMPLETED,null,2000);
        assertEquals(Status.COMPLETED,entry(complete,"a").status);assertEquals(1000,entry(complete,"a").arrivedAt);assertEquals(2000,entry(complete,"a").completedAt);
        assertEquals("nhắc",entry(complete,"a").note);
        Progress reverted=undo(complete);assertEquals(Status.ARRIVED,entry(reverted,"a").status);assertEquals(0,entry(reverted,"a").completedAt);assertNull(undo(reverted));
    }
    @Test public void skipKeepsReasonAndRestoreRemovesActualStatus(){
        Progress skipped=change(new Progress(),track("a"),Status.SKIPPED,"  trời mưa  ",700);
        assertEquals(Status.SKIPPED,entry(skipped,"a").status);assertEquals("trời mưa",entry(skipped,"a").note);assertEquals(700,entry(skipped,"a").skippedAt);
        Progress reset=change(skipped,track("a"),Status.PENDING,null,800);assertEquals(Status.PENDING,entry(reset,"a").status);assertEquals(0,entry(reset,"a").skippedAt);
        assertEquals(Status.SKIPPED,entry(undo(reset),"a").status);
    }
    @Test public void invalidTransitionsAndDoubleClickNoRewrite(){
        Progress empty=new Progress();assertNull(change(empty,track("a"),Status.COMPLETED,null,1));assertNull(change(empty,track("a"),Status.PENDING,null,1));
        Progress p=change(empty,track("a"),Status.ARRIVED,null,2);
        assertNull(change(p,track("a"),Status.ARRIVED,null,3));assertEquals(2,entry(p,"a").arrivedAt);
        assertNull(change(p,track("a"),Status.COMPLETED,null,0));
    }
    @Test public void nextPrefersArrivedThenPendingAndCountsDayOnly(){
        List<Visit> all=List.of(stop("a",1,"07:00"),stop("b",1,"08:00"),stop("c",1,"09:00"),stop("d",2,"10:00"));
        Progress p=change(new Progress(),track("b"),Status.ARRIVED,null,11);
        assertEquals("b",next(rows(all,1),p).visit().id());
        p=change(p,track("b"),Status.COMPLETED,null,12);p=change(p,track("a"),Status.SKIPPED,null,13);
        Counts count=counts(rows(all,1),p);assertEquals(3,count.total());assertEquals(1,count.completed());assertEquals(1,count.skipped());assertEquals(1,count.pending());
        assertEquals("c",next(rows(all,1),p).visit().id());assertEquals(1,counts(rows(all,2),p).pending());
        assertEquals(0,counts(rows(all,3),p).total());assertNull(next(rows(all,3),p));
    }
    @Test public void stopIdSurvivesTimeAndDayEditsAndRemovedEntriesRemain(){
        Progress p=change(new Progress(),track("stable"),Status.ARRIVED,null,1);
        List<Visit> moved=List.of(stop("stable",2,"11:30"));assertEquals(1,counts(rows(moved,2),p).arrived());assertEquals(0,counts(rows(moved,1),p).total());
        assertEquals(Status.ARRIVED,entry(p,"stable").status);assertEquals(0,counts(rows(List.of(),2),p).total());
    }
    @Test public void notesAreBoundedAndUndoNeverRewindsOtherPoints(){
        Progress p=change(new Progress(),track("a"),Status.ARRIVED,null,1);
        p=note(p,track("b"),"x".repeat(550),2);assertEquals(500,entry(p,"b").note.length());
        Progress u=undo(p);assertEquals("",entry(u,"b").note);assertEquals(Status.ARRIVED,entry(u,"a").status);
        p.entries.get("b").updatedAt=3;assertNull(undo(p));
    }
    @Test public void personalFinishDoesNotCompletePendingAndCanReopen(){
        Progress p=start(new Progress(),100);assertEquals(100,p.startedAt);assertNull(start(p,200));
        Progress done=finish(p,400);assertEquals(400,done.finishedAt);assertEquals(Status.PENDING,entry(done,"pending").status);
        assertNull(change(done,track("pending"),Status.ARRIVED,null,500));
        Progress reopened=reopen(done);assertEquals(0,reopened.finishedAt);assertEquals(100,reopened.startedAt);assertNotNull(change(reopened,track("pending"),Status.ARRIVED,null,500));
    }
}