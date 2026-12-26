package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.greensteps.mobile.ui.VisitHours.State.*;
import java.util.*;

public class VisitHoursTest {
    @Test public void splitShiftsAndBoundaries() {
        String hours = "07:30–11:30, 14:00–17:00";
        assertEquals(INSIDE,VisitHours.check(hours,"07:30"));
        assertEquals(OUTSIDE,VisitHours.check(hours,"11:30"));
        assertEquals(OUTSIDE,VisitHours.check(hours,"13:59"));
        assertEquals(INSIDE,VisitHours.check(hours,"14:00"));
        assertEquals(OUTSIDE,VisitHours.check(hours,"17:00"));
    }
    @Test public void noGuessingOnUnknownHours() {
        assertEquals(UNKNOWN,VisitHours.check(null,"12:00"));
        assertEquals(UNKNOWN,VisitHours.check("Chưa cập nhật","12:00"));
        assertEquals(OUTSIDE,VisitHours.check("Đóng cửa","12:00"));
        assertEquals(INSIDE,VisitHours.check("Mở cửa cả ngày","12:00"));
        assertEquals(INSIDE,VisitHours.check("20:00–02:00","22:00"));
        assertEquals(UNKNOWN,VisitHours.check("20:00–02:00","01:00"));
    }
    @Test public void dateRangeAndWeekday() {
        var schedule = new PlaceSchedule(new StopDraft("Hội An","Chợ",3),null,null,false);
        Calendar start = Calendar.getInstance(VisitHours.VN);
        start.set(2026,11,31);
        schedule.departure = start;
        var lines = Arrays.asList("Thứ Sáu: Đóng cửa","Thứ Năm: 07:00–16:00");
        assertEquals("07:00–16:00", VisitHours.hours(lines,start));
        assertEquals("Đóng cửa",VisitHours.hours(lines,VisitHours.date(start,1)));
        assertEquals("2026-12-31",schedule.plan().startDate);
        assertEquals("2027-01-02",schedule.plan().endDate);
        assertEquals("02/01/2027",VisitHours.displayDate(schedule.plan().endDate));
        assertEquals("16:00",VisitHours.alternative(schedule,schedule.visits.get(0),"16:00–22:00"));
        assertNull(VisitHours.alternative(schedule,schedule.visits.get(0),"Đóng cửa"));
    }
}
