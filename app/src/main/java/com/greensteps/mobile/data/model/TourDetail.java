package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.greensteps.mobile.config.AppConfig;
import java.util.*;

public final class TourDetail extends CatalogItem {
    public JsonElement gallery, data;
    public String editorialItineraryNotice;

    private static String text(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString().trim() : "";
    }

    public List<String> photos() {
        Set<String> urls = new LinkedHashSet<>();
        if (!getDisplayImage().isEmpty()) urls.add(getDisplayImage());
        if (gallery != null && gallery.isJsonArray()) for (JsonElement entry : gallery.getAsJsonArray()) {
            String url = text(entry.isJsonObject() ? entry.getAsJsonObject().get("url") : entry);
            if (!url.isEmpty()) urls.add(AppConfig.resolveImageUrl(url));
        }
        return new ArrayList<>(urls);
    }

    public Map<Integer,List<String>> schedule() {
        Map<Integer,List<String>> days = new LinkedHashMap<>();
        if (data == null || !data.isJsonArray()) return days;
        int day = 0;
        for (JsonElement group : data.getAsJsonArray()) {
            day++;
            if (!group.isJsonArray()) continue;
            List<String> stops = new ArrayList<>();
            for (JsonElement row : group.getAsJsonArray()) {
                if (!row.isJsonObject()) continue;
                JsonObject obj = row.getAsJsonObject();
                String name = text(obj.get("title"));
                if (name.isEmpty()) name = text(obj.get("name"));
                String time = text(obj.get("time"));
                if (!name.isEmpty()) stops.add(time.isEmpty() ? name : time + "    " + name);
            }
            if (!stops.isEmpty()) days.put(day,stops);
        }
        return days;
    }
}
