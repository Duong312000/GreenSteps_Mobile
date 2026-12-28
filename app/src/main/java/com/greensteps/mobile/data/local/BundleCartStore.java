package com.greensteps.mobile.data.local;
import android.content.Context;
import android.util.AtomicFile;
import com.google.gson.Gson;
import com.greensteps.mobile.data.network.BundlePilotApi;
import com.greensteps.mobile.data.model.GuestItineraryModels;
import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;
import java.io.*;
/** Cart and receipt committed together; contacts and capabilities remain in private no-backup storage. */
public final class BundleCartStore {
    public record Entry(BundlePilotApi.Line line,String title){}
    public static class State {public List<Entry> entries=new ArrayList<>();public List<BundlePilotApi.Order> orders=new ArrayList<>();}
    private final AtomicFile file;private final Gson gson=new Gson();private final GuestItineraryPendingStore pending;
    public BundleCartStore(Context c,String owner){
        String key=owner==null?"guest":"account:"+owner;
        pending=new GuestItineraryPendingStore(c,"bundle-cart:"+key);
        var b=new StringBuilder();try{for(byte x:java.security.MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8)))b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));}catch(Exception e){throw new IllegalStateException(e);}
        file=new AtomicFile(new File(c.getNoBackupFilesDir(),"bundle_cart_"+b+".json"));
    }
    public State load(){if(!file.getBaseFile().exists())return new State();try{State s=gson.fromJson(new String(file.readFully(),StandardCharsets.UTF_8),State.class);if(s!=null&&s.entries!=null&&s.orders!=null)return s;}catch(Exception ignored){}return null;}
    private boolean write(State s){FileOutputStream out=null;try{out=file.startWrite();out.write(gson.toJson(s).getBytes(StandardCharsets.UTF_8));file.finishWrite(out);return true;}catch(Exception e){if(out!=null)file.failWrite(out);return false;}}
    public GuestItineraryPendingStore pending(){return pending;}
    public boolean add(Entry e){State s=load();if(s==null||pending.exists()||s.entries.size()>=12)return false;if(s.entries.stream().anyMatch(x->x.line().equals(e.line())))return true;s.entries.add(e);return write(s);}
    public boolean remove(int index){State s=load();if(s==null||pending.exists()||index<0||index>=s.entries.size())return false;s.entries.remove(index);return write(s);}
    public boolean saveOrder(BundlePilotApi.Order o,boolean checkout){State s=load();if(s==null||o==null||o.bookingId==null)return false;
        for(var old:s.orders)if(o.bookingId.equals(old.bookingId)){if(o.guestManagementCapability==null)o.guestManagementCapability=old.guestManagementCapability;if(o.sepayPaymentCapability==null)o.sepayPaymentCapability=old.sepayPaymentCapability;}
        s.orders.removeIf(x->o.bookingId.equals(x.bookingId));s.orders.add(0,o);if(checkout)s.entries.clear();return write(s);}
    public static String scope(SessionManager s){return s.isLoggedIn()?s.getUserId():null;}
}
