package com.greensteps.mobile;

import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripWorkspaceDeviceTest {
    public static class TestRecord {public String value;public TestRecord(){}TestRecord(String v){value=v;}}
    @Test public void localWorkspaceIsolatedAndStableAfterReopen(){
        var c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        var store=new LocalTourDraftStore(c);
        String id="qa_workspace_"+UUID.randomUUID(),other=id+"_other";
        var d=new FullApiModels.SaveItineraryRequest(id,"QA Workspace","VN",2,0,0,List.of(List.of(Map.of("name","QA stop")),List.of()));
        var d2=new FullApiModels.SaveItineraryRequest(other,"QA other","VN",1,0,0,List.of(List.of()));
        assertTrue(store.save(d));assertTrue(store.save(d2));
        try{
            var intent=TripWorkspace.intent(c,TripOverviewActivity.class,id,true);
            var workspace=TripWorkspace.open(c,intent);assertNotNull(workspace);assertEquals(2,workspace.days);
            assertNotNull(workspace.stops.get(0).id());String stopId=workspace.stops.get(0).id();
            assertTrue(workspace.write("qa-1",new TestRecord("private")));
            assertTrue(workspace.exists("qa-1"));assertFalse(workspace.write("../outside",new TestRecord("bad")));
            var reopened=TripWorkspace.open(c,intent);assertNotNull(reopened);
            assertEquals(stopId,reopened.stops.get(0).id());assertEquals("private",reopened.read("qa-1",TestRecord.class).value);
            var second=TripWorkspace.open(c,TripWorkspace.intent(c,TripOverviewActivity.class,other,true));assertNotNull(second);
            assertNull(second.read("qa-1",TestRecord.class));
            var stale=new Intent(intent).putExtra("workspace_session","__qa_wrong_account__");
            assertNull(TripWorkspace.open(c,stale));
            assertTrue(store.delete(id));assertFalse(reopened.isCurrent(c));assertNull(reopened.read("qa-1",TestRecord.class));
        }finally{store.delete(id);store.delete(other);}
    }
}