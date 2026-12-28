package com.greensteps.mobile.domain;

import org.junit.Test;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class TripCalendarTest {
    private static TripCalendar.Stop point(int day,String time,String id){return new TripCalendar.Stop(day,time,"Hồ Xuân Hương","Đà Lạt",id);}
    private static TripCalendar.Preview plan(String start,String end,TripCalendar.Stop... stops){
        return TripCalendar.preview("private-user/trip","Chuyến đi",start,end,3,Arrays.asList(stops));
    }
    private static String output(TripCalendar.Preview p){return new String(TripCalendar.encode(p,0L),StandardCharsets.UTF_8);}
    @Test public void timezoneAndMidnightRollover(){
        var p=plan("2026-12-27","2026-12-29",point(2,"00:15","b"),point(1,"8:30","a"));
        String data=output(p);
        assertEquals(0,p.skipped());
        assertTrue(data.contains("DTSTART:20261227T013000Z"));
        assertTrue(data.contains("DTSTART:20261227T171500Z"));
        assertTrue(data.contains("DTSTAMP:19700101T000000Z"));
        assertFalse(data.contains("DTEND"));assertFalse(data.contains("DURATION"));
    }
    @Test public void missingAndInvalidFieldsAreCounted(){
        var p=plan("2026-12-27","2026-12-28",point(1,null,"a"),point(1,"24:00","b"),point(3,"09:30","c"),null,point(2,"09:30","d"),point(0,"09:00","e"),new TripCalendar.Stop(1,"09:00"," ","",null));
        assertEquals(6,p.skipped());assertEquals(1,p.events().size());
        assertEquals(1,plan(null,null,point(1,"10:00","a")).skipped());
        assertEquals(1,plan("2026-02-29",null,point(1,"10:00","a")).skipped());
        assertEquals(1,plan("2026-12-27","2026-12-26",point(1,"10:00","a")).skipped());
        assertEquals(1,plan("2026-12-27Tgarbage",null,point(1,"10:00","a")).skipped());
    }
    @Test public void explicitStartAndDaySupportNoEnd(){
        var p=plan("28/02/2028",null,point(2,"09:30","d"));
        assertTrue(output(p).contains("DTSTART:20280229T023000Z"));
        assertEquals(1,plan("2026-12-27T00:00:00.000Z",null,point(2,"09:30","d")).events().size());
    }
    @Test public void stableHashesNotRawPrivateIdentifiers(){
        var p=plan("2026-12-27",null,point(1,"09:30","private-stop"));
        var q=plan("2026-12-27",null,point(2,"10:30","private-stop"));
        assertEquals(p.events().get(0).uid(),q.events().get(0).uid());
        assertTrue(p.events().get(0).uid().matches("[0-9a-f]{64}@greensteps\\.local"));
        assertFalse(output(p).contains("private"));
        var dup=plan("2026-12-27",null,point(1,"09:30","private-stop"),point(1,"09:30","private-stop"));
        assertNotEquals(dup.events().get(0).uid(),dup.events().get(1).uid());
    }
    @Test public void escapingNoInjectedProperties(){
        var p=plan("2026-12-27",null,new TripCalendar.Stop(1,"10:00","Đồi; hoa, \\ đẹp\r\nATTENDEE:email","A,B; C",null));
        String s=output(p).replace("\r\n ","");
        assertTrue(s.contains("Đồi\\; hoa\\, \\\\ đẹp ATTENDEE:email"));
        assertTrue(s.contains("LOCATION:A\\,B\\; C"));
        assertFalse(s.contains("\r\nATTENDEE"));
        assertTrue(s.endsWith("END:VCALENDAR\r\n"));
    }
    @Test public void foldUtf8NoBrokenCodepoints(){
        String value="Địa chỉ 🌊 ".repeat(20);
        StringBuilder out=new StringBuilder();TripCalendar.line(out,"LOCATION:"+value);
        String[] lines=out.toString().split("\r\n");
        for(String l:lines)assertTrue(l.getBytes(StandardCharsets.UTF_8).length<=75);
        assertEquals("LOCATION:"+value+"\r\n",out.toString().replace("\r\n ",""));
    }
    @Test(expected=IllegalArgumentException.class) public void emptyCalendarNeverEncoded(){output(plan(null,null));}
}