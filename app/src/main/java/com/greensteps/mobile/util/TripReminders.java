package com.greensteps.mobile.util;

import android.app.*;
import android.content.*;
import android.os.Build;
import android.util.AtomicFile;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageManager;
import com.google.gson.Gson;
import com.greensteps.mobile.R;
import com.greensteps.mobile.data.local.SessionManager;
import com.greensteps.mobile.data.local.TripHubData;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.domain.TripChecklist;
import com.greensteps.mobile.ui.TripHubActivity;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Device-only opt-in reminders. One inexact alarm wakes the next pending reminder. */
public final class TripReminders {
    private TripReminders(){}
    static final String CHANNEL="greensteps_trip_reminders";
    static final String ACTION="com.greensteps.mobile.TRIP_REMINDERS";
    private static final String LOCAL="device-trip", GUEST="device-booking";
    private static final Gson GSON=new Gson();
    private static final Object LOCK=new Object();
    private static final class Source {
        String scope,id,kind;int choice;boolean nearby;Map<String,Long> delivered=new HashMap<>();List<TripReminderRules.Event> events=new ArrayList<>();
    }
    private static final class State {List<Source> sources=new ArrayList<>();}
    private static AtomicFile file(Context c){return new AtomicFile(new File(c.getNoBackupFilesDir(),"trip_reminders.json"));}
    private static State load(Context c){
        try{State s=GSON.fromJson(new String(file(c).readFully(),StandardCharsets.UTF_8),State.class);return s==null||s.sources==null?new State():s;}
        catch(Exception ignored){return new State();}
    }
    private static boolean save(Context c,State s){
        AtomicFile f=file(c);FileOutputStream out=null;
        try{out=f.startWrite();out.write(GSON.toJson(s).getBytes(StandardCharsets.UTF_8));f.finishWrite(out);return true;}
        catch(Exception e){if(out!=null)f.failWrite(out);return false;}
    }
    private static boolean valid(String id){return id!=null&&!CompatText.isBlank(id);}
    private static String tripScope(boolean local,String account){return local?LOCAL:account;}
    private static String orderScope(boolean guest,String account){return guest?GUEST:account;}
    private static Source find(State state,String scope,String kind,String id){
        if(!valid(scope)||!valid(id))return null;
        for(Source s:state.sources)if(s!=null&&scope.equals(s.scope)&&kind.equals(s.kind)&&id.equals(s.id))return s;
        return null;
    }
    static int tripChoice(Context c,TripHubData.Trip trip,String account){
        synchronized(LOCK){Source s=find(load(c),tripScope(trip.local(),account),"trip",trip.id());return s==null?-1:s.choice;}
    }
    static boolean nearbyChoice(Context c,TripHubData.Trip trip,String account){
        synchronized(LOCK){Source s=find(load(c),tripScope(trip.local(),account),"trip",trip.id());return s!=null&&s.nearby;}
    }
    static boolean setNearby(Context c,TripHubData.Trip trip,String account,boolean enabled){
        synchronized(LOCK){
            State state=load(c);Source s=find(state,tripScope(trip.local(),account),"trip",trip.id());
            if(s==null||s.choice<0||!inCurrentScope(c,s.scope)||!localSourcePermitted(c,s))return false;
            if(enabled){
                TripWorkspace ws=TripWorkspace.open(c,TripWorkspace.intent(c,TripHubActivity.class,s.id,trip.local()));
                if(ws==null||!ws.hasDetail||!ws.isCurrent(c))return false;
                // Upgrade existing cached time-only events to actual mapped coordinates. Keep already-due events.
                long now=System.currentTimeMillis();
                var fresh=TripReminderRules.trip(new TripHubData.Detail(ws.title,ws.destination,ws.startDate,ws.endDate,ws.stops),s.choice,now);
                if(s.events!=null)for(var e:s.events)if(e!=null&&e.due()<=now&&e.eventAt()>now)fresh.add(e);
                s.events=fresh;suppressDelivered(s);
            }
            s.nearby=enabled;if(!save(c,state))return false;schedule(c,state);return true;
        }
    }
    private static void suppressDelivered(Source s){
        if(s.delivered==null)s.delivered=new HashMap<>();
        long now=System.currentTimeMillis();
        s.delivered.entrySet().removeIf(entry->entry.getValue()==null||entry.getValue()<=now);
        if(s.events!=null)s.events.removeIf(e->e!=null&&s.delivered.containsKey(TripReminderRules.identity(e)));
    }
    /** Called from visible travel mode only. No device position is persisted or sent. */
    public static boolean hasNearbyWindow(Context c,TripWorkspace ws,long now){
        if(ws==null||!ws.isCurrent(c))return false;
        synchronized(LOCK){
            Source source=find(load(c),tripScope(ws.local,ws.scope),"trip",ws.id);
            if(source==null||!source.nearby||!localSourcePermitted(c,source)||source.events==null)return false;
            suppressDelivered(source);
            for(var e:source.events)if(TripReminderRules.locationWindow(e,now)&&currentTripEvent(c,source,e,now)!=null)return true;
            return false;
        }
    }
    /** Consume the very same pending time event when near its upcoming mapped point. */
    public static boolean alertNearby(Context c,TripWorkspace ws,double lat,double lng,float accuracy,long age){
        if(ws==null||!ws.isCurrent(c)||!canNotify(c))return false;
        synchronized(LOCK){
            State state=load(c);Source source=find(state,tripScope(ws.local,ws.scope),"trip",ws.id);
            if(source==null||!source.nearby||source.events==null||!localSourcePermitted(c,source))return false;
            long now=System.currentTimeMillis();
            suppressDelivered(source);
            for(Iterator<TripReminderRules.Event> it=source.events.iterator();it.hasNext();){
                var event=it.next();
                if(!TripReminderRules.near(event,now,lat,lng,accuracy,age))continue;
                var fresh=currentTripEvent(c,source,event,now);
                if(fresh==null||!TripReminderRules.near(fresh,now,lat,lng,accuracy,age))continue;
                it.remove();source.delivered.put(TripReminderRules.identity(event),event.eventAt());
                if(!save(c,state))return false;
                schedule(c,state);
                notifyDue(c,Collections.singletonList(fresh),"Bạn đang gần điểm hẹn trong lịch");
                return true;
            }
            return false;
        }
    }
    private static TripReminderRules.Event currentTripEvent(Context c,Source source,TripReminderRules.Event scheduled,long now){
        boolean local=LOCAL.equals(source.scope);
        if(!inCurrentScope(c,source.scope)||!localSourcePermitted(c,source))return null;
        TripWorkspace ws=TripWorkspace.open(c,TripWorkspace.intent(c,TripHubActivity.class,source.id,local));
        if(ws==null||!ws.hasDetail||!ws.isCurrent(c)||(!local&&!source.scope.equals(ws.scope)))return null;
        var progress=ws.read("today_progress_v1",com.greensteps.mobile.domain.TripTodayLogic.Progress.class);
        if(progress==null&&ws.exists("today_progress_v1"))return null;
        if(progress!=null&&progress.finishedAt>0)return null;
        var detail=new TripHubData.Detail(ws.title,ws.destination,ws.startDate,ws.endDate,ws.stops);
        for(var event:TripReminderRules.trip(detail,source.choice,scheduled.due()-1)){
            if(event.eventAt()!=scheduled.eventAt()||event.due()!=scheduled.due())continue;
            if(scheduled.stopId()!=null?!scheduled.stopId().equals(event.stopId()):!Objects.equals(scheduled.label(),event.label()))continue;
            if(progress!=null&&event.stopId()!=null&&com.greensteps.mobile.domain.TripTodayLogic.entry(progress,event.stopId()).status!=com.greensteps.mobile.domain.TripTodayLogic.Status.PENDING)return null;
            return event.eventAt()>now?event:null;
        }
        return null;
    }
    static int orderChoice(Context c,TripHubData.Order row,boolean guest,String account){
        synchronized(LOCK){Source s=find(load(c),orderScope(guest,account),"order",row.id());return s==null?-1:s.choice;}
    }
    static boolean setTrip(Context c,TripHubData.Trip trip,TripHubData.Detail d,String account,int choice){
        if(trip.local()){var drafts=new com.greensteps.mobile.data.local.LocalTourDraftStore(c);var session=new SessionManager(c);if(drafts.isArchived(trip.id())||!drafts.workspaceAccessible(trip.id(),session.isLoggedIn()?session.getUserId():null))return false;}
        String scope=tripScope(trip.local(),account);if(!inCurrentScope(c,scope))return false;
        return set(c,scope,"trip",trip.id(),choice,TripReminderRules.trip(d,choice,System.currentTimeMillis()));
    }
    static boolean setOrder(Context c,TripHubData.Order row,boolean guest,String account,int choice){
        return set(c,orderScope(guest,account),"order",row.id(),choice,TripReminderRules.booking(row,choice,System.currentTimeMillis()));
    }
    private static boolean set(Context c,String scope,String kind,String id,int choice,List<TripReminderRules.Event> events){
        if(!valid(scope)||!valid(id)||events.isEmpty())return false;
        synchronized(LOCK){
            State s=load(c);Source old=find(s,scope,kind,id);if(old!=null)s.sources.remove(old);
            Source source=new Source();source.scope=scope;source.kind=kind;source.id=id;source.choice=choice;source.events=events;if(old!=null){source.nearby=old.nearby;source.delivered=old.delivered;}suppressDelivered(source);s.sources.add(source);
            if(!save(c,s))return false;schedule(c,s);return true;
        }
    }
    /** Checklist alerts are explicitly selected separately from itinerary/booking alerts. */
    public static int checklistChoice(Context c,boolean local,String account,String id){
        synchronized(LOCK){Source source=find(load(c),tripScope(local,account),"checklist",id);return source==null?-1:source.choice;}
    }
    private static List<TripReminderRules.Event> checklistEvents(TripChecklist.State checklist,int choice,long now){
        List<TripReminderRules.Event> result=new ArrayList<>();
        for(var reminder:TripChecklist.reminders(checklist,choice,now)){
            String date=reminder.dueDate;
            String display=date.substring(8,10)+"/"+date.substring(5,7)+"/"+date.substring(0,4);
            result.add(new TripReminderRules.Event(reminder.triggerAt,reminder.expiresAt,
                    reminder.count+" mục chuẩn bị cần xem","Hạn ngày "+display+" • Mở Chuyến đi của tôi"));
        }
        return result;
    }
    public static boolean setChecklist(Context c,boolean local,String account,String id,int choice,TripChecklist.State checklist){
        String scope=tripScope(local,account);
        if(!valid(scope)||!valid(id)||checklist==null||(choice!=0&&choice!=1)||!inCurrentScope(c,scope)||(local&&new com.greensteps.mobile.data.local.LocalTourDraftStore(c).isArchived(id)))return false;
        try{TripChecklist.validate(checklist);}catch(RuntimeException invalid){return false;}
        synchronized(LOCK){
            State s=load(c);Source old=find(s,scope,"checklist",id);if(old!=null)s.sources.remove(old);
            Source source=new Source();source.scope=scope;source.kind="checklist";source.id=id;source.choice=choice;
            // Keep the opt-in even if no current future deadline. Subsequent edits may add one.
            source.events=checklistEvents(checklist,choice,System.currentTimeMillis());s.sources.add(source);
            if(!save(c,s))return false;schedule(c,s);return true;
        }
    }
    public static boolean refreshChecklist(Context c,boolean local,String account,String id,TripChecklist.State checklist){
        if(checklist==null)return false;
        try{TripChecklist.validate(checklist);}catch(RuntimeException invalid){return false;}
        synchronized(LOCK){
            State s=load(c);Source current=find(s,tripScope(local,account),"checklist",id);
            if(current==null)return true; // not opted in
            if(!inCurrentScope(c,current.scope))return false;
            current.events=checklistEvents(checklist,current.choice,System.currentTimeMillis());
            if(!save(c,s))return false;schedule(c,s);return true;
        }
    }
    /** Clear account checklist alarms on logout; device-local trips remain private to this device. */
    public static void cancelAccountChecklists(Context c,String userId){
        if(!valid(userId))return;String scope="account:"+userId;
        var drafts=new com.greensteps.mobile.data.local.LocalTourDraftStore(c);
        synchronized(LOCK){
            State s=load(c);
            if(s.sources.removeIf(source->source!=null&&(scope.equals(source.scope)||
                    (LOCAL.equals(source.scope)&&userId.equals(drafts.privateOwner(source.id)))))&&save(c,s))schedule(c,s);
        }
        NotificationManagerCompat.from(c).cancel(39253);
    }
    public static boolean disableChecklist(Context c,boolean local,String account,String id){
        synchronized(LOCK){
            State s=load(c);Source source=find(s,tripScope(local,account),"checklist",id);if(source==null)return true;
            s.sources.remove(source);if(!save(c,s))return false;schedule(c,s);return true;
        }
    }
    /** Revalidate identity and pending date at fire time. A stale/deleted/finished item never alerts.
     *  No checklist item title or notes enter the notification. */
    private static TripReminderRules.Event currentChecklistEvent(Context c,Source source,TripReminderRules.Event scheduled){
        boolean local=LOCAL.equals(source.scope);
        if(!inCurrentScope(c,source.scope)||(local&&new com.greensteps.mobile.data.local.LocalTourDraftStore(c).isArchived(source.id)))return null;
        TripWorkspace workspace=TripWorkspace.open(c,TripWorkspace.intent(c,TripHubActivity.class,source.id,local));
        if(workspace==null||!workspace.isCurrent(c)||(!local&&!source.scope.equals(workspace.scope)))return null;
        TripChecklist.State state=workspace.read(TripChecklist.STORAGE_KIND,TripChecklist.State.class);
        if(state==null)return null;
        try{
            TripChecklist.validate(state);
            for(var event:checklistEvents(state,source.choice,scheduled.due()-1))
                if(event.due()==scheduled.due()&&event.eventAt()==scheduled.eventAt())return event;
        }catch(RuntimeException invalid){return null;}
        return null;
    }

