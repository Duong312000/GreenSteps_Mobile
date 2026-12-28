package com.greensteps.mobile.widget;

import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.net.Uri;
import android.widget.RemoteViews;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.*;
import com.greensteps.mobile.domain.TripTodayLogic;
import com.greensteps.mobile.domain.TripWidgetLogic;
import com.greensteps.mobile.domain.TripWidgetLogic.*;
import com.greensteps.mobile.ui.TripWidgetConfigureActivity;
import com.greensteps.mobile.ui.TripWidgetOpenActivity;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/** Explicit guest-only widget. No network, periodic work or alarm. */
public final class TripWidgetProvider extends AppWidgetProvider {
    private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"trip-widget");t.setDaemon(true);return t;});
    private static final AtomicBoolean QUEUED=new AtomicBoolean(),DIRTY=new AtomicBoolean(),INVALIDATE=new AtomicBoolean();
    private static final AtomicLong SESSION_EPOCH=new AtomicLong();
    private static final String REFRESH="com.greensteps.mobile.widget.REFRESH";
    public static void execute(Runnable r){WORK.execute(r);}
    public static boolean guest(Context c){return !new SessionManager(c).isLoggedIn();}
    public static boolean validId(Context c,int id){
        if(id<=0)return false;
        try{AppWidgetProviderInfo info=AppWidgetManager.getInstance(c).getAppWidgetInfo(id);
            return info!=null&&new ComponentName(c,TripWidgetProvider.class).equals(info.provider);
        }catch(RuntimeException e){return false;}
    }
    private static int[] installed(Context c){return AppWidgetManager.getInstance(c).getAppWidgetIds(new ComponentName(c,TripWidgetProvider.class));}
    public static void changed(Context context){
        try{Context c=context.getApplicationContext();DIRTY.set(true);queue(c);}catch(RuntimeException ignored){}
    }
    /** After a session transition, forget all prior guest choices, even if the user logs out quickly. */
    public static void sessionChanged(Context context){
        try{SESSION_EPOCH.incrementAndGet();INVALIDATE.set(true);changed(context);}catch(RuntimeException ignored){}
    }
    private static void queue(Context c){
        if(!QUEUED.compareAndSet(false,true))return;
        WORK.execute(()->{
            try{
                while(DIRTY.getAndSet(false)){
                    boolean invalidate=INVALIDATE.getAndSet(false);int[] ids=installed(c);
                    if(ids.length==0)continue; // no storage reads/writes or projection without an installed widget
                    for(int id:ids){
                        if(invalidate)TripWidgetStore.remove(c,id);
                        update(c,id);
                    }
                }
            }catch(RuntimeException ignored){}
            finally{QUEUED.set(false);if(DIRTY.get())queue(c);}
        });
    }
    public static String selected(Context c,int id){
        if(!validId(c,id)||!guest(c)||INVALIDATE.get())return null;
        String trip=TripWidgetStore.read(c,id);
        return trip!=null&&TripWorkspace.openWidgetGuest(c,trip)!=null?trip:null;
    }
    public static boolean configure(Context c,int id,String trip){
        long epoch=SESSION_EPOCH.get();
        if(!validId(c,id)||!guest(c)||INVALIDATE.get()||TripWorkspace.openWidgetGuest(c,trip)==null)return false;
        boolean saved=TripWidgetStore.write(c,id,trip);
        if(!saved)return false;
        if(epoch!=SESSION_EPOCH.get()||!guest(c)){TripWidgetStore.remove(c,id);update(c,id);return false;}
        update(c,id);return true;
    }
    static Snapshot projection(Context c,int id,long now){
        if(!guest(c)){TripWidgetStore.remove(c,id);return new Snapshot(Kind.SELECT,0,now);}if(INVALIDATE.get())return new Snapshot(Kind.SELECT,0,now);
        String trip=TripWidgetStore.read(c,id);
        if(trip==null)return new Snapshot(Kind.SELECT,0,now);
        TripWorkspace ws=TripWorkspace.openWidgetGuest(c,trip);
        if(ws==null){TripWidgetStore.remove(c,id);return new Snapshot(Kind.UNAVAILABLE,0,now);}
        TripTodayLogic.Progress progress=ws.read("today_progress_v1",TripTodayLogic.Progress.class);
        boolean readable=progress!=null||!ws.exists("today_progress_v1");
        if(progress==null)progress=new TripTodayLogic.Progress();
        if(progress.entries==null||progress.startedAt<0||progress.finishedAt<0)readable=false;else for(var e:progress.entries.entrySet())if(e.getKey()==null||com.greensteps.mobile.util.CompatText.isBlank(e.getKey())||e.getKey().length()>512||e.getValue()==null||e.getValue().status==null){readable=false;break;}
        List<TripTodayLogic.Visit> visits=new ArrayList<>();
        for(TripHubData.Stop stop:ws.stops)if(stop!=null)visits.add(new TripTodayLogic.Visit(stop.id(),stop.day(),stop.time(),null,null));
        return TripWidgetLogic.project(ws.startDate,ws.endDate,ws.days,visits,progress,now,readable);
    }
    private static String stamp(long value){SimpleDateFormat f=new SimpleDateFormat("HH:mm dd/MM/yyyy",new Locale("vi","VN"));f.setTimeZone(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));return f.format(new Date(value));}
    private static String label(Snapshot s){
        return switch(s.kind()){
            case TIMED -> "Mốc lịch: "+stamp(s.targetAt());
            case IN_PROGRESS -> "Có hoạt động đang thực hiện";
            case OVERDUE -> "Có hoạt động đã qua giờ";
            case FINISHED -> "Đã tổng kết chuyến đi";
            case NO_TIME -> "Chưa có mốc giờ tiếp theo";
            case UNDATED -> "Chưa đủ ngày đi/về";
            case INVALID -> "Ngày lịch trình chưa hợp lệ";
            case PAST -> "Đã qua ngày về";
            case UNAVAILABLE -> "Không còn mở được lịch";
            case SELECT -> "Chọn chuyến đi trên máy";
        };
    }
    private static PendingIntent action(Context c,int id,boolean refresh,boolean configure){
        Intent i=new Intent(c,refresh?TripWidgetProvider.class:configure?TripWidgetConfigureActivity.class:TripWidgetOpenActivity.class);
        i.setAction(refresh?REFRESH:configure?AppWidgetManager.ACTION_APPWIDGET_CONFIGURE:"com.greensteps.mobile.widget.OPEN");
        i.setData(Uri.parse("greensteps-widget://"+(refresh?"refresh":configure?"configure":"open")+"/"+id));
        i.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id);
        int flags=PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT;
        return refresh?PendingIntent.getBroadcast(c,id,i,flags):PendingIntent.getActivity(c,id,i,flags);
    }
    static void update(Context context,int id){
        if(!validId(context,id))return;
        long epoch=SESSION_EPOCH.get(),now=System.currentTimeMillis();Snapshot snap;
        try{snap=projection(context,id,now);}catch(RuntimeException e){snap=new Snapshot(Kind.UNAVAILABLE,0,now);}
        if(epoch!=SESSION_EPOCH.get()||!guest(context)||INVALIDATE.get())snap=new Snapshot(Kind.SELECT,0,now);
        boolean configured=snap.kind()!=Kind.SELECT&&snap.kind()!=Kind.UNAVAILABLE;
        RemoteViews views=new RemoteViews(context.getPackageName(),R.layout.widget_trip_today);
        views.setTextViewText(R.id.widget_trip_title,"GreenSteps • Lịch đi");
        views.setTextViewText(R.id.widget_trip_value,label(snap));
        views.setTextViewText(R.id.widget_trip_stamp,configured?"Tính lúc "+stamp(snap.updatedAt())+" (giờ VN)":"Chỉ hiện mốc giờ, không hiện địa điểm.");
        views.setTextViewText(R.id.widget_trip_open,configured?"Mở lịch":"Chọn lịch");
        views.setOnClickPendingIntent(R.id.widget_trip_open,action(context,id,false,!configured));
        views.setOnClickPendingIntent(R.id.widget_trip_refresh,action(context,id,true,false));
        AppWidgetManager.getInstance(context).updateAppWidget(id,views);
    }
    @Override public void onReceive(Context context,Intent intent){
        Context c=context.getApplicationContext();PendingResult result=goAsync();
        try{WORK.execute(()->{try{
            if(intent!=null&&REFRESH.equals(intent.getAction())){int id=intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);if(validId(c,id))update(c,id);}
            else if(intent!=null)super.onReceive(c,intent);
        }catch(RuntimeException ignored){}finally{result.finish();}});}
        catch(RuntimeException e){result.finish();}
    }
    @Override public void onUpdate(Context c,AppWidgetManager manager,int[] ids){for(int id:ids)update(c,id);}
    @Override public void onAppWidgetOptionsChanged(Context c,AppWidgetManager manager,int id,android.os.Bundle options){update(c,id);}
    @Override public void onDeleted(Context c,int[] ids){for(int id:ids)TripWidgetStore.remove(c,id);}
    @Override public void onRestored(Context c,int[] oldIds,int[] newIds){for(int id:oldIds)TripWidgetStore.remove(c,id);for(int id:newIds)TripWidgetStore.remove(c,id);}
}
