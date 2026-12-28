package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class LinkedLocalDraftOwnershipDeviceTest {
    private SaveItineraryRequest draft(String id){
        Map<String,Object> row=new LinkedHashMap<>();row.put("stopId","qa_stop");row.put("name","QA private plan");row.put("time","09:00");
        return new SaveItineraryRequest(id,"QA linked draft","VN",1,0,0,Collections.singletonList(Collections.singletonList(row)));
    }
    private void login(SessionManager session,String account){
        session.saveSession("qa_token_"+account,account,"QA synthetic","qa@example.invalid");
    }
    // Wait for the normal clearSession apply() to reach disk before instrumentation exits.
    private void clearFixtureSession(Context context,SessionManager session){
        session.clearSession();
        assertTrue("Persist cleared fixture session",context.getSharedPreferences("greensteps_session",Context.MODE_PRIVATE).edit().commit());
        assertFalse("Fixture session must be signed out",session.isLoggedIn());
        assertEquals("",session.getUserId());
    }
    @Test public void clearPersistedLinkedFixtureSessionOnly(){
        Assume.assumeTrue(BuildConfig.STAGING&&!BuildConfig.STAGING_CONFIGURED);
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var session=new SessionManager(context);
        if(!session.isLoggedIn()){
            assertEquals("",session.getUserId());
            return;
        }
        String id=session.getUserId();
        // Refuse every non-fixture account, even in staging. No draft or other app data touched.
        assertTrue("Refuse to clear nonfixture user",id.matches("qa_link_[ab]_[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
            &&("qa_token_"+id).equals(session.getToken())&&"qa@example.invalid".equals(session.getUserEmail())
            &&"QA synthetic".equals(session.getUserName())&&session.getPendingBookingId()==null&&session.getPendingCapability()==null);
        clearFixtureSession(context,session);
    }
    @Test public void firstGuestLinkClaimsOwnerAndLegacyLinkFailsClosedAcrossAccounts(){
        Assume.assumeTrue(BuildConfig.STAGING&&!BuildConfig.STAGING_CONFIGURED);
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var session=new SessionManager(context);assertFalse("Never overwrite existing session",session.isLoggedIn());
        Assume.assumeTrue(session.getPendingBookingId()==null&&session.getPendingCapability()==null);
        var store=new LocalTourDraftStore(context);SharedPreferences prefs=context.getSharedPreferences("greensteps_local_tour_drafts",Context.MODE_PRIVATE);
        String owner="qa_link_a_"+UUID.randomUUID(),other="qa_link_b_"+UUID.randomUUID();
        String guest="qa_link_guest_"+UUID.randomUUID(),legacy="qa_link_legacy_"+UUID.randomUUID(),conflict="qa_link_conflict_"+UUID.randomUUID(),accountPrivate="qa_link_private_"+UUID.randomUUID();
        String cloud="iti_qa_cloud_"+UUID.randomUUID(),oldCloud="iti_qa_old_"+UUID.randomUUID(),conflictCloud="iti_qa_conflict_"+UUID.randomUUID(),privateCloud="iti_qa_private_"+UUID.randomUUID();
        try{
            assertTrue(store.save(draft(guest)));assertTrue(store.save(draft(legacy)));assertTrue(store.save(draft(conflict)));
            assertNull(store.privateOwner(guest));assertNotNull(store.load(guest));assertNotNull(store.loadWidgetGuest(guest));
            var preview=store.previewLocalClone(guest);assertNotNull(preview);
            login(session,owner);
            assertTrue(store.markCheckoutSynced(guest,cloud,owner));assertEquals(owner,store.privateOwner(guest));
            assertTrue(prefs.getBoolean("checkout_sync_was_guest:"+guest,false));
            assertEquals(guest,store.workspaceLocalId(cloud,owner));assertEquals(cloud,store.checkoutSyncedId(guest,owner));assertNotNull(store.load(guest));
            assertFalse(store.workspaceAccessible(guest,owner));assertNull(store.cloneFromPreview(preview,true));
            // Synthetic historical state: linked owner only, no private_owner and no provenance.
            assertTrue(prefs.edit().putBoolean("synced:"+legacy,true).putString("checkout_sync_owner:"+legacy,owner).putString("checkout_sync_id:"+legacy,oldCloud).commit());
            assertNull(store.privateOwner(legacy));assertNotNull(store.load(legacy));assertEquals(legacy,store.workspaceLocalId(oldCloud,owner));
            assertFalse(prefs.contains("checkout_sync_was_guest:"+legacy));
            assertTrue(prefs.edit().putBoolean("synced:"+conflict,true).putString("private_owner:"+conflict,other).putString("checkout_sync_owner:"+conflict,owner).putString("checkout_sync_id:"+conflict,conflictCloud).commit());
            assertNull(store.load(conflict));assertNull(store.workspaceLocalId(conflictCloud,owner));assertFalse(store.delete(conflict));
            assertTrue(store.saveForAccount(draft(accountPrivate),owner));assertTrue(store.markCheckoutSynced(accountPrivate,privateCloud,owner));
            assertFalse(prefs.contains("checkout_sync_was_guest:"+accountPrivate));
            session.clearSession();
            for(String id:new String[]{guest,legacy,conflict,accountPrivate}){
                assertNull(store.load(id));assertNull(store.loadWidgetGuest(id));assertNull(store.previewLocalClone(id));assertFalse(store.delete(id));
            }
            assertNull(store.workspaceLocalId(cloud,owner));assertTrue(prefs.contains("draft:"+guest));assertTrue(prefs.contains("draft:"+legacy));
            login(session,other);
            for(String id:new String[]{guest,legacy,conflict,accountPrivate}){assertNull(store.load(id));assertFalse(store.delete(id));}
            assertNull(store.workspaceLocalId(cloud,owner));assertNull(store.checkoutSyncedId(guest,owner));assertFalse(store.markCheckoutSynced(guest,cloud,other));
            session.clearSession();login(session,owner);
            assertEquals(guest,store.workspaceLocalId(cloud,owner));assertEquals(legacy,store.workspaceLocalId(oldCloud,owner));assertNotNull(store.load(guest));assertNotNull(store.load(legacy));
            // Authorized retry of existing historical linkage repairs owner but must never infer former-guest provenance.
            assertTrue(store.markCheckoutSynced(legacy,oldCloud,owner));assertEquals(owner,store.privateOwner(legacy));assertFalse(prefs.contains("checkout_sync_was_guest:"+legacy));
            assertTrue(store.markCheckoutSynced(guest,cloud,owner));assertTrue(prefs.getBoolean("checkout_sync_was_guest:"+guest,false));
        }finally{
            try{
                if(!session.isLoggedIn()||!owner.equals(session.getUserId())){session.clearSession();login(session,owner);}
                store.delete(guest);store.delete(legacy);store.delete(accountPrivate);
                // Conflicting corrupt claims are deliberately not deletable via production API.
                // Remove ONLY this test-created fixture and exact metadata keys.
                var editor=prefs.edit();for(String key:new String[]{"draft:","updated:","synced:","private_owner:","checkout_sync_id:","checkout_sync_owner:","checkout_sync_was_guest:","archived:"})editor.remove(key+conflict);
                assertTrue("Remove exact corrupt fixture",editor.commit());
            }finally{clearFixtureSession(context,session);}
        }
    }
}
