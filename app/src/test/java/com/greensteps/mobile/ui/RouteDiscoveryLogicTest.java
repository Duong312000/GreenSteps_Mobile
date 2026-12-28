package com.greensteps.mobile.ui;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteDiscoveryLogicTest {
    private RouteDiscoveryLogic.Anchor anchor(String id,double lng,String time,boolean locked){
        return new RouteDiscoveryLogic.Anchor(id,id,null,id,0d,lng,time,locked);
    }
    private RouteDiscoveryLogic.Candidate<String> item(String id,double lat,double lng,Double price,MapResultsLogic.Category cat){
        return new RouteDiscoveryLogic.Candidate<>(id,id,null,id,"",lat,lng,EnumSet.of(cat),price);
    }
    private RouteDiscoveryLogic.Filters filters(MapResultsLogic.Category cat,double km,int minutes,double price,boolean unknown,RouteDiscoveryLogic.Mode mode){return new RouteDiscoveryLogic.Filters(cat,km,minutes,price,unknown,mode);}
    private List<RouteDiscoveryLogic.Anchor> path(){return Arrays.asList(anchor("start",0,"08:00",false),anchor("middle",.02,"10:00",false),anchor("end",.04,"12:00",false));}
    @Test public void actualLoadedLocationsRankByLeastAddedDistanceAndLeg(){
        var food=item("food",0,.01,200000d,MapResultsLogic.Category.FOOD);
        var park=item("park",.002,.031,100000d,MapResultsLogic.Category.ATTRACTION);
        var far=item("far",1,1,100000d,MapResultsLogic.Category.FOOD);
        var rows=RouteDiscoveryLogic.rank(path(),Arrays.asList(far,park,food),filters(null,3,20,300000,false,RouteDiscoveryLogic.Mode.DRIVE));
        assertEquals(2,rows.size());assertEquals("food",rows.get(0).candidate().value());assertEquals(0,rows.get(0).afterIndex());assertEquals(0,rows.get(0).detourKm(),.00001);assertEquals(1,rows.get(1).afterIndex());
    }
    @Test public void priceUnknownNeverTreatedAsFreeAndInterestFilters(){
        var known=item("cheap",0,.01,200000d,MapResultsLogic.Category.FOOD);
        var expensive=item("expensive",0,.015,600000d,MapResultsLogic.Category.FOOD);
        var unknown=item("unknown",0,.014,0d,MapResultsLogic.Category.FOOD);
        var park=item("park",0,.013,100000d,MapResultsLogic.Category.ATTRACTION);
        var all=Arrays.asList(known,expensive,unknown,park);
        assertEquals(1,RouteDiscoveryLogic.rank(path(),all,filters(MapResultsLogic.Category.FOOD,3,20,300000,false,RouteDiscoveryLogic.Mode.DRIVE)).size());
        assertEquals(2,RouteDiscoveryLogic.rank(path(),all,filters(MapResultsLogic.Category.FOOD,3,20,300000,true,RouteDiscoveryLogic.Mode.DRIVE)).size());
        assertFalse(RouteDiscoveryLogic.knownPrice(0d));assertFalse(RouteDiscoveryLogic.knownPrice(null));assertFalse(RouteDiscoveryLogic.knownPrice(Double.NaN));
    }
    @Test public void timeEstimateUsesModeAndNoClaimOfTravelTime(){
        var c=item("side",.02,.01,100000d,MapResultsLogic.Category.FOOD);
        var drive=RouteDiscoveryLogic.rank(path(),Collections.singletonList(c),filters(null,10,20,0,false,RouteDiscoveryLogic.Mode.DRIVE));
        var walk=RouteDiscoveryLogic.rank(path(),Collections.singletonList(c),filters(null,10,20,0,false,RouteDiscoveryLogic.Mode.WALK));
        assertEquals(1,drive.size());assertTrue(walk.isEmpty());assertTrue(drive.get(0).extraMinutes()>0);
    }
    @Test public void protectedOrUnorderedLegIsNotEditableAndInvalidRouteFails(){
        var fixed=Arrays.asList(anchor("a",0,"08:00",true),anchor("b",.02,"09:00",false));
        var unordered=Arrays.asList(anchor("a",0,"08:00",false),anchor("b",.02,"08:00",false));
        var c=Collections.singletonList(item("c",0,.01,100000d,MapResultsLogic.Category.ATTRACTION));
        var f=filters(null,1,10,0,false,RouteDiscoveryLogic.Mode.DRIVE);
        assertTrue(RouteDiscoveryLogic.rank(fixed,c,f).get(0).protectedLeg());
        assertFalse(RouteDiscoveryLogic.rank(unordered,c,f).get(0).orderedTimes());
        assertTrue(RouteDiscoveryLogic.rank(Arrays.asList(anchor("a",0,"08:00",false),anchor("b",Double.NaN,"09:00",false)),c,f).isEmpty());
    }
    @Test public void exactExistingAndDuplicatePlacesExcluded(){
        var already=item("middle",0,.02,100000d,MapResultsLogic.Category.FOOD);
        var p=item("new",0,.01,null,MapResultsLogic.Category.FOOD);
        var priced=item("new",0,.01,100000d,MapResultsLogic.Category.FOOD);
        var rows=RouteDiscoveryLogic.rank(path(),Arrays.asList(already,p,priced),filters(null,1,10,0,true,RouteDiscoveryLogic.Mode.DRIVE));
        assertEquals(1,rows.size());assertEquals(Double.valueOf(100000),rows.get(0).candidate().indicativePrice());
    }
    @Test public void catalogTypeNamesUseActualKnownInterestFamilies(){
        assertTrue(RouteDiscoveryLogic.catalogCategories("activity",false).contains(MapResultsLogic.Category.ATTRACTION));
        assertTrue(RouteDiscoveryLogic.catalogCategories("transport",false).contains(MapResultsLogic.Category.TRANSPORT));
        assertTrue(RouteDiscoveryLogic.catalogCategories("L\u01b0u tr\u00fa",false).contains(MapResultsLogic.Category.LODGING));
        assertTrue(RouteDiscoveryLogic.catalogCategories("dining",false).contains(MapResultsLogic.Category.FOOD));
    }
}