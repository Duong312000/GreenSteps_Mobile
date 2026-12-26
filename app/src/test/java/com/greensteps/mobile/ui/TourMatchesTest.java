package com.greensteps.mobile.ui;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.ItineraryModels.Trip;
import com.greensteps.mobile.data.model.TourDetail;
import org.junit.Test;
import static org.junit.Assert.*;

public class TourMatchesTest {
    private final Gson gson = new Gson();

    @Test public void readsBothTourFormats() {
        for (String json : new String[]{
                "{'title':'Đà Lạt','cost':790000,'days':'2'}",
                "{'name':'Đà Lạt','price':790000,'durationDays':2}"}) {
            Trip tour = gson.fromJson(json, Trip.class);
            assertEquals("Đà Lạt", tour.name);
            assertEquals(790000, tour.price, 0);
            assertEquals(2, tour.durationDays.intValue());
        }
    }

    private TourDetail tour(String time) {
        return gson.fromJson("{'destination':'Đà Lạt','title':'Đà Lạt chill','data':[[{'time':'"
                + time + "','title':'Đi dạo'}]]}", TourDetail.class);
    }

    @Test public void copiesTimeAndStopSeparately() {
        var plan = TourMatches.fromTour(tour("08:00"));
        assertEquals("08:00", plan.days.get(0).get(0).time);
        assertEquals("Đi dạo", plan.days.get(0).get(0).name);
    }

    @Test public void rejectsMissingOrInvalidTime() {
        assertNull(TourMatches.fromTour(tour("")));
        assertNull(TourMatches.fromTour(tour("25:00")));
    }
}
