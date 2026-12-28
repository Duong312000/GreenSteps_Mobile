package com.greensteps.mobile;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.hardware.Sensor;
import android.hardware.SensorManager;
import android.os.SystemClock;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.greensteps.mobile.ui.CompassActivity;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import static org.junit.Assert.*;
import static org.junit.Assume.*;

/** Actual device sensor availability; never substitutes fake headings in the UI. */
@RunWith(AndroidJUnit4.class)
public class CompassDeviceTest {
    private final Instrumentation device=InstrumentationRegistry.getInstrumentation();
    private final Context context=device.getTargetContext();
    private String text(Activity activity,int id){return ((TextView)activity.findViewById(id)).getText().toString();}
    private void await(BooleanSupplier condition){long end=SystemClock.elapsedRealtime()+18000;boolean[] found={false};do{device.runOnMainSync(()->found[0]=condition.getAsBoolean());if(found[0])return;SystemClock.sleep(120);}while(SystemClock.elapsedRealtime()<end);fail("Compass screen state not received");}
    @Test public void realDeviceCapabilityAndPauseDoNotInventHeading(){
        assumeTrue("Use isolated staging",BuildConfig.STAGING);
        SensorManager manager=(SensorManager)context.getSystemService(Context.SENSOR_SERVICE);
        boolean rotation=manager!=null&&manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)!=null;
        boolean fallback=manager!=null&&manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)!=null&&manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)!=null;
        Activity activity=device.startActivitySync(new Intent(context,CompassActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try{
            await(()->!text(activity,R.id.compassHeading).isEmpty()&&!text(activity,R.id.compassSource).isEmpty());
            if(!rotation&&!fallback){
                await(()->text(activity,R.id.compassStatus).equals(activity.getString(R.string.compass_unavailable)));
                device.runOnMainSync(()->assertEquals(activity.getString(R.string.compass_no_reading),text(activity,R.id.compassHeading)));
            }else{
                // Emulators may report available hardware but deliver no usable signal; both states are valid and explicit.
                device.runOnMainSync(()->{
                    String reading=text(activity,R.id.compassHeading),source=text(activity,R.id.compassSource);
                    if(reading.equals(activity.getString(R.string.compass_no_reading)))assertFalse(text(activity,R.id.compassStatus).isEmpty());
                    else{int mark=reading.indexOf('\u00b0');assertTrue(mark>0);int heading=Integer.parseInt(reading.substring(0,mark).trim());assertTrue(heading>=0&&heading<360);assertNotEquals(activity.getString(R.string.compass_source_none),source);}
                    if(!rotation&&fallback)assertTrue(source.equals(activity.getString(R.string.compass_source_fallback))||source.equals(activity.getString(R.string.compass_source_none)));
                });
            }
            device.runOnMainSync(()->activity.findViewById(R.id.compassBack).performClick());
            await(()->{try{Field field=CompassActivity.class.getDeclaredField("listening");field.setAccessible(true);return activity.isFinishing()&&!field.getBoolean(activity);}catch(ReflectiveOperationException error){throw new AssertionError(error);}});
        }finally{device.runOnMainSync(activity::finish);device.waitForIdleSync();}
    }
    @Test public void compassResourcesAreActuallyLocalizedWithoutChangingAppLocale(){
        assumeTrue(BuildConfig.STAGING);
        Configuration en=new Configuration(context.getResources().getConfiguration());en.setLocale(Locale.ENGLISH);
        Configuration vi=new Configuration(context.getResources().getConfiguration());vi.setLocale(Locale.forLanguageTag("vi"));
        Context english=context.createConfigurationContext(en),vietnamese=context.createConfigurationContext(vi);
        assertEquals("Compass",english.getString(R.string.compass_title));assertEquals("La b\u00e0n",vietnamese.getString(R.string.compass_title));
        assertNotEquals(english.getString(R.string.compass_magnetic),vietnamese.getString(R.string.compass_magnetic));
    }
}