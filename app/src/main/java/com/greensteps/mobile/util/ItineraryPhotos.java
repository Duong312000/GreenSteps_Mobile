package com.greensteps.mobile.util;
import com.google.gson.*;
import com.greensteps.mobile.config.AppConfig;
import com.greensteps.mobile.data.model.FullApiModels;
import java.util.*;
import java.text.Normalizer;

/** Stored media first; never invent an image for an unspecified activity. */
public final class ItineraryPhotos {
    private ItineraryPhotos() {}
    private static String text(JsonElement e){return e!=null&&e.isJsonPrimitive()&&e.getAsJsonPrimitive().isString()?e.getAsString().trim():"";}
    public static String resolve(String s){
        if(s==null)return "";s=s.trim();
        if(s.isEmpty()||s.equalsIgnoreCase("null")||s.equalsIgnoreCase("image/Viet Nam.png"))return "";
        if(s.startsWith("data:image/"))return s;
        if(s.startsWith("https://")||s.startsWith("http://")||s.startsWith("/image")||s.startsWith("image")||s.startsWith("/uploads/")||s.startsWith("uploads/"))return AppConfig.resolveImageUrl(s);
        return "";
    }
    private static String value(JsonElement node){
        if(node==null||node.isJsonNull())return "";
        if(node.isJsonPrimitive())return resolve(text(node));
        if(node.isJsonArray()){for(JsonElement e:node.getAsJsonArray()){String s=value(e);if(!s.isEmpty())return s;}}
        if(node.isJsonObject()){JsonObject o=node.getAsJsonObject();for(String k:new String[]{"url","image_url","imageUrl","src","img","photoUrl"}){String s=value(o.get(k));if(!s.isEmpty())return s;}}
        return "";
    }
    public static String stored(JsonObject o){
        if(o==null)return "";
        for(String k:new String[]{"img","image","image_url","imageUrl","photoUrl","photo_url","thumbnail","photos","images","gallery"}){String s=value(o.get(k));if(!s.isEmpty())return s;}
        return "";
    }
    public static String mapImage(FullApiModels.MapPlaceItem p){
        if(p==null)return "";String img=resolve(p.img); return img.isEmpty()?value(p.photos):img;
    }
    static String normalized(String s){
        if(s==null)return "";
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}","").toLowerCase(Locale.ROOT).replace('đ','d').replaceAll("[^a-z0-9]+"," ").trim().replaceAll(" +"," ");
    }
    private static boolean sameRegion(String stop,String place){String a=normalized(stop),b=normalized(place);return !a.isEmpty()&&!b.isEmpty()&&(a.contains(b)||b.contains(a));}
    private static double distance(Double a,Double b,Double c,Double d){
        if(a==null||b==null||c==null||d==null)return Double.POSITIVE_INFINITY;
        double da=Math.toRadians(c-a),db=Math.toRadians(d-b);
        double h=Math.sin(da/2)*Math.sin(da/2)+Math.cos(Math.toRadians(a))*Math.cos(Math.toRadians(c))*Math.sin(db/2)*Math.sin(db/2);
        return 6371*2*Math.asin(Math.sqrt(Math.min(1,h)));
    }
    public static String matchingMap(String title,String dest,Double lat,Double lng,String id,List<FullApiModels.MapPlaceItem> places){
        String name=normalized(title),region=normalized(dest),matched="";
        if(places==null)return "";
        for(var place:places){
            String photo=mapImage(place);if(photo.isEmpty())continue;
            if(id!=null&&!id.isBlank()&&(id.equals(place.id)||id.equals(place.placeId)))return photo;
            String candidate=normalized(place.getDisplayName());
            if(!region.isEmpty()&&candidate.endsWith(" "+region))candidate=candidate.substring(0,candidate.length()-region.length()-1);
            if(candidate.length()<6)continue;
            double km=distance(lat,lng,place.lat,place.lng);
            boolean exact=name.equals(candidate)||name.equals(normalized(place.getDisplayName()));
            boolean phrase=(" "+name+" ").contains(" "+candidate+" ")&&candidate.split(" ").length>=2;
            if((exact&&(sameRegion(dest,place.destination)||km<=1))||(phrase&&sameRegion(dest,place.destination)&&km<=1)){
                if(!matched.isEmpty()&&!matched.equals(photo))return ""; // ambiguous: never pick arbitrarily
                matched=photo;
            }
        }
        return matched;
    }
}
