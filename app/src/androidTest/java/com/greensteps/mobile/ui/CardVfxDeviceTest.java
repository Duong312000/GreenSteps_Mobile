package com.greensteps.mobile.ui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.model.CatalogItem;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Assume;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

/** Actual Profile screen + actual CatalogAdapter, with ephemeral staging-only
 * recent item and click spies to avoid changing saved favorites/auth/booking. */
@RunWith(AndroidJUnit4.class)
public final class CardVfxDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();

    @Test public void rowAndCatalogTouchRemainIndependentOnStaging(){
        Context c=device.getTargetContext();
        Assume.assumeTrue("Explicit isolated card QA required",BuildConfig.STAGING
                &&c.getPackageName().endsWith(".staging")
                &&"true".equals(InstrumentationRegistry.getArguments().getString("qaCardVfx")));
        Assume.assumeFalse("Offline guest staging only",NetworkMonitorReceiver.isConnected(c));
        assertFalse(new SessionManager(c).isLoggedIn());
        SharedPreferences prefs=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        boolean hadAmbient=prefs.contains("ambient"),ambient=prefs.getBoolean("ambient",true);
        String oldMode=prefs.getString("landscape_mode",null),oldTheme=prefs.getString("landscape_theme",null);
        Activity activity=null;
        try{
            device.runOnMainSync(()->{prefs.edit().putBoolean("ambient",true).commit();EnvironmentVisuals.choose(c,EnvironmentTheme.FOREST);});
            activity=launch(c);
            MainActivity main=(MainActivity)activity;
            View help=waitView(main,R.id.rowHelpCenter);
            assertTrue(help instanceof CinematicActionLayout);
            device.runOnMainSync(()->help.requestRectangleOnScreen(new Rect(0,0,help.getWidth(),help.getHeight()),true));
            SystemClock.sleep(5000);
            // The real HelpCenter listener opens only local help, no real account or network.
            Instrumentation.ActivityMonitor monitor=device.addMonitor(HelpCenterActivity.class.getName(),null,false);
            Activity localHelp;
            try{
                point(help,help.getWidth()*.42f,help.getHeight()*.5f,false,180);
                localHelp=monitor.waitForActivityWithTimeout(12000);
                assertNotNull("Help entry did not open",localHelp);
            }finally{device.removeMonitor(monitor);}
            device.runOnMainSync(localHelp::finish);
            SystemClock.sleep(700);

            // The actual recent-grid adapter sees the item only for this Activity.
            CatalogItem fixture=new CatalogItem();
            fixture.id="qa-vfx-card-fixture";fixture.title="QA fixture: Da Lat";fixture.destination="Da Lat";fixture.isTour=true;
            device.runOnMainSync(()->{
                main.remember(fixture);
                assertTrue(main.findViewById(R.id.nav_itinerary).performClick());
                assertTrue(main.findViewById(R.id.nav_profile).performClick());
            });
            RecyclerView grid=(RecyclerView)waitView(main,R.id.recentGrid);
            device.runOnMainSync(()->grid.requestRectangleOnScreen(new Rect(0,0,grid.getWidth(),grid.getHeight()),true));
            SystemClock.sleep(1200);
            View[] card={null};
            device.runOnMainSync(()->{assertTrue(grid.getChildCount()>0);card[0]=grid.getChildAt(0);});
            assertTrue(card[0] instanceof CinematicActionLayout);
            ImageView photo=card[0].findViewById(R.id.ivThumb);
            View heart=card[0].findViewById(R.id.heart);
            assertNotNull(photo);assertNotNull(heart);
            AtomicInteger cardClicks=new AtomicInteger(),heartClicks=new AtomicInteger();
            String[] transition={null};
            device.runOnMainSync(()->{
                assertTrue(photo.getDrawable() instanceof CatalogPhotoPlaceholder);
                EnvironmentVisuals.choose(c,EnvironmentTheme.SEA);
            });
            awaitPlaceholderTheme(photo,EnvironmentTheme.SEA);
            device.runOnMainSync(()->EnvironmentVisuals.choose(c,EnvironmentTheme.FOREST));
            awaitPlaceholderTheme(photo,EnvironmentTheme.FOREST);
            SystemClock.sleep(800);
            device.runOnMainSync(()->{
                assertTrue("Empty URL uses an intentional missing-photo drawable",photo.getDrawable() instanceof CatalogPhotoPlaceholder);
                assertTrue(((CatalogPhotoPlaceholder)photo.getDrawable()).isMissing());
                com.bumptech.glide.Glide.with(card[0]).clear(photo);
                photo.setImageResource(R.drawable.gs_dalat); // clearly labeled test-only fixture
                transition[0]=photo.getTransitionName();
                assertEquals("catalog:tour:"+fixture.id,transition[0]);
                card[0].setOnClickListener(v->cardClicks.incrementAndGet());
                heart.setOnClickListener(v->heartClicks.incrementAndGet());
            });
            int[] xy=new int[2];
            device.runOnMainSync(()->{
                int[] a=new int[2],b=new int[2];card[0].getLocationOnScreen(a);heart.getLocationOnScreen(b);
                xy[0]=b[0]-a[0]+heart.getWidth()/2;xy[1]=b[1]-a[1]+heart.getHeight()/2;
            });
            point(card[0],xy[0],xy[1],false,120);
            awaitClick(heartClicks,1,heart,"heart tap");
            assertEquals(0,cardClicks.get());
            point(card[0],card[0].getWidth()*.25f,photo.getHeight()*.45f,true,160);
            SystemClock.sleep(300);
            assertEquals(0,cardClicks.get());

            String run=InstrumentationRegistry.getArguments().getString("reviewRun");
            boolean recording=run!=null&&run.matches("[A-Za-z0-9_-]{1,64}");
            if(recording){Log.i("GSReviewCard","READY-"+run);SystemClock.sleep(2300);}
            int repeats=recording?6:1;
            for(int i=0;i<repeats;i++){
                point(card[0],card[0].getWidth()*(i%2==0?.24f:.58f),photo.getHeight()*.48f,false,recording?380:200);
                awaitClick(cardClicks,i+1,card[0],"catalog card tap "+(i+1));
                if(recording)SystemClock.sleep(900);
                assertEquals(i+1,cardClicks.get());
            }
            assertEquals(1,heartClicks.get());
            device.runOnMainSync(()->assertEquals(transition[0],photo.getTransitionName()));
            if(recording){SystemClock.sleep(2000);Log.i("GSReviewCard","DONE-"+run);}
            device.runOnMainSync(()->{
                // Rebind the recycled holder after a real local image; old image must not leak into empty item.
                CatalogAdapter adapter=(CatalogAdapter)grid.getAdapter();
                assertNotNull(adapter);
                CatalogAdapter.VH holder=(CatalogAdapter.VH)grid.getChildViewHolder(card[0]);
                int position=holder.getBindingAdapterPosition();assertTrue(position>=0);
                adapter.onBindViewHolder(holder,position);
                assertTrue(photo.getDrawable() instanceof CatalogPhotoPlaceholder);
                assertTrue(((CatalogPhotoPlaceholder)photo.getDrawable()).isMissing());
                assertEquals(transition[0],photo.getTransitionName());

                CatalogAdapter compact=new CatalogAdapter((item,image)->{});
                compact.setCompact(true);compact.submitList(java.util.Collections.singletonList(fixture));
                CatalogAdapter.VH compactHolder=compact.onCreateViewHolder(grid,1);
                compact.onBindViewHolder(compactHolder,0);
                assertTrue(compactHolder.ivThumb.getDrawable() instanceof CatalogPhotoPlaceholder);
                assertTrue(((CatalogPhotoPlaceholder)compactHolder.ivThumb.getDrawable()).isMissing());
                var missing=(CatalogPhotoPlaceholder)compactHolder.ivThumb.getDrawable();
                var loading=new CatalogPhotoPlaceholder(c,false);
                assertFalse(loading.isMissing());

                android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(152,152,android.graphics.Bitmap.Config.ARGB_8888);
                try{
                    var canvas=new android.graphics.Canvas(bitmap);
                    var colors=new java.util.HashSet<Integer>();
                    for(EnvironmentTheme theme:EnvironmentTheme.values()){
                        missing.setTheme(theme);missing.setBounds(0,0,152,152);missing.draw(canvas);
                        colors.add(bitmap.getPixel(76,6));
                        assertEquals(255,android.graphics.Color.alpha(bitmap.getPixel(76,6)));
                    }
                    assertEquals("Actual palettes remain distinct",6,colors.size());
                    loading.setBounds(0,0,152,152);loading.draw(canvas);
                }finally{bitmap.recycle();}
                compact.onViewRecycled(compactHolder);
            });
            device.runOnMainSync(main::clearRecent);
        }finally{
            if(activity!=null){final Activity screen=activity;device.runOnMainSync(screen::finish);}
            device.runOnMainSync(()->{
                SharedPreferences.Editor e=prefs.edit();
                if(hadAmbient)e.putBoolean("ambient",ambient);else e.remove("ambient");
                if(oldMode==null)e.remove("landscape_mode");else e.putString("landscape_mode",oldMode);
                if(oldTheme==null)e.remove("landscape_theme");else e.putString("landscape_theme",oldTheme);
                e.commit();
            });
        }
    }
    private void awaitPlaceholderTheme(ImageView photo,EnvironmentTheme expected){
        boolean[] matched={false};long end=SystemClock.uptimeMillis()+10000;
        do{
            device.runOnMainSync(()->matched[0]=photo.getDrawable() instanceof CatalogPhotoPlaceholder p&&p.theme()==expected);
            if(matched[0])return;SystemClock.sleep(100);
        }while(SystemClock.uptimeMillis()<end);
        fail("Existing catalog placeholder did not update to "+expected);
    }
    private Activity launch(Context c){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
        try{
            c.startActivity(new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",R.id.nav_profile));
            Activity a=monitor.waitForActivityWithTimeout(20000);assertNotNull(a);return a;
        }finally{device.removeMonitor(monitor);}
    }
    private View waitView(Activity a,int id){
        View[] found={null};long limit=SystemClock.uptimeMillis()+12000;
        do{device.runOnMainSync(()->{View v=a.findViewById(id);if(v!=null&&v.isShown()&&v.getWidth()>0&&v.getHeight()>0)found[0]=v;});if(found[0]!=null)return found[0];SystemClock.sleep(120);}while(SystemClock.uptimeMillis()<limit);
        throw new AssertionError("View missing: "+id);
    }
    private void awaitClick(AtomicInteger clicks,int count,View target,String label){
        // Android may post performClick on its UI queue. A fixed subsecond
        // sleep is not a useful bound when a staging GPU frame stalls.
        long deadline=SystemClock.elapsedRealtime()+15000L;
        while(clicks.get()<count&&SystemClock.elapsedRealtime()<deadline)SystemClock.sleep(50);
        device.runOnMainSync(()->{
            if(clicks.get()!=count)fail(label+": expected "+count+" got "+clicks.get()
                    +" attached="+target.isAttachedToWindow()+" shown="+target.isShown()
                    +" clickable="+target.isClickable()+" focus="+target.hasWindowFocus()+" pressed="+target.isPressed()
                    +" bounds="+target.getWidth()+"x"+target.getHeight());
            assertTrue("Touch target remained attached",target.isAttachedToWindow());
        });
    }
    private void point(View v,float x,float y,boolean cancel,long hold){
        long time=SystemClock.uptimeMillis();
        event(v,time,MotionEvent.ACTION_DOWN,x,y,true);SystemClock.sleep(hold);
        if(cancel)event(v,time,MotionEvent.ACTION_MOVE,x,y+120,false);
        event(v,time,cancel?MotionEvent.ACTION_CANCEL:MotionEvent.ACTION_UP,x,y,!cancel);
    }
    private void event(View v,long time,int action,float x,float y,boolean requireConsumed){
        device.runOnMainSync(()->{
            assertTrue("Gesture target detached: "+action,v.isAttachedToWindow()&&v.isShown());
            MotionEvent e=MotionEvent.obtain(time,SystemClock.uptimeMillis(),action,x,y,0);
            try{
                boolean consumed=v.dispatchTouchEvent(e);
                if(requireConsumed)assertTrue("Gesture not consumed: action="+action+" x="+x+" y="+y+" size="+v.getWidth()+"x"+v.getHeight(),consumed);
            }finally{e.recycle();}
        });
    }
}