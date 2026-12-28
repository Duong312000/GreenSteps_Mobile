package com.greensteps.mobile.domain;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TripCompanionLogicTest {
    private long now(int h,int minute){Calendar c=Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));c.clear();c.set(2027,Calendar.JANUARY,12,h,minute);return c.getTimeInMillis();}
    private TripTodayLogic.Visit visit(String id,int day,String time,String name){return new TripTodayLogic.Visit(id,day,time,name,"PRIVATE_ADDRESS");}
    private List<TripTodayLogic.Visit> visits(){return Arrays.asList(visit("PRIVATE_ID_A",1,"08:00","Museum"),visit("PRIVATE_ID_B",1,"09:30","Cafe"),visit("PRIVATE_ID_C",2,null,"Park"));}
    private TripCompanionLogic.Snapshot snap(TripTodayLogic.Progress p,int day,long time){
        return TripCompanionLogic.snapshot("Da Lat","2027-01-12","2027-01-13",2,visits(),p,true,true,day,time);
    }
    @Test public void onlyAllowlistedContextAndStatusesAreSent(){
        var p=new TripTodayLogic.Progress();var a=new TripTodayLogic.Entry();a.status=TripTodayLogic.Status.COMPLETED;a.note="PRIVATE_NOTE";p.entries.put("PRIVATE_ID_A",a);
        var s=snap(p,1,now(9,45));assertTrue(s.attachable());assertEquals(TripCompanionLogic.Hint.LATE,s.hint());assertEquals(15,s.lateMinutes());assertEquals("Cafe",s.nextName());
        var payload=s.payload();assertEquals(new HashSet<>(Arrays.asList("consent","destination","phase","selectedDay","days","currentDay","currentLocalTime")),payload.keySet());
        assertFalse(payload.toString().contains("PRIVATE"));assertEquals("completed",s.days().get(0).get(0).status());assertEquals("pending",s.days().get(0).get(1).status());assertNull(s.days().get(1).get(0).time());
    }
    @Test public void currentClockAloneIsNotChangeButProgressAndSelectedDayAre(){
        var p=new TripTodayLogic.Progress();var a=snap(p,1,now(8,0));assertTrue(a.sameData(snap(p,1,now(8,15))));
        var e=new TripTodayLogic.Entry();e.status=TripTodayLogic.Status.ARRIVED;p.entries.put("PRIVATE_ID_A",e);
        var b=snap(p,1,now(8,15));assertFalse(a.sameData(b));assertEquals(TripCompanionLogic.Hint.ARRIVED,b.hint());assertFalse(b.sameData(snap(p,2,now(8,15))));
    }
    @Test public void undatedOrUntrackableOrFinishedNeverCalledLate(){
        var p=new TripTodayLogic.Progress();var undated=TripCompanionLogic.snapshot("Da Lat",null,null,1,visits(),p,true,true,1,now(10,0));
        assertNull(undated.currentDay());assertFalse(undated.payload().containsKey("currentLocalTime"));assertEquals(TripCompanionLogic.Hint.UNDATED,undated.hint());
        var untracked=TripCompanionLogic.snapshot("Da Lat","2027-01-12","2027-01-12",1,Arrays.asList(visit(null,1,"08:00","Unknown"),visit(null,1,"09:00","Other")),p,true,true,1,now(10,0));assertNotEquals(TripCompanionLogic.Hint.LATE,untracked.hint());assertEquals("unknown",untracked.days().get(0).get(0).status());
        p.finishedAt=now(8,0);assertEquals(TripCompanionLogic.Hint.FINISHED,snap(p,1,now(10,0)).hint());
    }
    @Test public void limitsAndUnverifiedProgressFailClosed(){
        var s=TripCompanionLogic.snapshot("Da Lat",null,null,15,visits(),new TripTodayLogic.Progress(),true,true,1,now(10,0));assertFalse(s.attachable());assertNull(s.payload());
        var missing=TripCompanionLogic.snapshot("Da Lat",null,null,2,visits(),null,true,false,1,now(10,0));assertFalse(missing.attachable());assertNull(missing.payload());
        List<TripTodayLogic.Visit> longDay=new ArrayList<>();for(int i=0;i<13;i++)longDay.add(visit("x"+i,1,"08:00","Stop "+i));
        assertFalse(TripCompanionLogic.snapshot("Da Lat",null,null,1,longDay,new TripTodayLogic.Progress(),true,true,1,now(10,0)).attachable());
    }
}