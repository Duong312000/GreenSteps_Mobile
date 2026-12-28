package com.greensteps.mobile.ui;

import android.graphics.*;
import android.util.Base64;
import java.io.*;

/** Recompress only the private photo the author explicitly selected, with a small upload budget. */
final class GroupJournalMedia {
    static final int MAX_BYTES=160*1024;
    private GroupJournalMedia(){}
    static String prepare(File image) throws IOException {
        if(image==null||!image.isFile())throw new IOException("Một ảnh đã chọn không còn trên máy.");
        Bitmap original=null,output=null;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(image.getAbsolutePath(),bounds);
            if(bounds.outWidth<=0||bounds.outHeight<=0||bounds.outWidth>2000||bounds.outHeight>2000)throw new IOException("Ảnh không hợp lệ.");
            BitmapFactory.Options opt=new BitmapFactory.Options();opt.inPreferredConfig=Bitmap.Config.ARGB_8888;opt.inSampleSize=1;
            original=BitmapFactory.decodeFile(image.getAbsolutePath(),opt);if(original==null)throw new IOException("Không thể đọc ảnh.");
            for(int max:new int[]{800,600,420}){
                float ratio=Math.min(1f,max/(float)Math.max(original.getWidth(),original.getHeight()));
                int w=Math.max(1,Math.round(original.getWidth()*ratio)),h=Math.max(1,Math.round(original.getHeight()*ratio));
                if(output!=null)output.recycle();output=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
                Canvas canvas=new Canvas(output);canvas.drawColor(Color.WHITE);
                canvas.drawBitmap(original,null,new Rect(0,0,w,h),new Paint(Paint.FILTER_BITMAP_FLAG));
                for(int quality:new int[]{82,68,52,40}){
                    ByteArrayOutputStream bytes=new ByteArrayOutputStream();
                    if(!output.compress(Bitmap.CompressFormat.JPEG,quality,bytes))continue;
                    byte[] clean=GroupJournalJpeg.stripMetadata(bytes.toByteArray());
                    if(clean.length<=MAX_BYTES)return Base64.encodeToString(clean,Base64.NO_WRAP);
                }
            }
            throw new IOException("Không thể nén ảnh trong giới hạn chia sẻ.");
        }catch(OutOfMemoryError e){throw new IOException("Không đủ bộ nhớ để chuẩn bị ảnh.",e);}
        finally{if(output!=null)output.recycle();if(original!=null)original.recycle();}
    }
    static Bitmap decode(String b64) throws IOException {
        if(b64==null||b64.length()>Math.ceil(MAX_BYTES/3.0)*4)throw new IOException("Ảnh chia sẻ quá lớn.");
        try{
            byte[] data=Base64.decode(b64,Base64.NO_WRAP);if(data.length>MAX_BYTES||!Base64.encodeToString(data,Base64.NO_WRAP).equals(b64))throw new IOException("Ảnh chia sẻ không hợp lệ.");
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(data,0,data.length,bounds);
            if(bounds.outWidth<1||bounds.outHeight<1||bounds.outWidth>800||bounds.outHeight>800)throw new IOException("Ảnh chia sẻ không hợp lệ.");
            Bitmap decoded=BitmapFactory.decodeByteArray(data,0,data.length);if(decoded==null)throw new IOException("Không thể mở ảnh chia sẻ.");return decoded;
        }catch(IllegalArgumentException|OutOfMemoryError ex){throw new IOException("Không thể mở ảnh chia sẻ.",ex);}
    }
}