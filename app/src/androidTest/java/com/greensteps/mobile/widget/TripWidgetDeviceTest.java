package com.greensteps.mobile.widget;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripTodayLogic;
import com.greensteps.mobile.domain.TripWidgetLogic.Kind;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import java.io.File;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripWidgetDeviceTest {
    @Test public void localWidgetProjectionRejectsArchivedAndInvalidHostWithoutNetwork(){
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        org.junit.Assume.assumeTrue(c.getPackageName().endsWith(".staging"));org.junit.Assume.assumeFalse(new SessionManager(c).isLoggedIn());
        var drafts=new LocalTourDraftStore(c);String id="qa_widget_"+UUID.randomUUID();
        int fakeId=Integer.MAX_VALUE-1000-new Random().nextInt(100000);
        assertFalse(TripWidgetProvider.validId(c,fakeId));
        var draft=new FullApiModels.SaveItineraryRequest(id,"QA private title","QA private destination",1,0,0,List.of(List.of(Map.of("name","QA private stop","time","09:00","address","QA private address"))));
        draft.startDate="2026-12-27";draft.endDate="2026-12-27";
        assertTrue(drafts.save(draft));
        try{
            assertNotNull(drafts.loadWidgetGuest(id));assertNotNull(TripWorkspace.openWidgetGuest(c,id));
            assertFalse(TripWidgetProvider.configure(c,fakeId,id)); // invalid hosts cannot configure by arbitrary extras
            assertTrue(TripWidgetStore.write(c,fakeId,id));
            assertEquals(id,TripWidgetStore.read(c,fakeId));
            var snapshot=TripWidgetProvider.projection(c,fakeId,TripTodayLogic.date("2026-12-27")+8*3600000);
            assertEquals(Kind.TIMED,snapshot.kind());assertFalse(snapshot.toString().contains("QA private"));
            assertTrue(drafts.setArchived(id,true));
            assertNull(drafts.loadWidgetGuest(id));assertNull(TripWorkspace.openWidgetGuest(c,id));
            assertEquals(Kind.UNAVAILABLE,TripWidgetProvider.projection(c,fakeId,System.currentTimeMillis()).kind());
            assertNull(TripWidgetStore.read(c,fakeId));
            assertTrue(drafts.setArchived(id,false));assertNull(TripWidgetStore.read(c,fakeId)); // never silently restore
        }finally{TripWidgetStore.remove(c,fakeId);drafts.delete(id);}
    }
}