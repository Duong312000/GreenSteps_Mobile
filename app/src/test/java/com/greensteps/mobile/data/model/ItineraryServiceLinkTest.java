package com.greensteps.mobile.data.model;

import org.junit.Test;
import static org.junit.Assert.*;
import com.google.gson.Gson;

public class ItineraryServiceLinkTest {
 @Test public void noInventedDateOrGoogleIdentity(){
    assertEquals("2027-01-01",ItineraryServiceLink.exactDay("2026-12-31",2));
    assertNull(ItineraryServiceLink.exactDay("2026-02-29",1));
    assertNull(ItineraryServiceLink.exactDay(null,2));
    assertFalse(ItineraryServiceLink.exactId("GGP_public_place"));
    assertFalse(ItineraryServiceLink.exactId("Place title"));
 }
 @Test public void onlyVerifiedMatchingPartnerCanOpenCheckout(){
    String json="{\"id\":\"A\",\"type\":\"attraction\",\"is_partner\":true,\"vender_id\":\"V\",\"source\":\"partner\",\"status\":\"active\",\"catalog_status\":\"verified\",\"priceStatus\":\"verified\",\"cost\":100000}";
    CatalogItem item=new Gson().fromJson(json,CatalogItem.class);
    assertTrue(ItineraryServiceLink.confirmedPartner("A",item));
    assertFalse(ItineraryServiceLink.confirmedPartner("B",item));
    item.isPartner=false;assertFalse(ItineraryServiceLink.confirmedPartner("A",item));
    item.isPartner=true;item.type="transport";assertFalse(ItineraryServiceLink.confirmedPartner("A",item));
 }
}