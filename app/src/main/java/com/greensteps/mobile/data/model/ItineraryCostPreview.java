package com.greensteps.mobile.data.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import java.util.List;

/** Device-only estimate; never a payment authorization or server quote. */
public final class ItineraryCostPreview {
    public record Line(String title, long unitCost, boolean shared, boolean partner) {
        public long cost(int guests) { return Math.multiplyExact(unitCost, shared ? 1 : guests); }
    }
    public record Estimate(long subtotal,long discount,long vat,long total,long partnerCost,long deposit,long remaining) {}
    private ItineraryCostPreview() {}
    public static Line from(String title,double cost,JsonObject meta) {
        long value = !Double.isFinite(cost) || cost < 0 || cost > 1_000_000_000L ? 0 : Math.round(cost);
        boolean shared=flag(meta,"is_shared") || flag(meta,"isShared") || "lodging".equalsIgnoreCase(text(meta,"type"));
        String provider=text(meta,"provider");
        boolean partner=flag(meta,"is_partner") || flag(meta,"isPartner") || "partner".equalsIgnoreCase(text(meta,"source"))
                || (!provider.isBlank() && !provider.equalsIgnoreCase("Google Maps"));
        return new Line(title,value,shared,partner);
    }
    private static String text(JsonObject o,String key) {
        JsonElement x=o==null?null:o.get(key); return x!=null && x.isJsonPrimitive()?x.getAsString():"";
    }
    private static boolean flag(JsonObject o,String key) {
        JsonElement x=o==null?null:o.get(key); return x!=null && x.isJsonPrimitive() && x.getAsJsonPrimitive().isBoolean() && x.getAsBoolean();
    }
    public static Estimate calculate(List<Line> rows,int guests) {
        if(guests<1 || guests>100) throw new IllegalArgumentException("Guests out of range");
        long subtotal=0, partner=0;
        for(Line line:rows){long v=line.cost(guests); subtotal=Math.addExact(subtotal,v);if(line.partner())partner=Math.addExact(partner,v);}
        long discount=subtotal>=1_000_000?50_000:0;
        long vat=Math.round((subtotal-discount)*.08);
        long total=subtotal-discount+vat;
        long deposit=Math.round(partner*.30);
        return new Estimate(subtotal,discount,vat,total,partner,deposit,total-deposit);
    }
}
