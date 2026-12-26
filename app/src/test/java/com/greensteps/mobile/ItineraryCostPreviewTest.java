package com.greensteps.mobile;
import com.greensteps.mobile.data.model.ItineraryCostPreview;
import com.google.gson.JsonParser;
import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;
public class ItineraryCostPreviewTest {
 @Test public void webEstimateSeparatesSharedAndPartnerCosts(){
  var partner=ItineraryCostPreview.from("Partner",300000, JsonParser.parseString("{\"is_partner\":true}").getAsJsonObject());
  var stay=ItineraryCostPreview.from("Stay",500000, JsonParser.parseString("{\"type\":\"lodging\",\"source\":\"partner\"}").getAsJsonObject());
  var personal=ItineraryCostPreview.from("Personal",100000, JsonParser.parseString("{}").getAsJsonObject());
  var e=ItineraryCostPreview.calculate(List.of(partner,stay,personal),2);
  assertEquals(1300000,e.subtotal()); assertEquals(50000,e.discount()); assertEquals(100000,e.vat()); assertEquals(1350000,e.total()); assertEquals(1100000,e.partnerCost()); assertEquals(330000,e.deposit()); assertEquals(1020000,e.remaining());
 }
 @Test public void unknownOrInvalidCostNeverFabricatesDeposit(){
  var line=ItineraryCostPreview.from("Unknown",Double.NaN,JsonParser.parseString("{\"provider\":\"Google Maps\"}").getAsJsonObject());
  var e=ItineraryCostPreview.calculate(List.of(line),1);assertEquals(0,e.total());assertEquals(0,e.deposit());assertFalse(line.partner());
 }
}
