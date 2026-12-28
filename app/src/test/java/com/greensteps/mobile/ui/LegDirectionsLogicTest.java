package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;

public class LegDirectionsLogicTest {
    @Test public void validatesCoordinatesAndIdenticalStops(){
        assertTrue(LegDirectionsLogic.valid(16.07,108.23));
        assertFalse(LegDirectionsLogic.valid(null,108.23));
        assertFalse(LegDirectionsLogic.valid(91d,108.23));
        assertFalse(LegDirectionsLogic.valid(Double.NaN,0d));
        assertTrue(LegDirectionsLogic.same(16.07,108.23,16.07,108.23));
        assertFalse(LegDirectionsLogic.same(16.07,108.23,16.08,108.23));
    }
    @Test public void mapsTravelModesNeverUseUnsupportedValues(){
        assertEquals("driving",LegDirectionsLogic.mapsMode("bad"));
        assertEquals("walking",LegDirectionsLogic.mapsMode("WALK"));
        assertEquals("two_wheeler",LegDirectionsLogic.mapsMode("TWO_WHEELER"));
        assertEquals("w",LegDirectionsLogic.nativeNavMode("WALK"));
        assertEquals("l",LegDirectionsLogic.nativeNavMode("TWO_WHEELER"));
    }
    @Test public void localPlanIsScopedToTripOwnerAndOrderedLeg(){
        String a=LegDirectionsLogic.planKey("guest","trip","day1-8am","day1-9am");
        assertNotNull(a);assertEquals(64,a.length());
        assertEquals(a,LegDirectionsLogic.planKey("guest","trip","day1-8am","day1-9am"));
        assertNotEquals(a,LegDirectionsLogic.planKey("other","trip","day1-8am","day1-9am"));
        assertNotEquals(a,LegDirectionsLogic.planKey("guest","trip2","day1-8am","day1-9am"));
        assertNotEquals(a,LegDirectionsLogic.planKey("guest","trip","day1-9am","day1-8am"));
        assertNull(LegDirectionsLogic.planKey("guest","trip",null,"day1-9am"));
        assertNull(LegDirectionsLogic.planKey("guest","trip","same","same"));
    }
    @Test public void routeAreaHandlesVietnameseAndGroupedDestinations(){
        assertEquals("da nang",LegDirectionsLogic.normalize("Đà Nẵng"));
        assertTrue(LegDirectionsLogic.relevantArea("Đà Nẵng - Hội An","Trung tâm Hội An"));
        assertTrue(LegDirectionsLogic.relevantArea("Đà Lạt","Đà Lạt, Lâm Đồng"));
        assertFalse(LegDirectionsLogic.relevantArea("Đà Nẵng","Đà Lạt"));
    }
}
