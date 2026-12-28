package com.greensteps.mobile.domain;

import org.junit.Test;
import com.google.gson.*;
import static org.junit.Assert.*;
import com.greensteps.mobile.domain.TripGroupChecklist.*;
import com.greensteps.mobile.domain.TripGroupChecklist.Record;

public class TripGroupChecklistTest {
    private JsonObject payload(){
        return TripGroupChecklist.create("Áo khoác","Hành lý",2,1,true,"2027-01-01","ghi chú chung","editor-a").json();
    }
    private JsonObject row(String id,long rev,boolean removed){
        JsonObject r=new JsonObject();r.addProperty("id",id);r.addProperty("authorId","owner");r.addProperty("revision",rev);
        r.addProperty("deleted",removed);r.add("payload",payload());return r;
    }
    private JsonObject member(String id,String role){
        JsonObject m=new JsonObject();m.addProperty("id",id);m.addProperty("fullname","Tên "+id);m.addProperty("role",role);return m;
    }
    private JsonObject response(String role){
        JsonObject body=new JsonObject();body.addProperty("success",true);body.addProperty("role",role);
        JsonArray people=new JsonArray();people.add(member("owner","owner"));people.add(member("editor-a","editor"));people.add(member("viewer","viewer"));
        body.add("members",people);JsonArray rows=new JsonArray();rows.add(row("item-a",1,false));body.add("items",rows);return body;
    }
    @Test public void parseVerifiedMemberListAndRevision(){
        ViewData data=TripGroupChecklist.list(response("editor"));
        assertTrue(TripGroupChecklist.canWrite(data.role));assertEquals(3,data.members.size());assertEquals(1,data.items.size());
        assertEquals("editor-a",data.item("item-a").payload.assigneeId);assertEquals(1,data.item("item-a").revision);
        assertTrue(data.member("editor-a").assignable());assertFalse(data.member("viewer").assignable());
    }
    @Test public void viewerReadonly(){assertFalse(TripGroupChecklist.canWrite(TripGroupChecklist.list(response("viewer")).role));}
    @Test(expected=IllegalArgumentException.class) public void malformedRoleRejected(){TripGroupChecklist.list(response("guest"));}
    @Test(expected=IllegalArgumentException.class) public void duplicateItemRejected(){
        JsonObject b=response("editor");b.getAsJsonArray("items").add(row("item-a",2,false));TripGroupChecklist.list(b);
    }
    @Test(expected=IllegalArgumentException.class) public void deletedItemCannotLeakIntoActiveList(){
        JsonObject b=response("editor");b.getAsJsonArray("items").add(row("removed",1,true));TripGroupChecklist.list(b);
    }
    @Test(expected=IllegalArgumentException.class) public void numericCoercionRejected(){
        JsonObject p=payload();p.addProperty("quantity","2");TripGroupChecklist.payload(p);
    }
    @Test(expected=IllegalArgumentException.class) public void fractionalQuantityRejected(){
        JsonObject p=payload();p.addProperty("completedQuantity",1.5);TripGroupChecklist.payload(p);
    }
    @Test(expected=IllegalArgumentException.class) public void privateFieldCannotEnterSharedPayload(){
        JsonObject p=payload();p.addProperty("privateNotebook","secret");TripGroupChecklist.payload(p);
    }
    @Test public void formerAssignmentCannotResendReadOnlyProjection(){
        JsonObject projected=payload();projected.add("assigneeId",JsonNull.INSTANCE);projected.addProperty("formerAssignee",true);
        Payload parsed=TripGroupChecklist.payload(projected);assertTrue(parsed.formerAssignee);assertNull(parsed.assigneeId);
        assertFalse(parsed.json().has("formerAssignee"));
    }
    @Test public void pendingSameOpIdAndRevisionAfterProcessDeath(){
        Pending staged=Pending.createOperation("update","item-a",4,payload());
        String serialized=new Gson().toJson(staged);Pending restored=new Gson().fromJson(serialized,Pending.class);restored.validate();
        assertEquals(staged.opId,restored.opId);assertEquals(staged.request(),restored.request());assertFalse(restored.rejected());
        restored.rejection="HTTP_409";assertTrue(restored.rejected());
        assertEquals(staged.request(),restored.request()); // marker stays local and not on the wire
    }
    @Test public void operationRequiresMatchingRecordAndNewRevision(){
        Pending p=Pending.createOperation("update","item-a",4,payload());
        assertTrue(p.matches(TripGroupChecklist.record(row("item-a",5,false))));
        assertFalse(p.matches(TripGroupChecklist.record(row("item-a",4,false))));
        assertFalse(p.matches(TripGroupChecklist.record(row("item-a",5,true))));
        assertFalse(p.matches(TripGroupChecklist.record(row("different",5,false))));
        Pending del=Pending.createOperation("delete","item-a",4,new JsonObject());
        assertTrue(del.matches(TripGroupChecklist.record(row("item-a",5,true))));
    }
    @Test(expected=IllegalArgumentException.class) public void noCreateWithNonzeroRevision(){
        Pending.createOperation("create","new",2,payload());
    }
    @Test(expected=IllegalArgumentException.class) public void noDeleteWithPayload(){
        Pending.createOperation("delete","old",2,payload());
    }
}
