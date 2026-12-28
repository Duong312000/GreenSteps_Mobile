package com.greensteps.mobile.util;

import com.greensteps.mobile.data.local.TripHubData;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.*;

/** Pure calendar logic. All Vietnam trips use Vietnam local time; no invented check-in hour. */
public final class TripReminderRules {
    private TripReminderRules(){}
    public static final TimeZone VIETNAM=TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    public record Event(long due, long eventAt, String label, String detail,String stopId,Double lat,Double lng){public Event(long due,long eventAt,String label,String detail){this(due,eventAt,label,detail,null,null,null);}}
    private static Calendar date(String raw){
        if(raw==null)return null;
        String value=raw.trim();
        if(value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T.*"))value=value.substring(0,10);
        String pattern=value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")?"yyyy-MM-dd":value.matches("[0-9]{2}/[0-9]{2}/[0-9]{4}")?"dd/MM/yyyy":null;
        if(pattern==null)return null;
        var format=new SimpleDateFormat(pattern,Locale.ROOT);format.setTimeZone(VIETNAM);format.setLenient(false);
        var pos=new ParsePosition(0);Date parsed=format.parse(value,pos);
        if(parsed==null||pos.getIndex()!=value.length())return null;
        Calendar cal=Calendar.getInstance(VIETNAM,Locale.ROOT);cal.setTime(parsed);return cal;
    }
    private static boolean time(Calendar cal,String raw){
        if(raw==null||!raw.trim().matches("[0-9]{1,2}:[0-9]{2}"))return false;
        String[] chunks=raw.trim().split(":");
        int h=Integer.parseInt(chunks[0]),m=Integer.parseInt(chunks[1]);
        if(h<0||h>23||m<0||m>59)return false;
        cal.set(Calendar.HOUR_OF_DAY,h);cal.set(Calendar.MINUTE,m);cal.set(Calendar.SECOND,0);cal.set(Calendar.MILLISECOND,0);return true;
    }
    public static String format(long at){
        var date=new SimpleDateFormat("HH:mm dd/MM/yyyy",new Locale("vi","VN"));date.setTimeZone(VIETNAM);return date.format(new Date(at));
    }
    public static List<Event> trip(TripHubData.Detail detail,int lead,long now){
        List<Event> result=new ArrayList<>();
        if(detail==null||detail.stops()==null||lead<=0||lead>24*60)return result;
        Calendar start=date(detail.startDate()),end=date(detail.endDate());if(start==null)return result;
        Set<String> seen=new HashSet<>();
        for(var stop:detail.stops()){
            if(stop==null||stop.day()<1||stop.day()>366||stop.name()==null||CompatText.isBlank(stop.name()))continue;
            Calendar cal=(Calendar)start.clone();cal.add(Calendar.DAY_OF_MONTH,stop.day()-1);
            if(end!=null&&cal.after(end))continue;
            if(!time(cal,stop.time()))continue;
            long at=cal.getTimeInMillis(),due=at-lead*60_000L;
            if(due<=now||!seen.add(at+"|"+stop.name()))continue;
            result.add(new Event(due,at,stop.name(),"Ngày "+stop.day()+" · "+format(at)+" (giờ Việt Nam)",stop.id(),stop.lat(),stop.lng()));
        }
        result.sort(Comparator.comparingLong(Event::due));return result;
    }
    /** Only 10 minutes before the selected time alarm, for a real mapped, stable point. */
    public static boolean locationWindow(Event e,long now){
        return e!=null&&e.stopId()!=null&&!CompatText.isBlank(e.stopId())&&coordinates(e.lat(),e.lng())
            &&now>=e.due()-600_000L&&now<e.due()&&now<e.eventAt();
    }
    public static boolean coordinates(Double a,Double b){
        return a!=null&&b!=null&&Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a)<=90&&Math.abs(b)<=180&&(a!=0||b!=0);
    }
    public static String identity(Event e){
        return e.eventAt()+"|"+(e.stopId()==null?e.label():e.stopId());
    }
    /** Conservative eligibility: fresh real fix, <=100m accuracy, entire uncertainty circle inside 500m. */
    public static boolean near(Event e,long now,double latitude,double longitude,float accuracy,long fixAgeMs){
        if(!locationWindow(e,now)||!coordinates(latitude,longitude)||!Float.isFinite(accuracy)||
            accuracy<=0||accuracy>100||fixAgeMs<0||fixAgeMs>90_000L)return false;
        double dLat=Math.toRadians(e.lat()-latitude),dLon=Math.toRadians(e.lng()-longitude);
        double h=Math.pow(Math.sin(dLat/2),2)+Math.cos(Math.toRadians(latitude))*Math.cos(Math.toRadians(e.lat()))*Math.pow(Math.sin(dLon/2),2);
        double distance=6_371_000*2*Math.asin(Math.sqrt(Math.min(1,Math.max(0,h))));
        return distance+accuracy<=500;
    }
    public static boolean confirmed(String status){
        if(status==null)return false;
        String s=status.trim().toLowerCase(Locale.ROOT);
        return s.equals("đã xác nhận")||s.equals("đã đặt cọc")||s.equals("confirmed")||s.equals("deposit")||s.equals("deposit_paid")||s.equals("approved")||s.equals("paid");
    }
    /** date-only booking: user chooses a reminder time, not a departure/check-in time. */
    public static List<Event> booking(TripHubData.Order row,int choice,long now){
        List<Event> result=new ArrayList<>();if(row==null||!confirmed(row.status()))return result;
        Calendar cal=date(row.date());if(cal==null)return result;
        Calendar end=(Calendar)cal.clone();end.add(Calendar.DAY_OF_MONTH,1);
        if(choice==0){cal.add(Calendar.DAY_OF_MONTH,-1);cal.set(Calendar.HOUR_OF_DAY,18);}
        else if(choice==1){cal.set(Calendar.HOUR_OF_DAY,8);}
        else return result;
        long due=cal.getTimeInMillis();
        if(due<=now)return result;
        var d=new SimpleDateFormat("dd/MM/yyyy",Locale.ROOT);d.setTimeZone(VIETNAM);
        Calendar booked=(Calendar)end.clone();booked.add(Calendar.DAY_OF_MONTH,-1);
        result.add(new Event(due,end.getTimeInMillis(),row.title(),"Ngày đã đặt: "+d.format(booked.getTime())+" · Kiểm tra giờ và trạng thái mới trong ứng dụng."));
        return result;
    }
}
