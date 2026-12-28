package com.greensteps.mobile.util;

import android.content.*;
import android.net.Uri;
import androidx.core.content.FileProvider;
import com.greensteps.mobile.data.local.TripWorkspace;
import com.greensteps.mobile.domain.TripCalendar;
import java.io.*;
import java.util.*;

/** Only a one-time, explicitly approved snapshot is written, in the existing dedicated export cache. */
public final class TripCalendarExporter {
    private TripCalendarExporter(){}
    public static TripCalendar.Preview preview(TripWorkspace w){
        List<TripCalendar.Stop> stops=new ArrayList<>();
        for(var s:w.stops)stops.add(s==null?null:new TripCalendar.Stop(s.day(),s.time(),s.name(),s.address(),s.id()));
        return TripCalendar.preview(w.scope+"\u0000"+w.id,w.title,w.startDate,w.endDate,w.days,stops);
    }
    private static File folder(Context c)throws IOException{
        File result=new File(c.getCacheDir(),"trip_exports");
        if(!result.isDirectory()&&!result.mkdirs())throw new IOException("Export cache unavailable");
        result=result.getCanonicalFile();
        if(!result.getParentFile().equals(c.getCacheDir().getCanonicalFile()))throw new IOException("Invalid export folder");
        return result;
    }
    private static boolean own(File f){return f.getName().matches("GreenSteps-calendar-[0-9a-f-]{36}\\.ics");}
    public static File create(Context c,TripWorkspace w,TripCalendar.Preview snapshot)throws IOException{
        if(w==null||!w.hasDetail||!w.isCurrent(c)||snapshot==null||snapshot.events().isEmpty())throw new IOException("Trip unavailable");
        File dir=folder(c);File[] children=dir.listFiles();long now=System.currentTimeMillis();
        if(children!=null)for(File f:children)if(own(f)&&f.isFile()&&f.getCanonicalFile().getParentFile().equals(dir)&&now-f.lastModified()>86_400_000L)f.delete();
        File out=new File(dir,"GreenSteps-calendar-"+UUID.randomUUID()+".ics");
        try(FileOutputStream stream=new FileOutputStream(out)){stream.write(TripCalendar.encode(snapshot,now));}
        catch(IOException|RuntimeException e){out.delete();throw new IOException("Calendar export failed",e);}
        if(!w.isCurrent(c)||out.length()==0){out.delete();throw new IOException("Trip unavailable");}
        return out;
    }
    public static void discard(Context c,File f){if(f==null)return;try{if(own(f)&&f.getCanonicalFile().getParentFile().equals(folder(c)))f.delete();}catch(IOException ignored){}}
    public static Intent shareIntent(Context c,File f)throws IOException{
        if(f==null||!own(f)||!f.isFile()||!f.getCanonicalFile().getParentFile().equals(folder(c)))throw new IOException("Invalid calendar file");
        Uri uri=FileProvider.getUriForFile(c,c.getPackageName()+".trip.exports",f);
        Intent intent=new Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM,uri);
        intent.setClipData(ClipData.newRawUri("GreenSteps calendar",uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);return intent;
    }
}