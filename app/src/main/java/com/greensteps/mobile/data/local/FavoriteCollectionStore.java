package com.greensteps.mobile.data.local;

import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.greensteps.mobile.domain.FavoriteCollections;
import com.greensteps.mobile.domain.FavoriteCollections.Book;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Consumer;

/** No-backup, device-local collection metadata; account/source isolated, no server writes. */
public final class FavoriteCollectionStore {
    private static final Gson GSON=new Gson();
    private static final Object LOCK=new Object();
    private static final long MAX_BYTES=2L*1024*1024;
    private final Context app;
    private final String account,scope;
    private final boolean device;
    public FavoriteCollectionStore(Context c,String account,boolean device){
        app=c.getApplicationContext();this.account=account;this.device=device;scope=FavoriteCollections.scope(account,device);
    }
    public static String accountKey(Context c){SessionManager s=new SessionManager(c);return s.isLoggedIn()?"account:"+s.getUserId():"guest";}
    private void check(){if(!account.equals(accountKey(app)))throw new IllegalStateException("Phiên yêu thích đã thay đổi.");}
    private File dir(){return new File(app.getNoBackupFilesDir(),"favorite_collections_v1");}
    private File path(){
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8));StringBuilder name=new StringBuilder();for(byte b:bytes)name.append(String.format(java.util.Locale.ROOT,"%02x",b&255));return new File(dir(),name+".json");}
        catch(Exception e){throw new IllegalStateException("Không xác định được phạm vi bộ sưu tập.",e);}
    }
    public Book read(){
        synchronized(LOCK){
            check();File p=path(),backup=new File(p.getPath()+".bak"),next=new File(p.getPath()+".new");
            if(!p.exists()&&!backup.exists()&&!next.exists())return new Book();
            try{
                if(p.length()>MAX_BYTES||backup.length()>MAX_BYTES||next.length()>MAX_BYTES)throw new IOException("size");
                byte[] bytes=new AtomicFile(p).readFully();if(bytes.length>MAX_BYTES)throw new IOException("size");
                Book b=GSON.fromJson(new String(bytes,StandardCharsets.UTF_8),Book.class);if(b==null)throw new IOException("empty");b.validate();check();return b;
            }catch(IOException|RuntimeException e){throw new IllegalStateException("Không đọc được bộ sưu tập trên máy. Dữ liệu được giữ lại.",e);}
        }
    }
    public Book update(Consumer<Book> action){
        synchronized(LOCK){
            check();Book b=read();action.accept(b);b.validate();check();File directory=dir();if(!directory.exists()&&!directory.mkdirs())throw new IllegalStateException("Không thể mở bộ nhớ.");
            AtomicFile f=new AtomicFile(path());FileOutputStream out=null;
            try{byte[] bytes=GSON.toJson(b).getBytes(StandardCharsets.UTF_8);if(bytes.length>MAX_BYTES)throw new IOException("size");out=f.startWrite();out.write(bytes);check();f.finishWrite(out);return b;}
            catch(IOException|RuntimeException e){if(out!=null)f.failWrite(out);throw new IllegalStateException("Chưa lưu được bộ sưu tập. Bản cũ được giữ lại.",e);}
        }
    }
}
