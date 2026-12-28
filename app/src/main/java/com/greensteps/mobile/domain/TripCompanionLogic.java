package com.greensteps.mobile.domain;

import java.util.*;
import com.greensteps.mobile.util.CompatText;

/** Minimal user-approved trip context; local progress and late rules use no GPS or network. */
public final class TripCompanionLogic {
    public enum Hint { NO_DETAIL, EMPTY_DAY, FINISHED, ALL_DONE, NEXT, ARRIVED, LATE, UNDATED, PROGRESS_UNAVAILABLE }
    public record Stop(String name,String time,String status) {}
    public record Snapshot(String destination,String phase,int selectedDay,Integer currentDay,String currentLocalTime,List<List<Stop>> days,
                           boolean attachable,String blockedReason,Hint hint,String nextName,String nextTime,int lateMinutes) {
        /** A ticking clock is not a trip-data change. A new date/day or progress status is. */
        public boolean sameData(Snapshot other){
            return other!=null&&Objects.equals(destination,other.destination)&&Objects.equals(phase,other.phase)&&selectedDay==other.selectedDay&&
                Objects.equals(currentDay,other.currentDay)&&Objects.equals(days,other.days)&&attachable==other.attachable;
        }
        public Map<String,Object> payload(){
            if(!attachable)return null;
            Map<String,Object> out=new LinkedHashMap<>();out.put("consent",true);out.put("destination",destination);out.put("phase",phase);out.put("selectedDay",selectedDay);
            if(currentDay!=null&&currentLocalTime!=null){out.put("currentDay",currentDay);out.put("currentLocalTime",currentLocalTime);}
            List<List<Map<String,Object>>> list=new ArrayList<>();
            for(List<Stop> day:days){
                List<Map<String,Object>> rows=new ArrayList<>();for(Stop s:day){Map<String,Object> row=new LinkedHashMap<>();row.put("name",s.name());if(s.time()!=null)row.put("time",s.time());row.put("status",s.status());rows.add(row);}list.add(rows);
            }
            out.put("days",list);return out;
        }
    }
    private TripCompanionLogic(){}
    private static String normalizedClock(String raw){int min=TripTodayLogic.minutes(raw);return min<0?null:String.format(Locale.ROOT,"%02d:%02d",min/60,min%60);}
    private static String clean(String value){return value==null?"":value.trim().replaceAll("[\\p{Cntrl}]"," ");}
    private static String status(TripTodayLogic.VisitRow row,TripTodayLogic.Progress progress,boolean progressKnown){
        return !progressKnown||!row.trackable()?"unknown":TripTodayLogic.entry(progress,row.visit().id()).status.name().toLowerCase(Locale.ROOT);
    }
    public static Snapshot snapshot(String destination,String start,String end,int declared,List<TripTodayLogic.Visit> visits,TripTodayLogic.Progress progress,boolean detail,boolean progressKnown,int selected,long now){
        List<TripTodayLogic.Visit> safe=visits==null?Collections.emptyList():visits;
        var window=TripTodayLogic.window(start,end,declared,safe,now);int day=selected>=1&&selected<=window.days()?selected:window.recommendedDay();
        Integer today=window.relation()==TripTodayLogic.Relative.TODAY?window.recommendedDay():null;
        Calendar clock=Calendar.getInstance(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));clock.setTimeInMillis(now);int current=clock.get(Calendar.HOUR_OF_DAY)*60+clock.get(Calendar.MINUTE);
        String time=today==null?null:String.format(Locale.ROOT,"%02d:%02d",current/60,current%60);
        String phase=progressKnown&&progress!=null&&progress.finishedAt>0?"finished":today!=null||progressKnown&&progress!=null&&progress.startedAt>0?"traveling":"planning";
        List<List<Stop>> days=new ArrayList<>();String reason=null;
        if(!detail)reason="NO_DETAIL";else if(!progressKnown)reason="PROGRESS_UNAVAILABLE";else if(window.days()>14)reason="DAY_LIMIT";
        String dest=clean(destination);if(CompatText.isBlank(dest)||dest.length()>100)reason="DESTINATION";
        for(int d=1;d<=Math.min(14,window.days());d++){
            List<Stop> rows=new ArrayList<>();
            for(var row:TripTodayLogic.rows(safe,d)){
                String name=clean(row.visit().name());if(CompatText.isBlank(name)||name.length()>140)reason="NAME_LIMIT";
                rows.add(new Stop(name,normalizedClock(row.visit().time()),status(row,progress,progressKnown)));
            }
            if(rows.size()>12)reason="STOP_LIMIT";days.add(Collections.unmodifiableList(rows));
        }
        for(var visit:safe)if(visit!=null&&(visit.day()<1||visit.day()>window.days()))reason="INVALID_DAY";
        var rows=TripTodayLogic.rows(safe,day);var next=progressKnown?TripTodayLogic.next(rows,progress):null;Hint hint;String nextName=null,nextTime=null;int late=0;
        if(!detail)hint=Hint.NO_DETAIL;else if(!progressKnown)hint=Hint.PROGRESS_UNAVAILABLE;else if("finished".equals(phase))hint=Hint.FINISHED;else if(rows.isEmpty())hint=Hint.EMPTY_DAY;else if(next==null)hint=Hint.ALL_DONE;
        else {
            nextName=clean(next.visit().name());nextTime=normalizedClock(next.visit().time());
            String state=status(next,progress,progressKnown);
            if("arrived".equals(state))hint=Hint.ARRIVED;
            else if("pending".equals(state)&&today!=null&&today==day&&nextTime!=null&&current-TripTodayLogic.minutes(nextTime)>=10){
                hint=Hint.LATE;late=current-TripTodayLogic.minutes(nextTime);
            }else if(today==null)hint=Hint.UNDATED;else hint=Hint.NEXT;
        }
        return new Snapshot(dest,phase,day,today,time,Collections.unmodifiableList(days),reason==null,reason,hint,nextName,nextTime,late);
    }
}