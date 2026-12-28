package com.greensteps.mobile.util;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.*;
import androidx.core.content.ContextCompat;
import com.greensteps.mobile.data.local.TripWorkspace;
import java.util.concurrent.*;
import java.util.function.Supplier;

/** Scoped foreground checks only. No location service, geofencing, network or persisted fixes. */
public final class TripNearbyReminder {
    private final Context app;
    private final Supplier<TripWorkspace> workspace;
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private final LocationManager manager;
    private CancellationSignal signal;
    private LocationListener listener;
    private volatile int generation;
    private int fixId;
    private volatile boolean active,destroyed;
    private final Runnable tick=this::check;
    private final Runnable timeout=this::cancelFix;

    public TripNearbyReminder(Context c,Supplier<TripWorkspace> workspace){
        this.app=c.getApplicationContext();this.workspace=workspace;
        manager=(LocationManager)app.getSystemService(Context.LOCATION_SERVICE);
    }
    public void resume(){
        if(destroyed||active)return;
        active=true;++generation;main.post(tick);
    }
    public void pause(){
        active=false;++generation;main.removeCallbacks(tick);cancelFix();
    }
    public void destroy(){pause();destroyed=true;worker.shutdownNow();}
    private boolean permitted(){
        return ContextCompat.checkSelfPermission(app,Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
    }
    private boolean current(int ticket){return active&&!destroyed&&generation==ticket;}
    private void check(){
        if(!active||destroyed)return;
        main.postDelayed(tick,60_000L); // never poll continuously or outside this screen
        if(manager==null||!permitted()||signal!=null||listener!=null)return;
        int ticket=generation;TripWorkspace ws=workspace.get();
        if(ws==null)return;
        worker.execute(()->{
            if(current(ticket)&&TripReminders.canNotify(app)&&TripReminders.hasNearbyWindow(app,ws,System.currentTimeMillis()))
                main.post(()->{if(current(ticket)&&permitted())locate(ws,ticket);});
        });
    }
    @SuppressWarnings("MissingPermission")
    private void locate(TripWorkspace ws,int ticket){
        if(!current(ticket)||!permitted()||signal!=null||listener!=null)return;
        try{
            String provider=manager.isProviderEnabled(LocationManager.GPS_PROVIDER)?LocationManager.GPS_PROVIDER:
                manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER)?LocationManager.NETWORK_PROVIDER:null;
            if(provider==null)return; // time alarm unchanged
            Location last=manager.getLastKnownLocation(provider);
            if(usable(last)){deliver(ws,ticket,last);return;}
            int request=++fixId;main.postDelayed(timeout,12_000L);
            if(Build.VERSION.SDK_INT>=30){
                signal=new CancellationSignal();
                manager.getCurrentLocation(provider,signal,app.getMainExecutor(),loc->complete(ws,ticket,request,loc));
            }else {
                listener=new LocationListener(){
                    @Override public void onLocationChanged(Location location){complete(ws,ticket,request,location);}
                    @Override public void onProviderEnabled(String provider){}
                    @Override public void onProviderDisabled(String provider){if(request==fixId)cancelFix();}
                    @Override public void onStatusChanged(String provider,int status,Bundle extras){}
                };
                manager.requestSingleUpdate(provider,listener,Looper.getMainLooper());
            }
        }catch(RuntimeException e){cancelFix();}
    }
    private void complete(TripWorkspace ws,int ticket,int request,Location loc){
        if(!current(ticket)||request!=fixId||signal==null&&listener==null)return;
        cancelFix();if(usable(loc))deliver(ws,ticket,loc);
    }
    private static long age(Location l){return (SystemClock.elapsedRealtimeNanos()-l.getElapsedRealtimeNanos())/1_000_000L;}
    private static boolean usable(Location l){
        return l!=null&&l.hasAccuracy()&&l.getAccuracy()>0&&l.getAccuracy()<=100&&age(l)>=0&&age(l)<=90_000L&&
            !(Build.VERSION.SDK_INT>=31?l.isMock():l.isFromMockProvider());
    }
    private void deliver(TripWorkspace ws,int ticket,Location loc){
        if(!current(ticket)||!permitted())return;
        final double latitude=loc.getLatitude(),longitude=loc.getLongitude();
        final float accuracy=loc.getAccuracy(); final long fixAt=loc.getElapsedRealtimeNanos();
        worker.execute(()->{
            if(current(ticket)&&permitted())TripReminders.alertNearby(app,ws,latitude,longitude,accuracy,
                (SystemClock.elapsedRealtimeNanos()-fixAt)/1_000_000L);
        });
    }
    @SuppressWarnings("MissingPermission")
    private void cancelFix(){
        ++fixId;main.removeCallbacks(timeout);
        if(signal!=null){CancellationSignal old=signal;signal=null;old.cancel();}
        if(listener!=null){LocationListener old=listener;listener=null;try{manager.removeUpdates(old);}catch(RuntimeException ignored){}}
    }
}
