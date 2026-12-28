package com.greensteps.mobile;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.ui.TripOverviewActivity;
import com.greensteps.mobile.ui.TripChecklistActivity;
import com.greensteps.mobile.ui.TripExpensesActivity;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class) @SdkSuppress(minSdkVersion=29)
public class CourseReviewClipDeviceTest {
    private final android.app.Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private View find(View r,String s,boolean hint,boolean exact){
        if(r.isShown()&&r instanceof TextView){TextView t=(TextView)r;CharSequence v=hint?t.getHint():t.getText();if(v!=null&&(exact?v.toString().equals(s):v.toString().contains(s)))return r;}
        if(r instanceof ViewGroup){ViewGroup g=(ViewGroup)r;for(int i=0;i<g.getChildCount();i++){View v=find(g.getChildAt(i),s,hint,exact);if(v!=null)return v;}}return null;
    }
    private View waitText(String s,boolean hint,boolean exact){View[] v={null};for(int i=0;i<80;i++){device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){View got=find(root,s,hint,exact);if(got!=null){v[0]=got;break;}}});if(v[0]!=null)return v[0];SystemClock.sleep(150);}throw new AssertionError("Missing "+s);}
    private void reveal(View v){device.runOnMainSync(()->v.requestRectangleOnScreen(new Rect(0,0,v.getWidth(),v.getHeight()),false));SystemClock.sleep(550);}
    private void click(String s,boolean exact){View v=waitText(s,false,exact);reveal(v);device.runOnMainSync(()->{View a=v;while(a!=null&&!a.isClickable()&&a.getParent() instanceof View)a=(View)a.getParent();assertTrue(a!=null&&a.performClick());});SystemClock.sleep(650);}
    private void fill(String hint,String value){View v=waitText(hint,true,false);reveal(v);device.runOnMainSync(()->((EditText)v).setText(value));SystemClock.sleep(500);}
    private void pause(long ms){SystemClock.sleep(ms);}
    private void back(){device.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK);pause(900);}
    private void caption(String text){device.runOnMainSync(()->Toast.makeText(device.getTargetContext(),text,Toast.LENGTH_LONG).show());}
    private ListView list(View v){if(v instanceof ListView&&v.isShown())return (ListView)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){ListView l=list(g.getChildAt(i));if(l!=null)return l;}}return null;}
    private void chooseTemplates(){
        ListView[] target={null};device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews()){if(find(root,"Chọn gợi ý hành lý",false,true)==null)continue;target[0]=list(root);if(target[0]!=null)break;}assertNotNull(target[0]);assertTrue(target[0].getChildCount()>=3);});
        for(int index:new int[]{0,2}){
            float[] pt={0,0};device.runOnMainSync(()->{View row=target[0].getChildAt(index);int[] loc=new int[2];row.getLocationOnScreen(loc);pt[0]=loc[0]+row.getWidth()/2f;pt[1]=loc[1]+row.getHeight()/2f;});
            long time=SystemClock.uptimeMillis();
            var down=android.view.MotionEvent.obtain(time,time,android.view.MotionEvent.ACTION_DOWN,pt[0],pt[1],0);
            var up=android.view.MotionEvent.obtain(time,time+80,android.view.MotionEvent.ACTION_UP,pt[0],pt[1],0);
            device.sendPointerSync(down);device.sendPointerSync(up);down.recycle();up.recycle();pause(450);
            device.runOnMainSync(()->assertTrue("Template row selected",target[0].isItemChecked(index)));
        }
        pause(1000);
    }
    private void gone(String text){
        for(int i=0;i<45;i++){boolean[] present={false};device.runOnMainSync(()->{for(View root:WindowInspector.getGlobalWindowViews())if(find(root,text,false,true)!=null){present[0]=true;break;}});if(!present[0])return;pause(120);}throw new AssertionError("Dialog still visible: "+text);
    }
    @Test public void recordActualThreeNewFeatures()throws Exception{
        String run=InstrumentationRegistry.getArguments().getString("reviewRun");org.junit.Assume.assumeTrue(run!=null&&BuildConfig.STAGING);
        var c=device.getTargetContext();assertFalse("Review only with synthetic guest session",new SessionManager(c).isLoggedIn());
        var store=new LocalTourDraftStore(c);String id="qa_review_"+UUID.randomUUID();
        var days=List.of(List.of(Map.<String,Object>of("name","Hồ Xuân Hương","time","08:00","address","Phường 1, Đà Lạt"),Map.<String,Object>of("name","Vườn hoa thành phố","time","10:30","address","Đường Trần Nhân Tông, Đà Lạt")),List.of(Map.<String,Object>of("name","Thung lũng Tình Yêu","time","08:30","address","Đường Mai Anh Đào, Đà Lạt"),Map.<String,Object>of("name","Chợ Đà Lạt","time","17:00","address","Phường 1, Đà Lạt")));
        assertTrue(store.save(new FullApiModels.SaveItineraryRequest(id,"Đà Lạt • 2 ngày xanh","Đà Lạt",2,650000,0,days)));
        Activity overview=null,checklist=null,expenses=null,overview2=null;boolean ready=false;
        long start=SystemClock.elapsedRealtime();
        try{
            overview=device.startActivitySync(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitText("Đà Lạt • 2 ngày xanh",false,true);
            Log.i("GSReview","READY-"+run);ready=true;pause(4000);caption("1. ASSETS • Mẫu hành lý ngoại tuyến");
            checklist=device.startActivitySync(TripWorkspace.intent(c,TripChecklistActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));click("Gợi ý hành lý",true);waitText("Chọn gợi ý hành lý",false,true);pause(3300);chooseTemplates();click("Thêm mục đã chọn",true);gone("Chọn gợi ý hành lý");waitText("Giấy tờ tùy thân",false,false);pause(4000);
            Activity ch=checklist;device.runOnMainSync(ch::finish);checklist=null;expenses=device.startActivitySync(TripWorkspace.intent(c,TripExpensesActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));caption("2. SQLITE • Thêm, xem, sửa, xóa khoản chi");
            click("+ Thêm chi tiêu",true);fill("Ví dụ: ăn trưa","Cà phê Đà Lạt");fill("150000 hoặc 150.000","120000");pause(1300);
            click("Xem trước",true);pause(2200);click("Xác nhận",true);View expense=waitText("Cà phê Đà Lạt",false,true);reveal(expense);pause(2500);
            click("Sửa",true);fill("150000 hoặc 150.000","150000");click("Xem trước",true);click("Xác nhận",true);expense=waitText("Cà phê Đà Lạt",false,true);reveal(expense);pause(2000);
            click("Xóa khỏi tổng chi",true);pause(2000);click("Xác nhận",true);click("Lịch sử",true);waitText("Cà phê Đà Lạt",false,true);pause(3000);
            Activity ex=expenses;device.runOnMainSync(ex::finish);expenses=null;overview2=device.startActivitySync(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitText("Chia sẻ lịch trình PDF",false,true);caption("3. CONTENT PROVIDER • Chia sẻ PDF lịch trình");
            click("Chia sẻ lịch trình PDF",true);pause(3000);click("Tạo PDF",true);pause(5000);
            // Do not choose any recipient. The Android Sharesheet is only a preview of a local PDF.
            back();waitText("Chia sẻ lịch trình PDF",false,true);caption("Hoàn tất • Dữ liệu mẫu, không gửi tài liệu");
            Log.i("GSReview","DONE-"+run);pause(Math.max(1000,78000-(SystemClock.elapsedRealtime()-start)));
        }finally{
            // Keep the isolated QA UI visible until any recording expires, even on assertion failure.
            if(ready)pause(Math.max(1000,83000-(SystemClock.elapsedRealtime()-start)));
            for(Activity a:new Activity[]{overview2,expenses,checklist,overview})if(a!=null)device.runOnMainSync(a::finish);store.delete(id);
        }
    }
}
