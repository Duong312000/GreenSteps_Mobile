package com.greensteps.mobile.data.local;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.*;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class TripHubDataTest {
 @Test public void localTripWinsDuplicateId(){var local=new TripHubData.Trip("a","local","VN","2",true);var cloud=new TripHubData.Trip("a","cloud","VN","2",false);assertEquals(List.of(local),TripHubData.combine(List.of(local),List.of(cloud)));}
 @Test public void localSnapshotRetainsDayTimeAndAddress(){
  var draft=new FullApiModels.SaveItineraryRequest("id","Trip","Da Lat",2,0,0,List.of(List.of(Map.of("name","Cafe","time","08:00","address","Street")),List.of(Map.of("title","Museum"))));
  var detail=TripHubData.local(draft);assertEquals(2,detail.stops().size());assertEquals("Street",detail.stops().get(0).address());assertEquals(2,detail.stops().get(1).day());
 }
 @Test public void remoteAddressObjectDoesNotCrash(){
  var dto=new Gson().fromJson("{\"id\":\"x\",\"daysData\":[[{\"name\":\"Hotel\",\"address\":{\"formatted_address\":\"123 Street\"}}]]}",FullApiModels.ItineraryDetailResponse.class);
  assertEquals("123 Street",TripHubData.remote(dto).stops().get(0).address());
 }
 @Test public void cacheIsolatesAccountsAndKinds(){assertNotEquals(TripHubCache.cacheKey("account:a","orders"),TripHubCache.cacheKey("account:b","orders"));assertNotEquals(TripHubCache.cacheKey("account:a","orders"),TripHubCache.cacheKey("account:a","notices"));}
 @Test public void bookingSnapshotOmitsCustomerContact(){var b=new BookingModels.BookingItem();b.id="X";b.email="private@example.test";b.phone="0123456789";String result=new Gson().toJson(TripHubData.orders(List.of(b)));assertFalse(result.contains(b.email));assertFalse(result.contains(b.phone));assertTrue(result.contains("X"));}
}
