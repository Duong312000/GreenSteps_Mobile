package com.greensteps.mobile.ui;

import java.text.Normalizer;
import java.util.*;

/** Local projections of already-loaded map results. No location lookup or network dependency. */
final class MapResultsLogic {
    enum Category {
        ATTRACTION("Tham quan"),FOOD("Ăn uống"),LODGING("Lưu trú"),SHOPPING("Mua sắm"),TRANSPORT("Di chuyển"),UTILITY("Tiện ích"),OTHER("Khác / chưa phân loại");
        final String label;Category(String label){this.label=label;}
    }
    enum Sort { LOADED, NAME, DISTANCE }
    record Origin(double lat,double lng,String label){boolean valid(){return coordinates(lat,lng);}}
    record Entry<T>(T place,int ordinal,String name,String address,List<String> types,Double lat,Double lng){}
    record Row<T>(Entry<T> entry,Set<Category> categories,Double distanceKm){}
    static boolean coordinates(Double lat,Double lng){return lat!=null&&lng!=null&&Double.isFinite(lat)&&Double.isFinite(lng)&&Math.abs(lat)<=90&&Math.abs(lng)<=180;}
    static String fold(String value){
        if(value==null)return "";
        return Normalizer.normalize(value,Normalizer.Form.NFD).replaceAll("\\p{M}+","").toLowerCase(Locale.ROOT).replace('đ','d').trim().replaceAll("\\s+"," ");
    }
    static EnumSet<Category> categories(List<String> types){
        EnumSet<Category> out=EnumSet.noneOf(Category.class);
        if(types!=null)for(String raw:types){
            String t=fold(raw).replace(' ','_');if(com.greensteps.mobile.util.CompatText.isBlank(t))continue;
            if(t.contains("restaurant")||t.endsWith("_food")||java.util.Arrays.asList("food","cafe","coffee_shop","bar","bakery","meal_takeaway","meal_delivery","ice_cream_shop","tea_house","food_court","breakfast_restaurant","dessert_shop").contains(t))out.add(Category.FOOD);
            if(java.util.Arrays.asList("lodging","hotel","motel","hostel","guest_house","resort_hotel","bed_and_breakfast","campground","rv_park","cottage","farmstay","extended_stay_hotel","private_guest_room").contains(t))out.add(Category.LODGING);
            if(java.util.Arrays.asList("tourist_attraction","natural_feature","park","beach","historical_landmark","museum","art_gallery","amusement_park","aquarium","zoo","place_of_worship","hindu_temple","church","mosque","buddhist_temple","cultural_center","botanical_garden","national_park","hiking_area","scenic_spot","observation_deck","monument","wildlife_park").contains(t))out.add(Category.ATTRACTION);
            if(t.endsWith("_store")||t.endsWith("_shop")&&!java.util.Arrays.asList("coffee_shop","ice_cream_shop","dessert_shop").contains(t)||java.util.Arrays.asList("market","shopping_mall","supermarket","department_store","store","shopping_center").contains(t))out.add(Category.SHOPPING);
            if(t.endsWith("_station")||java.util.Arrays.asList("airport","bus_stop","transit_stop","taxi_stand","parking","car_rental","car_sharing","ferry_terminal","electric_vehicle_charging_station").contains(t))out.add(Category.TRANSPORT);
            if(java.util.Arrays.asList("hospital","pharmacy","doctor","dentist","bank","atm","post_office","police","gas_station","public_bathroom","library","tourist_information_center","convenience_store").contains(t))out.add(Category.UTILITY);
        }
        if(out.isEmpty())out.add(Category.OTHER);return out;
    }
    static Double distance(Origin origin,Double lat,Double lng){
        if(origin==null||!origin.valid()||!coordinates(lat,lng))return null;
        double a=Math.toRadians(origin.lat()),b=Math.toRadians(lat);
        double x=Math.sin((b-a)/2),y=Math.sin(Math.toRadians(lng-origin.lng())/2);
        double h=x*x+Math.cos(a)*Math.cos(b)*y*y;
        return 12742.0*Math.asin(Math.sqrt(Math.max(0,Math.min(1,h))));
    }
    private static final int[] RADII={0,1,3,5,10};
    static int radiusForIndex(int index){return index>=0&&index<RADII.length?RADII[index]:0;}
    static int radiusIndex(int radius){for(int i=0;i<RADII.length;i++)if(RADII[i]==radius)return i;return 0;}
    static boolean validRadius(int radius){return radiusForIndex(radiusIndex(radius))==radius;}
    static <T> List<Row<T>> rows(List<Entry<T>> entries,String query,Category filter,Sort sort,Origin origin){return rows(entries,query,filter,sort,origin,0);}
    static <T> List<Row<T>> rows(List<Entry<T>> entries,String query,Category filter,Sort sort,Origin origin,int radiusKm){
        List<Row<T>> result=new ArrayList<>();if(entries==null)return result;
        String q=fold(query);String[] tokens=q.isEmpty()?new String[0]:q.split(" ");
        for(Entry<T> entry:entries){
            if(entry==null||entry.place()==null||!coordinates(entry.lat(),entry.lng()))continue;
            var categories=categories(entry.types());if(filter!=null&&!categories.contains(filter))continue;
            StringBuilder hay=new StringBuilder(fold(entry.name())).append(' ').append(fold(entry.address()));for(Category category:categories)hay.append(' ').append(fold(category.label));
            boolean match=true;for(String token:tokens)if(hay.indexOf(token)<0){match=false;break;}if(!match)continue;
            Double km=distance(origin,entry.lat(),entry.lng());
            if(radiusKm>0&&validRadius(radiusKm)&&km!=null&&km>radiusKm+0.000001)continue;
            result.add(new Row<>(entry,Collections.unmodifiableSet(categories),km));
        }
        if(sort==Sort.NAME)result.sort(Comparator.comparing((Row<T> r)->fold(r.entry().name())).thenComparingInt(r->r.entry().ordinal()));
        else if(sort==Sort.DISTANCE&&origin!=null&&origin.valid())result.sort(Comparator.comparingDouble((Row<T> r)->r.distanceKm()==null?Double.POSITIVE_INFINITY:r.distanceKm()).thenComparingInt(r->r.entry().ordinal()));
        return result;
    }
    static String labels(Set<Category> categories){StringJoiner join=new StringJoiner(" · ");for(Category c:categories)join.add(c.label);return join.toString();}
}