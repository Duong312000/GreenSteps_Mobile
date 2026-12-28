package com.greensteps.mobile.data.local;

import com.greensteps.mobile.data.model.FullApiModels;
import java.util.*;

/** Stops are identified by an itinerary-scoped ID, not position, time or service ID. */
public final class TripStopIdentity {
    private TripStopIdentity(){}
    public static boolean valid(String id){return id!=null&&id.matches("[A-Za-z0-9_-]{1,128}");}
    public static String newId(){return "stop_"+UUID.randomUUID();}
    /** Editor metadata and Gson maps can represent the same string as a JsonPrimitive. */
    public static String canonical(Object value){
        String id=value instanceof String?(String)value:value instanceof com.google.gson.JsonPrimitive&&((com.google.gson.JsonPrimitive)value).isString()?((com.google.gson.JsonPrimitive)value).getAsString():null;
        return valid(id)?id:null;
    }
    public static boolean ensure(FullApiModels.SaveItineraryRequest draft){
        if(draft==null||draft.daysData==null)return false;
        Set<String> used=new HashSet<>();
        List<List<Map<String,Object>>> days=new ArrayList<>();
        boolean changed=false;
        for(List<Map<String,Object>> day:draft.daysData){
            if(day==null){days.add(null);continue;}
            List<Map<String,Object>> rows=new ArrayList<>();
            for(Map<String,Object> row:day){
                if(row==null){rows.add(null);continue;}
                Object raw=row.get("stopId");String id=canonical(raw);
                if(id==null)id=canonical(row.get("stop_id"));
                if(!valid(id)||!used.add(id)){
                    do{id=newId();}while(!used.add(id));
                    Map<String,Object> copy=new LinkedHashMap<>(row);copy.put("stopId",id);rows.add(copy);changed=true;
                }else if(!(raw instanceof String)||!id.equals(raw)){Map<String,Object> copy=new LinkedHashMap<>(row);copy.put("stopId",id);rows.add(copy);changed=true;}else rows.add(row);
            }
            days.add(rows);
        }
        if(changed)draft.daysData=days;
        return changed;
    }
}