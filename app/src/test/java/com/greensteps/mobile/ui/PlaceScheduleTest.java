package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaceScheduleTest {
    private MapPlaceItem place(String name, double latitude) {
        MapPlaceItem p = new MapPlaceItem();
        p.name = name;
        p.lat = latitude;
        p.lng = 108d;
        p.address = "Phường 1, Đà Lạt, Lâm Đồng";
        return p;
    }

    @Test public void avoidsDuplicatesAndWrongCity() {
        var other = place("Bến",11);
        other.address = "Phường 2, Hội An";
        var schedule = new PlaceSchedule(new StopDraft("Đà Lạt","Chợ Đà Lạt",2),
                Arrays.asList(other,place("Cho da lat",11),place("Hồ",11)),null,false);
        assertEquals(2,schedule.visits.size());
        assertEquals("Chợ Đà Lạt",schedule.plan().days.get(0).get(0).name);
        assertEquals("Hồ",schedule.plan().days.get(1).get(0).name);
    }
    @Test public void retimeSortsAndRejectsTimeConflicts() {
        var schedule = new PlaceSchedule(new StopDraft("Đà Lạt","Chợ",1),
                Arrays.asList(place("Hồ",11)),Arrays.asList(place("Bếp",11)),false);
        var first = schedule.visits.get(0);
        assertFalse(schedule.retime(first,"12:00"));
        assertFalse(schedule.retime(first,"25:00"));
        assertTrue(schedule.retime(first,"17:15"));
        assertEquals("Chợ",schedule.plan().days.get(0).get(2).name);
        assertEquals("17:15",schedule.plan().days.get(0).get(2).time);
    }

    @Test public void routeUsesSelectedStopsInTimeOrderAndRequiresCoordinates() {
        var draft = new StopDraft("Đà Lạt","Chợ",2).withPlace(new com.google.gson.Gson().toJson(place("Chợ",11)));
        var schedule = new PlaceSchedule(draft,Arrays.asList(place("Hồ",11.2),place("Đồi",11.4)),Arrays.asList(place("Quán",11.1)),false);
        assertEquals(3,schedule.route(0).size());
        assertEquals(1,schedule.route(1).size());
        assertTrue(schedule.retime(schedule.visits.get(0),"18:00"));
        assertEquals("Chợ",schedule.route(0).get(2).name);
        schedule.visits.get(0).selected = false;
        assertEquals(2,schedule.route(0).size());
        draft.chosen.lat = null;
        assertTrue(schedule.route(0).isEmpty());
    }
    @Test public void nearbyLunchAndExclusion() {
        var schedule = new PlaceSchedule(new StopDraft("Đà Lạt",null,1),
                Arrays.asList(place("Xa",12),place("Gần",11.01)),Arrays.asList(place("Hồ",11)),true);
        assertEquals("Gần",schedule.plan().days.get(0).get(1).name);
        schedule.visits.get(1).selected = false;
        assertEquals(1,schedule.plan().days.get(0).size());
        schedule.visits.get(0).selected = false;
        assertFalse(schedule.plan().usable());
    }
}
