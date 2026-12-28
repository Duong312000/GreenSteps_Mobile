package com.greensteps.mobile.data.local;

import com.google.gson.*;
import com.greensteps.mobile.data.model.*;
import java.util.*;

/** Minimal display snapshots: no contacts, payment credentials or sharing tokens. */
public final class TripHubData {
    private TripHubData(){}
    public record Trip(String id,String title,String destination,String days,boolean local){}
    public record Stop(int day,String time,String name,String address,String id,Double lat,Double lng){
        public Stop(int day,String time,String name,String address,String id){this(day,time,name,address,id,null,null);}
        public Stop(int day,String time,String name,String address){this(day,time,name,address,null,null,null);}
    }
    public record Detail(String title,String destination,String startDate,String endDate,List<Stop> stops,Long plannedCost,Integer days){public Detail(String title,String destination,String startDate,String endDate,List<Stop> stops){this(title,destination,startDate,endDate,stops,null,null);}}
    public record Order(String id,String title,String date,Integer guests,Double amount,String status){}
    public record Notice(String title,String message,String date){}
    public record Ticket(String orderId,String code,String title,String date,String checkOutDate,Integer guests,long checkedAt){}
    public record Snapshot<T>(long savedAt,List<T> items){}
    private static String text(JsonObject obj,String... keys){
        for(String key:keys) if(obj.has(key)&&obj.get(key).isJsonPrimitive()){
            String s=obj.get(key).getAsString();if(!s.isBlank())return s;
        }
        return "";
    }
    public static boolean validId(String s){return s!=null&&!s.isBlank();}
    public static List<Trip> trips(List<ItineraryModels.ItineraryItem> rows){
        List<Trip> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(rows!=null)for(var a:rows)if(a!=null&&validId(a.id)&&seen.add(a.id))
            result.add(new Trip(a.id,a.title,a.destination,a.days,a.localOnly));
        return result;
    }
    public static List<Trip> combine(List<Trip> local,List<Trip> remote){
        List<Trip> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        for(var list:Arrays.asList(local,remote))if(list!=null)for(var trip:list)
            if(trip!=null&&validId(trip.id)&&seen.add(trip.id))result.add(trip);
        return result;
    }
    public static List<Order> orders(List<BookingModels.BookingItem> rows){
        List<Order> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(rows!=null)for(var row:rows)if(row!=null&&validId(row.id)&&seen.add(row.id))
            result.add(new Order(row.id,row.getDisplayTitle(),row.bookingDate,row.guests,row.value,row.displayStatus()));
        return result;
    }
    /** Must use actual server e-voucher, eligible for the existing provider check-in endpoint. */
    public static Ticket ticket(BookingModels.BookingItem row) {
        if(row==null||!validId(row.id)||!"deposit".equals(row.status)||!"holding".equals(row.escrowStatus))return null;
        if(row.paymentStatus!=null&&java.util.Set.of("refunded","expired","failed","unpaid","pending").contains(row.paymentStatus))return null;
        if("completed".equals(row.operationStatus)||"cancelled".equals(row.operationStatus)||"canceled".equals(row.operationStatus))return null;
        String code=validId(row.evoucherCode)?row.evoucherCode:row.evoucher;
        if(!validId(code))return null;
        return new Ticket(row.id,code,row.getDisplayTitle(),row.bookingDate,row.checkOutDate,row.guests,System.currentTimeMillis());
    }
    public static List<Ticket> tickets(List<BookingModels.BookingItem> rows){
        List<Ticket> result=new ArrayList<>();Set<String> seen=new HashSet<>();
        if(rows!=null)for(var row:rows){var ticket=ticket(row);if(ticket!=null&&seen.add(ticket.orderId()))result.add(ticket);}
        return result;
    }
    public static List<Notice> notices(List<FullApiModels.NotificationItem> rows){
        List<Notice> result=new ArrayList<>();
        if(rows!=null)for(var row:rows)if(row!=null)result.add(new Notice(row.title,row.message,row.createdAt));
        return result;
    }
    private static Stop stop(JsonElement value,int day,boolean flat){
        if(value==null||!value.isJsonObject())return null;
        JsonObject o=value.getAsJsonObject();String name=text(o,"name","title");
        String address=text(o,"address","location","destination");
        if(address.isBlank()&&o.has("address")&&o.get("address").isJsonObject())
            address=text(o.getAsJsonObject("address"),"formatted_address","formattedAddress","address","full","name");
        try{if(flat&&o.has("day"))day=Math.max(1,Math.min(366,o.get("day").getAsInt()));}catch(RuntimeException ignored){}
        if(name.isBlank())return null;
        String stable=text(o,"stopId","stop_id");
        Double lat=null,lng=null;
        try {
            if(o.has("lat")&&o.has("lng")&&o.get("lat").isJsonPrimitive()&&o.get("lng").isJsonPrimitive()){
                double a=o.get("lat").getAsDouble(),b=o.get("lng").getAsDouble();
                if(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180&&(a!=0||b!=0)){lat=a;lng=b;}
            }
        } catch(RuntimeException ignored){}
        return new Stop(day,text(o,"time","start_time"),name,address,TripStopIdentity.valid(stable)?stable:null,lat,lng);
    }
    public static Detail local(FullApiModels.SaveItineraryRequest d){
        if(d==null)return null;List<Stop> stops=new ArrayList<>();
        if(d.daysData!=null)for(int i=0;i<d.daysData.size();i++)if(d.daysData.get(i)!=null)for(var row:d.daysData.get(i)){
            var s=stop(new Gson().toJsonTree(row),i+1,false);if(s!=null)stops.add(s);
        }
        return new Detail(d.name,d.destination,d.startDate,d.endDate,uniqueStops(stops),safeCost(d.totalCost),Math.max(1,d.days));
    }
    public static Detail remote(FullApiModels.ItineraryDetailResponse d){
        if(d==null||!validId(d.id))return null;List<Stop> stops=new ArrayList<>();
        if(d.daysData!=null&&!d.daysData.isEmpty()){
            for(int i=0;i<d.daysData.size();i++)if(d.daysData.get(i)!=null)for(var row:d.daysData.get(i)){var s=stop(row,i+1,false);if(s!=null)stops.add(s);}
        }else if(d.activities!=null)for(var row:d.activities){var s=stop(row,1,true);if(s!=null)stops.add(s);}
        return new Detail(d.getDisplayTitle(),d.destination,d.startDate,d.endDate,uniqueStops(stops),safeCost(d.totalCost),parseDays(d.days));
    }
    private static Long safeCost(Double value){return value!=null&&Double.isFinite(value)&&value>=0&&value<=1_000_000_000_000L?Math.round(value):null;}
    static Integer parseDays(String value){try{int d=Integer.parseInt(value);return d>=1&&d<=366?d:null;}catch(Exception ignored){return null;}}
    /** Legacy cloud points with missing/duplicate IDs are display-only until refreshed with stable IDs. */
    static List<Stop> uniqueStops(List<Stop> stops){
        Map<String,Integer> counts=new HashMap<>();
        for(Stop s:stops)if(s.id()!=null)counts.merge(s.id(),1,Integer::sum);
        List<Stop> result=new ArrayList<>();
        for(Stop s:stops)result.add(s.id()!=null&&counts.getOrDefault(s.id(),0)>1?new Stop(s.day(),s.time(),s.name(),s.address(),null,s.lat(),s.lng()):s);
        return result;
    }
}
