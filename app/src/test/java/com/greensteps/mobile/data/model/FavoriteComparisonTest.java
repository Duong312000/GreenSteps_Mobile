package com.greensteps.mobile.data.model;
import com.google.gson.JsonPrimitive;
import com.greensteps.mobile.data.model.CustomerModels.FavoriteItem;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class FavoriteComparisonTest {
    FavoriteItem saved(String id,String type,double price){FavoriteItem f=new FavoriteItem();f.id="favorite_"+id;f.targetId=id;f.type=type;f.title=id;f.cost=price;return f;}
    CatalogItem item(String id,String type,long price){CatalogItem i=new CatalogItem();i.id=id;i.title="current "+id;i.type=type;i.cost=new JsonPrimitive(price);return i;}
    @Test public void duplicateAndNullFavoritesCannotBecomeColumns(){
        FavoriteItem a=saved("a","tour",100),b=saved("b","service",100);assertEquals(2,FavoriteComparison.selectable(Arrays.asList(a,a,null,b)).size());
    }
    @Test public void snapshotNeverClaimsFreshPriceAvailabilityOrRating(){
        FavoriteItem f=saved("a","tour",100);var c=FavoriteComparison.project(f,null);
        assertFalse(c.fresh);assertEquals(100,c.price,0);assertTrue(c.priceUnit.contains("đã lưu"));assertNull(c.rating);assertNull(c.reviewCount);
        assertFalse(FavoriteComparison.comparablePrices(List.of(c,c)));assertTrue(c.booking.contains("Chưa xác minh"));
    }
    @Test public void mismatchedDetailFailsClosed(){var c=FavoriteComparison.project(saved("a","tour",100),item("b","tour",300));assertFalse(c.fresh);assertEquals(100,c.price,0);}
    @Test public void onlyKnownSamePriceBasisComparable(){
        var a=FavoriteComparison.project(saved("a","tour",100),item("a","tour",150));
        var b=FavoriteComparison.project(saved("b","tour",100),item("b","tour",200));
        var food=FavoriteComparison.project(saved("c","service",100),item("c","food",300));
        assertTrue(FavoriteComparison.comparablePrices(List.of(a,b)));assertFalse(FavoriteComparison.comparablePrices(List.of(a,food)));assertFalse(FavoriteComparison.comparablePrices(List.of(food,food)));assertEquals("Từ / khách",a.priceUnit);
    }
    @Test public void lodgingUsesRealRoomPriceAndNeverInfersAvailability(){
        CatalogItem i=item("a","lodging",500);i.bookingEnabled=true;i.currentData=new ServiceInfo();
        ServiceInfo.Room room=new ServiceInfo.Room();room.id="eco";room.capacity=new JsonPrimitive(2);room.availableRooms=new JsonPrimitive(1);room.pricePerNight=new JsonPrimitive(250);
        i.currentData.rooms=List.of(room);i.currentData.popularAmenities=List.of(new JsonPrimitive("Wifi"));
        var c=FavoriteComparison.project(saved("a","service",100),i);
        assertEquals(250,c.price,0);assertEquals("Từ / phòng / đêm",c.priceUnit);assertEquals(Integer.valueOf(1),c.roomCount);assertTrue(c.booking.contains("báo giá"));assertEquals("Wifi",c.amenities);
        room.availableRooms=new JsonPrimitive(0);assertNull(FavoriteComparison.project(saved("a","service",100),i).price);
    }
    @Test public void unknownEligibilityAndReviewDataNotInvented(){
        CatalogItem i=item("a","food",0);i.rating=Double.NaN;i.votesCount=null;
        var c=FavoriteComparison.project(saved("a","service",100),i);assertNull(c.price);assertNull(c.rating);assertNull(c.reviewCount);assertTrue(c.booking.startsWith("Chưa xác nhận"));
        i.bookingEnabled=false;assertTrue(FavoriteComparison.project(saved("a","service",100),i).booking.startsWith("Chưa hỗ trợ"));
    }
}