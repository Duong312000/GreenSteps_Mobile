package com.greensteps.mobile.data.local;

import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.*;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Separate, account-scoped private snapshots in the non-backed-up app directory. */
public final class TripHubCache {
    private final File base;
    private static final Object CACHE_LOCK=new Object();
    private static final Gson GSON=new Gson();
    public TripHubCache(Context context){base=new File(context.getNoBackupFilesDir(),"trip_hub");}
    private static String hash(String key){
        try{byte[] h=MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            StringBuilder s=new StringBuilder();for(byte b:h)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    static String cacheKey(String scope,String kind){
        if(scope==null||scope.isBlank()||kind==null||kind.isBlank())throw new IllegalArgumentException();
        return hash(scope.length()+":"+scope+":"+kind);
    }
    private AtomicFile file(String scope,String kind){return new AtomicFile(new File(base,cacheKey(scope,kind)+".json"));}
    public <T> T read(String scope,String kind,Type type){
        if(scope==null||scope.isBlank())return null;
        synchronized(CACHE_LOCK){
            try{return GSON.fromJson(new String(file(scope,kind).readFully(),StandardCharsets.UTF_8),type);}
            catch(Exception ignored){return null;}
        }
    }
    public void write(String scope,String kind,Object value){writeChecked(scope,kind,value);}
    public boolean writeChecked(String scope,String kind,Object value){
        if(scope==null||scope.isBlank()||value==null)return false;
        synchronized(CACHE_LOCK){
            if(!base.exists()&&!base.mkdirs())return false;
            AtomicFile f=file(scope,kind);FileOutputStream out=null;
            try{out=f.startWrite();out.write(GSON.toJson(value).getBytes(StandardCharsets.UTF_8));f.finishWrite(out);return true;}
            catch(Exception error){if(out!=null)f.failWrite(out);return false;}
        }
    }
    public <T> TripHubData.Snapshot<T> list(String account,String kind,Class<T> type){
        return read(account,kind,TypeToken.getParameterized(TripHubData.Snapshot.class,type).getType());
    }
    public <T> void save(String account,String kind,List<T> rows){write(account,kind,new TripHubData.Snapshot<>(System.currentTimeMillis(),rows));}
    public void saveDetail(String account,com.greensteps.mobile.data.model.FullApiModels.ItineraryDetailResponse d){
        if(d!=null&&TripHubData.validId(d.id))write(account,"detail:"+d.id,TripHubData.remote(d));
    }
    public TripHubData.Detail detail(String account,String id){return read(account,"detail:"+id,TripHubData.Detail.class);}
    public void invalidateTrip(String scope,String tripId){
        if(scope==null||!TripHubData.validId(tripId))return;
        synchronized(CACHE_LOCK){
        file(scope,"detail:"+tripId).delete();
        var snapshot=list(scope,"itineraries",TripHubData.Trip.class);
        if(snapshot!=null&&snapshot.items()!=null){
            List<TripHubData.Trip> remaining=new ArrayList<>(snapshot.items());
            if(remaining.removeIf(t->t==null||tripId.equals(t.id())))save(scope,"itineraries",remaining);
        }
        }
    }
    public void updateTicket(String scope,com.greensteps.mobile.data.model.BookingModels.BookingItem item){
        if(item==null||!TripHubData.validId(item.id))return;
        synchronized(CACHE_LOCK){
        var snapshot=list(scope,"tickets",TripHubData.Ticket.class);
        var rows=snapshot==null||snapshot.items()==null?new ArrayList<TripHubData.Ticket>():new ArrayList<>(snapshot.items());
        rows.removeIf(t->item.id.equals(t.orderId()));
        var ticket=TripHubData.ticket(item);if(ticket!=null)rows.add(0,ticket);
        save(scope,"tickets",rows);
        }
    }
    public void invalidateTicket(String scope,String orderId){
        if(!TripHubData.validId(orderId))return;
        synchronized(CACHE_LOCK){
        var snapshot=list(scope,"tickets",TripHubData.Ticket.class);
        if(snapshot==null||snapshot.items()==null)return;
        var rows=new ArrayList<>(snapshot.items());
        if(rows.removeIf(t->orderId.equals(t.orderId())))save(scope,"tickets",rows);
        }
    }
}
