package com.greensteps.mobile.data.local;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteException;
import com.google.gson.Gson;
import com.greensteps.mobile.domain.TripExpenseLedger.*;
import java.io.File;
import java.util.*;

/** Private trip-scoped SQL record persistence. Legacy JSON is a read-only recovery copy. */
public final class TripExpenseSqlite {
    public static final String LEGACY="expense-ledger-v1";
    private static final String MARKER="expense-sqlite-marker-v1", DIR="expense-sqlite-v1";
    private static final Gson GSON=new Gson();
    private static final Object LOCK=new Object();
    private static final String[] TABLES={"people","expenses","refunds","settlements","audit"};
    public static final class Snapshot {
        public final Book book;
        public final long revision;
        Snapshot(Book book,long revision){this.book=book;this.revision=revision;}
    }
    static final class Marker {int version=1;}
    private TripExpenseSqlite(){}
    private static IllegalStateException bad(){return new IllegalStateException("Không đọc được sổ chi tiêu SQLite. Dữ liệu cũ được giữ lại.");}
    private static void current(Context c,TripWorkspace ws){if(ws==null||!ws.isCurrent(c))throw new IllegalStateException("Phiên chuyến đi đã thay đổi.");}
    private static SQLiteDatabase db(Context c,TripWorkspace ws){
        current(c,ws);File directory=ws.mediaDirectory(DIR);
        if(directory==null)throw bad();
        File path=new File(directory,"ledger.sqlite");
        if(!path.exists()&&ws.exists(MARKER))throw bad();
        // Never invoke Android's default corruption handler: it deletes damaged DB files.
        return SQLiteDatabase.openDatabase(path.getAbsolutePath(),null,SQLiteDatabase.CREATE_IF_NECESSARY,ignored->{});
    }
    public static Snapshot load(Context context,TripWorkspace ws){
        Context c=context.getApplicationContext();
        synchronized(LOCK){
            try(SQLiteDatabase db=db(c,ws)){
                Snapshot out;db.beginTransaction();
                try{
                    if(!hasMeta(db)){
                        if(ws.exists(MARKER)||hasAnyTables(db))throw bad();
                        Book old=ws.read(LEGACY,Book.class);
                        if(old==null){if(ws.exists(LEGACY))throw bad();old=Book.fresh();}
                        old.validate();create(db);writeAll(db,old,1);out=new Snapshot(old,1);
                    }else out=read(db);
                    current(c,ws);db.setTransactionSuccessful();
                }finally{db.endTransaction();}
                mark(c,ws);current(c,ws);return out;
            }catch(SQLiteException e){throw bad();}
        }
    }
    private static void mark(Context c,TripWorkspace ws){
        current(c,ws);
        Marker marker=ws.read(MARKER,Marker.class);
        if(marker==null){if(ws.exists(MARKER))throw bad();if(!ws.write(MARKER,new Marker()))throw bad();}
        else if(marker.version!=1)throw bad();
    }
    public static boolean save(Context context,TripWorkspace ws,long expectedRevision,Book changed){
        Context c=context.getApplicationContext();
        synchronized(LOCK){
            current(c,ws);changed.validate();
            if(expectedRevision<1||expectedRevision==Long.MAX_VALUE)return false;
            // Do not open/create a missing DB during save.
            File directory=ws.mediaDirectory(DIR);
            if(directory==null||!new File(directory,"ledger.sqlite").isFile())throw bad();
            try(SQLiteDatabase db=db(c,ws)){
                db.beginTransaction();
                try{
                    Snapshot old=read(db);
                    if(old.revision!=expectedRevision)return false;
                    writeAll(db,changed,expectedRevision+1);
                    // Verify SQLite roundtrip and invariants before commit.
                    Snapshot check=read(db);
                    if(check.revision!=expectedRevision+1||!GSON.toJson(check.book).equals(GSON.toJson(changed)))throw bad();
                    current(c,ws);db.setTransactionSuccessful();
                }finally{db.endTransaction();}
                return true;
            }catch(SQLiteException e){throw bad();}
        }
    }
    private static boolean hasMeta(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='meta'",null)){return c.moveToFirst();}
    }
    private static boolean hasAnyTables(SQLiteDatabase db){
        try(Cursor c=db.rawQuery("SELECT name FROM sqlite_master WHERE type='table' AND name NOT IN ('android_metadata','sqlite_sequence')",null)){return c.moveToFirst();}
    }
    private static void create(SQLiteDatabase db){
        db.execSQL("CREATE TABLE meta (singleton INTEGER PRIMARY KEY CHECK(singleton=1), schema INTEGER NOT NULL, revision INTEGER NOT NULL CHECK(revision>0), people_count INTEGER NOT NULL, expenses_count INTEGER NOT NULL, refunds_count INTEGER NOT NULL, settlements_count INTEGER NOT NULL, audit_count INTEGER NOT NULL)");
        for(String table:TABLES)db.execSQL("CREATE TABLE "+table+" (id TEXT PRIMARY KEY NOT NULL, position INTEGER NOT NULL, body TEXT NOT NULL)");
    }
    private static Snapshot read(SQLiteDatabase db){
        Book b=new Book();long revision;int[] counts=new int[5];
        try(Cursor c=db.rawQuery("SELECT schema, revision, people_count, expenses_count, refunds_count, settlements_count, audit_count FROM meta WHERE singleton=1",null)){
            if(!c.moveToFirst()||c.getInt(0)!=1)throw bad();revision=c.getLong(1);if(revision<1)throw bad();
            for(int i=0;i<counts.length;i++){counts[i]=c.getInt(i+2);if(counts[i]<0||counts[i]>10000)throw bad();}
        }
        b.people=rows(db,TABLES[0],Person.class,counts[0]);
        b.expenses=rows(db,TABLES[1],Expense.class,counts[1]);
        b.refunds=rows(db,TABLES[2],Refund.class,counts[2]);
        b.settlements=rows(db,TABLES[3],Settlement.class,counts[3]);
        b.audit=rows(db,TABLES[4],Audit.class,counts[4]);b.validate();
        return new Snapshot(b,revision);
    }
    private static String idOf(Object value,int position){
        if(value instanceof Person)return ((Person)value).id;
        if(value instanceof Expense)return ((Expense)value).id;
        if(value instanceof Refund)return ((Refund)value).id;
        if(value instanceof Settlement)return ((Settlement)value).id;
        if(value instanceof Audit)return Integer.toString(position);
        throw bad();
    }
    private static <T>List<T> rows(SQLiteDatabase db,String table,Class<T> type,int expected){
        List<T> result=new ArrayList<>();
        try(Cursor c=db.query(table,new String[]{"id","position","body"},null,null,null,null,"position ASC")){
            while(c.moveToNext()){
                int pos=result.size();if(pos>=expected||c.getInt(1)!=pos||c.isNull(2))throw bad();
                T value=GSON.fromJson(c.getString(2),type);
                if(value==null||!Objects.equals(idOf(value,pos),c.getString(0)))throw bad();
                result.add(value);
            }
        }
        if(result.size()!=expected)throw bad();return result;
    }
    private static void writeAll(SQLiteDatabase db,Book b,long revision){
        List<?>[] values={b.people,b.expenses,b.refunds,b.settlements,b.audit};
        for(int i=0;i<TABLES.length;i++)sync(db,TABLES[i],values[i]);
        ContentValues meta=new ContentValues();meta.put("singleton",1);meta.put("schema",b.schema);meta.put("revision",revision);
        for(int i=0;i<TABLES.length;i++)meta.put(TABLES[i]+"_count",values[i].size());
        if(db.update("meta",meta,"singleton=1",null)==0)db.insertOrThrow("meta",null,meta);
    }
    private static void sync(SQLiteDatabase db,String table,List<?> rows){
        Map<String,String> prior=new HashMap<>();Map<String,Integer> positions=new HashMap<>();
        try(Cursor c=db.query(table,new String[]{"id","position","body"},null,null,null,null,null)){
            while(c.moveToNext()){prior.put(c.getString(0),c.getString(2));positions.put(c.getString(0),c.getInt(1));}
        }
        Set<String> retained=new HashSet<>();
        for(int i=0;i<rows.size();i++){
            Object value=rows.get(i);String id=idOf(value,i),body=GSON.toJson(value);if(id==null||!retained.add(id))throw bad();
            ContentValues fields=new ContentValues();fields.put("id",id);fields.put("position",i);fields.put("body",body);
            if(!prior.containsKey(id))db.insertOrThrow(table,null,fields);
            else if(!Objects.equals(prior.get(id),body)||!Objects.equals(positions.get(id),i)){
                if(db.update(table,fields,"id=?",new String[]{id})!=1)throw bad();
            }
        }
        // Domain soft deletions change row state; actual SQL DELETE only prunes entries
        // expressly removed from the validated domain book (e.g. bounded audit history).
        for(String id:prior.keySet())if(!retained.contains(id)){if(!"audit".equals(table)||db.delete(table,"id=?",new String[]{id})!=1)throw bad();}
    }
}
