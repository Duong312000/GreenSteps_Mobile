package com.greensteps.mobile.widget;

import android.content.Context;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** One explicit local trip ID per widget; no trip details, no backup. */
final class TripWidgetStore {
    private TripWidgetStore(){}
    private static File directory(Context c){return new File(c.getNoBackupFilesDir(),"trip_widget_v1");}
    private static AtomicFile file(Context c,int id){if(id<=0)throw new IllegalArgumentException();return new AtomicFile(new File(directory(c),id+".selection"));}
    static String read(Context c,int id){
        if(id<=0)return null;
        try{AtomicFile f=file(c,id);if(!f.getBaseFile().exists()&&!new File(f.getBaseFile().getPath()+".bak").exists())return null;
            if(f.getBaseFile().length()>1024)return null;byte[] bytes=f.readFully();if(bytes.length>1024)return null;String value=new String(bytes,StandardCharsets.UTF_8);
            String[] fields=value.split("\\n",2);String epoch=new com.greensteps.mobile.data.local.SessionManager(c).widgetGuestEpoch();return fields.length==2&&epoch.equals(fields[0])&&valid(fields[1])?fields[1]:null;
        }catch(IOException|RuntimeException ignored){return null;}
    }
    static boolean write(Context c,int id,String trip){
        if(!valid(trip)||id<=0)return false;
        FileOutputStream out=null;AtomicFile f=file(c,id);
        try{File dir=directory(c);if(!dir.exists()&&!dir.mkdirs())return false;out=f.startWrite();String epoch=new com.greensteps.mobile.data.local.SessionManager(c).widgetGuestEpoch();out.write((epoch+"\n"+trip).getBytes(StandardCharsets.UTF_8));f.finishWrite(out);return true;}
        catch(IOException|RuntimeException e){if(out!=null)f.failWrite(out);return false;}
    }
    static void remove(Context c,int id){if(id>0)file(c,id).delete();}
    private static boolean valid(String s){return s!=null&&s.matches("[A-Za-z0-9_-]{1,180}");}
}
