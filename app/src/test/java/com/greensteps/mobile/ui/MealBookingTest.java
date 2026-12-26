package com.greensteps.mobile.ui;

import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;

public class MealBookingTest {
    @Test public void comparesVietnamTimeStrictly() {
        long now = 1735689600000L;
        assertFalse(MealBooking.validArrival("2025-01-01","07:00",now));
        assertTrue(MealBooking.validArrival("2025-01-01","07:01",now));
        assertFalse(MealBooking.validArrival("2025-02-30","11:00",now));
        assertFalse(MealBooking.validArrival("2026-01-01","07:01",now));
        assertTrue(MealBooking.validArrival("2026-01-01","07:00",now));
    }
    @Test public void sendsRequiredContactFields() {
        assertEquals("",MealBooking.cleanPhone("123"));
        String phone = MealBooking.cleanPhone("090 000 0000");
        var payload = new FullApiModels.FoodReservationRequest("2025-01-01","18:30",2,"An",phone);
        var row = new Gson().toJsonTree(payload).getAsJsonObject();
        assertEquals("0900000000",row.get("phone").getAsString());
        assertEquals("An",row.get("fullname").getAsString());
    }
}
