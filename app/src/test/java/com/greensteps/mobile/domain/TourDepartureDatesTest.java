package com.greensteps.mobile.domain;
import org.junit.Test;
import java.time.LocalDate;
import java.util.List;
import static org.junit.Assert.*;
public class TourDepartureDatesTest {
 @Test public void onlyExplicitFutureDatesAreSelectable(){
  assertEquals(List.of("2027-01-01","2027-01-05"),TourDepartureDates.upcoming(List.of("2027-01-05","2027-01-01","2026-12-26","2027-02-30","2027-01-05","invalid"),LocalDate.parse("2026-12-27")));
  assertTrue(TourDepartureDates.upcoming(null,LocalDate.parse("2026-12-27")).isEmpty());
 }
 @Test public void departureDatesSurviveCheckoutIntent() throws Exception {
  var item=new com.greensteps.mobile.data.model.CatalogItem();
  item.isTour=true;item.pilotDepartures=List.of("2027-01-05");
  var bytes=new java.io.ByteArrayOutputStream();
  try(var out=new java.io.ObjectOutputStream(bytes)){out.writeObject(item);}
  try(var in=new java.io.ObjectInputStream(new java.io.ByteArrayInputStream(bytes.toByteArray()))){
    var copy=(com.greensteps.mobile.data.model.CatalogItem)in.readObject();
    assertTrue(copy.isTour);assertEquals(item.pilotDepartures,copy.pilotDepartures);
  }
 }
}