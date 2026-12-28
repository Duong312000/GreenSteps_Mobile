package com.greensteps.mobile.data.local;

import android.content.Context;
import com.google.gson.reflect.TypeToken;
import java.util.*;

/** Guest order capabilities stay in app-private storage; history is excluded from backup. */
public final class GuestReceiptStore {
    public record Receipt(String id,String capability,String title,String date,Double amount,String status,long updatedAt,String managementCapability){}
    private final android.content.SharedPreferences prefs;
    private final TripHubCache cache;
    private static final String SCOPE="device-guest-receipts", KIND="history";
    public GuestReceiptStore(Context c){prefs=c.getApplicationContext().getSharedPreferences("guest_sepay_receipt",Context.MODE_PRIVATE);cache=new TripHubCache(c);}
    public String id(){return prefs.getString("id",null);}
    public String capability(){return prefs.getString("capability",null);}
    public synchronized List<Receipt> list(){
        List<Receipt> rows=cache.read(SCOPE,KIND,new TypeToken<List<Receipt>>(){}.getType());
        rows=rows==null?new ArrayList<>():new ArrayList<>(rows);
        String previous=id(),cap=capability();
        if(TripHubData.validId(previous)&&TripHubData.validId(cap)&&rows.stream().noneMatch(x->previous.equals(x.id)))
            rows.add(new Receipt(previous,cap,null,null,null,null,0,null));
        rows.sort(Comparator.comparingLong(Receipt::updatedAt).reversed());return rows;
    }
    public void save(String id,String capability){remember(id,capability,null,null,null,null);}
    public void remember(String id,String capability,String title,String date,Double amount,String status){
        remember(id,capability,title,date,amount,status,null);
    }
    public synchronized void remember(String id,String capability,String title,String date,Double amount,String status,String managementCapability){
        if(!TripHubData.validId(id)||(!TripHubData.validId(capability)&&!TripHubData.validId(managementCapability)))return;
        List<Receipt> rows=list();Receipt previous=null;
        for(var row:rows)if(id.equals(row.id)){previous=row;break;}
        rows.removeIf(row->id.equals(row.id));
        String paymentCapability=TripHubData.validId(capability)?capability:previous==null?null:previous.capability;
        rows.add(new Receipt(id,paymentCapability,title!=null?title:previous==null?null:previous.title,
                date!=null?date:previous==null?null:previous.date,amount!=null?amount:previous==null?null:previous.amount,
                status!=null?status:previous==null?null:previous.status,System.currentTimeMillis(),
                TripHubData.validId(managementCapability)?managementCapability:previous==null?null:previous.managementCapability));
        cache.write(SCOPE,KIND,rows);
        if(TripHubData.validId(paymentCapability))prefs.edit().putString("id",id).putString("capability",paymentCapability).apply();
    }
}
