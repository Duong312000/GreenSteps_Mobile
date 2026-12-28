package com.greensteps.mobile.data.local;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;
import com.greensteps.mobile.BuildConfig;
import com.greensteps.mobile.R;
import com.greensteps.mobile.domain.TripBudgetAlertRules;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Objects;

/** Explicit local-only estimate crossings; no schedule, polling, network or monetary actions. */
public final class TripBudgetAlerts {
    private static final String CHANNEL="trip_budget_alert_v1",PREFIX="budget-alert-";
    private static final int ID=39254;
    private static final Object LOCK=new Object();
    private TripBudgetAlerts(){}
    private static final class State {
        int schema=1;
        boolean enabled;
        String epoch;
        long planned,revision;
        boolean valid(){return schema==1&&epoch!=null&&!epoch.isEmpty()&&planned>=0&&revision>=1;}
    }
    public enum Status {OFF, ON, BLOCKED, UNREADABLE}
    /** An isolated, unconfigured staging fixture may substitute only notification delivery. */
    public interface StageSink {boolean canNotify();void notifyCrossing(int threshold);void cancel(String tag);}
    private static volatile StageSink fixture;
    public static void setStagingFixture(StageSink sink){
        if(!BuildConfig.STAGING||!BuildConfig.LOCAL_DIAGNOSTICS||BuildConfig.STAGING_CONFIGURED)throw new SecurityException("Staging fixture unavailable");
        fixture=sink;
    }
    private static String epoch(Context c){return new SessionManager(c).widgetGuestEpoch();}
    private static String kind(Context c,TripWorkspace ws){
        SessionManager session=new SessionManager(c);
        String scope=session.isLoggedIn()?"account:"+session.getUserId():"guest";
        String key=scope.length()+":"+scope+":"+ws.local+":"+ws.id;
        try{StringBuilder b=new StringBuilder(PREFIX);
            for(byte x:MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)))b.append(String.format(Locale.ROOT,"%02x",x&255));
            return b.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    private static TripWorkspace fresh(Context c,TripWorkspace ws,String e){
        if(ws==null||!Objects.equals(e,epoch(c))||!ws.isCurrent(c))return null;
        TripWorkspace latest=TripWorkspace.open(c,new Intent().putExtra("id",ws.id).putExtra("local_draft",ws.local));
        return latest!=null&&Objects.equals(e,epoch(c))&&ws.isCurrent(c)&&latest.isCurrent(c)?latest:null;
    }
    private static State read(TripWorkspace ws,String kind){
        State s=ws.read(kind,State.class);
        if(s==null&&ws.exists(kind)||s!=null&&!s.valid())throw new IllegalStateException("Invalid budget alert state");
        return s;
    }
    public static boolean canNotify(Context c){
        StageSink sink=fixture;if(sink!=null)return sink.canNotify();
        if(Build.VERSION.SDK_INT>=33&&ContextCompat.checkSelfPermission(c,android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return false;
        if(!NotificationManagerCompat.from(c).areNotificationsEnabled())return false;
        if(Build.VERSION.SDK_INT>=26){NotificationManager n=c.getSystemService(NotificationManager.class);if(n==null)return false;
            NotificationChannel channel=n.getNotificationChannel(CHANNEL);if(channel!=null&&channel.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;}
        return true;
    }
    public static Status status(Context c,TripWorkspace ws){
        synchronized(LOCK){try{String e=epoch(c);TripWorkspace live=fresh(c,ws,e);if(live==null)return Status.OFF;
            State s=read(live,kind(c,live));if(s==null||!s.enabled||!e.equals(s.epoch))return Status.OFF;
            return live.plannedCost>0&&canNotify(c)?Status.ON:Status.BLOCKED;
        }catch(RuntimeException ignored){return Status.UNREADABLE;}}
    }
    public static boolean enable(Context c,TripWorkspace ws,String expectedEpoch){
        synchronized(LOCK){try{TripWorkspace live=fresh(c,ws,expectedEpoch);if(live==null||live.plannedCost<=0||!canNotify(c))return false;
            String kind=kind(c,live);read(live,kind); // fail closed on corrupt state
            TripExpenseSqlite.Snapshot snapshot=TripExpenseSqlite.load(c,live);
            State s=new State();s.enabled=true;s.epoch=expectedEpoch;s.planned=live.plannedCost;s.revision=snapshot.revision;
            return fresh(c,live,expectedEpoch)!=null&&live.write(kind,s);
        }catch(RuntimeException ignored){return false;}}
    }
    public static boolean disable(Context c,TripWorkspace ws){
        synchronized(LOCK){try{String e=epoch(c);TripWorkspace live=fresh(c,ws,e);if(live==null)return false;String key=kind(c,live);
            State s=read(live,key);if(s==null||!s.enabled||!e.equals(s.epoch))return true;
            s.enabled=false;boolean saved=fresh(c,live,e)!=null&&live.write(key,s);if(saved)cancel(c,key);return saved;
        }catch(RuntimeException ignored){return false;}}
    }
    /** Called only after an acknowledged local ledger commit, while change() still owns its lock. */
    public static void committed(Context c,TripWorkspace ws,String expectedEpoch,long revision,long oldNet,long newNet){
        synchronized(LOCK){try{TripWorkspace live=fresh(c,ws,expectedEpoch);if(live==null)return;
            String key=kind(c,live);State s=read(live,key);if(s==null||!s.enabled||!expectedEpoch.equals(s.epoch)||revision<=s.revision)return;
            int crossing=TripBudgetAlertRules.crossing(s.planned,live.plannedCost,oldNet,newNet);boolean clear=s.planned!=live.plannedCost||TripBudgetAlertRules.band(live.plannedCost,newNet)<TripBudgetAlertRules.band(live.plannedCost,oldNet);
            s.revision=revision;s.planned=Math.max(0,live.plannedCost);
            if(!canNotify(c)){s.enabled=false;crossing=0;clear=true;}
            if(fresh(c,live,expectedEpoch)==null||!live.write(key,s))return;
            if(clear)cancel(c,key);TripWorkspace after=fresh(c,live,expectedEpoch);
            if(crossing>0&&after!=null&&after.plannedCost==live.plannedCost&&canNotify(c))deliver(c,key,crossing);
        }catch(RuntimeException ignored){/* Never interrupt a committed expense mutation. */}}
    }
    private static void deliver(Context c,String tag,int crossing){
        StageSink sink=fixture;if(sink!=null){sink.notifyCrossing(crossing);return;}
        if(Build.VERSION.SDK_INT>=26){NotificationManager n=c.getSystemService(NotificationManager.class);if(n==null)return;
            n.createNotificationChannel(new NotificationChannel(CHANNEL,"Nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n",NotificationManager.IMPORTANCE_DEFAULT));}
        if(!canNotify(c))return;
        String title="Nh\u1eafc m\u1ed1c d\u1ef1 to\u00e1n";
        String body="\u0110\u00e3 ch\u1ea1m m\u1ed1c d\u1ef1 to\u00e1n \u0111\u00e3 ch\u1ecdn. M\u1edf s\u1ed5 chi ti\u00eau \u0111\u1ec3 xem.";
        NotificationManagerCompat.from(c).notify(tag,ID,new NotificationCompat.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_brand_leaf)
            .setContentTitle(title).setContentText(body).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true).build());
    }
    private static void cancel(Context c,String tag){
        StageSink sink=fixture;if(sink!=null){sink.cancel(tag);return;}NotificationManagerCompat.from(c).cancel(tag,ID);
    }
    /** Session changes invalidate prior consent via epoch and remove only this feature's notices. */
    public static void sessionChanged(Context c){
        synchronized(LOCK){try{StageSink sink=fixture;if(sink!=null){sink.cancel(PREFIX);return;}
            NotificationManager manager=c.getSystemService(NotificationManager.class);if(manager!=null)
                for(android.service.notification.StatusBarNotification n:manager.getActiveNotifications())
                    if(n.getId()==ID&&n.getTag()!=null&&n.getTag().startsWith(PREFIX))manager.cancel(n.getTag(),ID);
        }catch(RuntimeException ignored){}}
    }
}