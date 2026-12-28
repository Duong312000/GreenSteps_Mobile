package com.greensteps.mobile.ui;

import java.util.Locale;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;

/** Pure rules for itinerary directions, local transport-plan identity, and navigation. */
final class LegDirectionsLogic {
    private LegDirectionsLogic() {}
    static boolean valid(Double lat, Double lng) {
        return lat != null && lng != null && Double.isFinite(lat) && Double.isFinite(lng)
                && Math.abs(lat)<=90 && Math.abs(lng)<=180;
    }
    static boolean same(Double a, Double b, Double c, Double d) {
        return valid(a,b) && valid(c,d) && Math.abs(a-c)<1e-7 && Math.abs(b-d)<1e-7;
    }
    static String mode(String mode) {
        if ("WALK".equals(mode)||"TWO_WHEELER".equals(mode)) return mode;
        return "DRIVE";
    }
    static String mapsMode(String mode) {
        switch (mode(mode)) {
            case "WALK": return "walking";
            case "TWO_WHEELER": return "two_wheeler";
            default: return "driving";
        }
    }
    static String nativeNavMode(String mode) {
        switch (mode(mode)) {
            case "WALK": return "w";
            case "TWO_WHEELER": return "l";
            default: return "d";
        }
    }
    static String normalize(String s) {
        if (s==null) return "";
        return Normalizer.normalize(s,Normalizer.Form.NFD).replaceAll("\\p{M}","")
                .toLowerCase(Locale.ROOT).replace('đ','d').replaceAll("[^a-z0-9]+"," ").trim();
    }
    static boolean relevantArea(String city, String area) {
        String c=normalize(city), a=normalize(area);
        if (c.length()<4||a.length()<4)return false;
        if (a.contains(c)||c.contains(a))return true;
        // Destination groups such as "Đà Nẵng - Hội An" should match one complete city.
        for(String part:city.split("[-–/;,|]")) {
            String term=normalize(part);
            if(term.length()>=4&&(a.contains(term)||term.contains(a)))return true;
        }
        return false;
    }
    static String planKey(String owner,String itinerary,String fromKey,String toKey) {
        if(itinerary==null||itinerary.isBlank()||fromKey==null||fromKey.isBlank()||toKey==null||toKey.isBlank()||fromKey.equals(toKey))return null;
        String raw=owner+(char)31+itinerary+(char)31+fromKey+(char)31+toKey;
        try {
            StringBuilder out=new StringBuilder();
            for(byte b:MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8)))out.append(String.format(Locale.ROOT,"%02x",b&255));
            return out.toString();
        }catch(java.security.NoSuchAlgorithmException impossible){return null;}
    }
}
