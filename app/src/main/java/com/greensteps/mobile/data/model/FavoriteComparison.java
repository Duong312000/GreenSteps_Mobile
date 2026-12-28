package com.greensteps.mobile.data.model;

import java.util.*;
import com.greensteps.mobile.data.model.CustomerModels.FavoriteItem;

/** A comparison projects only public catalog facts; saved favorites never prove live facts. */
public final class FavoriteComparison {
    private FavoriteComparison(){}
    public static final class Column {
        public final FavoriteItem saved;
        public final CatalogItem detail;
        public final boolean fresh;
        public final String title,destination,category,kind,image,priceUnit,duration,booking,amenities;
        public final Double price,rating;
        public final Integer reviewCount,roomCount;
        Column(FavoriteItem f,CatalogItem current){
            saved=f;detail=current;fresh=current!=null;
            title=fresh?current.getDisplayTitle():f.getDisplayTitle();
            destination=nonblank(fresh?current.destination:f.destination,"Chưa có dữ liệu");
            image=fresh?nonblank(current.image,current.imageUrl):nonblank(f.image,f.imageUrl);
            kind=kind(f,current);
            category=kind.equals("tour")?"Tour":kind.equals("unknown")?"Chưa rõ loại dịch vụ":CatalogItem.displayServiceType(current.type);
            Double p=null;String unit="";
            Integer rooms=null;String am="";
            if(fresh){
                if(kind.equals("lodging")&&current.currentData!=null){
                    Long min=null;Set<String> ids=new HashSet<>();
                    for(ServiceInfo.Room room:current.currentData.roomList())if(room!=null){
                        if(room.id!=null&&!com.greensteps.mobile.util.CompatText.isBlank(room.id))ids.add(room.id);
                        Long nightly=room.nightlyPrice();
                        if(nightly!=null&&room.bookable()&&(min==null||nightly<min))min=nightly;
                    }
                    if(!ids.isEmpty())rooms=ids.size();
                    if(min!=null){p=min.doubleValue();unit="Từ / phòng / đêm";}
                    LinkedHashSet<String> labels=new LinkedHashSet<>();
                    if(current.currentData.popularAmenities!=null)for(var entry:current.currentData.popularAmenities){addAvailableAmenity(labels,entry);if(labels.size()>=4)break;}
                    if(labels.size()<4&&current.currentData.amenityGroups!=null)for(ServiceInfo.AmenityGroup group:current.currentData.amenityGroups)if(group!=null&&group.items!=null){for(var item:group.items){addAvailableAmenity(labels,item);if(labels.size()>=4)break;}if(labels.size()>=4)break;}
                    am=com.greensteps.mobile.util.CompatText.join(" • ",labels);
                }else if(current.getPriceValue()>0){p=current.getPriceValue();unit=kind.equals("tour")?"Từ / khách":"Giá danh mục • chưa rõ đơn vị";}
            }else if(f.cost!=null&&Double.isFinite(f.cost)&&f.cost>0){p=f.cost;unit="Giá đã lưu • đơn vị chưa xác nhận";}
            price=p;priceUnit=unit;roomCount=rooms;amenities=am;
            rating=fresh&&current.rating!=null&&Double.isFinite(current.rating)&&current.rating>0&&current.rating<=5?current.rating:null;
            reviewCount=fresh?count(current.reviewsCount,current.votesCount):null;
            duration=fresh&&current.days!=null&&!com.greensteps.mobile.util.CompatText.isBlank(current.days)?(current.days.trim().matches("[0-9]+")?current.days.trim()+" ngày":current.days.trim()):"";
            if(!fresh)booking="Chưa xác minh (bản đã lưu)";
            else if(!current.canBook())booking="Chưa hỗ trợ đặt";
            else if(Boolean.TRUE.equals(current.bookingEnabled)||(current.currentData!=null&&Boolean.TRUE.equals(current.currentData.bookingEnabled)))booking="Hỗ trợ đặt • kiểm tra ngày ở báo giá";
            else booking="Chưa xác nhận khả năng đặt";
        }
    }
    private static void addAvailableAmenity(Set<String> output,com.google.gson.JsonElement item){
        if(item!=null&&item.isJsonObject()&&item.getAsJsonObject().has("available")){
            try{if(!item.getAsJsonObject().get("available").getAsBoolean())return;}catch(Exception e){return;}
        }
        String label=ServiceInfo.amenityLabel(item);if(!com.greensteps.mobile.util.CompatText.isBlank(label))output.add(label);
    }
    private static Integer count(Integer a,Integer b){return a!=null&&a>=0?a:b!=null&&b>=0?b:null;}
    private static String nonblank(String a,String b){return a!=null&&!com.greensteps.mobile.util.CompatText.isBlank(a)?a.trim():b==null?"":b;}
    public static String target(FavoriteItem f){return f==null?"":nonblank(f.targetId,f.id);}
    public static boolean tour(FavoriteItem f){return f!=null&&"tour".equalsIgnoreCase(f.type);}
    public static String key(FavoriteItem f){String id=target(f);return com.greensteps.mobile.util.CompatText.isBlank(id)?"":(tour(f)?"tour:":"service:")+id;}
    public static List<FavoriteItem> selectable(List<FavoriteItem> rows){
        List<FavoriteItem> out=new ArrayList<>();Set<String> seen=new HashSet<>();if(rows!=null)for(FavoriteItem item:rows)if(item!=null&&!com.greensteps.mobile.util.CompatText.isBlank(key(item))&&seen.add(key(item)))out.add(item);return out;
    }
    public static Column project(FavoriteItem saved,CatalogItem current){
        Objects.requireNonNull(saved);
        // The response must correspond to the selected target; never use a mismatched result.
        if(current!=null&&!target(saved).equals(current.id))current=null;
        return new Column(saved,current);
    }
    private static String kind(FavoriteItem saved,CatalogItem item){
        if(tour(saved))return "tour";
        if(item==null||item.type==null)return "unknown";
        return switch(item.type.trim().toLowerCase(Locale.ROOT)){
            case "stay","lodging","hotel","accommodation" -> "lodging";
            case "food","restaurant","dining" -> "food";
            case "attraction","activity","experience" -> "attraction";
            case "transport","transfer" -> "transport";
            default -> "unknown";
        };
    }
    public static boolean comparablePrices(List<Column> columns){
        if(columns==null||columns.size()<2||columns.size()>3)return false;
        Column first=columns.get(0);if(!first.kind.equals("tour")&&!first.kind.equals("lodging"))return false;
        for(Column c:columns)if(!c.fresh||c.price==null||!c.kind.equals(first.kind)||!c.priceUnit.equals(first.priceUnit))return false;
        return true;
    }
}
