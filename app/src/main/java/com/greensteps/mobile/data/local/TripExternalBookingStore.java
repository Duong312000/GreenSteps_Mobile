package com.greensteps.mobile.data.local;

import android.content.Context;
import com.greensteps.mobile.domain.TripExternalBooking;
import com.greensteps.mobile.domain.TripExternalBooking.Record;
import com.greensteps.mobile.domain.TripExternalBooking.State;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Account-scoped personal records in TripWorkspace's no-backup storage. No API or official order IDs. */
public final class TripExternalBookingStore {
    private static final Object LOCK=new Object();
    private final Context app;private final TripWorkspace workspace;private final String kind;
    public TripExternalBookingStore(Context c,TripWorkspace w){
        app=c.getApplicationContext();workspace=w;
        var session=new SessionManager(app);String account=session.isLoggedIn()?"account:"+session.getUserId():"guest";
        try{
            byte[] hash=MessageDigest.getInstance("SHA-256").digest(account.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder();for(byte b:hash)s.append(String.format(Locale.ROOT,"%02x",b&255));
            kind="external_book_"+s;
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private void require(BooleanSupplier live)throws IOException{if(!live.getAsBoolean()||!workspace.isCurrent(app))throw new InterruptedIOException("Workspace changed");}
    private State load(BooleanSupplier live)throws IOException{
        require(live);
        boolean exists=workspace.exists(kind);
        State s=workspace.read(kind,State.class);
        if(s==null&&exists)throw new IOException("Corrupt document");
        if(!exists&&s!=null)throw new IOException("Inconsistent document");
        require(live);
        try{return s==null?TripExternalBooking.empty():TripExternalBooking.normalize(s);}catch(IllegalArgumentException e){throw new IOException("Corrupt document",e);}
    }
    private void save(State state,BooleanSupplier live)throws IOException{
        require(live);if(!workspace.write(kind,TripExternalBooking.normalize(state)))throw new IOException("Could not save");
    }
    public List<Record> list(BooleanSupplier live)throws IOException{
        synchronized(LOCK){State s=load(live);List<Record> rows=new ArrayList<>(s.records);rows.sort(Comparator.comparing((Record r)->r.date.isEmpty()?"9999-99-99":r.date).thenComparing(r->r.time).thenComparing(r->r.title,String.CASE_INSENSITIVE_ORDER));return rows;}
    }
    public Record add(Record input,BooleanSupplier live)throws IOException{
        synchronized(LOCK){State s=load(live);if(s.records.size()>=TripExternalBooking.MAX_RECORDS)throw new IOException("Record cap");Record r=TripExternalBooking.newRecord(input,System.currentTimeMillis());s.records.add(r);save(s,live);return r;}
    }
    public Record edit(String id,long expected,Record input,BooleanSupplier live)throws IOException{
        synchronized(LOCK){State s=load(live);for(int i=0;i<s.records.size();i++){Record old=s.records.get(i);if(old.id.equals(id)){Record r=TripExternalBooking.edit(input,old,expected,System.currentTimeMillis());s.records.set(i,r);save(s,live);return r;}}throw new IOException("Record not found");}
    }
    public void remove(String id,long expected,BooleanSupplier live)throws IOException{
        synchronized(LOCK){State s=load(live);for(int i=0;i<s.records.size();i++){Record old=s.records.get(i);if(old.id.equals(id)){if(old.updatedAt!=expected)throw new IOException("Stale record");s.records.remove(i);save(s,live);return;}}throw new IOException("Record not found");}
    }
}
