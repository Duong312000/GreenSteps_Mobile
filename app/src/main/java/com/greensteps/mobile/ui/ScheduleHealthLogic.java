package com.greensteps.mobile.ui;

import java.util.*;

/** Read-only facts and separately labeled heuristic timing proposals. */
final class ScheduleHealthLogic {
    enum Kind { OVERLAP, SIMULTANEOUS_UNKNOWN, TIME_MISSING, TIME_INVALID, DURATION_MISSING, DURATION_INVALID, DAY_OVERFLOW, LOCATION_MISSING, PROTECTED }
    enum Block { NONE, EMPTY, INVALID_TIME, INVALID_DURATION, INVALID_LOCATION, INVALID_ID, PROTECTED, OVERFLOW }
    record Stop(String id,int day,String title,String time,String duration,String end,boolean located,boolean locked,int estimatedGapAfter,int estimatedDwell) {}
    record Finding(Kind kind,Stop first,Stop second) {}
    record Change(String id,int day,String title,String before,String after) {}
    record Audit(List<Finding> findings,List<Change> changes,Block block) {}
    private record Span(int start,int end,Kind issue) {}

    private static boolean blank(String s){return s==null||com.greensteps.mobile.util.CompatText.isBlank(s);}
    static int clock(String s){
        if(blank(s)||!s.trim().matches("[0-9]{1,2}:[0-9]{2}"))return -1;
        String[] parts=s.trim().split(":");int h=Integer.parseInt(parts[0]),m=Integer.parseInt(parts[1]);
        return h<24&&m<60?h*60+m:-1;
    }
    private static String label(int min){return String.format(Locale.ROOT,"%02d:%02d",min/60,min%60);}
    private static Span span(Stop stop){
        int start=clock(stop.time());if(start<0)return new Span(-1,-1,blank(stop.time())?Kind.TIME_MISSING:Kind.TIME_INVALID);
        Integer until=null;
        if(!blank(stop.duration())){
            try {var value=new java.math.BigDecimal(stop.duration().trim());int duration=value.intValueExact();
                if(duration<=0)return new Span(start,-1,Kind.DURATION_INVALID);
                if(duration>1440-start)return new Span(start,-1,Kind.DAY_OVERFLOW);
                until=start+duration;
            }catch(RuntimeException e){return new Span(start,-1,Kind.DURATION_INVALID);}
        }
        if(!blank(stop.end())){
            int value=clock(stop.end());
            if(value<0||value<=start||until!=null&&until!=value)return new Span(start,-1,Kind.DURATION_INVALID);
            until=value;
        }
        return until==null?new Span(start,-1,Kind.DURATION_MISSING):new Span(start,until,null);
    }
    static int knownEnd(Stop stop){Span value=span(stop);return value.issue()==null?value.end():-1;}
    static Audit audit(List<Stop> stops,int selectedDay){
        List<Finding> facts=new ArrayList<>();List<Change> changes=new ArrayList<>();
        Map<Integer,List<Stop>> byDay=new LinkedHashMap<>();
        if(stops!=null)for(Stop s:stops)if(s!=null&&(selectedDay==0||selectedDay==s.day()))byDay.computeIfAbsent(s.day(),d->new ArrayList<>()).add(s);
        Block block=byDay.isEmpty()?Block.EMPTY:Block.NONE;Set<String> ids=new HashSet<>();
        for(var day:byDay.values()){
            List<Span> times=new ArrayList<>();
            for(Stop s:day){
                Span t=span(s);times.add(t);if(t.issue()!=null)facts.add(new Finding(t.issue(),s,null));
                if(!s.located())facts.add(new Finding(Kind.LOCATION_MISSING,s,null));
                if(s.locked())facts.add(new Finding(Kind.PROTECTED,s,null));
                if(blank(s.id())||!ids.add(s.id())||s.day()<1)block=Block.INVALID_ID;
                else if(block==Block.NONE){
                    if(t.start()<0)block=Block.INVALID_TIME;
                    else if(t.issue()==Kind.DAY_OVERFLOW)block=Block.OVERFLOW;
                    else if(t.issue()==Kind.DURATION_INVALID)block=Block.INVALID_DURATION;
                    else if(!s.located())block=Block.INVALID_LOCATION;
                }
            }
            for(int i=0;i<day.size();i++)for(int j=i+1;j<day.size();j++){
                Span a=times.get(i),b=times.get(j);
                if(a.start()<0||b.start()<0)continue;
                if(a.end()>a.start()&&b.end()>b.start()&&Math.max(a.start(),b.start())<Math.min(a.end(),b.end()))
                    facts.add(new Finding(Kind.OVERLAP,day.get(i),day.get(j)));
                else if(a.start()==b.start()&&(a.end()<0||b.end()<0))
                    facts.add(new Finding(Kind.SIMULTANEOUS_UNKNOWN,day.get(i),day.get(j)));
            }
            if(block!=Block.NONE)continue;
            int beforeDay=changes.size(),prior=-1;
            for(int n=0;n<day.size();n++){
                Stop s=day.get(n);Span t=times.get(n);int proposed=t.start();
                if(n>0){
                    Stop p=day.get(n-1);Span pt=times.get(n-1);
                    int known=pt.end()<0?0:pt.end()-pt.start();
                    int gap=Math.max(known,Math.max(1,p.estimatedGapAfter()-p.estimatedDwell()+Math.max(known,p.estimatedDwell())));
                    if(gap>=1440||prior+gap>=1440){block=Block.OVERFLOW;break;}
                    proposed=Math.max(proposed,prior+gap);
                }
                if(proposed>1440-(t.end()>0?t.end()-t.start():Math.max(1,s.estimatedDwell()))){block=Block.OVERFLOW;break;}
                if(proposed!=t.start()){
                    if(s.locked()){block=Block.PROTECTED;break;}
                    changes.add(new Change(s.id(),s.day(),s.title(),s.time(),label(proposed)));
                }
                prior=proposed;
            }
            // A heuristic cannot guarantee a protected appointment when an intervening duration is unknown.
            if(changes.size()>beforeDay&&day.stream().anyMatch(Stop::locked)&&times.stream().anyMatch(t->t.end()<0))block=Block.PROTECTED;
        }
        return new Audit(com.greensteps.mobile.util.CompatCollections.immutableList(facts),block==Block.NONE?com.greensteps.mobile.util.CompatCollections.immutableList(changes):java.util.Collections.emptyList(),block);
    }
}