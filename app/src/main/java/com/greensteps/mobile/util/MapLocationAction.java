package com.greensteps.mobile.util;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import org.osmdroid.util.GeoPoint;
import java.util.function.Consumer;

/** A foreground, user-triggered location request. No location tracking until the button is tapped. */
public final class MapLocationAction implements DefaultLifecycleObserver {
    private final AppCompatActivity activity;
    private final Consumer<GeoPoint> success;
    private final LocationManager manager;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ActivityResultLauncher<String[]> permission;
    private CancellationSignal signal;
    private LocationListener listener;
    private int generation;
    private boolean waitingPermission, requesting, destroyed;
    public MapLocationAction(AppCompatActivity host,Consumer<GeoPoint> callback){
        activity=host;success=callback;manager=(LocationManager)host.getSystemService(Context.LOCATION_SERVICE);
        permission=host.registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(),result->{
            waitingPermission=false;if(destroyed)return;if(allowed())request();else message("Ch\u01b0a c\u1ea5p quy\u1ec1n v\u1ecb tr\u00ed. B\u1ea1n v\u1eabn c\u00f3 th\u1ec3 xem l\u1ecbch tr\u00ecnh.");
        });host.getLifecycle().addObserver(this);
    }
    private boolean fine(){return ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private boolean allowed(){return fine()||ContextCompat.checkSelfPermission(activity,Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    public void locate(){
        if(destroyed||requesting||waitingPermission)return;
        if(!allowed()){waitingPermission=true;permission.launch(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION});return;}
        request();
    }
    @SuppressWarnings("MissingPermission") private void request(){
        if(!allowed()||destroyed)return;
        if(manager==null){message("Thi\u1ebft b\u1ecb kh\u00f4ng h\u1ed7 tr\u1ee3 \u0111\u1ecbnh v\u1ecb.");return;}
        String provider=null;
        try {
            if(manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER))provider=LocationManager.NETWORK_PROVIDER;
            else if(fine()&&manager.isProviderEnabled(LocationManager.GPS_PROVIDER))provider=LocationManager.GPS_PROVIDER;
            if(provider==null){message("H\u00e3y b\u1eadt v\u1ecb tr\u00ed tr\u00ean \u0111i\u1ec7n tho\u1ea1i r\u1ed3i th\u1eed l\u1ea1i.");return;}
            Location recent=manager.getLastKnownLocation(provider);
            if(recent!=null&&SystemClock.elapsedRealtimeNanos()-recent.getElapsedRealtimeNanos()<120000000000L&&recent.hasAccuracy()&&recent.getAccuracy()<5000){deliver(recent);return;}
            requesting=true;int ticket=++generation;message("\u0110ang x\u00e1c \u0111\u1ecbnh v\u1ecb tr\u00ed\u2026");
            main.postDelayed(()->{if(requesting&&ticket==generation){cancel();message("Ch\u01b0a x\u00e1c \u0111\u1ecbnh \u0111\u01b0\u1ee3c v\u1ecb tr\u00ed. Th\u1eed l\u1ea1i khi t\u00edn hi\u1ec7u t\u1ed1t h\u01a1n.");}},18000);
            if(Build.VERSION.SDK_INT>=30){signal=new CancellationSignal();manager.getCurrentLocation(provider,signal,activity.getMainExecutor(),location->complete(ticket,location));}
            else {listener=new LocationListener(){@Override public void onLocationChanged(Location location){complete(ticket,location);} @Override public void onProviderEnabled(String provider){} @Override public void onProviderDisabled(String provider){complete(ticket,null);} @Override public void onStatusChanged(String provider,int status,android.os.Bundle extras){}};manager.requestSingleUpdate(provider,listener,Looper.getMainLooper());}
        }catch(SecurityException|IllegalArgumentException fault){cancel();message("Kh\u00f4ng th\u1ec3 l\u1ea5y v\u1ecb tr\u00ed. Ki\u1ec3m tra quy\u1ec1n v\u00e0 GPS.");}
    }
    private void complete(int ticket,Location value){if(!requesting||ticket!=generation||destroyed)return;cancel();if(value==null)message("Ch\u01b0a x\u00e1c \u0111\u1ecbnh \u0111\u01b0\u1ee3c v\u1ecb tr\u00ed. H\u00e3y th\u1eed l\u1ea1i.");else deliver(value);}
    private void deliver(Location location){if(!destroyed&&!activity.isFinishing()&&success!=null)success.accept(new GeoPoint(location.getLatitude(),location.getLongitude()));}
    private void message(String text){if(!destroyed&&!activity.isFinishing())Toast.makeText(activity,text,Toast.LENGTH_SHORT).show();}
    private void cancel(){requesting=false;++generation;main.removeCallbacksAndMessages(null);if(signal!=null){signal.cancel();signal=null;}if(listener!=null&&manager!=null){manager.removeUpdates(listener);listener=null;}}
    @Override public void onStop(LifecycleOwner owner){cancel();}
    @Override public void onDestroy(LifecycleOwner owner){destroyed=true;cancel();}
}
