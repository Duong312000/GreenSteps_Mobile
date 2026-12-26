package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.FullApiModels;
import java.util.*;
/** Independent food stop, like web pending-food handoff; never a paid partner service. */
final class FoodDraftEntry {
    static boolean append(FullApiModels.SaveItineraryRequest draft,int day,FullApiModels.FoodPlaceItem food) {
        if(draft==null || food==null || food.id==null || day<1 || day>draft.days || draft.daysData==null || day>draft.daysData.size()) return false;
        List<Map<String,Object>> list=draft.daysData.get(day-1);
        if(list==null) { list=new ArrayList<>();draft.daysData.set(day-1,list); }
        for(var stop:list) if(food.id.equals(stop.get("foodId")) || food.getDisplayName().equals(stop.get("title"))) return false;
        double cost=food.priceMin!=null && Double.isFinite(food.priceMin)?Math.max(0,food.priceMin):0;
        Map<String,Object> entry=new LinkedHashMap<>();
        entry.put("foodId",food.id);entry.put("title",food.getDisplayName());entry.put("name",food.getDisplayName());entry.put("day",day);
        entry.put("time","12:00");entry.put("address",food.address);entry.put("type","dining");entry.put("isPartner",false);entry.put("is_partner",false);
        entry.put("cost",cost);entry.put("carbon",0);entry.put("img",food.getDisplayImage());
        list.add(entry); draft.totalCost+=cost; return true;
    }
}
