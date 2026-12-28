package com.greensteps.mobile.domain;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
public final class TourDepartureDates {
    private TourDepartureDates(){}
    public static List<String> upcoming(List<String> offered,LocalDate today){
        TreeSet<String> dates=new TreeSet<>();
        if(offered!=null)for(String raw:offered){
            try{LocalDate d=LocalDate.parse(raw);if(!d.isBefore(today)&&d.toString().equals(raw))dates.add(raw);}catch(Exception ignored){}
        }
        return new ArrayList<>(dates);
    }
    public static List<String> upcoming(List<String> offered){
        return upcoming(offered,LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));
    }
}