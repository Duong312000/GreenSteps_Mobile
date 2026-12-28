package com.greensteps.mobile.data.local;
import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/** Per-draft, private no-backup checkout state. Never logs contact or capabilities. */
public final class GuestItineraryPendingStore {
    private final AtomicFile file;
    private final Gson gson=new Gson();
    public GuestItineraryPendingStore(Context context,String draftId){
        StringBuilder key=new StringBuilder();
        try{for(byte x:MessageDigest.getInstance("SHA-256").digest(draftId.getBytes(StandardCharsets.UTF_8)))key.append(String.format(java.util.Locale.ROOT,"%02x",x&255));}
        catch(Exception e){throw new IllegalStateException("Cannot derive draft key",e);}
        file=new AtomicFile(new File(context.getNoBackupFilesDir(),"guest_itinerary_"+key+".json"));
    }
    public boolean exists(){return file.getBaseFile().exists();}
    public GuestItineraryModels.Pending load(){
        try{return gson.fromJson(new String(file.readFully(),StandardCharsets.UTF_8),GuestItineraryModels.Pending.class);}
        catch(Exception e){return null;}
    }
    public boolean save(GuestItineraryModels.Pending pending){
        FileOutputStream stream=null;
        try{stream=file.startWrite();stream.write(gson.toJson(pending).getBytes(StandardCharsets.UTF_8));file.finishWrite(stream);return true;}
        catch(Exception e){if(stream!=null)file.failWrite(stream);return false;}
    }
    public void clear(){file.delete();}
}