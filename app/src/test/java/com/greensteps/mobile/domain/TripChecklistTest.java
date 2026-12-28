package com.greensteps.mobile.domain;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.greensteps.mobile.domain.TripChecklist.*;

public class TripChecklistTest {
    private Item item(String title,String category,int qty,int done){
        return create(title,category,"","","",qty,done,false);
    }
    private State sample(){
        State s=new State();add(s,item("Áo khoác","Hành lý",2,1));return s;
    }
    @Test public void emptyIsNotComplete(){
        Summary s=summary(new State(),"2026-12-27");assertEquals(0,s.items);assertEquals(0,s.done);assertEquals(0,s.quantity);
    }
    @Test public void quantityPartialAndToggle(){
        State s=sample();Item i=s.items.get(0);assertFalse(i.done());assertEquals(1,summary(s,"2026-12-27").completed);
        setCompleted(s,i.id,2);assertTrue(i.done());assertEquals(1,summary(s,"2026-12-27").done);
        toggle(s,i.id);assertEquals(0,i.completedQuantity);toggle(s,i.id);assertEquals(2,i.completedQuantity);
    }
    @Test public void quantityIncreaseKeepsActualProgress(){
        State s=sample();Item next=s.items.get(0).copy();next.quantity=3;edit(s,next);
        assertEquals(1,s.items.get(0).completedQuantity);assertFalse(s.items.get(0).done());
    }
    @Test(expected=IllegalArgumentException.class) public void quantityCannotDropBelowActual(){
        State s=sample();setCompleted(s,s.items.get(0).id,2);Item copy=s.items.get(0).copy();copy.quantity=1;edit(s,copy);
    }
    @Test(expected=IllegalArgumentException.class) public void cannotCompleteMoreThanRequired(){
        State s=sample();setCompleted(s,s.items.get(0).id,3);
    }
    @Test public void duplicateMergeOnlyCompatible(){
        State s=sample();Item added=item("áo khoác","hành lý",2,2);
        Item duplicate=duplicate(s,added.title,added.category,null);assertNotNull(duplicate);assertTrue(mergeCompatible(duplicate,added));
        merge(s,duplicate.id,added);assertEquals(4,duplicate.quantity);assertEquals(3,duplicate.completedQuantity);
        added.note="Riêng";assertFalse(mergeCompatible(duplicate,added));assertEquals(1,s.items.size());
    }
    @Test public void templatePreviewDoesNotAutoApplyAndRepeatedTemplateKeepsDone(){
        State s=new State();List<Suggestion> list=suggestions("Đà Lạt",3);assertEquals(0,s.items.size());
        Suggestion chosen=list.stream().filter(x->x.id.equals("hill:jacket")).findFirst().get();
        assertEquals(1,applySuggestions(s,list,Collections.singleton(chosen.id)));
        Item i=byTemplate(s,chosen.id);setCompleted(s,i.id,i.quantity);
        assertEquals(0,applySuggestions(s,list,Collections.singleton(chosen.id)));assertTrue(i.done());
        delete(s,i.id,5);assertEquals(1,applySuggestions(s,list,Collections.singleton(chosen.id)));
        assertEquals(i.id,byTemplate(s,chosen.id).id);assertTrue(i.done());assertEquals(1,activeCount(s));
    }
    @Test public void templateMatchesExistingManualTitle(){
        State s=new State();add(s,item("Bình nước cá nhân","Hành lý",1,1));
        List<Suggestion> rows=suggestions("",1);assertEquals(0,applySuggestions(s,rows,Collections.singleton("bag:water")));
        assertEquals(1,s.items.size());assertTrue(s.items.get(0).done());
    }
    @Test public void suggestionContextIsBroadAndNeverChangesExistingItems(){
        Set<String> sea=new HashSet<>(),hill=new HashSet<>();
        for(Suggestion row:suggestions("Phú Quốc",2))sea.add(row.id);
        for(Suggestion row:suggestions("Đà Lạt",2))hill.add(row.id);
        assertTrue(sea.contains("beach:hat"));assertTrue(hill.contains("hill:jacket"));assertFalse(sea.contains("hill:jacket"));
    }
    @Test public void deleteRestoreAndGroupOperationsPreserveIdentity(){
        State s=sample();Item i=s.items.get(0);String id=i.id;delete(s,id,10);
        assertEquals(0,activeCount(s));assertEquals(1,deletedCount(s));restore(s,id);
        assertEquals(1,i.completedQuantity);renameGroup(s,"Hành lý","Túi riêng");assertEquals("Túi riêng",i.category);
        moveGroupToOther(s,"Túi riêng");assertEquals(OTHER,i.category);
        deleteGroup(s,OTHER,12);assertEquals(0,summary(s,"2026-12-27").items);
        restore(s,id);assertEquals(id,s.items.get(0).id);
    }
    @Test public void purgeNeverDeletesActive(){
        State s=sample();Item hidden=item("Mục bỏ","Khác",1,0);add(s,hidden);delete(s,hidden.id,1);
        purgeDeleted(s);assertEquals(1,s.items.size());assertEquals(0,deletedCount(s));
    }
    @Test public void moveWithinGroupIgnoresOtherGroupAndDeletedItems(){
        State s=sample();Item other=item("Giấy tờ","Giấy tờ",1,0),b=item("Nón","Hành lý",1,1),c=item("Áo mưa","Hành lý",1,0);
        add(s,other);add(s,b);add(s,c);delete(s,b.id,100);moveWithinGroup(s,c.id,-1);
        assertEquals(c.id,s.items.get(0).id);assertEquals("Giấy tờ",s.items.get(1).title);
    }
    @Test public void dueDateStrictAndOverdueOnlyPending(){
        assertTrue(validDate("2024-02-29"));assertFalse(validDate("2025-02-29"));assertFalse(validDate("2026-13-01"));assertFalse(validDate("2026-1-1"));
        State s=sample();Item i=s.items.get(0);i.dueDate="2026-12-26";
        assertTrue(overdue(i,"2026-12-27"));assertFalse(overdue(i,"2026-12-26"));
        toggle(s,i.id);assertFalse(overdue(i,"2026-12-27"));
    }
    @Test public void localAssigneeFiltersAndNoCompletedDeletedRows(){
        State s=sample();Item own=s.items.get(0),other=create("Ví","Giấy tờ","Bạn A","","",1,1,false);
        add(s,other);assertTrue(visible(own,Filter.MINE));assertTrue(visible(other,Filter.ASSIGNED));assertTrue(visible(other,Filter.DONE));
        delete(s,other.id,10);assertFalse(visible(other,Filter.DONE));assertEquals(0,summary(s,"2026-12-27").done);
    }
    @Test public void legacyMigrationIsIdempotentAndKeepsNoteDuplicates(){
        LegacyNotebook old=new LegacyNotebook();old.note="Ghi chú nguyên bản\n ";
        LegacyCheck a=new LegacyCheck();a.text="Áo";a.done=true;LegacyCheck b=new LegacyCheck();b.text="Áo";b.done=false;
        old.checklist.add(a);old.checklist.add(b);
        State s=migrate(new State(),old);assertTrue(s.legacyMigrated);assertEquals(old.note,s.note);assertEquals(2,s.items.size());
        assertTrue(s.items.get(0).done());assertFalse(s.items.get(1).done());assertNotEquals(s.items.get(0).id,s.items.get(1).id);
        assertEquals(2,migrate(s,old).items.size());
    }
    @Test public void copyChecklistNeverCopiesNotesAssigneesOrDates(){
        State a=sample();Item old=a.items.get(0);old.assignee="Bạn A";old.dueDate="2027-01-01";old.note="riêng";old.templateId="t";
        State b=new State();assertEquals(1,copyPreparation(b,a,false));
        Item copied=b.items.get(0);assertNotEquals(old.id,copied.id);assertEquals("",copied.note);assertEquals("",copied.dueDate);assertEquals("",copied.assignee);
        assertEquals("",copied.templateId);assertEquals(0,copied.completedQuantity);assertEquals(0,copyPreparation(b,a,false));
        State c=new State();assertEquals(1,copyPreparation(c,a,true));assertEquals(1,c.items.get(0).completedQuantity);
    }
    @Test public void undoSnapshotNotMutatedByChanges(){
        State s=sample();State previous=s.copy();completeAll(s,true);assertEquals(1,previous.items.get(0).completedQuantity);assertEquals(0,summary(previous,"2026-12-27").done);
    }
    @Test(expected=IllegalArgumentException.class) public void corruptStateRejectsDuplicateIds(){
        State s=sample();s.items.add(s.items.get(0).copy());validate(s);
    }
    private long vn(String date) throws Exception {
        java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.ROOT);
        f.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));f.setLenient(false);return f.parse(date).getTime();
    }
    @Test public void reminderGroupedByDateAndIgnoresDoneDeletedOrUndated() throws Exception {
        State s=sample();Item a=s.items.get(0);a.dueDate="2027-01-02";
        Item b=item("Pin","Thiết bị",1,0);b.dueDate=a.dueDate;add(s,b);
        Item c=item("Vé","Giấy tờ",1,1);c.dueDate=a.dueDate;add(s,c);
        Item deleted=item("Mũ","Hành lý",1,0);deleted.dueDate=a.dueDate;add(s,deleted);delete(s,deleted.id,5);
        add(s,item("Không hạn","Khác",1,0));
        List<Reminder> result=reminders(s,0,vn("2027-01-01 12:00"));
        assertEquals(1,result.size());assertEquals(2,result.get(0).count);assertEquals(vn("2027-01-01 18:00"),result.get(0).triggerAt);
        assertEquals(vn("2027-01-03 00:00"),result.get(0).expiresAt);assertEquals("2027-01-02",result.get(0).dueDate);
    }
    @Test public void reminderDateOnlyTimingAndNoPastOrDuplicate() throws Exception {
        State s=sample();s.items.get(0).dueDate="2027-01-02";
        List<Reminder> result=reminders(s,1,vn("2027-01-02 07:59"));
        assertEquals(1,result.size());assertEquals(vn("2027-01-02 08:00"),result.get(0).triggerAt);
        assertTrue(reminders(s,1,vn("2027-01-02 08:00")).isEmpty());
        assertTrue(reminders(s,9,vn("2027-01-01 00:00")).isEmpty());
        toggle(s,s.items.get(0).id);assertTrue(reminders(s,1,vn("2027-01-01 00:00")).isEmpty());
        toggle(s,s.items.get(0).id);assertEquals(1,reminders(s,1,vn("2027-01-01 00:00")).size());
    }

}
