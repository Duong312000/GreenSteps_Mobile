package com.greensteps.mobile.domain;

import com.greensteps.mobile.data.model.ProviderModels.Order;
import java.util.*;

/** Counts are only for actual, deduplicated server rows already loaded under the active API filter. */
public final class ProviderQueueRules {
    public enum Kind {NONE,ACCEPT,CHECK_IN,COMPLETE,CONTRADICTORY}
    private ProviderQueueRules(){}
    public static Kind classify(Order row){
        if(row==null)return Kind.NONE;
        boolean a=Boolean.TRUE.equals(row.canAccept),b=Boolean.TRUE.equals(row.canCheckIn),c=Boolean.TRUE.equals(row.canComplete);
        int count=(a?1:0)+(b?1:0)+(c?1:0);
        if(count>1)return Kind.CONTRADICTORY;
        return a?Kind.ACCEPT:b?Kind.CHECK_IN:c?Kind.COMPLETE:Kind.NONE;
    }
    public static boolean actionable(Order row){Kind k=classify(row);return k==Kind.ACCEPT||k==Kind.CHECK_IN||k==Kind.COMPLETE;}
    public static boolean allows(Order row,String action){
        Kind k=classify(row);
        return ("accept".equals(action)&&k==Kind.ACCEPT)||("checkin".equals(action)&&k==Kind.CHECK_IN)||("complete".equals(action)&&k==Kind.COMPLETE);
    }
    public static final class View {
        public final List<Order> rows;
        public final int loaded,matching,accept,checkIn,complete,conflicts;
        View(List<Order> rows,int loaded,int matching,int accept,int checkIn,int complete,int conflicts){
            this.rows=Collections.unmodifiableList(rows);this.loaded=loaded;this.matching=matching;this.accept=accept;this.checkIn=checkIn;this.complete=complete;this.conflicts=conflicts;
        }
        public int actionable(){return accept+checkIn+complete;}
    }
    private static String dateKey(String value){
        if(value==null||!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return null;
        int y=Integer.parseInt(value.substring(0,4)),m=Integer.parseInt(value.substring(5,7)),d=Integer.parseInt(value.substring(8,10));
        if(y<1900||m<1||m>12||d<1)return null;
        int[] days={31,y%4==0&&(y%100!=0||y%400==0)?29:28,31,30,31,30,31,31,30,31,30,31};
        return d<=days[m-1]?value:null;
    }
    public static View analyze(List<Order> input,String query,Kind selected,boolean actionOnly){
        Map<String,Order> unique=new LinkedHashMap<>();
        if(input!=null)for(Order row:input)if(row!=null&&row.id!=null&&!row.id.trim().isEmpty()&&!unique.containsKey(row.id))unique.put(row.id,row);
        String q=query==null?"":query.trim().toLowerCase(Locale.ROOT);List<Order> result=new ArrayList<>();
        int matching=0,accept=0,check=0,complete=0,conflicts=0;
        Kind filter=selected==Kind.ACCEPT||selected==Kind.CHECK_IN||selected==Kind.COMPLETE?selected:Kind.NONE;
        for(Order row:unique.values()){
            if(!q.isEmpty()&&!(row.id+" "+(row.serviceName==null?"":row.serviceName)).toLowerCase(Locale.ROOT).contains(q))continue;
            matching++;
            Kind k=classify(row);
            switch(k){case ACCEPT:accept++;break;case CHECK_IN:check++;break;case COMPLETE:complete++;break;case CONTRADICTORY:conflicts++;break;default:break;}
            if(filter!=Kind.NONE&&k!=filter)continue;
            if(actionOnly&&!actionable(row))continue;
            result.add(row);
        }
        // Keep existing server order in the normal list; action queues are oldest actual date first.
        if(filter!=Kind.NONE||actionOnly)result.sort((a,b)->{
            String x=dateKey(a.bookingDate),y=dateKey(b.bookingDate);
            if(x==null&&y!=null)return 1;if(x!=null&&y==null)return -1;
            int byDate=x==null?0:x.compareTo(y);return byDate!=0?byDate:a.id.compareTo(b.id);
        });
        return new View(result,unique.size(),matching,accept,check,complete,conflicts);
    }
}
