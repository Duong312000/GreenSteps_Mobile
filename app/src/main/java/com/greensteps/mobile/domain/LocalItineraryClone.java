package com.greensteps.mobile.domain;

import com.google.gson.JsonElement;
import com.greensteps.mobile.data.local.TripStopIdentity;
import com.greensteps.mobile.data.model.FullApiModels.SaveItineraryRequest;
import java.net.URI;
import java.util.*;

/** Deep, allowlisted copy of planned itinerary data. No booking or attached workspace identity is carried over. */
public final class LocalItineraryClone {
    public static final int MAX_DAYS=60,MAX_STOPS=1000,MAX_PER_DAY=100;
    private static final String SUFFIX=" (B\u1ea3n sao)";
    private LocalItineraryClone(){}
    public static final class Result {
        public final SaveItineraryRequest draft;
        public final int stopCount;
        public final boolean hasDates;
        Result(SaveItineraryRequest draft,int count,boolean dates){this.draft=draft;stopCount=count;hasDates=dates;}
    }
    private static IllegalArgumentException invalid(){return new IllegalArgumentException("INVALID_CLONE_SOURCE");}
    private static Object primitive(Object value){
        if(value instanceof JsonElement){
            JsonElement j=(JsonElement)value;if(j.isJsonNull()||!j.isJsonPrimitive())return null;
            if(j.getAsJsonPrimitive().isBoolean())return j.getAsBoolean();
            if(j.getAsJsonPrimitive().isNumber())return j.getAsNumber();
            return j.getAsString();
        }
        return value instanceof String||value instanceof Number||value instanceof Boolean?value:null;
    }
    private static String text(Object value,int max){
        Object p=primitive(value);if(p==null)return null;if(!(p instanceof String))throw invalid();
        String s=(String)p;if(s.length()>max)throw invalid();
        for(int i=0;i<s.length();){int cp=s.codePointAt(i);i+=Character.charCount(cp);
            if(Character.isISOControl(cp)&&cp!='\n'&&cp!='\t')throw invalid();
        }
        return s;
    }
    private static String optionalText(Object value,int max){
        try{return text(value,max);}catch(IllegalArgumentException e){return null;}
    }
    private static double number(Object value,double max){
        Object p=primitive(value);if(!(p instanceof Number)&&!(p instanceof String))throw invalid();
        double d;try{d=p instanceof Number?((Number)p).doubleValue():Double.parseDouble((String)p);}catch(NumberFormatException e){throw invalid();}
        if(!Double.isFinite(d)||d<0||d>max)throw invalid();return d;
    }
    private static Double coordinate(Object value,double bound){
        Object p=primitive(value);if(!(p instanceof Number)&&!(p instanceof String))return null;
        try{double d=p instanceof Number?((Number)p).doubleValue():Double.parseDouble((String)p);return Double.isFinite(d)&&Math.abs(d)<=bound?d:null;}catch(NumberFormatException e){return null;}
    }
    private static boolean date(String s){
        if(s==null||s.isEmpty())return true;
        if(!s.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))return false;
        int y=Integer.parseInt(s.substring(0,4)),m=Integer.parseInt(s.substring(5,7)),d=Integer.parseInt(s.substring(8,10));
        if(y<1900||m<1||m>12||d<1)return false;boolean leap=y%4==0&&(y%100!=0||y%400==0);
        int[] lengths={31,leap?29:28,31,30,31,30,31,31,30,31,30,31};return d<=lengths[m-1];
    }
    private static void copyText(Map<String,Object> source,Map<String,Object> dest,String key,int cap,boolean requiredShape){
        if(!source.containsKey(key)||source.get(key)==null)return;
        String value=requiredShape?text(source.get(key),cap):optionalText(source.get(key),cap);
        if(value!=null)dest.put(key,value);
    }
    private static void catalogRef(Map<String,Object> source,Map<String,Object> dest,String key){
        String value=optionalText(source.get(key),256);
        if(value!=null&&value.matches("[A-Za-z0-9_-]{1,256}"))dest.put(key,value);
    }
    private static void flag(Map<String,Object> source,Map<String,Object> dest,String key){
        Object value=primitive(source.get(key));
        if(value instanceof Boolean)dest.put(key,value);
        else if("true".equalsIgnoreCase(String.valueOf(value))||"false".equalsIgnoreCase(String.valueOf(value)))dest.put(key,Boolean.parseBoolean(String.valueOf(value)));
    }
    private static String image(Object raw){
        String s=optionalText(raw,2048);if(s==null||s.isEmpty()||s.contains("\\")||s.contains(".."))return null;
        if(s.startsWith("image/")||s.startsWith("/image/")||s.startsWith("uploads/")||s.startsWith("/uploads/"))return s;
        try{URI uri=new URI(s);if("https".equalsIgnoreCase(uri.getScheme())&&uri.getHost()!=null&&uri.getUserInfo()==null&&uri.getFragment()==null)return s;}catch(Exception ignored){}
        return null;
    }
    private static void collectPhotos(Object raw,List<String> out,int depth){
        if(raw==null||depth>3||out.size()>=6)return;
        String direct=image(raw);if(direct!=null){if(!out.contains(direct))out.add(direct);return;}
        if(raw instanceof JsonElement){JsonElement j=(JsonElement)raw;
            if(j.isJsonArray())for(JsonElement e:j.getAsJsonArray())collectPhotos(e,out,depth+1);
            else if(j.isJsonObject())for(String k:new String[]{"url","image_url","imageUrl","src","img","photoUrl"})collectPhotos(j.getAsJsonObject().get(k),out,depth+1);
        }else if(raw instanceof Collection)for(Object value:(Collection<?>)raw)collectPhotos(value,out,depth+1);
        else if(raw instanceof Map)for(String k:new String[]{"url","image_url","imageUrl","src","img","photoUrl"})collectPhotos(((Map<?,?>)raw).get(k),out,depth+1);
    }
    private static Object mapValue(Object raw,String key){
        if(raw instanceof Map)return ((Map<?,?>)raw).get(key);
        if(raw instanceof JsonElement&&((JsonElement)raw).isJsonObject())return ((JsonElement)raw).getAsJsonObject().get(key);
        return null;
    }
    private static String plannedTime(Object value,boolean keepDates){
        String s=optionalText(value,64);
        if(s!=null&&!keepDates&&s.matches(".*[0-9]{4}-[0-9]{2}-[0-9]{2}.*"))return null;
        return s;
    }
    private static void plannedTimeWindow(Map<String,Object> row,Map<String,Object> copy,String name,boolean keepDates){
        Object source=row.get(name);String scalar=plannedTime(source,keepDates);
        if(scalar!=null){copy.put(name,scalar);return;}
        Map<String,Object> fields=new LinkedHashMap<>();
        for(String key:new String[]{"start","end","from","to","earliest","latest","startTime","endTime"}){
            String value=plannedTime(mapValue(source,key),keepDates);if(value!=null)fields.put(key,value);
        }
        if(!fields.isEmpty())copy.put(name,fields);
        else{
            java.util.List<?> list=source instanceof java.util.List?(java.util.List<?>)source:null;
            if(source instanceof JsonElement&&((JsonElement)source).isJsonArray()){
                java.util.List<Object> extracted=new ArrayList<>();for(JsonElement e:((JsonElement)source).getAsJsonArray())extracted.add(e);list=extracted;
            }
            if(list!=null&&list.size()==2){String a=plannedTime(list.get(0),keepDates),b=plannedTime(list.get(1),keepDates);if(a!=null&&b!=null)copy.put(name,Arrays.asList(a,b));}
        }
    }
    private static String copiedName(String source){
        String name=text(source,512);if(name==null||name.trim().isEmpty())throw invalid();
        int max=160-SUFFIX.length();if(name.length()>max){int end=max;if(Character.isHighSurrogate(name.charAt(end-1)))end--;name=name.substring(0,end).trim();}
        if(name.isEmpty())throw invalid();return name+SUFFIX;
    }
    public static Result create(SaveItineraryRequest source,String id,boolean keepDates){
        if(source==null||source.id==null||id==null||id.equals(source.id)||!id.matches("iti_[A-Za-z0-9_-]{1,150}"))throw invalid();
        String name=copiedName(source.name),destination=text(source.destination,512);
        int days=Math.max(source.days,source.daysData==null?0:source.daysData.size());
        if(days<1||days>MAX_DAYS)throw invalid();
        if(!date(source.startDate)||!date(source.endDate)||(source.startDate!=null&&!source.startDate.isEmpty()&&source.endDate!=null&&!source.endDate.isEmpty()&&source.startDate.compareTo(source.endDate)>0))throw invalid();
        boolean hasDates=(source.startDate!=null&&!source.startDate.isEmpty())||(source.endDate!=null&&!source.endDate.isEmpty());
        double totalCost=number(source.totalCost,1e12),totalCarbon=number(source.totalCarbon,1e9);
        Set<String> used=new HashSet<>();if(source.daysData!=null)for(List<Map<String,Object>> day:source.daysData)if(day!=null)for(Map<String,Object> row:day)if(row!=null){
            String old=TripStopIdentity.canonical(row.get("stopId"));if(old==null)old=TripStopIdentity.canonical(row.get("stop_id"));if(old!=null)used.add(old);
        }
        int count=0;List<List<Map<String,Object>>> all=new ArrayList<>();
        for(int d=0;d<days;d++){
            List<Map<String,Object>> day=new ArrayList<>();all.add(day);
            List<Map<String,Object>> original=source.daysData!=null&&d<source.daysData.size()?source.daysData.get(d):null;
            if(original==null)continue;if(original.size()>MAX_PER_DAY||count+original.size()>MAX_STOPS)throw invalid();
            for(Map<String,Object> row:original){
                if(row==null)throw invalid();
                String title=text(row.get("name"),512);if(title==null||title.trim().isEmpty())title=text(row.get("title"),512);
                if(title==null||title.trim().isEmpty())throw invalid();
                Map<String,Object> next=new LinkedHashMap<>();String stop;do{stop=TripStopIdentity.newId();}while(!used.add(stop));
                next.put("stopId",stop);next.put("name",title);next.put("title",title);next.put("day",d+1);
                String time=text(row.get("time"),32);next.put("time",time==null?"":time);
                if(row.get("cost")!=null)next.put("cost",number(row.get("cost"),1e9));
                if(row.get("carbon")!=null)next.put("carbon",number(row.get("carbon"),1e6));
                for(String k:new String[]{"note","description"})copyText(row,next,k,4000,true);
                for(String k:new String[]{"address","destination","location"})copyText(row,next,k,1000,false);
                for(String k:new String[]{"type","icon","provider","source"})copyText(row,next,k,256,false);
                for(String k:new String[]{"serviceId","service_id","greenServiceId","placeId","place_id"})catalogRef(row,next,k);
                // is_shared is an estimate-per-group flag, not a collaboration member or permission.
                for(String k:new String[]{"is_shared","isShared","is_partner","isPartner","verified","isFixed","timeLocked","time_locked","appointment"})flag(row,next,k);
                for(String k:new String[]{"fixedTime","fixed_time","appointmentTime","appointment_time","time_window_start","time_window_end","fixedStart","fixedEnd","earliestTime","latestTime"}){
                    Object scalar=primitive(row.get(k));if(scalar instanceof Boolean)next.put(k,scalar);else {String value=plannedTime(row.get(k),keepDates);if(value!=null)next.put(k,value);}
                }
                for(String k:new String[]{"timeWindow","time_window"})plannedTimeWindow(row,next,k,keepDates);
                if(keepDates)for(String k:new String[]{"startAt","endAt"}){
                    String timeValue=optionalText(row.get(k),64);
                    if(timeValue!=null&&timeValue.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}[T ][0-9]{2}:[0-9]{2}(:[0-9]{2})?"))next.put(k,timeValue);
                }
                for(String k:new String[]{"durationMinutes","durationMin","duration_minutes","duration_min","dwellMinutes","dwell_minutes","stayMinutes","stay_minutes","rating","reviews"}){
                    if(primitive(row.get(k))!=null)try{next.put(k,number(row.get(k),1e6));}catch(IllegalArgumentException ignored){}
                }
                Double lat=coordinate(row.get("lat"),90),lng=coordinate(row.get("lng"),180);if(lat!=null&&lng!=null){next.put("lat",lat);next.put("lng",lng);}
                for(String k:new String[]{"img","image","image_url","imageUrl","photoUrl","photo_url","thumbnail"}){
                    String value=image(row.get(k));if(value!=null)next.put(k,value);
                }
                List<String> photos=new ArrayList<>();for(String k:new String[]{"photos","images","gallery"})collectPhotos(row.get(k),photos,0);
                if(!photos.isEmpty())next.put("photos",photos);
                day.add(next);count++;
            }
        }
        SaveItineraryRequest draft=new SaveItineraryRequest(id,name,destination,days,totalCost,totalCarbon,all);
        draft.imageUrl=image(source.imageUrl);
        if(keepDates){draft.startDate=source.startDate;draft.endDate=source.endDate;}
        // baseRevision and opId are deliberately absent on this new local draft.
        return new Result(draft,count,hasDates);
    }
}
