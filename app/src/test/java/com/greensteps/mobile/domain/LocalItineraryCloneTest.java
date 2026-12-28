package com.greensteps.mobile.domain;
import com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class LocalItineraryCloneTest {
    private SaveItineraryRequest source(){
        Map<String,Object> a=new LinkedHashMap<>();a.put("stopId","old-stop");a.put("id","db-activity");
        a.put("name","Planned Museum");a.put("time","09:30");a.put("note","Bring umbrella");a.put("cost",150000);a.put("carbon",1.5);
        a.put("lat",11.94);a.put("lng",108.45);a.put("address","QA address");a.put("serviceId","service_QA");a.put("placeId","place_QA");
        a.put("type","attraction");a.put("is_shared",true);a.put("is_partner",true);a.put("provider","Catalog");a.put("durationMinutes",45);
        a.put("timeWindow",new LinkedHashMap<>(Map.of("start","09:00","end","11:00","bookingId","legacy")));
        a.put("startAt","2030-01-02T09:00");a.put("endAt","2030-01-02T11:00");a.put("time_window_start","2030-01-02T09:00");
        a.put("photos",List.of(Map.of("url","https://example.invalid/p.jpg","private","SECRET"),"content://private/photo"));
        for(String k:new String[]{"bookingId","order_id","reservation","paymentStatus","escrow_status","memberId","isCompleted","operation_status","progress","revision","opId","private_owner","companion_email","shareToken"})a.put(k,"DO_NOT_COPY");
        Map<String,Object> b=new LinkedHashMap<>();b.put("stopId","old-stop");b.put("name","Second stop");b.put("time","10:15");
        var d=new SaveItineraryRequest("qa_old","QA tour","QA destination",2,150000,1.5,List.of(List.of(a,b),new ArrayList<>()));
        d.startDate="2030-01-02";d.endDate="2030-01-03";d.imageUrl="image/greensteps/qa.jpg";d.baseRevision=9L;d.opId="old-operation";
        return d;
    }
    @Test public void copyPreservesPlannedFieldsAndDeepNewIdentityOnly(){
        var s=source();var r=LocalItineraryClone.create(s,"iti_new",true);var c=r.draft;
        assertEquals("QA tour (B\u1ea3n sao)",c.name);assertEquals("QA destination",c.destination);assertEquals(2,c.days);assertEquals(2,r.stopCount);
        assertEquals(150000,c.totalCost,0.01);assertEquals(1.5,c.totalCarbon,0.01);assertEquals(s.imageUrl,c.imageUrl);
        assertNull(c.baseRevision);assertNull(c.opId);assertEquals(s.startDate,c.startDate);assertEquals(s.endDate,c.endDate);
        Map<String,Object> a=c.daysData.get(0).get(0),b=c.daysData.get(0).get(1);
        assertNotEquals("old-stop",a.get("stopId"));assertNotEquals(a.get("stopId"),b.get("stopId"));
        assertFalse(a.containsKey("id"));assertFalse(a.containsKey("stop_id"));
        for(String k:new String[]{"bookingId","order_id","reservation","paymentStatus","escrow_status","memberId","isCompleted","operation_status","progress","revision","opId","private_owner","companion_email","shareToken"})assertFalse(k,a.containsKey(k));
        assertEquals("Planned Museum",a.get("name"));assertEquals("09:30",a.get("time"));assertEquals("Bring umbrella",a.get("note"));
        assertEquals(150000d,(Double)a.get("cost"),0.01);assertEquals(11.94d,(Double)a.get("lat"),0.001);
        assertEquals("service_QA",a.get("serviceId"));assertEquals("place_QA",a.get("placeId"));assertEquals(true,a.get("is_shared"));
        assertEquals(List.of("https://example.invalid/p.jpg"),a.get("photos"));
        Map<?,?> window=(Map<?,?>)a.get("timeWindow");assertEquals("09:00",window.get("start"));assertFalse(window.containsKey("bookingId"));
        assertNotSame(s.daysData.get(0).get(0),a);a.put("note","copy note");assertEquals("Bring umbrella",s.daysData.get(0).get(0).get("note"));
    }
    @Test public void templateOptionDropsOnlyAbsoluteTripDates(){
        var s=source();var c=LocalItineraryClone.create(s,"iti_template",false).draft;
        assertNull(c.startDate);assertNull(c.endDate);assertFalse(c.daysData.get(0).get(0).containsKey("startAt"));assertFalse(c.daysData.get(0).get(0).containsKey("endAt"));assertFalse(c.daysData.get(0).get(0).containsKey("time_window_start"));
        assertEquals("09:30",c.daysData.get(0).get(0).get("time"));assertEquals("2030-01-02",s.startDate);
    }
    @Test public void invalidBoundsAndIdentityFailClosed(){
        var s=source();assertThrows(IllegalArgumentException.class,()->LocalItineraryClone.create(s,s.id,true));
        s.startDate="2030-02-30";assertThrows(IllegalArgumentException.class,()->LocalItineraryClone.create(s,"iti_new",true));
        s.startDate="2030-01-02";s.days=61;assertThrows(IllegalArgumentException.class,()->LocalItineraryClone.create(s,"iti_new",true));
        s.days=2;s.totalCost=Double.NaN;assertThrows(IllegalArgumentException.class,()->LocalItineraryClone.create(s,"iti_new",true));
    }
}
