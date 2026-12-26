package com.greensteps.mobile.ui;
import com.greensteps.mobile.data.model.FullApiModels.TransportStop;
import java.util.*;
final class TransportStops {
 static boolean valid(TransportStop a,TransportStop b){return a!=null&&b!=null&&a.id!=null&&b.id!=null&&Boolean.TRUE.equals(a.allow_pickup)&&Boolean.TRUE.equals(b.allow_dropoff)&&a.order!=null&&b.order!=null&&a.order<b.order;}
 static List<TransportStop> pickups(List<TransportStop> list){List<TransportStop> out=new ArrayList<>();if(list!=null)for(var a:list)if(list.stream().anyMatch(b->valid(a,b)))out.add(a);out.sort(Comparator.comparingInt(a->a.order));return out;}
 static List<TransportStop> dropoffs(List<TransportStop> list,TransportStop chosen){List<TransportStop> out=new ArrayList<>();if(list!=null)for(var b:list)if(valid(chosen,b))out.add(b);out.sort(Comparator.comparingInt(a->a.order));return out;}
}
