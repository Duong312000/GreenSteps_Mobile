package com.greensteps.mobile.util;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import androidx.core.content.FileProvider;
import com.greensteps.mobile.data.local.TripHubData;
import com.greensteps.mobile.data.local.TripWorkspace;
import java.io.*;
import java.util.*;

/** Writes only an explicitly selected itinerary summary; scoped temporary read-only sharing. */
public final class TripPdfExporter {
    private TripPdfExporter(){}
    private static final String FOLDER="trip_exports";
    private static final String NAME_PREFIX="GreenSteps-trip-";
    private static final int W=595,H=842, M=42, BOTTOM=786;
    private static final int FOREST=Color.rgb(24,71,56), INK=Color.rgb(32,45,38), MUTED=Color.rgb(102,112,103);
    private static final long MAX_AGE=24L*60*60*1000;
    private static final class Writer implements AutoCloseable {
        final PdfDocument pdf=new PdfDocument();
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        PdfDocument.Page page;Canvas canvas;int number=0,y;
        Writer(){newPage();}
        void newPage(){
            if(page!=null)pdf.finishPage(page);
            page=pdf.startPage(new PdfDocument.PageInfo.Builder(W,H,++number).create());canvas=page.getCanvas();
            canvas.drawColor(Color.WHITE);paint.setColor(FOREST);canvas.drawRect(0,0,W,55,paint);
            paint.setColor(Color.WHITE);paint.setTextSize(14);paint.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));canvas.drawText("GREENSTEPS  /  LỊCH TRÌNH",M,34,paint);
            paint.setColor(MUTED);paint.setTextSize(9);paint.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));canvas.drawText("Lịch trình được chia sẻ theo yêu cầu",M,815,paint);
            canvas.drawText("Trang "+number,W-96,815,paint);y=77;
        }
        void space(int px){if(y+px>BOTTOM)newPage();else y+=px;}
        void line(String raw,int size,int color,boolean bold,int after){
            String value=raw==null?"":raw;
            TextPaint t=new TextPaint(Paint.ANTI_ALIAS_FLAG);t.setTextSize(size);t.setColor(color);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
            // Bounded text + measured lines support long Vietnamese titles and addresses.
            StaticLayout layout=StaticLayout.Builder.obtain(value,0,value.length(),t,W-2*M).setAlignment(Layout.Alignment.ALIGN_NORMAL).setIncludePad(false).setLineSpacing(3,1f).build();
            if(y+layout.getHeight()>BOTTOM&&y>77)newPage();
            if(layout.getHeight()>BOTTOM-77)throw new IllegalArgumentException("Summary text exceeds one page");
            canvas.save();canvas.translate(M,y);layout.draw(canvas);canvas.restore();y+=layout.getHeight()+after;
        }
        void rule(){space(3);paint.setColor(Color.rgb(223,229,222));canvas.drawLine(M,y,W-M,y,paint);space(8);}
        void write(OutputStream out)throws IOException{if(page!=null){pdf.finishPage(page);page=null;}pdf.writeTo(out);}
        public void close(){if(page!=null){pdf.finishPage(page);page=null;}pdf.close();}
    }
    private static String safe(String value,int max,String fallback){
        if(value==null||value.isBlank())return fallback;
        String t=value.replaceAll("[\\p{Cc}\\p{Cf}]"," ").replaceAll("\\s+"," ").trim();
        if(t.isEmpty())return fallback;
        if(t.length()>max){int end=max;if(Character.isHighSurrogate(t.charAt(end-1)))end--;return t.substring(0,end)+"…";}
        return t;
    }
    private static File root(Context context)throws IOException{
        File safeRoot=new File(context.getCacheDir(),FOLDER);
        if(!safeRoot.isDirectory()&&!safeRoot.mkdirs())throw new IOException("No export cache");
        File result=safeRoot.getCanonicalFile();
        if(!result.getParentFile().equals(context.getCacheDir().getCanonicalFile()))throw new IOException("Unexpected export folder");
        return result;
    }
    private static boolean allowedName(File f){return f.getName().matches("GreenSteps-trip-[0-9a-f-]{36}\\.pdf");}
    private static void cleanup(File folder){
        File[] children=folder.listFiles();if(children==null)return;
        long now=System.currentTimeMillis();
        for(File f:children)try{if(f.isFile()&&allowedName(f)&&f.getCanonicalFile().getParentFile().equals(folder)&&now-f.lastModified()>MAX_AGE)f.delete();}catch(IOException ignored){}
    }
    /** Off-main-thread. Cloud export needs fresh access check by calling UI; app storage rechecked throughout. */
    public static File create(Context context,TripWorkspace w)throws IOException{
        if(w==null||!w.isCurrent(context)||!w.hasDetail)throw new IOException("Trip unavailable");
        if(w.stops.size()>1000)throw new IOException("Too many stops");
        File folder=root(context);cleanup(folder);
        File out=new File(folder,NAME_PREFIX+UUID.randomUUID()+".pdf");
        try(Writer writer=new Writer();FileOutputStream stream=new FileOutputStream(out)){
            writer.line(safe(w.title,180,"Chuyến đi"),25,FOREST,true,12);
            writer.line(safe(w.destination,180,"Chưa chọn điểm đến")+"  •  "+w.days+" ngày",14,INK,false,7);
            if(w.startDate!=null&&!w.startDate.isBlank())writer.line(safe(w.startDate,32,"—")+" → "+safe(w.endDate,32,"Chưa xác định"),12,MUTED,false,8);
            writer.line("Bản tóm tắt điểm dừng, giờ và địa chỉ. Không gồm số tiền, vé, tài khoản, ghi chú hoặc ảnh riêng.",10,MUTED,false,13);
            Map<Integer,List<TripHubData.Stop>> days=new TreeMap<>();
            for(TripHubData.Stop s:w.stops){if(s!=null&&s.day()>0&&s.day()<=w.days)days.computeIfAbsent(s.day(),k->new ArrayList<>()).add(s);}
            if(days.isEmpty())writer.line("Lịch trình chưa có điểm dừng.",13,MUTED,false,8);
            for(var entry:days.entrySet()){
                if(!w.isCurrent(context))throw new IOException("Trip access changed");
                writer.space(6);writer.line("NGÀY "+entry.getKey(),15,FOREST,true,6);writer.rule();
                for(var s:entry.getValue()){
                    writer.line(safe(s.time(),24,"Chưa đặt giờ")+"  •  "+safe(s.name(),180,"Điểm dừng"),14,INK,true,4);
                    if(s.address()!=null&&!s.address().isBlank())writer.line(safe(s.address(),500,"—"),12,MUTED,false,8);else writer.space(5);
                }
            }
            if(days.size()<w.days&&(!days.isEmpty()))writer.line("Các ngày chưa được liệt kê hiện chưa có điểm dừng.",11,MUTED,false,8);
            writer.write(stream);
        }catch(IOException|RuntimeException e){out.delete();throw new IOException("Could not create trip summary",e);}
        if(!w.isCurrent(context)||out.length()==0){out.delete();throw new IOException("Trip access changed");}
        return out;
    }
    public static void discard(Context context,File file){
        if(file==null)return;try{File folder=root(context);if(allowedName(file)&&file.getCanonicalFile().getParentFile().equals(folder))file.delete();}catch(IOException ignored){}
    }
    /** Only grants a read permission for the one generated PDF. No external paths or broad file grants. */
    public static Intent shareIntent(Context context,File file)throws IOException{
        File folder=root(context);if(file==null||!allowedName(file)||!file.isFile()||!file.getCanonicalFile().getParentFile().equals(folder))throw new IOException("Invalid summary file");
        Uri uri=FileProvider.getUriForFile(context,context.getPackageName()+".trip.exports",file);
        Intent intent=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri);
        intent.setClipData(ClipData.newRawUri("Lịch trình GreenSteps",uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);return intent;
    }
}
