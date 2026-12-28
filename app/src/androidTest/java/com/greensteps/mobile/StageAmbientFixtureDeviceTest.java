package com.greensteps.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.data.local.SessionManager;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Only for isolated QA on a long-running emulator. Uses existing user motion setting;
 * never touches production app, network, account, theme, workflow, or user data. */
@RunWith(AndroidJUnit4.class)
public class StageAmbientFixtureDeviceTest {
    private static final String OWNER="GreenStepsNightQA_20261228";
    private Context context(String mode){
        Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
        assumeTrue(BuildConfig.STAGING&&BuildConfig.LOCAL_DIAGNOSTICS&&!BuildConfig.STAGING_CONFIGURED
            &&"https://staging-not-configured.invalid/".equals(BuildConfig.API_ORIGIN)
            &&mode.equals(InstrumentationRegistry.getArguments().getString("qaStageAmbientMode")));
        SessionManager session=new SessionManager(c);
        assertFalse("Never change an existing account's settings",session.isLoggedIn());
        assertNull(session.getPendingBookingId());assertNull(session.getPendingCapability());
        return c;
    }
    @Test public void disableForFunctionalTest(){
        Context c=context("disable");
        SharedPreferences display=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        SharedPreferences marker=c.getSharedPreferences("qa_stage_ambient_fixture",Context.MODE_PRIVATE);
        assertFalse("Refuse to overwrite prior restore marker",marker.contains("owner"));
        assertTrue(marker.edit().putString("owner",OWNER).putBoolean("had",display.contains("ambient"))
            .putBoolean("value",display.getBoolean("ambient",true)).commit());
        assertTrue(display.edit().putBoolean("ambient",false).commit());
        assertFalse(display.getBoolean("ambient",true));
    }
    @Test public void restoreAfterFunctionalTest(){
        Context c=context("restore");
        SharedPreferences display=c.getSharedPreferences("display",Context.MODE_PRIVATE);
        SharedPreferences marker=c.getSharedPreferences("qa_stage_ambient_fixture",Context.MODE_PRIVATE);
        assertEquals("Exact synthetic QA marker only",OWNER,marker.getString("owner",null));
        boolean had=marker.getBoolean("had",false),value=marker.getBoolean("value",true);
        SharedPreferences.Editor editor=display.edit();
        if(had)editor.putBoolean("ambient",value);else editor.remove("ambient");
        assertTrue(editor.commit());
        assertEquals(had,display.contains("ambient"));
        assertEquals(had?value:true,display.getBoolean("ambient",true));
        assertTrue(marker.edit().remove("owner").remove("had").remove("value").commit());
    }
}
