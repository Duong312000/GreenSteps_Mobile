package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.FullApiModels.MapPlaceItem;
import org.junit.Test;
import static org.junit.Assert.*;
public class MapPlaceIdentityTest {
    private MapPlaceItem place(String id,String title,double lat,double lng) {
        var p=new MapPlaceItem();p.id=id;p.title=title;p.lat=lat;p.lng=lng;return p;
    }
    @Test public void differentServicesAtSameCoordinatesRemainDistinct(){
        assertFalse(MapPlaceIdentity.same(place("a","Cafe",16,108),place("b","Hotel",16,108)));
        assertTrue(MapPlaceIdentity.same(place("a","Cafe",16,108),place("a","Cafe updated",16,108)));
    }
    @Test public void unlabeledIdsUseNameAndAddressNotCoordinatesAlone(){
        assertFalse(MapPlaceIdentity.same(place(null,"Cafe",16,108),place(null,"Hotel",16,108)));
        assertTrue(MapPlaceIdentity.same(place(null,"Cafe",16,108),place(null,"Cafe",16,108)));
    }
    @Test public void collapseOnlyConsecutiveDuplicateRouteCoordinates(){
        var a=place("a","Cafe",16,108);var b=place("b","Hotel",16,108);var c=place("c","Museum",17,108);
        assertEquals(1,MapPlaceIdentity.routePoints(java.util.List.of(a,b)).size());
        assertEquals(3,MapPlaceIdentity.routePoints(java.util.List.of(a,b,c,a)).size());
    }
}
