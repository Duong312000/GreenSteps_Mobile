package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.inspector.WindowInspector;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.ui.MainActivity;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class FirstVisitEntryTest {
    private static final String TAG="GSFirstVisit";
    private final Handler main=new Handler(Looper.getMainLooper());

    private View find(View root,int id){
        if(root.getId()==id)return root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){
            View hit=find(((ViewGroup)root).getChildAt(i),id);if(hit!=null)return hit;
        }
        return null;
    }

    /** Await an actual main-thread action, not a globally empty event queue.
     * If the main thread itself is unresponsive, fail with the specific stage. */
    private void onMain(String label,Runnable action){
        CountDownLatch done=new CountDownLatch(1);
        AtomicReference<Throwable> failure=new AtomicReference<>();
        AtomicBoolean expired=new AtomicBoolean(false);
        assertTrue("Main handler rejected "+label,main.post(()->{
            try{if(!expired.get())action.run();}
            catch(Throwable problem){failure.set(problem);}
            finally{done.countDown();}
        }));
        try{
            if(!done.await(8000,TimeUnit.MILLISECONDS)){
                expired.set(true);
                fail("Main thread did not respond within 8s: "+label);
            }
        }catch(InterruptedException e){
            expired.set(true);Thread.currentThread().interrupt();throw new AssertionError("Interrupted: "+label,e);
        }
        Throwable problem=failure.get();
        if(problem instanceof AssertionError)throw (AssertionError)problem;
        if(problem!=null)throw new AssertionError("Main action failed: "+label,problem);
    }

    private Activity launchMain(Instrumentation device,Context context,int tab){
        Instrumentation.ActivityMonitor monitor=device.addMonitor(MainActivity.class.getName(),null,false);
        long began=SystemClock.elapsedRealtime();
        try{
            context.startActivity(new Intent(context,MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("tab",tab));
            Activity screen=monitor.waitForActivityWithTimeout(30000);
            assertNotNull("MainActivity did not launch for tab "+tab,screen);
            assertTrue("Unexpected activity",screen instanceof MainActivity);
            Log.i(TAG,"MainActivity launched tab="+tab+" ms="+(SystemClock.elapsedRealtime()-began));
            return screen;
        }finally{device.removeMonitor(monitor);}
    }

    private View awaitEntry(Activity screen,int tab,int pageId,int controlId,String name){
        View[] found={null};String[] last={"not inspected"};
        long began=SystemClock.elapsedRealtime(),deadline=began+30000;
        do{
            onMain("inspect "+name,()->{
                BottomNavigationView nav=screen.findViewById(R.id.bottomNav);
                View page=screen.findViewById(pageId),control=screen.findViewById(controlId);
                int selected=nav==null?0:nav.getSelectedItemId();
                boolean pageVisible=page!=null&&page.isShown()&&page.getWidth()>0;
                boolean ready=control!=null&&control.isShown()&&control.isEnabled()
                        &&control.isClickable()&&control.getWidth()>0&&control.getHeight()>0;
                last[0]="tab="+selected+" pageVisible="+pageVisible+" control="+(control!=null)
                        +" ready="+ready+" finishing="+screen.isFinishing();
                if(selected==tab&&pageVisible&&ready)found[0]=control;
            });
            if(found[0]!=null){
                Log.i(TAG,name+" ready ms="+(SystemClock.elapsedRealtime()-began));return found[0];
            }
            SystemClock.sleep(150);
        }while(SystemClock.elapsedRealtime()<deadline);
        throw new AssertionError(name+" unavailable: "+last[0]);
    }

    @Test public void exploreDirectlyOpensGuestTripCreationWithoutSubmitting(){
        var device=InstrumentationRegistry.getInstrumentation();
        var context=device.getTargetContext();
        assertFalse("Test needs a signed-out emulator; never clears user data",new SessionManager(context).isLoggedIn());
        Activity screen=null;
        try {
            screen=launchMain(device,context,R.id.nav_explore);
            View cta=awaitEntry(screen,R.id.nav_explore,R.id.homeWorldRoot,R.id.btnNewTripExplore,"Explore entry");
            onMain("open guest trip creation",()->{
                assertNotNull("Explore entry missing",cta);
                assertTrue(cta.isEnabled());
                assertTrue(cta.performClick());
            });
            long deadline=SystemClock.elapsedRealtime()+30000;
            boolean[] found={false};
            do{
                onMain("inspect native trip creation form",()->{
                    for(View root:WindowInspector.getGlobalWindowViews()){
                        View button=find(root,R.id.btnSaveItinSheet);
                        View dest=find(root,R.id.etItinDest);
                        if(button instanceof TextView&&button.isShown()&&dest!=null){
                            assertEquals("L\u01b0u tr\u00ean m\u00e1y",((TextView)button).getText().toString());
                            found[0]=true;break;
                        }
                    }
                });
                if(found[0])break;
                SystemClock.sleep(150);
            }while(SystemClock.elapsedRealtime()<deadline);
            assertTrue("Creation form did not open",found[0]);
            Log.i(TAG,"Guest creation form visible; not submitted");
            assertFalse(new SessionManager(context).isLoggedIn());
        } finally {
            if(screen!=null){final Activity page=screen;onMain("finish explore",page::finish);}
        }
    }

    private boolean containsText(View root,String text){
        if(root instanceof TextView&&((TextView)root).getText().toString().contains(text))return true;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++)
            if(containsText(((ViewGroup)root).getChildAt(i),text))return true;
        return false;
    }

    @Test public void guestLookupUsesNativeRecoveryWithoutLoginOrOtpSubmission(){
        var device=InstrumentationRegistry.getInstrumentation();
        var context=device.getTargetContext();
        assertFalse("Signed-out emulator required",new SessionManager(context).isLoggedIn());
        var monitor=device.addMonitor(com.greensteps.mobile.ui.BookingLookupActivity.class.getName(),null,false);
        Activity profile=null,lookup=null;
        try{
            profile=launchMain(device,context,R.id.nav_profile);
            View button=awaitEntry(profile,R.id.nav_profile,R.id.profileWorldRoot,R.id.rowLookup,"Guest booking lookup");
            onMain("open guest booking lookup",()->{
                assertNotNull(button);assertTrue(button.performClick());
            });
            lookup=monitor.waitForActivityWithTimeout(30000);
            assertNotNull("Guest lookup wrongly redirects or fails",lookup);
            final Activity page=lookup;
            boolean[] found={false};long deadline=SystemClock.elapsedRealtime()+30000;
            do{
                onMain("inspect native guest recovery",()->found[0]=containsText(page.getWindow().getDecorView(),
                        "Tra c\u1ee9u \u0111\u01a1n tr\u00ean thi\u1ebft b\u1ecb kh\u00e1c"));
                if(found[0])break;
                SystemClock.sleep(150);
            }while(SystemClock.elapsedRealtime()<deadline);
            assertTrue("Native guest recovery text not visible",found[0]);
            Log.i(TAG,"Native guest recovery visible; OTP not submitted");
            assertFalse(new SessionManager(context).isLoggedIn());
        }finally{
            device.removeMonitor(monitor);
            if(lookup!=null){final Activity page=lookup;onMain("finish guest lookup",page::finish);}
            if(profile!=null){final Activity screen=profile;onMain("finish profile",screen::finish);}
        }
    }
}