package com.greensteps.mobile.ui;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import androidx.appcompat.app.AppCompatActivity;
import androidx.databinding.DataBindingUtil;
import com.greensteps.mobile.R;
import com.greensteps.mobile.databinding.ActivityCompassBinding;
import com.greensteps.mobile.util.InsetsHelper;

/** Foreground-only magnetic compass. Device sensors are the only source; no GPS, account or network. */
public final class CompassActivity extends AppCompatActivity implements SensorEventListener {
    private ActivityCompassBinding binding;
    private SensorManager manager;
    private Sensor rotation,accelerometer,magnetic;
    private CompassMath.Source source=CompassMath.Source.NONE;
    private final float[] matrix=new float[9],displayMatrix=new float[9],orientation=new float[3],gravity=new float[3],field=new float[3];
    private boolean listening,gotGravity,gotField,validReading;
    private long gravityAt,fieldAt,lastPublish,lastMatrixAt;
    private int accuracy=-1;
    private double heading=Double.NaN;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final Runnable noSignal=this::checkSignal;
    private final int[] directions={R.string.compass_north,R.string.compass_northeast,R.string.compass_east,R.string.compass_southeast,R.string.compass_south,R.string.compass_southwest,R.string.compass_west,R.string.compass_northwest};
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);binding=DataBindingUtil.setContentView(this,R.layout.activity_compass);InsetsHelper.applyTopAndBottomInsets(binding.getRoot());
        binding.compassBack.setOnClickListener(v->finish());manager=(SensorManager)getSystemService(Context.SENSOR_SERVICE);
        publish(Double.NaN,R.string.compass_waiting,-1);
    }
    @Override protected void onResume(){super.onResume();startCompass();}
    private void startCompass(){
        stopCompass();validReading=false;gotGravity=false;gotField=false;gravityAt=fieldAt=lastPublish=0;lastMatrixAt=SystemClock.elapsedRealtime();accuracy=-1;heading=Double.NaN;
        if(manager==null){source=CompassMath.Source.NONE;publish(Double.NaN,R.string.compass_unavailable,-1);return;}
        rotation=manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);accelerometer=manager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);magnetic=manager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD);
        source=CompassMath.chooseSource(rotation!=null,accelerometer!=null,magnetic!=null);
        try{
            if(source==CompassMath.Source.ROTATION_VECTOR){listening=manager.registerListener(this,rotation,SensorManager.SENSOR_DELAY_UI);if(!listening)source=CompassMath.chooseSource(false,accelerometer!=null,magnetic!=null);}
            if(source==CompassMath.Source.ACCEL_MAGNETIC)startFallback();
        }catch(RuntimeException unavailable){manager.unregisterListener(this);listening=false;source=CompassMath.Source.NONE;}
        if(!listening){source=CompassMath.Source.NONE;publish(Double.NaN,R.string.compass_unavailable,-1);return;}
        publish(Double.NaN,R.string.compass_waiting,-1);main.postDelayed(noSignal,2000);
    }
    private void startFallback(){
        manager.unregisterListener(this);listening=false;source=CompassMath.Source.ACCEL_MAGNETIC;gotGravity=gotField=false;gravityAt=fieldAt=0;heading=Double.NaN;accuracy=-1;
        boolean a=manager.registerListener(this,accelerometer,SensorManager.SENSOR_DELAY_UI),m=manager.registerListener(this,magnetic,SensorManager.SENSOR_DELAY_UI);listening=a&&m;
        if(!listening){manager.unregisterListener(this);source=CompassMath.Source.NONE;}
    }
    private void checkSignal(){
        if(!listening)return;
        long now=SystemClock.elapsedRealtime();if(now-lastMatrixAt>6500){
            // A silent rotation-vector sensor may still have a real accelerometer/magnetometer fallback.
            if(source==CompassMath.Source.ROTATION_VECTOR&&accelerometer!=null&&magnetic!=null){
                try{startFallback();}catch(RuntimeException unavailable){manager.unregisterListener(this);listening=false;source=CompassMath.Source.NONE;}
                lastMatrixAt=now;validReading=false;heading=Double.NaN;publish(Double.NaN,listening?R.string.compass_waiting:R.string.compass_unavailable,-1);
            }else invalidateReading(R.string.compass_no_signal);
        }
        if(listening)main.postDelayed(noSignal,2000);
    }
    private void stopCompass(){main.removeCallbacks(noSignal);if(manager!=null&&listening)manager.unregisterListener(this);listening=false;}
    @Override protected void onPause(){stopCompass();validReading=false;heading=Double.NaN;if(binding!=null)publish(Double.NaN,R.string.compass_waiting,-1);super.onPause();}
    @Override protected void onDestroy(){stopCompass();super.onDestroy();}
    private boolean valid3(float[] values){return values!=null&&values.length>=3&&Float.isFinite(values[0])&&Float.isFinite(values[1])&&Float.isFinite(values[2]);}
    private void lowPass(float[] values,float[] target,boolean previous){for(int i=0;i<3;i++)target[i]=previous?target[i]*.80f+values[i]*.20f:values[i];}
    @Override public void onSensorChanged(SensorEvent event){
        if(!listening||event==null||!valid3(event.values))return;
        try{
            if(source==CompassMath.Source.ROTATION_VECTOR&&event.sensor==rotation){
                accuracy=event.accuracy;SensorManager.getRotationMatrixFromVector(matrix,event.values);
            }else if(source==CompassMath.Source.ACCEL_MAGNETIC){
                if(event.sensor==accelerometer){lowPass(event.values,gravity,gotGravity);gotGravity=true;gravityAt=event.timestamp;}
                else if(event.sensor==magnetic){lowPass(event.values,field,gotField);gotField=true;fieldAt=event.timestamp;accuracy=event.accuracy;}
                else return;
                if(!gotGravity||!gotField||Math.abs(gravityAt-fieldAt)>1_500_000_000L||!SensorManager.getRotationMatrix(matrix,null,gravity,field)){invalidateReading(SystemClock.elapsedRealtime()-lastMatrixAt>6500?R.string.compass_no_signal:R.string.compass_waiting);return;}
            }else return;
            int[] axes=CompassMath.rotationAxes(getWindowManager().getDefaultDisplay().getRotation());if(!SensorManager.remapCoordinateSystem(matrix,axes[0],axes[1],displayMatrix)){invalidateReading(R.string.compass_no_signal);return;}
            SensorManager.getOrientation(displayMatrix,orientation);
            if(!valid3(orientation)){invalidateReading(R.string.compass_no_signal);return;}lastMatrixAt=SystemClock.elapsedRealtime();
            if(CompassMath.tilted(orientation[1],orientation[2])){invalidateReading(R.string.compass_hold_flat);return;}
            double raw=CompassMath.headingRadians(orientation[0]);if(!Double.isFinite(raw)){invalidateReading(R.string.compass_no_signal);return;}
            heading=CompassMath.smooth(heading,raw,.22);validReading=true;binding.compassRose.setHeading(heading);
            long now=SystemClock.elapsedRealtime();if(now-lastPublish<100)return;lastPublish=now;
            publish(heading,accuracy<=SensorManager.SENSOR_STATUS_ACCURACY_LOW?R.string.compass_low_confidence:R.string.compass_active,accuracy);
        }catch(RuntimeException invalid){invalidateReading(R.string.compass_no_signal);}
    }
    private void invalidateReading(int status){boolean hadReading=validReading;validReading=false;heading=Double.NaN;long now=SystemClock.elapsedRealtime();if(hadReading||now-lastPublish>=150){lastPublish=now;publish(Double.NaN,status,accuracy);}}
    @Override public void onAccuracyChanged(Sensor sensor,int value){if(listening&&(sensor==rotation&&source==CompassMath.Source.ROTATION_VECTOR||sensor==magnetic&&source==CompassMath.Source.ACCEL_MAGNETIC))accuracy=value;}
    private void publish(double value,int status,int accuracy){
        if(binding==null)return;int degrees=CompassMath.headingInteger(value),direction=CompassMath.directionIndex(value);
        String title=degrees<0||direction<0?getString(R.string.compass_no_reading):getString(R.string.compass_heading_format,degrees,getString(directions[direction]));
        int accuracyRes=switch(accuracy){case SensorManager.SENSOR_STATUS_ACCURACY_HIGH->R.string.compass_accuracy_high;case SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM->R.string.compass_accuracy_medium;case SensorManager.SENSOR_STATUS_ACCURACY_LOW->R.string.compass_accuracy_low;case SensorManager.SENSOR_STATUS_UNRELIABLE->R.string.compass_accuracy_unreliable;default->R.string.compass_accuracy_unknown;};
        int sourceRes=switch(source){case ROTATION_VECTOR->R.string.compass_source_rotation;case ACCEL_MAGNETIC->R.string.compass_source_fallback;case NONE->R.string.compass_source_none;};
        binding.setState(new CompassDisplayState(title,getString(status),getString(accuracyRes),getString(sourceRes)));binding.compassRose.setHeading(value);
    }
}