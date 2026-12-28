package com.greensteps.mobile.ui;

import org.junit.Test;
import java.net.URI;
import java.net.URLDecoder;
import java.util.*;
import static org.junit.Assert.*;

public class RouteExportLogicTest {
    private RouteExportLogic.Point point(int n){return new RouteExportLogic.Point(10+n*.01,108+n*.01);}
    private List<RouteExportLogic.Point> points(int n){List<RouteExportLogic.Point> rows=new ArrayList<>();for(int i=0;i<n;i++)rows.add(point(i));return rows;}
    private Map<String,String> params(String url) throws Exception {
        URI uri=URI.create(url);assertEquals("https",uri.getScheme());assertEquals("www.google.com",uri.getHost());assertEquals("/maps/dir/",uri.getPath());
        Map<String,String> result=new LinkedHashMap<>();for(String token:uri.getRawQuery().split("&")){String[] parts=token.split("=",2);result.put(parts[0],URLDecoder.decode(parts[1],"UTF-8"));}return result;
    }
    @Test public void twoSelectedStopsUseExplicitOriginAndDestination() throws Exception {
        var segments=RouteExportLogic.split(List.of(new RouteExportLogic.Point(-12.4,108.25),new RouteExportLogic.Point(0,-179.5)));assertEquals(1,segments.size());
        String url=RouteExportLogic.url(segments.get(0),"DRIVE");assertTrue(url.contains("-12.4%2C108.25"));var p=params(url);
        assertEquals("1",p.get("api"));assertEquals("-12.4,108.25",p.get("origin"));assertEquals("0,-179.5",p.get("destination"));assertEquals("driving",p.get("travelmode"));assertFalse(p.containsKey("waypoints"));assertEquals(4,p.size());
    }
    @Test public void fiveStopsKeepThreeEncodedWaypointsInOrder() throws Exception {
        var points=List.of(new RouteExportLogic.Point(1,2),new RouteExportLogic.Point(3,4),new RouteExportLogic.Point(5,6),new RouteExportLogic.Point(7,8),new RouteExportLogic.Point(9,10));
        var segments=RouteExportLogic.split(points);assertEquals(1,segments.size());String url=RouteExportLogic.url(segments.get(0),"WALK");assertTrue(url.contains("3%2C4%7C5%2C6%7C7%2C8"));
        assertEquals("3,4|5,6|7,8",params(url).get("waypoints"));assertEquals("walking",params(url).get("travelmode"));assertEquals(5,params(url).size());
    }
    @Test public void longRoutesAreSplitWithOverlappingEndpointsAndNoTruncation() {
        for(int size:List.of(6,9,10,27)){
            var original=points(size);var segments=RouteExportLogic.split(original);List<RouteExportLogic.Point> rebuilt=new ArrayList<>();int end=-1;
            for(var segment:segments){assertTrue(segment.points().size()>=2&&segment.points().size()<=5);assertEquals(original.subList(segment.startIndex(),segment.endIndex()+1),segment.points());
                if(end==-1){assertEquals(0,segment.startIndex());rebuilt.addAll(segment.points());}else{assertEquals(end,segment.startIndex());rebuilt.addAll(segment.points().subList(1,segment.points().size()));}end=segment.endIndex();}
            assertEquals(size-1,end);assertEquals(original,rebuilt);
        }
    }
    @Test public void retainsDuplicatePositionsInsteadOfDroppingStops(){
        var p=point(0);var route=List.of(p,p,point(2),p,point(3),p);var segments=RouteExportLogic.split(route);assertEquals(route.subList(0,5),segments.get(0).points());assertEquals(route.subList(4,6),segments.get(1).points());
    }
    @Test public void invalidCoordinateOrMissingRouteRefusedBeforeExport(){
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(List.of(point(0))));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(Arrays.asList(point(0),null)));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(List.of(point(0),new RouteExportLogic.Point(Double.NaN,5))));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(List.of(point(0),new RouteExportLogic.Point(91,5))));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(List.of(point(0),new RouteExportLogic.Point(5,181))));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.split(List.of(point(0),new RouteExportLogic.Point(5,Double.POSITIVE_INFINITY))));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.url(new RouteExportLogic.Segment(0,5,points(6)),"DRIVE"));
    }
    @Test public void supportedModesMapExactlyAndUnknownModeIsNotInvented() throws Exception {
        var segment=RouteExportLogic.split(points(2)).get(0);assertEquals("two-wheeler",params(RouteExportLogic.url(segment,"TWO_WHEELER")).get("travelmode"));
        assertEquals("bicycling",params(RouteExportLogic.url(segment,"BICYCLE")).get("travelmode"));assertNull(RouteExportLogic.travelMode(null));
        assertThrows(IllegalArgumentException.class,()->RouteExportLogic.url(segment,"TRANSIT"));
    }
}