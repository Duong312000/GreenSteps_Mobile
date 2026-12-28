package com.greensteps.mobile.data.network;
import org.junit.Test;
import static org.junit.Assert.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.google.gson.Gson;
public class TransportPilotApiTest {
 @Test public void tripUsesOnlyServerOfferAndExactStops(){
   var raw=new FullApiModels.TransportBookingRequest();raw.trip_id="abc";raw.passenger_count=3;raw.pickup_stop_id="first";raw.dropoff_stop_id="last";
   var q=TransportPilotApi.QuoteRequest.from(raw);assertEquals("trip",q.kind());assertEquals("abc",q.targetId());assertEquals(Integer.valueOf(3),q.guests());assertEquals("first",q.pickupStopId());assertEquals("last",q.dropoffStopId());assertNull(q.rentalStart());
 }
 @Test public void rentalUsesExactIntervalAndDoesNotSendClientCalculatedPrice(){
   var raw=new FullApiModels.TransportBookingRequest();raw.rental_id="xyz";raw.rental_start="2027-01-01T08:00:00Z";raw.rental_end="2027-01-03T08:00:00Z";
   var q=TransportPilotApi.QuoteRequest.from(raw);assertEquals("rental",q.kind());assertEquals(raw.rental_start,q.rentalStart());assertEquals(raw.rental_end,q.rentalEnd());assertNull(q.guests());assertFalse(new Gson().toJson(q).contains("price"));
 }
}