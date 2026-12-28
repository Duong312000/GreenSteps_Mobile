package com.greensteps.mobile.data.network;
import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.Gson;
public class BundlePilotApiTest {
 @Test public void preservesExactRoomAndStayDates(){
    var line=BundlePilotApi.Line.service("service","hotel","2027-01-01",2,"room",1,"2027-01-03");
    assertEquals("room",line.roomId());assertEquals("2027-01-03",line.checkOutDate());assertEquals(Integer.valueOf(1),line.roomCount());
 }
 @Test public void preservesTripPickupAndDropoffWithoutClientPrice(){
    var line=BundlePilotApi.Line.transport(new TransportPilotApi.QuoteRequest("trip","trip1",2,"pick","drop",null,null));
    assertEquals("pick",line.pickupStopId());assertEquals("drop",line.dropoffStopId());assertEquals("trip1",line.targetId());assertFalse(new Gson().toJson(line).contains("price"));
 }
 @Test public void rentalIntervalIsExactAndNoPassengerMultiplication(){
    var line=BundlePilotApi.Line.transport(new TransportPilotApi.QuoteRequest("rental","vehicle",null,null,null,"2027-01-01T00:00:00Z","2027-01-02T00:00:00Z"));
    assertNull(line.guests());assertEquals("2027-01-02T00:00:00Z",line.rentalEnd());
 }
}