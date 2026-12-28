package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.*;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class TripToolsOfflineSmokeTest {
    @Test public void allFourPrivateToolsOpenForSavedDeviceTrip(){
        var instrumentation=InstrumentationRegistry.getInstrumentation();
        var context=instrumentation.getTargetContext();var store=new LocalTourDraftStore(context);
        String id="qa_tools_"+UUID.randomUUID();
        var draft=new FullApiModels.SaveItineraryRequest(id,"QA local trip","Đà Lạt",2,0,0,List.of(List.of(Map.of("name","QA stop","time","08:30","address","QA address")),List.of()));
        assertTrue(store.save(draft));
        try{
            for(Class<?> screen:List.of(TripOverviewActivity.class,TripTodayActivity.class,TripChecklistActivity.class,TripExpensesActivity.class,TripJournalActivity.class)){
                Activity activity=instrumentation.startActivitySync(TripWorkspace.intent(context,screen,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                try{
                    instrumentation.waitForIdleSync();
                    instrumentation.runOnMainSync(()->assertFalse("Screen must remain open: "+screen.getSimpleName(),activity.isFinishing()));
                }finally{instrumentation.runOnMainSync(activity::finish);}
                instrumentation.waitForIdleSync();
            }
        }finally{store.delete(id);}
    }
}