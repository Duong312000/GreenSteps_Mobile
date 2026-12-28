package com.greensteps.mobile.ui;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;

public class TripJournalTest {
    private static TripJournal.Entry note(String date,String title,long at){
        TripJournal.Entry e=TripJournal.fresh(date,"stop-1","Điểm một",at);e.title=title;return e;
    }
    @Test public void strictCalendarValidationAndOutsideRange(){
        assertTrue(TripJournal.date("2028-02-29"));assertFalse(TripJournal.date("2027-02-29"));assertFalse(TripJournal.date("2027-13-01"));assertFalse(TripJournal.date("0000-01-01"));assertFalse(TripJournal.date("2027-1-1"));
        assertTrue(TripJournal.outside("2026-12-25","2026-12-26","2026-12-29"));assertFalse(TripJournal.outside("2026-12-26","2026-12-26","2026-12-29"));
        assertFalse(TripJournal.outside("2026-12-26",null,null));
    }
    @Test public void blankDraftRejectedAndPhotoOnlyAccepted(){
        TripJournal.Entry e=note("2026-12-27"," ",1);assertFalse(TripJournal.error(e).isEmpty());
        e.media.add(new TripJournal.Media(UUID.randomUUID().toString(),100));assertEquals("",TripJournal.error(e));
    }
    @Test public void editUpdatesSameRecordAndRetainsStableStop(){
        TripJournal.State s=new TripJournal.State();TripJournal.Entry e=note("2026-12-27","Ngày đầu",1);
        assertTrue(TripJournal.commit(s,e,2));String id=e.id;
        TripJournal.Entry edited=TripJournal.copy(s.entries.get(0));edited.title="Đã sửa";edited.date="2026-12-28";
        assertTrue(TripJournal.commit(s,edited,3));assertEquals(1,s.entries.size());assertEquals(id,s.entries.get(0).id);assertEquals("stop-1",s.entries.get(0).stopId);assertEquals("Điểm một",s.entries.get(0).stopName);assertEquals(1,s.entries.get(0).createdAt);assertEquals("Đã sửa",s.entries.get(0).title);
    }
    @Test public void timelineUsesExperienceDateNotEditTime(){
        TripJournal.State s=new TripJournal.State();
        TripJournal.Entry a=note("2026-12-20","Cũ",1),b=note("2026-12-27","Mới",2);TripJournal.commit(s,a,900);TripJournal.commit(s,b,3);
        assertEquals(b.id,TripJournal.list(s,false,"").get(0).id);
    }
    @Test public void softDeleteAndRestoreKeepPhotoReferenceUntilPurge(){
        TripJournal.State s=new TripJournal.State();TripJournal.Entry e=note("2026-12-27","Ảnh",1);String photo=UUID.randomUUID().toString();e.media.add(new TripJournal.Media(photo,50));TripJournal.commit(s,e,2);
        assertFalse(TripJournal.purge(s,e.id));assertTrue(TripJournal.delete(s,e.id,3));assertTrue(TripJournal.list(s,false,"").isEmpty());assertEquals(1,TripJournal.list(s,true,"").size());assertTrue(TripJournal.references(s).contains(photo));
        assertTrue(TripJournal.restore(s,e.id));assertEquals(1,TripJournal.list(s,false,"").size());assertTrue(TripJournal.delete(s,e.id,4));assertTrue(TripJournal.purge(s,e.id));assertFalse(TripJournal.references(s).contains(photo));
    }
    @Test public void retainedDraftPhotoCannotBeRemovedWhenDiscardingIndependentEntry(){
        TripJournal.State s=new TripJournal.State();TripJournal.Entry e=note("2026-12-27","Ảnh",1);String photo=UUID.randomUUID().toString();e.media.add(new TripJournal.Media(photo,50));TripJournal.commit(s,e,2);
        s.draft=note("2026-12-27","Khác",3);s.draft.media.add(new TripJournal.Media(photo,50));TripJournal.delete(s,e.id,4);TripJournal.purge(s,e.id);assertTrue(TripJournal.references(s).contains(photo));
    }
    @Test public void mediaInvalidOrDuplicateIdsRejected(){
        TripJournal.Entry e=note("2026-12-27","Ảnh",1);e.media.add(new TripJournal.Media("../unsafe",10));assertFalse(TripJournal.error(e).isEmpty());e.media.clear();
        String id=UUID.randomUUID().toString();e.media.add(new TripJournal.Media(id,50));e.media.add(new TripJournal.Media(id,50));assertFalse(TripJournal.error(e).isEmpty());
    }
    @Test public void filterIncludesOnlySelectedStopAndRetainsSnapshots(){
        TripJournal.State s=new TripJournal.State();TripJournal.Entry a=note("2026-12-27","A",1),b=note("2026-12-27","B",2);b.stopId="stop-2";
        TripJournal.commit(s,a,3);TripJournal.commit(s,b,4);assertEquals(1,TripJournal.list(s,false,"stop-1").size());assertEquals(a.id,TripJournal.list(s,false,"stop-1").get(0).id);
    }
    @Test public void persistedPendingQueueBelongsOnlyToCurrentDraft(){
        TripJournal.State s=new TripJournal.State();s.draft=note("2026-12-27","Nháp",1);s.pendingEntryId=s.draft.id;s.pendingUris.add("content://a");s.pendingOwnedUris.add("content://a");
        TripJournal.normalize(s);assertEquals(1,s.pendingUris.size());assertEquals(1,s.pendingOwnedUris.size());
        s.pendingEntryId="wrong";TripJournal.normalize(s);assertTrue(s.pendingUris.isEmpty());assertTrue(s.pendingOwnedUris.isEmpty());
    }
}