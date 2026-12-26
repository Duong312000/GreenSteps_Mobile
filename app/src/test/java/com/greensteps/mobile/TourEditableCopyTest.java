package com.greensteps.mobile;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.TourDetail;
import org.junit.Test;
import static org.junit.Assert.*;

public class TourEditableCopyTest {
    @Test public void preservesRawTourStopsAndCreatesIndependentDraft() {
        TourDetail tour = new Gson().fromJson(
                "{\"id\":\"tour_1\",\"title\":\"Da Lat\",\"destination\":\"Da Lat\",\"days\":\"2 days\",\"cost\":1200000,\"data\":[[{\"title\":\"Lake\",\"time\":\"08:00\",\"lat\":11.95,\"lng\":108.45,\"carbon\":2}]]}",
                TourDetail.class);
        var draft = tour.editableCopy("iti_test");
        assertEquals("iti_test", draft.id);
        assertEquals(2, draft.days);
        assertEquals(2, draft.daysData.size());
        assertEquals("Lake", draft.daysData.get(0).get(0).get("title"));
        assertEquals("08:00", draft.daysData.get(0).get(0).get("time"));
        assertEquals(11.95, ((Number)draft.daysData.get(0).get(0).get("lat")).doubleValue(), .001);
        assertEquals(1200000, draft.totalCost, .001);
        draft.daysData.get(0).get(0).put("title", "Edited");
        assertEquals("Lake", tour.data.getAsJsonArray().get(0).getAsJsonArray().get(0).getAsJsonObject().get("title").getAsString());
    }
    @Test(expected=IllegalArgumentException.class)
    public void rejectsOriginalTourId() {
        TourDetail tour = new TourDetail();
        tour.id = "tour_1";
        tour.editableCopy("tour_1");
    }
}
