package com.greensteps.mobile.ui;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** I/O worker only: bounded imports, isolated app-private copies, normalized JPGs (no source EXIF). */
final class JournalMediaStore {
    static final long MAX_INPUT=24L*1024*1024, QUOTA=96L*1024*1024;
    private final Context context;
    private final File dir;
    JournalMediaStore(Context context,File privateDirectory){
        this.context=context.getApplicationContext();
        if(privateDirectory==null)throw new IllegalArgumentException("Missing journal media directory");
        dir=privateDirectory;
    }
    File image(String id){return TripJournal.id(id)?new File(dir,id+".jpg"):null;}
    File thumbnail(String id){return TripJournal.id(id)?new File(dir,id+".thumb.jpg"):null;}
    private void ensure() throws IOException {if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không thể tạo thư mục ảnh.");}
    private long used(){long size=0;File[] files=dir.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&f.getName().endsWith(".jpg"))size+=f.length();return size;}
    TripJournal.Media importUri(Uri uri) throws IOException {
        if(uri==null||!"content".equals(uri.getScheme()))throw new IOException("Ảnh không còn quyền truy cập.");
        String mime=context.getContentResolver().getType(uri);
        if(mime!=null&&!mime.startsWith("image/"))throw new IOException("Tệp đã chọn không phải ảnh.");
        ensure();File raw=File.createTempFile("input_",".part",dir);
        Bitmap bitmap=null;
        try{
            try(InputStream in=context.getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(raw)){
                if(in==null)throw new IOException("Không thể đọc ảnh.");
                byte[] buf=new byte[32768];long total=0;int n;
                while((n=in.read(buf))!=-1){if(n==0)continue;total+=n;if(total>MAX_INPUT)throw new IOException("Ảnh lớn hơn 24 MB.");out.write(buf,0,n);}
            }
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(raw.getAbsolutePath(),bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>30000||bounds.outHeight>30000||
               (long)bounds.outWidth*bounds.outHeight>150_000_000L)throw new IOException("Định dạng hoặc kích thước ảnh không hỗ trợ.");
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inPreferredConfig=Bitmap.Config.ARGB_8888;opt.inSampleSize=1;
            while(Math.max(bounds.outWidth,bounds.outHeight)/(double)opt.inSampleSize>1800)opt.inSampleSize*=2;
            bitmap=BitmapFactory.decodeFile(raw.getAbsolutePath(),opt);
            if(bitmap==null)throw new IOException("Không thể đọc nội dung ảnh.");
            int orientation=ExifInterface.ORIENTATION_NORMAL;
            try{orientation=new ExifInterface(raw.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}catch(IOException|RuntimeException ignored){}
            Bitmap oriented=orient(bitmap,orientation);
            if(oriented!=bitmap){bitmap.recycle();bitmap=oriented;}
            return save(bitmap);
        }catch(SecurityException e){throw new IOException("Ảnh không còn quyền truy cập.",e);}
        catch(OutOfMemoryError e){throw new IOException("Ảnh quá nặng, vui lòng chọn ảnh nhỏ hơn.",e);}
        finally{if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();raw.delete();}
    }
    private static Bitmap orient(Bitmap source,int orientation){
        Matrix m=new Matrix();
        switch(orientation){
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.setScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_180:m.setRotate(180);break;
            case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.setScale(1,-1);break;
            case ExifInterface.ORIENTATION_TRANSPOSE:m.setRotate(90);m.postScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_90:m.setRotate(90);break;
            case ExifInterface.ORIENTATION_TRANSVERSE:m.setRotate(-90);m.postScale(-1,1);break;
            case ExifInterface.ORIENTATION_ROTATE_270:m.setRotate(-90);break;
            default:return source;
        }
        return Bitmap.createBitmap(source,0,0,source.getWidth(),source.getHeight(),m,true);
    }
    private static Bitmap whiteScaled(Bitmap src,int max){
        float ratio=Math.min(1f,max/(float)Math.max(src.getWidth(),src.getHeight()));
        int w=Math.max(1,Math.round(src.getWidth()*ratio)),h=Math.max(1,Math.round(src.getHeight()*ratio));
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(out);c.drawColor(Color.WHITE);
        Paint paint=new Paint(Paint.FILTER_BITMAP_FLAG);c.drawBitmap(src,null,new Rect(0,0,w,h),paint);return out;
    }
    TripJournal.Media save(Bitmap src) throws IOException {
        if(src==null||src.isRecycled())throw new IOException("Không có ảnh.");
        ensure();if(used()>=QUOTA)throw new IOException("Nhật ký đã đạt giới hạn lưu ảnh 96 MB.");
        String id=UUID.randomUUID().toString();File image=image(id),thumb=thumbnail(id);boolean ok=false;
        Bitmap full=null,small=null;
        try{
            full=whiteScaled(src,1600);small=whiteScaled(full,360);
            try(OutputStream out=new FileOutputStream(image)){if(!full.compress(Bitmap.CompressFormat.JPEG,86,out))throw new IOException("Không thể lưu ảnh.");}
            try(OutputStream out=new FileOutputStream(thumb)){if(!small.compress(Bitmap.CompressFormat.JPEG,80,out))throw new IOException("Không thể lưu ảnh xem trước.");}
            if(used()>QUOTA)throw new IOException("Nhật ký đã đạt giới hạn lưu ảnh 96 MB.");
            ok=true;return new TripJournal.Media(id,image.length()+thumb.length());
        }catch(OutOfMemoryError e){throw new IOException("Ảnh quá nặng.",e);}
        finally{
            if(full!=null)full.recycle();if(small!=null)small.recycle();
            if(!ok){image.delete();thumb.delete();}
        }
    }
    void discard(String id,Set<String> retained){if(TripJournal.id(id)&&!retained.contains(id)){image(id).delete();thumbnail(id).delete();}}
    // Ignore arbitrary paths. Only remove journal-owned abandoned temp/imports after a grace period.
    void sweep(Set<String> retained,long now){
        File[] files=dir.listFiles();if(files==null)return;
        for(File f:files){
            if(!f.isFile()||now-f.lastModified()<86_400_000L)continue;
            String name=f.getName();
            if(name.startsWith("input_")&&name.endsWith(".part")){f.delete();continue;}
            String id=name.endsWith(".thumb.jpg")?name.substring(0,name.length()-10):name.endsWith(".jpg")?name.substring(0,name.length()-4):"";
            if(TripJournal.id(id)&&!retained.contains(id))f.delete();
        }
    }
}