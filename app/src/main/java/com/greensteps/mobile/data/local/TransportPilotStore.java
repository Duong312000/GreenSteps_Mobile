package com.greensteps.mobile.data.local;

import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.greensteps.mobile.data.network.TransportPilotApi;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;

/** Guest and each account are isolated. A guest capability never enters ordinary booking receipts. */
public final class TransportPilotStore {
    private final AtomicFile file;
    private final Gson gson=new Gson();
    public TransportPilotStore(Context context,String owner){
        String scope=owner==null?"guest":owner;
        String key;
        try{StringBuilder b=new StringBuilder();for(byte x:java.security.MessageDigest.getInstance("SHA-256").digest(scope.getBytes(StandardCharsets.UTF_8)))b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));key=b.toString();}
        catch(Exception e){throw new IllegalStateException(e);}
        file=new AtomicFile(new File(context.getNoBackupFilesDir(),"transport_pilot_"+key+".json"));
    }
    public List<TransportPilotApi.Order> list(){
        try{List<TransportPilotApi.Order> rows=gson.fromJson(new String(file.readFully(),StandardCharsets.UTF_8),new TypeToken<List<TransportPilotApi.Order>>(){}.getType());return rows==null?new ArrayList<>():rows;}
        catch(Exception ex){return new ArrayList<>();}
    }
    public boolean remember(TransportPilotApi.Order order){
        if(order==null||order.id==null)return false;
        List<TransportPilotApi.Order> rows=list();
        for(var old:rows)if(order.id.equals(old.id)){
            if(order.managementCapability==null)order.managementCapability=old.managementCapability;
            if(order.sepayPaymentCapability==null)order.sepayPaymentCapability=old.sepayPaymentCapability;
        }
        rows.removeIf(o->order.id.equals(o.id));rows.add(0,order);
        FileOutputStream stream=null;
        try{stream=file.startWrite();stream.write(gson.toJson(rows).getBytes(StandardCharsets.UTF_8));file.finishWrite(stream);return true;}
        catch(Exception e){if(stream!=null)file.failWrite(stream);return false;}
    }
}
