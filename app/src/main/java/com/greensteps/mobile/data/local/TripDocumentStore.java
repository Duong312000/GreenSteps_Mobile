package com.greensteps.mobile.data.local;

import android.content.Context;
import android.graphics.BitmapFactory;
import com.greensteps.mobile.domain.TripDocumentRules;
import com.greensteps.mobile.domain.TripDocumentRules.Kind;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Private copies kept in no-backup trip workspace; account sub-scope never aliases another person. */
public final class TripDocumentStore {
    private static final Object IO=new Object();
    private final Context app;private final TripWorkspace trip;private final String kind;
    private static final String CACHE="trip_document_views";
    public static final class Entry {
        public final String id,title,mime;public final long size,addedAt;
        Entry(String id,String title,String mime,long size,long addedAt){this.id=id;this.title=title;this.mime=mime;this.size=size;this.addedAt=addedAt;}
    }
    public TripDocumentStore(Context context,TripWorkspace trip){
        this.app=context.getApplicationContext();this.trip=trip;
        SessionManager session=new SessionManager(app);
        String owner=session.isLoggedIn()?"account:"+session.getUserId():"guest";
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(owner.getBytes(StandardCharsets.UTF_8));StringBuilder h=new StringBuilder();for(byte b:bytes)h.append(String.format(Locale.ROOT,"%02x",b&255));kind="travel_docs_"+h;}
        catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
    }
    private void require(BooleanSupplier live)throws IOException{if(!trip.isCurrent(app)||!live.getAsBoolean())throw new InterruptedIOException("Workspace changed");}
    private File dir(BooleanSupplier live)throws IOException{require(live);File d=trip.mediaDirectory(kind);if(d==null)throw new IOException("Unavailable storage");return d;}
    private static boolean safeFile(File d,File f)throws IOException{return f.isFile()&&d.getCanonicalFile().equals(f.getCanonicalFile().getParentFile());}
    private static Entry entry(File d,File f)throws IOException{
        String name=f.getName();int split=name.indexOf("--"),dot=name.lastIndexOf('.');
        if(split!=36||dot<=split+2||!name.substring(0,split).matches("[0-9a-f-]{36}")||!safeFile(d,f))return null;
        Kind k=null;for(Kind v:Kind.values())if(v.extension.equals(name.substring(dot+1)))k=v;
        if(k==null||f.length()<8||f.length()>TripDocumentRules.MAX_FILE)return null;
        return new Entry(name.substring(0,split),name.substring(split+2),k.mime,f.length(),f.lastModified());
    }
    private List<Entry> entries(File d)throws IOException{
        File[] files=d.listFiles();if(files==null)throw new IOException("Storage unavailable");
        List<Entry> rows=new ArrayList<>();
        for(File f:files){
            if(f.getName().matches("[a-f0-9-]{36}\\.part")&&safeFile(d,f)){if(System.currentTimeMillis()-f.lastModified()>3600000L)f.delete();continue;}
            Entry e=entry(d,f);if(e!=null)rows.add(e);
        }
        rows.sort(Comparator.comparing(x->x.title,String.CASE_INSENSITIVE_ORDER));return rows;
    }
    private File find(File d,String id)throws IOException{
        if(id==null||!id.matches("[a-f0-9-]{36}"))throw new IOException("Invalid document");
        File[] files=d.listFiles();if(files==null)throw new IOException("Unavailable");
        for(File f:files){Entry e=entry(d,f);if(e!=null&&id.equals(e.id))return f;}
        throw new IOException("Document unavailable");
    }
    public List<Entry> list(BooleanSupplier live)throws IOException{
        synchronized(IO){File d=dir(live);cleanupStale(app);List<Entry> rows=entries(d);require(live);if(rows.isEmpty()&&d.list()!=null&&d.list().length==0)d.delete();return rows;}
    }
    public Entry add(InputStream input,String displayName,String declaredMime,BooleanSupplier live)throws IOException{
        synchronized(IO){
            File d=dir(live);List<Entry> rows=entries(d);long used=0;
            for(Entry e:rows)used+=e.size;
            long available=Math.min(TripDocumentRules.MAX_FILE,TripDocumentRules.MAX_TOTAL-used);
            if(rows.size()>=TripDocumentRules.MAX_COUNT||available<8)throw new IOException("Vault full");
            String id=UUID.randomUUID().toString();File tmp=new File(d,id+".part"),target=null;
            try{
                try(FileOutputStream out=new FileOutputStream(tmp)){TripDocumentRules.copy(input,out,available,()->trip.isCurrent(app)&&live.getAsBoolean());out.getFD().sync();}
                Kind k=TripDocumentRules.inspect(tmp,declaredMime);
                if(k!=Kind.PDF){
                    BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(tmp.getPath(),opts);
                    if(opts.outWidth<1||opts.outHeight<1||opts.outWidth>12000||opts.outHeight>12000||((long)opts.outWidth*opts.outHeight)>60000000L)throw new IOException("Invalid image dimensions");
                }
                require(live);target=new File(d,id+"--"+TripDocumentRules.safeName(displayName,k));
                if(target.exists()||!tmp.renameTo(target))throw new IOException("Could not save file");
                if(!trip.isCurrent(app)||!live.getAsBoolean()){target.delete();throw new InterruptedIOException("Workspace changed");}
                return entry(d,target);
            }finally{if(tmp.exists())tmp.delete();}
        }
    }
    public void remove(String id,BooleanSupplier live)throws IOException{
        synchronized(IO){File d=dir(live);File f=find(d,id);require(live);if(!f.delete())throw new IOException("Could not remove document");if(d.list()!=null&&d.list().length==0)d.delete();}
    }
    public File viewerCopy(String id,BooleanSupplier live)throws IOException{
        synchronized(IO){
            File d=dir(live),original=find(d,id);Entry e=entry(d,original);TripDocumentRules.inspect(original,e.mime);
            require(live);File root=new File(app.getCacheDir(),CACHE);
            if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Viewer unavailable");
            cleanupStale(app);File folder=new File(root,UUID.randomUUID().toString());
            if(!folder.mkdir())throw new IOException("Viewer unavailable");
            File outFile=new File(folder,e.title);
            try{
                try(InputStream in=new FileInputStream(original);FileOutputStream out=new FileOutputStream(outFile)){
                    TripDocumentRules.copy(in,out,TripDocumentRules.MAX_FILE,()->trip.isCurrent(app)&&live.getAsBoolean());
                }
                require(live);return outFile;
            }catch(IOException|RuntimeException e1){outFile.delete();folder.delete();throw e1;}
        }
    }
    public static void discardViewer(Context context,File file){
        if(file==null)return;
        synchronized(IO){try{
            File root=new File(context.getCacheDir(),CACHE).getCanonicalFile(),parent=file.getCanonicalFile().getParentFile();
            if(parent!=null&&root.equals(parent.getParentFile())&&parent.getName().matches("[a-f0-9-]{36}")&&file.getCanonicalFile().getParentFile().equals(parent)){file.delete();parent.delete();}
        }catch(IOException ignored){}}
    }
    private static void cleanupStale(Context context){
        File root=new File(context.getCacheDir(),CACHE);File[] folders=root.listFiles();if(folders==null)return;
        long now=System.currentTimeMillis();for(File folder:folders){
            if(!folder.isDirectory()||!folder.getName().matches("[a-f0-9-]{36}")||now-folder.lastModified()<24L*3600000)continue;
            File[] copies=folder.listFiles();if(copies==null)continue;for(File f:copies)discardViewer(context,f);
        }
    }
}
