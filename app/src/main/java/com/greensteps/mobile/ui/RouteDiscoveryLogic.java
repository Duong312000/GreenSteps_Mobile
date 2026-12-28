package com.greensteps.mobile.ui;

import java.util.*;

/** Rank only actual candidate locations using straight-line insertion estimates. */
final class RouteDiscoveryLogic {
    enum Mode {
        DRIVE(35), MOTORBIKE(30), WALK(4);
        final int kmh;Mode(int kmh){this.kmh=kmh;}
    }
    record Anchor(String stopId,String placeId,String serviceId,String title,Double lat,Double lng,String time,boolean locked) {}
    record Candidate<T>(T value,String placeId,String serviceId,String title,String address,Double lat,Double lng,Set<MapResultsLogic.Category> categories,Double indicativePrice) {}
    record Filters(MapResultsLogic.Category interest,double detourKm,int extraMinutes,double maxPrice,boolean includeUnknown,Mode mode) {}
    record Match<T>(Candidate<T> candidate,int afterIndex,double detourKm,int extraMinutes,boolean protectedLeg,boolean orderedTimes) {}
    static boolean validRoute(List<Anchor> points){
        return points!=null&&points.size()>=2&&points.size()<=100&&points.stream().allMatch(a->a!=null&&MapResultsLogic.coordinates(a.lat(),a.lng()));
    }
    private static double distance(double a,double b,double c,double d){return MapResultsLogic.distance(new MapResultsLogic.Origin(a,b,""),c,d);}
    private static boolean identity(String x,String y){return x!=null&&y!=null&&!x.isEmpty()&&x.equals(y);}
    private static boolean sameNamedLocation(String x,Double a,Double b,String y,Double c,Double d){
        String name=MapResultsLogic.fold(x);return !name.isEmpty()&&name.equals(MapResultsLogic.fold(y))&&MapResultsLogic.coordinates(a,b)&&MapResultsLogic.coordinates(c,d)&&distance(a,b,c,d)<=.05;
    }
    private static <T> boolean present(Candidate<T> c,List<Anchor> route){
        for(Anchor a:route)if(identity(c.placeId(),a.placeId())||identity(c.serviceId(),a.serviceId())||sameNamedLocation(c.title(),c.lat(),c.lng(),a.title(),a.lat(),a.lng()))return true;
        return false;
    }
    private static <T> boolean duplicate(Candidate<T> c,List<Candidate<T>> prior){
        for(Candidate<T> p:prior)if(identity(c.placeId(),p.placeId())||identity(c.serviceId(),p.serviceId())||sameNamedLocation(c.title(),c.lat(),c.lng(),p.title(),p.lat(),p.lng()))return true;
        return false;
    }
    static EnumSet<MapResultsLogic.Category> catalogCategories(String type,boolean lodging){
        if(lodging)return EnumSet.of(MapResultsLogic.Category.LODGING);
        String key=MapResultsLogic.fold(type).replace('\u0111','d').replace(' ','_');
        switch(key){
            case "attraction":case "experience":case "activity":case "tourist_attraction":case "tham_quan":return EnumSet.of(MapResultsLogic.Category.ATTRACTION);
            case "food":case "dining":case "restaurant":case "cafe":case "am_thuc":return EnumSet.of(MapResultsLogic.Category.FOOD);
            case "stay":case "hotel":case "lodging":case "accommodation":case "luu_tru":return EnumSet.of(MapResultsLogic.Category.LODGING);
            case "transport":case "transfer":case "di_chuyen":return EnumSet.of(MapResultsLogic.Category.TRANSPORT);
            case "shopping":case "shop":case "mua_sam":return EnumSet.of(MapResultsLogic.Category.SHOPPING);
            default:return MapResultsLogic.categories(Collections.singletonList(type));
        }
    }
    static boolean knownPrice(Double value){return value!=null&&Double.isFinite(value)&&value>0;}
    static <T> List<Match<T>> rank(List<Anchor> route,List<Candidate<T>> candidates,Filters filters){
        List<Match<T>> ranked=new ArrayList<>();
        if(!validRoute(route)||candidates==null||filters==null||filters.mode()==null||!Double.isFinite(filters.detourKm())||filters.detourKm()<0||filters.extraMinutes()<0||!Double.isFinite(filters.maxPrice())||filters.maxPrice()<0)return ranked;
        List<Candidate<T>> unique=new ArrayList<>();
        // A catalog row with an actual indicative price wins over a duplicate unpriced map result.
        List<Candidate<T>> input=new ArrayList<>(candidates);
        input.sort(Comparator.comparingInt(c->c!=null&&knownPrice(c.indicativePrice())?0:1));
        for(Candidate<T> c:input){
            if(Thread.currentThread().isInterrupted())return Collections.emptyList();
            if(c==null||c.value()==null||!MapResultsLogic.coordinates(c.lat(),c.lng())||present(c,route)||duplicate(c,unique))continue;
            unique.add(c);
            if(filters.interest()!=null&&(c.categories()==null||!c.categories().contains(filters.interest())))continue;
            boolean priceKnown=knownPrice(c.indicativePrice());
            if(!priceKnown&&!filters.includeUnknown()||priceKnown&&filters.maxPrice()>0&&c.indicativePrice()>filters.maxPrice())continue;
            double best=Double.POSITIVE_INFINITY;int index=-1;
            for(int i=0;i<route.size()-1;i++){
                Anchor a=route.get(i),b=route.get(i+1);
                double delta=Math.max(0,distance(a.lat(),a.lng(),c.lat(),c.lng())+distance(c.lat(),c.lng(),b.lat(),b.lng())-distance(a.lat(),a.lng(),b.lat(),b.lng()));
                if(delta<best-1e-7){best=delta;index=i;}
            }
            if(index<0||!Double.isFinite(best)||best>filters.detourKm()+1e-6)continue;
            int minutes=(int)Math.ceil(best*1.25/filters.mode().kmh*60d);
            if(minutes>filters.extraMinutes())continue;
            Anchor a=route.get(index),b=route.get(index+1);int start=ScheduleHealthLogic.clock(a.time()),end=ScheduleHealthLogic.clock(b.time());
            ranked.add(new Match<>(c,index,best,minutes,a.locked()||b.locked(),start>=0&&end>start+1));
        }
        ranked.sort(Comparator.comparingDouble((Match<T> m)->m.detourKm()).thenComparingInt(Match::extraMinutes).thenComparing(m->MapResultsLogic.fold(m.candidate().title())));
        return ranked;
    }
}