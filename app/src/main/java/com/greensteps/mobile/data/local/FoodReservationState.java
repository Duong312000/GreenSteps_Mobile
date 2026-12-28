package com.greensteps.mobile.data.local;
import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.greensteps.mobile.data.model.FullApiModels;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
/** Uncertain submissions are retried with the same request, not a new reservation. */
public final class FoodReservationState {
 public static final class Entry {
   public FullApiModels.FoodReservationRequest request;
   public String id,capability;
 }
 private final AtomicFile file;
 private final Gson gson=new Gson();
 public FoodReservationState(Context context,String scope,String place){
   StringBuilder key=new StringBuilder();
   try{for(byte x:MessageDigest.getInstance("SHA-256").digest((scope+":"+place).getBytes(StandardCharsets.UTF_8)))key.append(String.format(java.util.Locale.ROOT,"%02x",x&255));}
   catch(Exception e){throw new IllegalStateException(e);}
   file=new AtomicFile(new File(context.getNoBackupFilesDir(),"food_reservation_"+key+".json"));
 }
 public Entry load(){try{return gson.fromJson(new String(file.readFully(),StandardCharsets.UTF_8),Entry.class);}catch(Exception e){return null;}}
 public boolean save(Entry entry){
   FileOutputStream out=null;
   try{out=file.startWrite();out.write(gson.toJson(entry).getBytes(StandardCharsets.UTF_8));file.finishWrite(out);return true;}
   catch(Exception e){if(out!=null)file.failWrite(out);return false;}
 }
 public void clear(){file.delete();}
}