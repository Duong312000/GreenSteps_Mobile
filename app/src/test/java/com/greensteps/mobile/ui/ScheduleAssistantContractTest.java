package com.greensteps.mobile.ui;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.data.model.ItineraryModels;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class ScheduleAssistantContractTest {
    private ScheduleEditorActivity.StopItem oldStop(String title,String time,int day){
        var s=new ScheduleEditorActivity.StopItem();s.title=title;s.time=time;s.dayNumber=day;
        s.location="Dalat";s.lat=11.94;s.lng=108.43;s.cost=100000;s.metadata.put("note","keep");
        s.metadata.put("serviceId","srv");return s;
    }
    private ItineraryModels.Stop row(String title,String time){
        var row=new ItineraryModels.Stop();row.name=title;row.time=time;return row;
    }
    @Test public void editPreviewPreservesIdentityAndDoesNotMutateOld(){
        var stop=oldStop("Lake","09:00",1);
        var snap=new ScheduleAiAssistant.Snapshot("Trip","Dalat",null,null,2,List.of(stop));
        var plan=new ItineraryModels.Plan();plan.destination="Dalat";plan.days=List.of(List.of(),List.of(row("Lake","10:00"),row("New stop","11:00")));
        var suggested=ScheduleAiAssistant.proposal(snap,plan);
        assertNotNull(suggested);
        assertEquals(2,suggested.days()); assertEquals(2,suggested.stops().size());
        var retained=suggested.stops().get(0);
        assertEquals("10:00",retained.time);assertEquals(2,retained.dayNumber);
        assertEquals(11.94,retained.lat,0); assertEquals(100000,retained.cost,0);
        assertEquals("09:00",stop.time); assertEquals(1,stop.dayNumber);
        var added=suggested.stops().get(1);assertNull(added.lat);assertEquals(0,added.cost,0);
        assertTrue(added.metadata.containsKey("ai_unpriced"));
    }
    @Test public void rejectsCrossDestinationOrInvalidTime(){
        var snap=new ScheduleAiAssistant.Snapshot("Trip","Dalat",null,null,1,List.of());
        var plan=new ItineraryModels.Plan();plan.destination="Hanoi";plan.days=List.of(List.of(row("Lake","09:00")));
        assertNull(ScheduleAiAssistant.proposal(snap,plan));
        plan.destination="Dalat";plan.days=List.of(List.of(row("Lake","28:00")));
        assertNull(ScheduleAiAssistant.proposal(snap,plan));
    }
    @Test public void existingCatalogIdMismatchDoesNotReuseLocation(){
        var snap=new ScheduleAiAssistant.Snapshot("Trip","Dalat",null,null,1,List.of(oldStop("Lake","09:00",1)));
        var plan=new ItineraryModels.Plan();plan.destination="Dalat";var r=row("Lake","10:00");r.serviceId="other";r.verified=true;r.cost=50000d;plan.days=List.of(List.of(r));
        var suggested=ScheduleAiAssistant.proposal(snap,plan);
        assertNotNull(suggested);
        assertNull(suggested.stops().get(0).lat);assertEquals(50000,suggested.stops().get(0).cost,0);
    }
    @Test public void inviteApiAndEditAuthorization(){
        Gson gson=new Gson();
        String body=gson.toJson(new FullApiModels.InviteRequest("one@example.com","https://example.com/schedule/one"));
        assertTrue(body.contains("\"emails\""));assertTrue(body.contains("\"inviteUrl\""));assertFalse(body.contains("\"email\""));
        var detail=gson.fromJson("{\"user_id\":\"owner\",\"collaborators\":[{\"id\":\"member\",\"fullname\":\"Friend\"}]}",FullApiModels.ItineraryDetailResponse.class);
        assertTrue(ScheduleCollaboration.mayEdit(detail,"owner"));assertFalse(ScheduleCollaboration.mayEdit(detail,"member"));
    }
    @Test public void snapshotIsIndependentAndPlannerUsesCurrentContext(){
        var old=oldStop("Lake","09:00",1); var snap=new ScheduleAiAssistant.Snapshot("Trip","Dalat",null,null,1,List.of(old));
        old.time="11:00"; assertEquals("09:00",snap.stops().get(0).time);
        assertTrue(ScheduleAiAssistant.proposalPrompt(snap,"Replace one stop").contains("09:00 Lake"));
    }
}
