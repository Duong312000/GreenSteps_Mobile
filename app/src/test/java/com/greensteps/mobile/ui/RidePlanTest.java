package com.greensteps.mobile.ui;

import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RidePlanTest {
    @Test public void hourlyPriceCapsAtDailyRate() {
        TransportItem item = new TransportItem();
        item.pricePerDay = 90000d;
        item.pricePerHour = 15000d;
        assertEquals(45000,RidePlan.price(item,3),0);
        assertEquals(90000,RidePlan.price(item,8),0);
        assertEquals(105000,RidePlan.price(item,25),0);
        assertEquals(180000,RidePlan.price(item,48),0);
    }
    @Test public void rentalAcrossMidnightInVietnam() throws Exception {
        TransportBookingRequest request = RidePlan.rental("vehicle",RidePlan.format("yyyy-MM-dd HH:mm").parse("2026-12-31 23:30"),3);
        assertEquals("2027-01-01T02:30:00+07:00",request.rental_end);
        assertEquals("02:30 · 01/01/2027",RidePlan.display(request.rental_end));
        assertEquals("02:30 · 01/01/2027",RidePlan.display("2026-12-31T19:30:00.000Z"));
        String body = new Gson().toJson(request);
        assertTrue(body.contains("rental_id"));
        assertFalse(body.contains("trip_id"));
    }
    @Test public void detailEnvelopeAndRoute() {
        TransportItem t = new Gson().fromJson("{'data':{'_id':'id','route':{'origin':'A','destination':'B'},'price_per_person':99000}}",TransportDetailResponse.class).data;
        assertEquals("A → B", t.getDisplaySubtitle());
        assertEquals(99000,t.getPriceValue(),0);
    }
}
