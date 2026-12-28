package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.LocalTourDraftStore;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Genuine local trip overview; navigation intents are observed and blocked before external UI loads. */
@RunWith(AndroidJUnit4.class)
public final class TripToolTilesDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    @Test public void tilesPreserveAllActionsAndCancelWithoutClick(){
        Context c=device.getTargetContext();
        assumeTrue("Isolated staging only",BuildConfig.STAGING&&c.getPackageName().endsWith(".staging"));
        assumeFalse("Offline staging",NetworkMonitorReceiver.isConnected(c));
        assertFalse(new SessionManager(c).isLoggedIn());boolean capture="true".equals(InstrumentationRegistry.getArguments().getString("qaTripTilesCapture"));
        String id="qa_trip_tiles_"+UUID.randomUUID();LocalTourDraftStore drafts=new LocalTourDraftStore(c);
        List<Map<String,Object>> stops=new ArrayList<>();
        for(int i=0;i<6;i++){
            Map<String,Object> row=new HashMap<>();row.put("stopId","qa_"+i);String name=capture?new String[]{"H\u1ed3 Xu\u00e2n H\u01b0\u01a1ng","Qu\u1ea3ng tr\u01b0\u1eddng L\u00e2m Vi\u00ean","Dinh B\u1ea3o \u0110\u1ea1i","V\u01b0\u1eddn hoa \u0110\u00e0 L\u1ea1t","Nh\u00e0 th\u1edd Con G\u00e0","Ch\u1ee3 \u0110\u00e0 L\u1ea1t"}[i]:"QA stop "+i;row.put("name",name);row.put("title",name);row.put("time",capture?String.format(java.util.Locale.ROOT,"%02d:00",8+i):"09:00");row.put("address",capture?"D\u1eef li\u1ec7u minh h\u1ecda":"QA local address");stops.add(row);
        }
        assertTrue(drafts.save(new FullApiModels.SaveItineraryRequest(id,capture?"\u0110\u00e0 L\u1ea1t xanh \u2022 chuy\u1ebfn m\u1eabu":"QA local tile fixture",capture?"\u0110\u00e0 L\u1ea1t":"VN",1,capture?2400000:0,0,Collections.singletonList(stops))));
        Activity overview=null;
        var launch=device.addMonitor(TripOverviewActivity.class.getName(),null,false);
        try{
            c.startActivity(TripWorkspace.intent(c,TripOverviewActivity.class,id,true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            overview=launch.waitForActivityWithTimeout(20000);assertNotNull(overview);
        }catch(AssertionError|RuntimeException failure){drafts.delete(id);throw failure;}finally{device.removeMonitor(launch);}
        final Activity screen=overview;
        try{
            String[] tags={"trip_tool_schedule","trip_tool_expenses","trip_tool_checklist","trip_tool_journal"};
            String[] titles={"L\u1ecbch tr\u00ecnh","Chi ti\u00eau","Chu\u1ea9n b\u1ecb","Nh\u1eadt k\u00fd"};
            String[] subtitles={"B\u1ea3n \u0111\u1ed3, gi\u1edd v\u00e0 \u0111i\u1ec3m d\u1eebng","Th\u1ef1c chi v\u00e0 chia ti\u1ec1n","Checklist h\u00e0nh l\u00fd","Ghi ch\u00fa, \u1ea3nh ri\u00eang t\u01b0"};
            Class<?>[] targets={ScheduleEditorActivity.class,TripExpensesActivity.class,TripChecklistActivity.class,TripJournalActivity.class};
            View[] tiles=new View[4];
            long limit=SystemClock.uptimeMillis()+12000;
            while(SystemClock.uptimeMillis()<limit){
                device.runOnMainSync(()->{for(int i=0;i<tiles.length;i++)tiles[i]=screen.getWindow().getDecorView().findViewWithTag(tags[i]);});
                if(tiles[3]!=null&&tiles[3].getWidth()>0)break;
                SystemClock.sleep(100);
            }
            device.runOnMainSync(()->{
                var config=screen.getResources().getConfiguration();
                boolean compact=config.screenWidthDp<360||config.fontScale>=1.3f;
                if("true".equals(InstrumentationRegistry.getArguments().getString("qaCompactTripTiles")))assertTrue("Run with compact width or large font",compact);
                int min=Math.round(screen.getResources().getDisplayMetrics().density*48);
                View intro=screen.findViewById(R.id.tripOverviewIntro);assertNotNull(intro);assertTrue("Opaque intro behind text",opaque(intro.getBackground()));
                for(int i=0;i<tiles.length;i++){
                    View tile=tiles[i];assertNotNull(tile);assertTrue(tile instanceof CinematicActionLayout);
                    assertTrue(tile.isClickable()&&tile.isFocusable());assertTrue(tile.getHeight()>=min&&tile.getWidth()>=min);
                    assertTrue(tile.getContentDescription().toString().contains(titles[i]));
                    assertTrue(tile.getContentDescription().toString().contains(subtitles[i]));
                    TextView heading=findText(tile,titles[i]),detail=findText(tile,subtitles[i]);
                    assertNotNull(heading);assertNotNull(detail);
                    assertTrue("Full title laid out",heading.getLayout()!=null&&heading.getLineCount()>0&&heading.getLayout().getEllipsisCount(heading.getLineCount()-1)==0);
                    assertTrue("Full subtitle laid out",detail.getLayout()!=null&&detail.getLineCount()>0&&detail.getLayout().getEllipsisCount(detail.getLineCount()-1)==0);
                    assertEquals(compact?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL,((LinearLayout)tile.getParent()).getOrientation());
                }
                assertSame(tiles[0].getParent(),tiles[1].getParent());
                assertSame(tiles[2].getParent(),tiles[3].getParent());
                assertNotSame(tiles[0].getParent(),tiles[2].getParent());
                if(compact)assertTrue(tiles[0].getBottom()<=tiles[1].getTop());
                else assertTrue(tiles[0].getRight()<=tiles[1].getLeft());
            });
            if(capture){
                device.runOnMainSync(()->tiles[0].requestRectangleOnScreen(new android.graphics.Rect(0,0,tiles[0].getWidth(),tiles[0].getHeight()),true));
                SystemClock.sleep(1500);android.util.Log.i("GreenStepsReview","TRIP_TILES_READY");SystemClock.sleep(1800);
                for(View tile:tiles){
                    long down=SystemClock.uptimeMillis();
                    device.runOnMainSync(()->event(tile,down,MotionEvent.ACTION_DOWN,tile.getWidth()*.45f,tile.getHeight()*.5f));
                    SystemClock.sleep(300);
                    device.runOnMainSync(()->event(tile,down,MotionEvent.ACTION_CANCEL,tile.getWidth()*.45f,tile.getHeight()*.5f));
                    SystemClock.sleep(350);
                }
                SystemClock.sleep(3500);
            }
            for(int i=0;i<tiles.length;i++){
                View tile=tiles[i];var action=device.addMonitor(targets[i].getName(),null,true);
                try{
                    device.runOnMainSync(()->{
                        tile.requestRectangleOnScreen(new android.graphics.Rect(0,0,tile.getWidth(),tile.getHeight()),true);
                        float x=tile.getWidth()*.5f,y=tile.getHeight()*.5f;long down=SystemClock.uptimeMillis();
                        event(tile,down,MotionEvent.ACTION_DOWN,x,y);
                        event(tile,down,MotionEvent.ACTION_MOVE,x,y+140);
                        event(tile,down,MotionEvent.ACTION_CANCEL,x,y+140);
                    });
                    assertEquals("Cancelled scroll-like gesture must not open tool",0,action.getHits());
                    device.runOnMainSync(()->{
                        float x=tile.getWidth()*.5f,y=tile.getHeight()*.5f;long down=SystemClock.uptimeMillis();
                        event(tile,down,MotionEvent.ACTION_DOWN,x,y);
                        event(tile,down,MotionEvent.ACTION_UP,x,y);
                    });
                    long end=SystemClock.uptimeMillis()+5000;
                    while(action.getHits()==0&&SystemClock.uptimeMillis()<end)SystemClock.sleep(50);
                    assertEquals("Exactly one original tool navigation",1,action.getHits());
                }finally{device.removeMonitor(action);}
            }
        }finally{
            device.runOnMainSync(screen::finish);drafts.delete(id);
        }
    }
    private static boolean opaque(android.graphics.drawable.Drawable bg){
        if(bg instanceof android.graphics.drawable.ColorDrawable c)return android.graphics.Color.alpha(c.getColor())==255;
        if(bg instanceof android.graphics.drawable.GradientDrawable g&&g.getColor()!=null)return android.graphics.Color.alpha(g.getColor().getDefaultColor())==255;
        return false;
    }
    private static void event(View target,long down,int action,float x,float y){
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);
        try{target.dispatchTouchEvent(e);}finally{e.recycle();}
    }
    private static TextView findText(View v,String expected){
        if(v instanceof TextView text&&expected.contentEquals(text.getText()))return text;
        if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount();i++){TextView found=findText(group.getChildAt(i),expected);if(found!=null)return found;}
        return null;
    }
}
