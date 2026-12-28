package com.greensteps.mobile.data.local;

import android.content.Context;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;
import com.greensteps.mobile.domain.TripDocumentRules;
import com.greensteps.mobile.domain.TripExternalBooking;
import com.greensteps.mobile.util.NetworkMonitorReceiver;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Fixed former-guest namespaces, read only. Never imports, copies, repairs or deletes originals. */
public final class FormerGuestRecoveryStore {
    private static String guestHash(){
        try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest("guest".getBytes(StandardCharsets.UTF_8));StringBuilder h=new StringBuilder();for(byte b:bytes)h.append(String.format(Locale.ROOT,"%02x",b&255));return h.toString();}
        catch(Exception e){throw new IllegalStateException(e);}
    }
    static final String DOC_KIND="travel_docs_"+guestHash(),BOOK_KIND="external_book_"+guestHash();
    private static final long MAX_STATE=2L*1024*1024;
    private static final int MAX_RENDER=1600,MAX_PDF_PAGES=500;
    private static final Gson GSON=new Gson();
    private final Context app;private final TripWorkspace workspace;
    public FormerGuestRecoveryStore(Context c,TripWorkspace workspace){app=c.getApplicationContext();this.workspace=workspace;}
    /** One fresh verified response is accepted only for this exact current owner/workspace. */
    public static final class Access {
        private final TripWorkspace workspace;
        private final String owner,sessionEpoch;
        private final long verifiedAt;
        private final java.util.concurrent.atomic.AtomicBoolean used=new java.util.concurrent.atomic.AtomicBoolean();
        private Access(TripWorkspace ws,String owner,String sessionEpoch){workspace=ws;this.owner=owner;this.sessionEpoch=sessionEpoch;verifiedAt=SystemClock.elapsedRealtime();}
    }
    public static Access authorize(Context c,TripWorkspace ws,FullApiModels.ItineraryDetailResponse response,String expectedSessionEpoch){
        String owner=ws==null?null:ws.formerGuestOwner(c);
        if(owner==null||expectedSessionEpoch==null||!expectedSessionEpoch.equals(new SessionManager(c).widgetGuestEpoch())||!NetworkMonitorReceiver.isConnected(c)||response==null||!ws.id.equals(response.id)||!owner.equals(response.userId)||
                response.collaborationRole!=null&&!response.collaborationRole.trim().isEmpty()&&!"owner".equals(response.collaborationRole))return null;
        return new Access(ws,owner,expectedSessionEpoch);
    }
    private void require(Access access,BooleanSupplier live)throws IOException{
        if(access==null||access.workspace!=workspace||!access.owner.equals(workspace.formerGuestOwner(app))||!access.sessionEpoch.equals(new SessionManager(app).widgetGuestEpoch())||
                SystemClock.elapsedRealtime()-access.verifiedAt>30000||!NetworkMonitorReceiver.isConnected(app)||!live.getAsBoolean()||Thread.currentThread().isInterrupted())
            throw new InterruptedIOException("Former guest authorization changed");
    }
    private void begin(Access access,BooleanSupplier live)throws IOException{
        require(access,live);if(!access.used.compareAndSet(false,true))throw new IOException("Fresh authorization required");
    }
    public record Document(String id,String title,String mime,long size,long addedAt){}
    public record External(String id,long updatedAt,String category,String title,String provider,String date,String time,String address,String notes,boolean hasReference){}
    public record Records(List<Document> documents,List<External> bookings){}
    public record Preview(Bitmap image,int page,int pages){}
    private static Document doc(File dir,File f)throws IOException{
        if(!f.isFile()||!dir.getCanonicalFile().equals(f.getCanonicalFile().getParentFile())||!f.getName().equals(f.getCanonicalFile().getName()))return null;
        String name=f.getName();int split=name.indexOf("--"),dot=name.lastIndexOf('.');
        if(split!=36||dot<=split+2||!name.substring(0,split).matches("[0-9a-f-]{36}")||f.length()<8||f.length()>TripDocumentRules.MAX_FILE)return null;
        TripDocumentRules.Kind k=null;for(var candidate:TripDocumentRules.Kind.values())if(candidate.extension.equals(name.substring(dot+1)))k=candidate;
        return k==null?null:new Document(name.substring(0,split),name.substring(split+2),k.mime,f.length(),f.lastModified());
    }
    private List<Document> documents(Access access,BooleanSupplier live)throws IOException{
        require(access,live);File dir=workspace.formerGuestOriginal(app,DOC_KIND,true);
        if(!dir.exists())return Collections.emptyList();
        if(!dir.isDirectory())throw new IOException("Invalid document storage");
        File[] files=dir.listFiles();if(files==null||files.length>128)throw new IOException("Invalid document list");
        List<Document> result=new ArrayList<>();for(File f:files){Document d=doc(dir,f);if(d!=null)result.add(d);}
        if(result.size()>TripDocumentRules.MAX_COUNT)throw new IOException("Document cap");
        result.sort(Comparator.comparing(Document::title,String.CASE_INSENSITIVE_ORDER));require(access,live);return result;
    }
    private TripExternalBooking.State bookingState(Access access,BooleanSupplier live)throws IOException{
        require(access,live);File f=workspace.formerGuestOriginal(app,BOOK_KIND,false);
        if(new File(f.getPath()+".bak").exists()||new File(f.getPath()+".new").exists())throw new IOException("Incomplete former guest document");
        if(!f.exists())return TripExternalBooking.empty();
        if(!f.isFile()||f.length()<=0||f.length()>MAX_STATE)throw new IOException("Invalid former guest document");
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream in=new FileInputStream(f)){byte[] buffer=new byte[8192];int n;long size=0;while((n=in.read(buffer))!=-1){require(access,live);if(n==0)continue;if((size+=n)>MAX_STATE)throw new IOException("Oversized document");out.write(buffer,0,n);}}
        require(access,live);
        try{TripExternalBooking.State state=GSON.fromJson(new String(out.toByteArray(),StandardCharsets.UTF_8),TripExternalBooking.State.class);return TripExternalBooking.normalize(state);}
        catch(RuntimeException e){throw new IOException("Unreadable former guest bookings",e);}
    }
    public Records list(Access access,BooleanSupplier live)throws IOException{
        begin(access,live);
        List<Document> docs=documents(access,live);List<External> external=new ArrayList<>();
        for(var r:bookingState(access,live).records)external.add(new External(r.id,r.updatedAt,r.category,r.title,r.provider,r.date,r.time,r.address,r.notes,!r.reference.isEmpty()));
        external.sort(Comparator.comparing(External::date).thenComparing(External::time).thenComparing(External::title,String.CASE_INSENSITIVE_ORDER));
        require(access,live);return new Records(Collections.unmodifiableList(new ArrayList<>(docs)),Collections.unmodifiableList(new ArrayList<>(external)));
    }
    public String reveal(Access access,External selected,BooleanSupplier live)throws IOException{
        begin(access,live);
        if(selected==null||!selected.hasReference())throw new IOException("No booking reference");
        for(var r:bookingState(access,live).records)if(r.id.equals(selected.id())&&r.updatedAt==selected.updatedAt()){
            require(access,live);return r.reference;
        }
        throw new IOException("Former guest record changed");
    }
    private File documentFile(Access access,Document selected,BooleanSupplier live)throws IOException{
        require(access,live);if(selected==null)throw new IOException("Missing document");
        File dir=workspace.formerGuestOriginal(app,DOC_KIND,true);File[] files=dir.listFiles();
        if(files==null||files.length>128)throw new IOException("Invalid document list");
        for(File f:files){Document current=doc(dir,f);if(current!=null&&current.equals(selected)){TripDocumentRules.inspect(f,current.mime());require(access,live);return f;}}
        throw new IOException("Former guest document changed");
    }
    public Preview preview(Access access,Document selected,int page,BooleanSupplier live)throws IOException{
        begin(access,live);
        File original=documentFile(access,selected,live);Bitmap bitmap=null;
        try{
            int pages=1;
            if("application/pdf".equals(selected.mime())){
                ParcelFileDescriptor fd=ParcelFileDescriptor.open(original,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer=null;
                try{
                    renderer=new PdfRenderer(fd);pages=renderer.getPageCount();
                    if(pages<1||pages>MAX_PDF_PAGES||page<0||page>=pages)throw new IOException("Unsupported PDF page");
                    try(PdfRenderer.Page renderPage=renderer.openPage(page)){
                        double scale=Math.min(1.0,MAX_RENDER/(double)Math.max(renderPage.getWidth(),renderPage.getHeight()));
                        int w=Math.max(1,(int)Math.round(renderPage.getWidth()*scale)),h=Math.max(1,(int)Math.round(renderPage.getHeight()*scale));
                        bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);
                        Matrix matrix=new Matrix();matrix.setScale((float)scale,(float)scale);renderPage.render(bitmap,null,matrix,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    }
                }finally{if(renderer!=null)renderer.close();else fd.close();}
            }else{
                if(page!=0)throw new IOException("Invalid image page");
                BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(original.getPath(),bounds);
                if(bounds.outWidth<1||bounds.outHeight<1||bounds.outWidth>12000||bounds.outHeight>12000||(long)bounds.outWidth*bounds.outHeight>60000000L)throw new IOException("Unsupported image");
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inPreferredConfig=Bitmap.Config.ARGB_8888;opts.inSampleSize=1;
                while(Math.max(bounds.outWidth,bounds.outHeight)/(double)opts.inSampleSize>MAX_RENDER)opts.inSampleSize*=2;
                bitmap=BitmapFactory.decodeFile(original.getPath(),opts);if(bitmap==null)throw new IOException("Unreadable image");
            }
            require(access,live);Preview result=new Preview(bitmap,page,pages);bitmap=null;return result;
        }catch(OutOfMemoryError|RuntimeException e){throw new IOException("Could not preview former guest document",e);}
        finally{if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();}
    }
}
