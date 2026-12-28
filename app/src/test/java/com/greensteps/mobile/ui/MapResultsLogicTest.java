package com.greensteps.mobile.ui;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class MapResultsLogicTest {
    private MapResultsLogic.Entry<String> e(String id,int order,String name,String address,Double lat,Double lng,String... types){return new MapResultsLogic.Entry<>(id,order,name,address,Arrays.asList(types),lat,lng);}
    private List<String> ids(List<MapResultsLogic.Row<String>> items){List<String> out=new ArrayList<>();for(var item:items)out.add(item.entry().place());return out;}
    @Test public void accentCaseAndWhitespaceSearchUsesNameAndAddress(){
        var rows=List.of(e("a",0,"Đà Lạt","Lâm Đồng",11d,108d,"tourist_attraction"),e("b",1,"Hồ Xuân Hương","Đà Lạt",11d,108.2,"park"),e("c",2,"Nha Trang",null,12d,109d,"beach"));
        assertEquals(List.of("a","b"),ids(MapResultsLogic.rows(rows,"  DA   LAT ",null,MapResultsLogic.Sort.LOADED,null)));
        assertEquals(List.of("a"),ids(MapResultsLogic.rows(rows,"LAM dong",null,MapResultsLogic.Sort.LOADED,null)));
        assertEquals("da lat",MapResultsLogic.fold("ĐÀ LẠT"));
    }
    @Test public void categoriesComeFromKnownTypeMetadataAndCanOverlap(){
        var rows=List.of(e("cafe",0,"Cafe","A",1d,2d,"coffee_shop","tourist_attraction"),e("hotel",1,"Hotel","B",1d,3d,"lodging"),e("unknown",2,"Khách sạn","C",1d,4d,"point_of_interest"));
        assertEquals(List.of("cafe"),ids(MapResultsLogic.rows(rows,"",MapResultsLogic.Category.FOOD,MapResultsLogic.Sort.LOADED,null)));
        assertEquals(List.of("cafe"),ids(MapResultsLogic.rows(rows,"tham quan",MapResultsLogic.Category.ATTRACTION,MapResultsLogic.Sort.LOADED,null)));
        assertEquals(List.of("unknown"),ids(MapResultsLogic.rows(rows,"",MapResultsLogic.Category.OTHER,MapResultsLogic.Sort.LOADED,null)));
        assertEquals(Set.of(MapResultsLogic.Category.OTHER),MapResultsLogic.categories(null));
        assertEquals(Set.of(MapResultsLogic.Category.FOOD),MapResultsLogic.categories(List.of("coffee_shop")));
    }
    @Test public void invalidCoordinatesAreExcludedEvenWhenNameMatches(){
        var rows=List.of(e("valid",0,"Test",null,0d,0d),e("missing",1,"Test",null,null,108d),e("nan",2,"Test",null,Double.NaN,108d),e("badlat",3,"Test",null,91d,108d),e("badlng",4,"Test",null,11d,181d),e("infinity",5,"Test",null,11d,Double.POSITIVE_INFINITY));
        assertEquals(List.of("valid"),ids(MapResultsLogic.rows(rows,"test",null,MapResultsLogic.Sort.LOADED,null)));
    }
    @Test public void noOriginDoesNotInventDistanceOrReorder(){
        var rows=List.of(e("z",0,"Z",null,1d,2d),e("a",1,"Á",null,1d,3d));
        for(var sort:List.of(MapResultsLogic.Sort.LOADED,MapResultsLogic.Sort.DISTANCE)){
            var projected=MapResultsLogic.rows(rows,"",null,sort,null);assertEquals(List.of("z","a"),ids(projected));assertNull(projected.get(0).distanceKm());
        }
        var invalid=new MapResultsLogic.Origin(99,0,"bad");assertNull(MapResultsLogic.rows(rows,"",null,MapResultsLogic.Sort.DISTANCE,invalid).get(0).distanceKm());
        assertEquals(List.of("a","z"),ids(MapResultsLogic.rows(rows,"",null,MapResultsLogic.Sort.NAME,null)));
    }
    @Test public void explicitOriginSortsStraightLineDistanceWithStableTies(){
        var rows=List.of(e("far",0,"Far",null,0d,1d),e("near1",1,"Near 1",null,0d,0.1),e("near2",2,"Near 2",null,0d,-0.1),e("same",3,"Same",null,0d,0d));
        var origin=new MapResultsLogic.Origin(0,0,"Pinned origin");var sorted=MapResultsLogic.rows(rows,"",null,MapResultsLogic.Sort.DISTANCE,origin);
        assertEquals(List.of("same","near1","near2","far"),ids(sorted));assertEquals(0d,sorted.get(0).distanceKm(),.0001);assertEquals(11.119,sorted.get(1).distanceKm(),.03);
        assertEquals(222.39,MapResultsLogic.distance(new MapResultsLogic.Origin(0,179,"Origin"),0d,-179d),.2);
    }
    @Test public void filterDoesNotMutateInputOrDropUnrelatedLoadedRows(){
        List<MapResultsLogic.Entry<String>> rows=new ArrayList<>(List.of(e("a",0,"A",null,0d,0d,"park"),e("b",1,"B",null,0d,1d,"restaurant")));
        assertEquals(List.of("a"),ids(MapResultsLogic.rows(rows,"",MapResultsLogic.Category.ATTRACTION,MapResultsLogic.Sort.NAME,null)));
        assertEquals(List.of("a","b"),ids(MapResultsLogic.rows(rows,"",null,MapResultsLogic.Sort.LOADED,null)));assertTrue(MapResultsLogic.rows(rows,"not found",null,MapResultsLogic.Sort.LOADED,null).isEmpty());assertEquals(2,rows.size());
    }
    @Test public void radiusOptionsAreInclusiveAndOnlyFilterExistingCoordinates(){
        double one=Math.toDegrees(1d/6371d);
        var list=new ArrayList<>(List.of(e("outside",0,"Far",null,0d,one*10.001,"park"),e("edge3",1,"Đồi QA",null,0d,one*3,"park"),e("edge1",2,"Đồi QA Cafe",null,0d,one,"coffee_shop"),e("inside",3,"Near",null,0d,0d,"park"),e("edge5",4,"Five",null,0d,one*5,"park"),e("edge10",5,"Ten",null,0d,one*10,"park")));
        var origin=new MapResultsLogic.Origin(0,0,"Pinned");
        assertEquals(List.of("inside","edge1"),ids(MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.DISTANCE,origin,1)));
        assertEquals(List.of("edge3","edge1"),ids(MapResultsLogic.rows(list,"DOI QA",null,MapResultsLogic.Sort.LOADED,origin,3)));
        assertEquals(List.of("edge1"),ids(MapResultsLogic.rows(list,"doi qa",MapResultsLogic.Category.FOOD,MapResultsLogic.Sort.NAME,origin,3)));
        assertEquals(4,MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.LOADED,origin,5).size());
        assertEquals(5,MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.LOADED,origin,10).size());
        assertEquals(6,MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.LOADED,origin,0).size());assertEquals(6,list.size());
    }
    @Test public void radiusRequiresRealValidOriginAndRejectsUnsupportedOptions(){
        var list=List.of(e("a",0,"A",null,11d,108d),e("b",1,"B",null,12d,109d));
        assertEquals(List.of("a","b"),ids(MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.DISTANCE,null,1)));
        assertEquals(List.of("a","b"),ids(MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.LOADED,new MapResultsLogic.Origin(99,0,"Invalid"),1)));
        assertEquals(List.of("a","b"),ids(MapResultsLogic.rows(list,"",null,MapResultsLogic.Sort.LOADED,new MapResultsLogic.Origin(0,0,"Valid"),2)));
        for(int radius:List.of(0,1,3,5,10)){assertTrue(MapResultsLogic.validRadius(radius));assertEquals(radius,MapResultsLogic.radiusForIndex(MapResultsLogic.radiusIndex(radius)));}
        assertFalse(MapResultsLogic.validRadius(-1));assertFalse(MapResultsLogic.validRadius(2));assertEquals(0,MapResultsLogic.radiusForIndex(99));
    }
}