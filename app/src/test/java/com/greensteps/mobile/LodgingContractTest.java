package com.greensteps.mobile;

import com.google.gson.Gson;
import com.google.gson.JsonParser;
import com.greensteps.mobile.data.model.BookingModels;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ServiceInfo;
import org.junit.Test;
import java.io.*;
import static org.junit.Assert.*;

public class LodgingContractTest {
    private final Gson gson = new Gson();

    @Test public void onlyPublishedRoomsCanBeBooked() {
        CatalogItem hotel = gson.fromJson("""
            {"id":"srv_1","type":"stay","name":"Lodge","current_data":{
              "rooms":[{"id":"room_a","name":"Deluxe","price_per_night":500000,"capacity":2,"available_rooms":3},
                       {"id":"room_b","name":"Unknown","price_per_night":null,"capacity":2,"available_rooms":3},
                       {"id":"room_c","price_per_night":"500000","capacity":2,"available_rooms":3},
                       {"id":"room_d","price_per_night":500000,"capacity":2,"available_rooms":0},
                       {"id":"room_e","price_per_night":500000,"capacity":2.5,"available_rooms":3}]}}
            """, CatalogItem.class);
        assertTrue(hotel.isLodging());
        assertTrue(hotel.canBook());
        var room = hotel.roomById("room_a");
        assertEquals(Long.valueOf(500000), room.nightlyPrice());
        assertTrue(room.validSelection(2,4));
        assertFalse(room.validSelection(1,3));
        assertFalse(room.validSelection(4,4));
        assertFalse(hotel.roomById("room_b").bookable());
        assertFalse(hotel.roomById("room_c").bookable());
        assertFalse(hotel.roomById("room_d").bookable());
        assertFalse(hotel.roomById("room_e").bookable());
        assertNull(hotel.roomById("fictional"));
        assertNull(gson.fromJson("{\"type\":\"lodging\"}",CatalogItem.class).roomById("room_a"));
    }

    @Test public void intentSerializationPreservesRoomDataAndCoordinates() throws Exception {
        CatalogItem original = gson.fromJson("""
            {"id":"srv_1","type":"lodging","latitude":11.94,"longitude":108.45,
              "flashSale":{"id":"sale_a"},"current_data":{"bookingEnabled":false,
              "rooms":[{"id":"r1","price_per_night":450000,"capacity":2,"available_rooms":1}]}}
            """,CatalogItem.class);
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        new ObjectOutputStream(buffer).writeObject(original);
        CatalogItem restored = (CatalogItem)new ObjectInputStream(new ByteArrayInputStream(buffer.toByteArray())).readObject();
        assertFalse(restored.canBook());
        assertEquals(11.94,restored.actualLatitude(),0.001);
        assertEquals(108.45,restored.actualLongitude(),0.001);
        assertEquals("sale_a",restored.flashSaleId());
        assertEquals(Long.valueOf(450000),restored.roomById("r1").nightlyPrice());
    }

    @Test public void quoteAndCreateUseServerRoomKeysWithoutClientPrice() {
        var q = new FullApiModels.QuoteRequest("service","srv_1","2027-01-01",3);
        q.roomId="room_a"; q.roomCount=2; q.checkOutDate="2027-01-03"; q.flashSaleId="sale_a";
        var b = new BookingModels.CreateBookingRequest("service","srv_1","2027-01-01",3,"wallet","Test","","");
        b.roomId=q.roomId; b.roomCount=q.roomCount; b.checkOutDate=q.checkOutDate; b.flashSaleId=q.flashSaleId;
        for (Object request : new Object[]{q,b}) {
            var json=gson.toJsonTree(request).getAsJsonObject();
            assertEquals("room_a",json.get("roomId").getAsString());
            assertEquals(2,json.get("roomCount").getAsInt());
            assertEquals("2027-01-03",json.get("checkOutDate").getAsString());
            assertEquals(3,json.get("guests").getAsInt());
            assertEquals("sale_a",json.get("flashSaleId").getAsString());
            assertFalse(json.has("price_per_night"));
            assertFalse(json.has("totalPrice"));
        }
        assertFalse(gson.toJsonTree(new FullApiModels.QuoteRequest("tour","tour_1","2027-01-01",2))
                .getAsJsonObject().has("roomId"));
    }

    @Test public void amenityVariantsPreserveActualFeeAndAvailability() {
        assertEquals("Wifi",ServiceInfo.amenityLabel(JsonParser.parseString("\"Wifi\"")));
        assertEquals("Breakfast · Có phí · buffet",ServiceInfo.amenityLabel(JsonParser.parseString(
                "{\"name\":\"Breakfast\",\"fee\":\"paid\",\"note\":\"buffet\"}")));
        assertEquals("Pool · Không có",ServiceInfo.amenityLabel(JsonParser.parseString(
                "{\"name\":\"Pool\",\"available\":false}")));
    }
}
