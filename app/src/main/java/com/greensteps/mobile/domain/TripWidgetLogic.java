package com.greensteps.mobile.domain;

import java.util.*;
import com.greensteps.mobile.domain.TripTodayLogic.*;

/** Deliberately redacted public-home-screen projection: no trip or stop names, notes or addresses. */
public final class TripWidgetLogic {
    private TripWidgetLogic(){}
    public enum Kind { TIMED, IN_PROGRESS, OVERDUE, FINISHED, NO_TIME, UNDATED, INVALID, PAST, UNAVAILABLE, SELECT }
    public record Snapshot(Kind kind,long targetAt,long updatedAt){}
    public static Snapshot project(String from,String to,int days,List<Visit> stops,Progress progress,long now,boolean readable){
        if(!readable||progress==null)return new Snapshot(Kind.UNAVAILABLE,0,now);
        Window w=TripTodayLogic.window(from,to,days,stops,now);
        if(w.relation()==Relative.INVALID)return new Snapshot(Kind.INVALID,0,now);
        if(w.relation()==Relative.UNDATED)return new Snapshot(Kind.UNDATED,0,now);
        if(progress.finishedAt>0)return new Snapshot(Kind.FINISHED,0,now);
        if(w.relation()==Relative.AFTER)return new Snapshot(Kind.PAST,0,now);
        long next=Long.MAX_VALUE;boolean overdue=false,arrived=false;
        Map<String,Integer> counts=new HashMap<>();if(stops!=null)for(Visit v:stops)if(v!=null&&v.id()!=null&&!com.greensteps.mobile.util.CompatText.isBlank(v.id())&&v.id().length()<=512)counts.merge(v.id(),1,Integer::sum);
        if(stops!=null)for(Visit visit:stops){
            if(visit==null)continue;int day=visit.day();Long midnight=TripTodayLogic.dayDate(w,day);if(midnight==null)continue;
            Status status=visit.id()!=null&&counts.getOrDefault(visit.id(),0)==1?TripTodayLogic.entry(progress,visit.id()).status:Status.PENDING;
            if(status==Status.COMPLETED||status==Status.SKIPPED)continue;
            if(status==Status.ARRIVED){arrived=true;continue;}
            int minutes=TripTodayLogic.minutes(visit.time());if(minutes<0)continue;
            long target=midnight+minutes*60000L;
            if(target>=now)next=Math.min(next,target);
            else if(day==w.recommendedDay()&&w.relation()==Relative.TODAY)overdue=true;
        }
        if(arrived)return new Snapshot(Kind.IN_PROGRESS,0,now);
        if(overdue)return new Snapshot(Kind.OVERDUE,0,now);
        if(next!=Long.MAX_VALUE)return new Snapshot(Kind.TIMED,next,now);
        return new Snapshot(Kind.NO_TIME,0,now);
    }
}
