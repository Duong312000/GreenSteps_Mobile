package com.greensteps.mobile.data.local;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest;
import com.greensteps.mobile.ui.TripOverviewActivity;
import java.io.File;
import java.util.*;
import org.junit.Test;
import org.junit.Assume;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LocalItineraryCloneDeviceTest {
    private SaveItineraryRequest draft(String id){
        Map<String,Object> row=new LinkedHashMap<>();
        row.put("stopId","qa_old_stop");row.put("name","QA Museum");row.put("time","09:00");row.put("note","QA planned note");row.put("cost",12000);row.put("lat",11.94);row.put("lng",108.45);row.put("serviceId","QA_TEST_SERVICE");
        row.put("bookingId","QA_OLD_BOOKING");row.put("operation_status","completed");row.put("paymentStatus","paid");
        var d=new SaveItineraryRequest(id,"QA clone","VN",1,12000,0,Collections.singletonList(Collections.singletonList(row)));
        d.startDate="2030-01-02";d.endDate="2030-01-02";d.baseRevision=2L;d.opId="qa_old_operation";return d;
    }
    @Test public void guestClonePreviewOneUseSourceUnchangedAndNoWorkspaceLinkage(){
        Assume.assumeTrue(BuildConfig.STAGING);
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();var session=new SessionManager(context);
        assertFalse("Do not overwrite an existing account",session.isLoggedIn());
        var store=new LocalTourDraftStore(context);String source="qa_clone_guest_"+UUID.randomUUID();String copyId=null;
        var prefs=context.getSharedPreferences("greensteps_local_tour_drafts",android.content.Context.MODE_PRIVATE);
        assertTrue(store.save(draft(source)));
        File sentinelFolder=new File(new File(context.getNoBackupFilesDir(),"trip_workspace_v1"),TripHubCache.cacheKey("local-device","trip:"+source));
        try{
            String before=prefs.getString("draft:"+source,null);int countBefore=store.list().size();
            var ws=TripWorkspace.open(context,TripWorkspace.intent(context,TripOverviewActivity.class,source,true));assertNotNull(ws);assertTrue(ws.write("qa_clone_progress",Collections.singletonMap("value","QA-only")));
            var preview=store.previewLocalClone(source);assertNotNull(preview);assertFalse(preview.accountPrivate);assertEquals(1,preview.stops);assertEquals(countBefore,store.list().size());
            var copy=store.cloneFromPreview(preview,true);assertNotNull(copy);copyId=copy.id;
            assertTrue(store.canOpenClone(preview,copy.id));assertFalse(store.canOpenClone(preview,source));assertNull(store.cloneFromPreview(preview,true));
            assertEquals(before,prefs.getString("draft:"+source,null));assertNull(store.privateOwner(copy.id));assertNull(store.sourceTourFor(copy.id));
            assertNull(copy.opId);assertNull(copy.baseRevision);assertEquals("2030-01-02",copy.startDate);
            Map<String,Object> row=copy.daysData.get(0).get(0);assertNotEquals("qa_old_stop",row.get("stopId"));assertFalse(row.containsKey("bookingId"));assertFalse(row.containsKey("operation_status"));assertFalse(row.containsKey("paymentStatus"));
            assertEquals("QA planned note",row.get("note"));assertEquals("QA_TEST_SERVICE",row.get("serviceId"));
            var newWorkspace=TripWorkspace.open(context,TripWorkspace.intent(context,TripOverviewActivity.class,copy.id,true));assertNotNull(newWorkspace);assertNull(newWorkspace.read("qa_clone_progress",Map.class));assertFalse(newWorkspace.hasPrivateRecords());
            assertEquals("QA-only",ws.read("qa_clone_progress",Map.class).get("value"));
            var changed=store.previewLocalClone(source);assertNotNull(changed);var updated=store.load(source);updated.name="QA changed";assertTrue(store.save(updated));assertNull(store.cloneFromPreview(changed,true));
            var archived=store.previewLocalClone(source);assertNotNull(archived);assertTrue(store.setArchived(source,true));assertNull(store.cloneFromPreview(archived,false));assertNull(store.previewLocalClone(source));assertTrue(store.setArchived(source,false));
        }finally{
            if(copyId!=null)store.delete(copyId);store.delete(source);
            // Only this generated fixture's sentinel, not a real workspace or recursive directory.
            for(String file:new String[]{"qa_clone_progress.json","qa_clone_progress.json.bak","qa_clone_progress.json.new"})new File(sentinelFolder,file).delete();
            if(sentinelFolder.isDirectory()&&sentinelFolder.list()!=null&&sentinelFolder.list().length==0)sentinelFolder.delete();
        }
    }
    @Test public void privateCloneNeverBecomesGuestAndStaleSessionOrSyncedSourceFails(){
        Assume.assumeTrue(BuildConfig.STAGING);
        var context=InstrumentationRegistry.getInstrumentation().getTargetContext();var session=new SessionManager(context);
        assertFalse("Do not overwrite existing account",session.isLoggedIn());
        var store=new LocalTourDraftStore(context);String owner="qa_clone_owner_"+UUID.randomUUID(),source="qa_clone_private_"+UUID.randomUUID(),linked="qa_clone_linked_"+UUID.randomUUID(),copyId=null;
        try{
            session.saveSession("qa_clone_token",owner,"QA fixture","qa@example.invalid");assertTrue(store.saveForAccount(draft(source),owner));
            var preview=store.previewLocalClone(source);assertNotNull(preview);assertTrue(preview.accountPrivate);
            var copy=store.cloneFromPreview(preview,false);assertNotNull(copy);copyId=copy.id;
            assertEquals(owner,store.privateOwner(copy.id));assertNull(copy.startDate);assertNull(copy.endDate);assertTrue(store.canOpenClone(preview,copy.id));assertNotEquals("qa_old_stop",copy.daysData.get(0).get(0).get("stopId"));
            var stale=store.previewLocalClone(source);assertNotNull(stale);session.clearSession();
            assertNull(store.load(source));assertNull(store.load(copy.id));assertNull(store.previewLocalClone(source));assertNull(store.cloneFromPreview(stale,true));assertFalse(store.canOpenClone(preview,copy.id));
            session.saveSession("qa_other_token","qa_other_"+UUID.randomUUID(),"QA other","qa-other@example.invalid");
            assertNull(store.load(copy.id));assertNull(store.previewLocalClone(source));
            session.clearSession();session.saveSession("qa_new_token",owner,"QA fixture","qa@example.invalid");
            assertNotNull(store.load(copy.id));assertNull("Old session preview cannot resurrect",store.cloneFromPreview(stale,true));
            assertTrue(store.saveForAccount(draft(linked),owner));var previous=store.previewLocalClone(linked);assertNotNull(previous);
            assertTrue(store.markCheckoutSynced(linked,"iti_qa_linked_"+UUID.randomUUID(),owner));assertNull(store.cloneFromPreview(previous,true));assertNull(store.previewLocalClone(linked));
        }finally{
            if(!session.isLoggedIn()||!owner.equals(session.getUserId())){session.clearSession();session.saveSession("qa_cleanup_token",owner,"QA fixture","qa@example.invalid");}
            try{if(copyId!=null)store.delete(copyId);store.delete(source);store.delete(linked);}
            finally{
                session.clearSession();
                assertTrue("Persist cleared fixture session",context.getSharedPreferences("greensteps_session",android.content.Context.MODE_PRIVATE).edit().commit());
                assertFalse(session.isLoggedIn());
            }
        }
    }
}
