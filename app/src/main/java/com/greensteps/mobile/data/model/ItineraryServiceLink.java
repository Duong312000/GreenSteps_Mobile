package com.greensteps.mobile.data.model;

import java.time.LocalDate;
import java.time.ZoneId;

/** A catalog identity is never inferred from an activity title or a Google Maps place. */
public final class ItineraryServiceLink {
    private ItineraryServiceLink(){}
    public static String exactDay(String startDate,int day){
        if(startDate==null||!startDate.matches("\\d{4}-\\d{2}-\\d{2}")||day<1||day>30)return null;
        try{return LocalDate.parse(startDate).plusDays(day-1).toString();}catch(Exception e){return null;}
    }
    public static boolean futureOrToday(String day){
        try{return day!=null&&!LocalDate.parse(day).isBefore(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));}catch(Exception e){return false;}
    }
    public static boolean exactId(String id){
        return id!=null&&id.matches("[A-Za-z0-9_-]{1,128}")&&!id.regionMatches(true,0,"GGP_",0,4);
    }
    public static boolean confirmedPartner(String requestedId,CatalogItem item){
        if(!exactId(requestedId)||item==null||!requestedId.equals(item.id)||!Boolean.TRUE.equals(item.isPartner)
                ||item.venderId==null||item.venderId.isBlank()||!"active".equals(item.status)||!"partner".equals(item.source)||!item.canBook())return false;
        if(item.catalogStatus!=null&&!java.util.List.of("verified","bookable","published","active").contains(item.catalogStatus))return false;
        if("unconfirmed".equalsIgnoreCase(item.priceStatus))return false;
        if(item.isLodging())return item.currentData!=null&&item.currentData.roomList().stream().anyMatch(r->r!=null&&r.bookable()&&r.nightlyPrice()>0);
        return "attraction".equals(item.type)&&item.getPriceValue()>0;
    }
}