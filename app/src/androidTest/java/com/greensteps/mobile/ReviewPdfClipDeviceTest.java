package com.greensteps.mobile;
import android.app.Activity;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import android.widget.Toast;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class) @SdkSuppress(minSdkVersion=29)
public class ReviewPdfClipDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View r,String text){if(r.isShown()&&r instanceof TextView&&text.equals(((TextView)r).getText().toString()))return r;if(r instanceof ViewGroup){var g=(ViewGroup)r;for(int i=0;i<g.getChildCount();i++){View f=find(g.getChildAt(i),text);if(f!=null)return f;}}return null;}
    private View waitText(String text){View[] got={null};for(int i=0;i<90;i++){device.runOnMainSync(()->{for(View r:WindowInspector.getGlobalWindowViews()){View f=find(r,text);if(f!=null){got[0]=f;break;}}});if(got[0]!=null)return got[0];SystemClock.sleep(150);}throw new AssertionError("Missing "+text);}
    private void click(String text){View v=waitText(text);device.runOnMainSync(()->assertTrue(v.performClick()));SystemClock.sleep(800);}
    @Test public void recordPdfSharePreview()throws Exception{
        String run=InstrumentationRegistry.getArguments().getString("reviewRun");org.junit.Assume.assumeTrue(run!=null&&BuildConfig.STAGING);
        var c=device.getTargetContext();assertFalse(new SessionManager(c).isLoggedIn());
        var store=new LocalTourDraftStore(c);String id="qa_pdf_review_"+UUID.randomUUID();
        var days=List.of(List.of(Map.<String,Object>of("name","Hồ Xuân Hương","time","08:00","address","Phường 1, Đà Lạt"),Map.<String,Object>of("name","Vườn hoa thành phố","time","10:30","address","Đường Trần Nhân Tông, Đà Lạt")),List.of(Map.<String,Object>of("name","Thung lũng Tình Yêu","time","08:30","address","Đường Mai Anh Đào, Đà Lạt"),Map.<String,Object>of("name","Chợ Đà Lạt","time","17:00","address","Phường 1, Đà Lạt")));
        assertTrue(store.save(new FullApiModels.SaveItineraryRequest(id,"Đà Lạt • 2 ngày xanh","Đà Lạt",2,650000,0,days)));
        Activity activity=null;long began=SystemClock.elapsedRealtime();boolean started=false;
        try{
            activity=device.startActivitySync(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitText("Chia sẻ lịch trình PDF");
            Log.i("GSReview","READY-"+run);started=true;SystemClock.sleep(2800);
            device.runOnMainSync(()->Toast.makeText(c,"3. CONTENT PROVIDER • Chia sẻ PDF",Toast.LENGTH_LONG).show());
            click("Chia sẻ lịch trình PDF");waitText("Tạo PDF");SystemClock.sleep(3000);click("Tạo PDF");SystemClock.sleep(5000);
            // Do not choose any recipient; file creation and system sheet are user-visible.
            Log.i("GSReview","DONE-"+run);SystemClock.sleep(Math.max(1000,24000-(SystemClock.elapsedRealtime()-began)));
        }finally{
            if(started)SystemClock.sleep(Math.max(1000,30000-(SystemClock.elapsedRealtime()-began)));
            if(activity!=null){Activity a=activity;device.runOnMainSync(a::finish);}store.delete(id);
        }
    }
}
