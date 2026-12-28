package com.greensteps.mobile.data.local;
import com.greensteps.mobile.data.model.FullApiModels;
import com.google.gson.Gson;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class TripStopIdentityTest {
    private FullApiModels.SaveItineraryRequest draft(List<List<Map<String,Object>>> days){
        return new FullApiModels.SaveItineraryRequest("trip","x","VN",days.size(),0,0,days);
    }
    @Test public void assignsUniqueStableIdsEvenWithIdenticalNames(){
        var d=draft(List.of(List.of(Map.of("name","Same","serviceId","svc"),Map.of("name","Same","serviceId","svc"))));
        assertTrue(TripStopIdentity.ensure(d));
        String a=(String)d.daysData.get(0).get(0).get("stopId"),b=(String)d.daysData.get(0).get(1).get("stopId");
        assertNotEquals(a,b);assertTrue(TripStopIdentity.valid(a));assertFalse(TripStopIdentity.ensure(d));
        assertEquals("svc",d.daysData.get(0).get(0).get("serviceId"));
        var restored=new Gson().fromJson(new Gson().toJson(d),FullApiModels.SaveItineraryRequest.class);
        assertFalse(TripStopIdentity.ensure(restored));assertEquals(a,TripHubData.local(restored).stops().get(0).id());
    }
    @Test public void keepsIdsAcrossReorderingAndDates(){
        var d=draft(List.of(List.of(Map.of("name","A","stopId","stop_a")),List.of(Map.of("name","B","stopId","stop_b"))));
        assertFalse(TripStopIdentity.ensure(d));
        var a=d.daysData.get(0).get(0);var b=d.daysData.get(1).get(0);d.daysData=List.of(List.of(b,a),List.of());
        assertFalse(TripStopIdentity.ensure(d));assertEquals("stop_b",TripHubData.local(d).stops().get(0).id());
        assertEquals("stop_a",TripHubData.local(d).stops().get(1).id());
    }
    @Test public void repairsDuplicateAndMalformedIdsWithoutChangingSourceData(){
        var d=draft(List.of(List.of(Map.of("name","A","stopId","stop_a"),Map.of("name","B","stopId","stop_a"),Map.of("name","C","stopId","../"))));
        assertTrue(TripStopIdentity.ensure(d));assertEquals("stop_a",d.daysData.get(0).get(0).get("stopId"));
        assertNotEquals("stop_a",d.daysData.get(0).get(1).get("stopId"));assertTrue(TripStopIdentity.valid((String)d.daysData.get(0).get(2).get("stopId")));
        assertEquals("B",d.daysData.get(0).get(1).get("name"));
    }
    @Test public void cloudLegacyDuplicateIdsAreNotInventedOrAssociated(){
        var snapshot=new Gson().fromJson("{\"id\":\"a\",\"daysData\":[[{\"name\":\"X\",\"stopId\":\"dup\"},{\"name\":\"Y\",\"stopId\":\"dup\"},{\"name\":\"Z\",\"id\":\"service_id\"},{\"name\":\"W\",\"stopId\":\"real\"}]]}",FullApiModels.ItineraryDetailResponse.class);
        var s=TripHubData.remote(snapshot).stops();
        assertNull(s.get(0).id());assertNull(s.get(1).id());assertNull(s.get(2).id());assertEquals("real",s.get(3).id());
    }
    @Test public void olderCachedDetailDeserializesWithUnknownCost(){
        var detail=new Gson().fromJson("{\"title\":\"Old\",\"stops\":[{\"day\":1,\"name\":\"A\"}]}",TripHubData.Detail.class);
        assertNull(detail.plannedCost());assertNull(detail.stops().get(0).id());
    }
    @Test public void editorJsonPrimitiveIdsRemainStableAcrossReorderAndSave(){
        var a=Map.<String,Object>of("name","A","stopId",new com.google.gson.JsonPrimitive("qa_start"));
        var b=Map.<String,Object>of("name","B","stop_id",new com.google.gson.JsonPrimitive("qa_near"));
        var c=Map.<String,Object>of("name","C","stopId",new com.google.gson.JsonPrimitive("qa_far"));
        var d=draft(List.of(List.of(a,b,c)));
        assertTrue(TripStopIdentity.ensure(d));
        assertEquals("qa_start",d.daysData.get(0).get(0).get("stopId"));
        assertEquals("qa_near",d.daysData.get(0).get(1).get("stopId"));
        assertEquals("qa_far",d.daysData.get(0).get(2).get("stopId"));
        var restored=new Gson().fromJson(new Gson().toJson(d),FullApiModels.SaveItineraryRequest.class);
        assertFalse(TripStopIdentity.ensure(restored));assertEquals("qa_near",TripHubData.local(restored).stops().get(1).id());
        assertEquals("qa_start",TripStopIdentity.canonical(new com.google.gson.JsonPrimitive("qa_start")));
        assertNull(TripStopIdentity.canonical(new com.google.gson.JsonPrimitive(123)));
        assertNull(TripStopIdentity.canonical(new com.google.gson.JsonPrimitive(true)));
        assertNull(TripStopIdentity.canonical(new com.google.gson.JsonPrimitive("../bad")));
    }
}