    static boolean disableTrip(Context c,TripHubData.Trip trip,String account){
        synchronized(LOCK){
            State state=load(c);Source s=find(state,tripScope(trip.local(),account),"trip",trip.id());
            if(s==null)return true;
            // Keep only future delivered identities so disabling and re-enabling won't repeat a fired event.
            s.choice=-1;s.nearby=false;s.events=new ArrayList<>();suppressDelivered(s);
            if(s.delivered.isEmpty())state.sources.remove(s);
            if(!save(c,state))return false;schedule(c,state);return true;
        }
    }
    static void disableOrder(Context c,TripHubData.Order row,boolean guest,String account){remove(c,orderScope(guest,account),"order",row.id());}
    public static void cancelLocalTrip(Context c,String id){synchronized(LOCK){State s=load(c);if(s.sources.removeIf(source->source!=null&&LOCAL.equals(source.scope)&&id!=null&&id.equals(source.id)&&("trip".equals(source.kind)||"checklist".equals(source.kind)))&&save(c,s))schedule(c,s);}}
    public static void refreshLocalTrip(Context c,String id,TripHubData.Detail detail){refreshTrip(c,LOCAL,id,detail);}
    public static void refreshLocalDraft(Context c,com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest draft){
        if(draft==null||!file(c).getBaseFile().exists())return;
        synchronized(LOCK){
            State s=load(c);Source old=find(s,LOCAL,"trip",draft.id);if(old==null)return;
            old.events=TripReminderRules.trip(TripHubData.local(draft),old.choice,System.currentTimeMillis());suppressDelivered(old);
            if(save(c,s))schedule(c,s);
        }
    }
    public static void refreshRemoteTrip(Context c,String account,String id,TripHubData.Detail detail){refreshTrip(c,account,id,detail);}
    private static void refreshTrip(Context c,String scope,String id,TripHubData.Detail detail){
        synchronized(LOCK){
            State s=load(c);Source old=find(s,scope,"trip",id);if(old==null)return;
            old.events=TripReminderRules.trip(detail,old.choice,System.currentTimeMillis());suppressDelivered(old);
            if(save(c,s))schedule(c,s);
        }
    }
    /** Called only for actual refreshed/cancelled records. An unconfirmed order is never scheduled. */
    public static void refreshOrder(Context c,String account,TripHubData.Order order){
        if(order==null)return;String scope=account==null?GUEST:account;
        synchronized(LOCK){State s=load(c);Source old=find(s,scope,"order",order.id());if(old==null)return;
            if(!TripReminderRules.confirmed(order.status()))s.sources.remove(old);else old.events=TripReminderRules.booking(order,old.choice,System.currentTimeMillis());
            if(save(c,s))schedule(c,s);}
    }
    public static void refreshOrders(Context c,String account,List<TripHubData.Order> orders){
        if(!valid(account)||orders==null)return;
        synchronized(LOCK){
            State s=load(c);boolean changed=false;
            for(Iterator<Source> it=s.sources.iterator();it.hasNext();){
                Source old=it.next();if(!account.equals(old.scope)||!"order".equals(old.kind))continue;
                TripHubData.Order fresh=null;for(var order:orders)if(order!=null&&old.id.equals(order.id())){fresh=order;break;}
                if(fresh==null||!TripReminderRules.confirmed(fresh.status())){it.remove();}else old.events=TripReminderRules.booking(fresh,old.choice,System.currentTimeMillis());
                changed=true;
            }
            if(changed&&save(c,s))schedule(c,s);
        }
    }
    public static void refreshRemoteTripList(Context c,String account,List<TripHubData.Trip> trips){
        if(!valid(account)||trips==null)return;
        synchronized(LOCK){
            State s=load(c);Set<String> ids=new HashSet<>();for(var trip:trips)if(trip!=null)ids.add(trip.id());
            if(s.sources.removeIf(source->account.equals(source.scope)&&("trip".equals(source.kind)||"checklist".equals(source.kind))&&!ids.contains(source.id))&&save(c,s))schedule(c,s);
        }
    }
    private static void remove(Context c,String scope,String kind,String id){
        synchronized(LOCK){State s=load(c);Source old=find(s,scope,kind,id);if(old!=null){s.sources.remove(old);if(save(c,s))schedule(c,s);}}
    }
    public static boolean canNotify(Context c){
        if((Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(c,android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)||!NotificationManagerCompat.from(c).areNotificationsEnabled())return false;
        if(Build.VERSION.SDK_INT>=26){
            NotificationManager manager=c.getSystemService(NotificationManager.class);
            NotificationChannel channel=manager==null?null:manager.getNotificationChannel(CHANNEL);
            if(channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
        }
        return true;
    }
    public static void ensureChannel(Context c){
        if(Build.VERSION.SDK_INT>=26){NotificationManager manager=c.getSystemService(NotificationManager.class);if(manager!=null){
            NotificationChannel channel=new NotificationChannel(CHANNEL,"Nhắc lịch chuyến đi",NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Các mốc đã chọn để nhắc trên thiết bị");manager.createNotificationChannel(channel);}}
    }
    private static PendingIntent alarmIntent(Context c){return PendingIntent.getBroadcast(c,39251,new Intent(c,TripReminderReceiver.class).setAction(ACTION),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private static void schedule(Context c,State s){
        AlarmManager alarm=c.getSystemService(AlarmManager.class);if(alarm==null)return;
        PendingIntent intent=alarmIntent(c);alarm.cancel(intent);
        long next=Long.MAX_VALUE,now=System.currentTimeMillis();
        for(Source source:s.sources)if(source.events!=null)for(var e:source.events)
            if(e!=null&&e.eventAt()>now)next=Math.min(next,e.due());
        if(next!=Long.MAX_VALUE)alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,Math.max(now+1000,next),intent);
    }
    private static boolean inCurrentScope(Context c,String scope){
        if(LOCAL.equals(scope))return true;
        SessionManager s=new SessionManager(c);
        if(GUEST.equals(scope))return !s.isLoggedIn();
        return s.isLoggedIn()&&("account:"+s.getUserId()).equals(scope);
    }
    private static boolean localSourcePermitted(Context c,Source source){
        if(!LOCAL.equals(source.scope))return true;
        SessionManager session=new SessionManager(c);
        var drafts=new com.greensteps.mobile.data.local.LocalTourDraftStore(c);
        return !drafts.isArchived(source.id)&&drafts.workspaceAccessible(source.id,session.isLoggedIn()?session.getUserId():null);
    }
    static void fire(Context c){
        synchronized(LOCK){
            State s=load(c);long now=System.currentTimeMillis();ensureChannel(c);
            List<TripReminderRules.Event> due=new ArrayList<>();
            for(Source source:s.sources)if(source.events!=null){
                suppressDelivered(source);
                for(Iterator<TripReminderRules.Event> it=source.events.iterator();it.hasNext();){
                    var event=it.next();if(event==null){it.remove();continue;}
                    if(event.due()<=now||event.eventAt()<=now){
                        if(event.due()<=now&&now<event.eventAt()&&inCurrentScope(c,source.scope)&&localSourcePermitted(c,source)){
                            TripReminderRules.Event fresh="checklist".equals(source.kind)?currentChecklistEvent(c,source,event):"trip".equals(source.kind)?currentTripEvent(c,source,event,now):event;
                            if(fresh!=null){due.add(fresh);if("trip".equals(source.kind)){if(source.delivered==null)source.delivered=new HashMap<>();source.delivered.put(TripReminderRules.identity(fresh),fresh.eventAt());}}
                        }
                        it.remove();
                    }
                }
            }
            if(!save(c,s)){schedule(c,s);return;}
            schedule(c,s);
            notifyDue(c,due,"Nhắc lịch chuyến đi");
        }
    }
    private static void notifyDue(Context c,List<TripReminderRules.Event> due,String title){
            if(due.isEmpty()||!canNotify(c))return;
            // Avoid leaking itinerary information on lock screens; open the user's hub by tapping.
            PendingIntent open=PendingIntent.getActivity(c,39252,new Intent(c,TripHubActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            var e=due.get(0);
            String body=due.size()==1?(e.label()==null?"Xem chi tiết mốc chuyến đi":e.label())+" · "+e.detail():"Bạn có "+due.size()+" mốc chuyến đi cần xem.";
            var n=new NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_brand_leaf).setContentTitle(title)
                .setContentText(body).setStyle(new NotificationCompat.BigTextStyle().bigText(body)).setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(open).setAutoCancel(true).build();
            try{NotificationManagerCompat.from(c).notify(39253,n);}catch(SecurityException ignored){}
    }
    public static void restore(Context c){if(!file(c).getBaseFile().exists())return;synchronized(LOCK){schedule(c,load(c));}}
}
