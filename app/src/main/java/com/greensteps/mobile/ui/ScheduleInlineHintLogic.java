package com.greensteps.mobile.ui;

import java.util.*;

/** One passive factual hint for the selected itinerary day. No mutation or routing. */
final class ScheduleInlineHintLogic {
    enum Kind { CHECK_HOURS, GAP }
    record Hint(Kind kind,String key,String first,String second,int minutes){}
    static Hint choose(List<ScheduleHealthLogic.Stop> rows,int day,boolean editable){
        if(day<=0||rows==null)return null;
        List<ScheduleHealthLogic.Stop> selected=new ArrayList<>();for(var row:rows)if(row!=null&&row.day()==day)selected.add(row);
        if(selected.size()<2||selected.size()>100)return null;
        var facts=ScheduleHealthLogic.audit(selected,day).findings();
        for(var fact:facts)if(fact.kind()==ScheduleHealthLogic.Kind.OVERLAP){
            return new Hint(Kind.CHECK_HOURS,key(day,"overlap",fact.first(),fact.second()),fact.first().title(),fact.second().title(),0);
        }
        for(int n=1;n<selected.size();n++){
            var a=selected.get(n-1);var b=selected.get(n);int start=ScheduleHealthLogic.clock(a.time()),next=ScheduleHealthLogic.clock(b.time());
            if(start>=0&&next>=0&&next<start)return new Hint(Kind.CHECK_HOURS,key(day,"order",a,b),a.title(),b.title(),0);
        }
        if(!editable)return null;
        // A known end and the next actual start are required. Travel time is not assumed.
        Hint best=null;
        for(int n=1;n<selected.size();n++){
            var a=selected.get(n-1);var b=selected.get(n);
            if(a.locked()||b.locked()||!a.located()||!b.located())continue;
            int end=ScheduleHealthLogic.knownEnd(a),next=ScheduleHealthLogic.clock(b.time());
            if(end<0||next<0||next-end<120)continue;
            int gap=next-end;
            if(best==null||gap>best.minutes())best=new Hint(Kind.GAP,key(day,"gap",a,b),a.title(),b.title(),gap);
        }
        return best;
    }
    private static String key(int day,String kind,ScheduleHealthLogic.Stop a,ScheduleHealthLogic.Stop b){
        return day+"|"+kind+"|"+a.id()+"|"+a.title()+"|"+a.time()+"|"+a.duration()+"|"+a.end()+"|"+b.id()+"|"+b.title()+"|"+b.time()+"|"+b.duration()+"|"+b.end();
    }
}