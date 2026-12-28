package com.greensteps.mobile.data.local;

import android.content.Context;
import android.content.Intent;
import android.util.AtomicFile;
import com.google.gson.Gson;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Private, per-trip feature workspace. Never obtains cloud permission from caller extras.
 *  An explicitly linked local draft retains its private records on this device; linking does not upload them. */
public final class TripWorkspace {
    private static final Gson GSON=new Gson();
    private static final long MAX_DOCUMENT_BYTES=2L*1024*1024;
    private static final Object STORAGE_LOCK=new Object();
    private final Context app;
    private final String openedAccount, storageScope, storageTrip;
    private final File base;
    public final String id,title,destination,scope,startDate,endDate;
    public final boolean local, hasDetail;
    public final int days;
    public final long plannedCost; // -1 unknown
    public final List<TripHubData.Stop> stops;

    private TripWorkspace(Context context,String account,String id,boolean local,String scope,
                          String storageScope,String storageTrip,TripHubData.Trip row,TripHubData.Detail detail){
        app=context.getApplicationContext();openedAccount=account;this.id=id;this.local=local;this.scope=scope;
        this.storageScope=storageScope;this.storageTrip=storageTrip;
        base=new File(new File(app.getNoBackupFilesDir(),"trip_workspace_v1"),TripHubCache.cacheKey(storageScope,"trip:"+storageTrip));
        hasDetail=detail!=null&&detail.stops()!=null;
        title=nonblank(detail==null?null:detail.title(),row==null?null:row.title(),"Chuyến đi");
        destination=nonblank(detail==null?null:detail.destination(),row==null?null:row.destination(),"");
        startDate=detail==null?null:detail.startDate();endDate=detail==null?null:detail.endDate();
        stops=detail==null||detail.stops()==null?List.of():Collections.unmodifiableList(new ArrayList<>(detail.stops()));
        Integer d=detail!=null&&detail.days()!=null?detail.days():TripHubData.parseDays(row==null?null:row.days());
        int largest=1;for(var s:stops)if(s!=null&&s.day()>largest&&s.day()<=366)largest=s.day();
        days=Math.min(366,Math.max(largest,d==null?1:d));
        plannedCost=detail==null||detail.plannedCost()==null?-1:detail.plannedCost();
    }
    private static String nonblank(String ...values){for(String value:values)if(value!=null&&!value.isBlank())return value;return "";}
    private static String account(Context c){
        var s=new SessionManager(c);return s.isLoggedIn()&&TripHubData.validId(s.getUserId())?s.getUserId():null;
    }
    public static Intent intent(Context c,Class<?> activity,String id,boolean local){
        String account=account(c);
        return new Intent(c,activity).putExtra("id",id).putExtra("local_draft",local)
            .putExtra("workspace_session",account==null?"":account);
    }
    public static TripWorkspace open(Context context,Intent intent){
        if(context==null||intent==null)return null;
        String id=intent.getStringExtra("id");if(id==null||id.isBlank()||id.length()>180)return null;
        boolean local=intent.getBooleanExtra("local_draft",false);
        String account=account(context),expected=intent.getStringExtra("workspace_session");
        if(expected!=null&&!expected.equals(account==null?"":account))return null;
        var drafts=new LocalTourDraftStore(context);
        if(local){
            if(!drafts.workspaceAccessible(id,account))return null;
            var d=drafts.load(id);if(d==null)return null;
            return new TripWorkspace(context,account,id,true,"local-device","local-device",id,
                new TripHubData.Trip(id,d.name,d.destination,String.valueOf(d.days),true),TripHubData.local(d));
        }
        if(account==null)return null;
        String scope="account:"+account;
        var cache=new TripHubCache(context);
        var detail=cache.detail(scope,id);
        var rows=cache.list(scope,"itineraries",TripHubData.Trip.class);
        TripHubData.Trip row=null;
        if(rows!=null&&rows.items()!=null)for(var candidate:rows.items())if(candidate!=null&&id.equals(candidate.id())){row=candidate;break;}
        if(detail==null&&row==null)return null; // no evidence that this account accessed the trip
        String alias=drafts.workspaceLocalId(id,account);
        return new TripWorkspace(context,account,id,false,scope,alias==null?scope:"local-device",alias==null?id:alias,row,detail);
    }
    public static TripWorkspace openWidgetGuest(Context context,String id){
        if(context==null||account(context)!=null)return null;
        var drafts=new LocalTourDraftStore(context);
        var d=drafts.loadWidgetGuest(id);if(d==null)return null;
        return new TripWorkspace(context,null,id,true,"local-device","local-device",id,
            new TripHubData.Trip(id,d.name,d.destination,String.valueOf(d.days),true),TripHubData.local(d));
    }
    public boolean isCurrent(Context context){
        if(context==null||!Objects.equals(openedAccount,account(context)))return false;
        var drafts=new LocalTourDraftStore(context);
        if(local)return drafts.workspaceAccessible(id,openedAccount);
        if(openedAccount==null)return false;
        String alias=drafts.workspaceLocalId(id,openedAccount);
        if(!Objects.equals(storageTrip,alias==null?id:alias)||!Objects.equals(storageScope,alias==null?scope:"local-device"))return false;
        var cache=new TripHubCache(context);
        if(cache.detail(scope,id)!=null)return true;
        var snapshot=cache.list(scope,"itineraries",TripHubData.Trip.class);
        if(snapshot!=null&&snapshot.items()!=null)for(var trip:snapshot.items())if(trip!=null&&id.equals(trip.id()))return true;
        return false;
    }
    /** Recovery authorization cannot be supplied by Intent extras or arbitrary owner strings. */
    public boolean formerGuestAuthorized(Context context){
        return context!=null&&!local&&openedAccount!=null&&"local-device".equals(storageScope)&&isCurrent(context)
            &&new LocalTourDraftStore(context).provenFormerGuestLink(storageTrip,id,openedAccount);
    }
    String formerGuestOwner(Context context){return formerGuestAuthorized(context)?openedAccount:null;}
    /** Read-only fixed namespace access; never creates or repairs original files. */
    File formerGuestOriginal(Context context,String kind,boolean directory)throws java.io.IOException{
        if(!formerGuestAuthorized(context))throw new java.io.IOException("Former guest link unavailable");
        if(directory?!FormerGuestRecoveryStore.DOC_KIND.equals(kind):!FormerGuestRecoveryStore.BOOK_KIND.equals(kind))throw new java.io.IOException("Invalid recovery kind");
        synchronized(STORAGE_LOCK){
            File root=base.getCanonicalFile();File path=new File(base,kind+(directory?"":".json")).getCanonicalFile();
            if(!root.equals(path.getParentFile())||!path.getName().equals(kind+(directory?"":".json"))||!formerGuestAuthorized(context))throw new java.io.IOException("Invalid recovery path");
            return path;
        }
    }
    private static boolean validKind(String kind){return kind!=null&&kind.matches("[A-Za-z0-9_-]{1,80}");}
    private AtomicFile doc(String kind){return new AtomicFile(new File(base,kind+".json"));}
    public boolean exists(String kind){
        if(!validKind(kind)||!isCurrent(app))return false;
        synchronized(STORAGE_LOCK){File f=doc(kind).getBaseFile();return f.exists()||new File(f.getPath()+".bak").exists()||new File(f.getPath()+".new").exists();}
    }
    public <T>T read(String kind,Class<T> type){
        if(!validKind(kind)||type==null||!isCurrent(app))return null;
        synchronized(STORAGE_LOCK){
            try{
                AtomicFile f=doc(kind);
                if(f.getBaseFile().length()>MAX_DOCUMENT_BYTES)return null;
                byte[] bytes=f.readFully();if(bytes.length>MAX_DOCUMENT_BYTES)return null;
                T value=GSON.fromJson(new String(bytes,StandardCharsets.UTF_8),type);
                return isCurrent(app)?value:null;
            }catch(IOException|RuntimeException ignored){return null;}
        }
    }
    public boolean write(String kind,Object data){
        if(!validKind(kind)||data==null||!isCurrent(app))return false;
        synchronized(STORAGE_LOCK){
            if(!isCurrent(app))return false;
            if(!base.exists()&&!base.mkdirs())return false;
            AtomicFile f=doc(kind);FileOutputStream out=null;
            try{
                byte[] bytes=GSON.toJson(data).getBytes(StandardCharsets.UTF_8);
                if(bytes.length>MAX_DOCUMENT_BYTES)return false;
                out=f.startWrite();out.write(bytes);
                if(!isCurrent(app)){f.failWrite(out);return false;}
                f.finishWrite(out);return true;
            }catch(IOException|RuntimeException e){if(out!=null)f.failWrite(out);return false;}
        }
    }
    /** Visual delete guard: records remain recoverable by archiving the draft. */
    public boolean hasPrivateRecords(){
        if(!isCurrent(app))return false;
        synchronized(STORAGE_LOCK){File[] children=base.listFiles();return children!=null&&children.length>0;}
    }
    public File mediaDirectory(String kind){
        if(!validKind(kind)||!isCurrent(app))return null;
        synchronized(STORAGE_LOCK){
            File folder=new File(base,kind);
            return (folder.isDirectory()||folder.mkdirs())&&isCurrent(app)?folder:null;
        }
    }
}