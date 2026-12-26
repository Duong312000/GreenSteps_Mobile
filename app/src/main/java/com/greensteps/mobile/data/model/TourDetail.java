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

    /** Create a new editable copy; never reuse or overwrite the original tour id. */
    public FullApiModels.SaveItineraryRequest editableCopy(String copyId) {
        if (copyId == null || copyId.trim().isEmpty() || copyId.equals(id)) {
            throw new IllegalArgumentException("A new itinerary id is required");
        }
        List<List<Map<String,Object>>> daysData = new ArrayList<>();
        com.google.gson.Gson gson = new com.google.gson.Gson();
        java.lang.reflect.Type rowType = new com.google.gson.reflect.TypeToken<Map<String,Object>>() {}.getType();
        if (data != null && data.isJsonArray()) for (JsonElement group : data.getAsJsonArray()) {
            List<Map<String,Object>> rows = new ArrayList<>();
            if (group.isJsonArray()) for (JsonElement row : group.getAsJsonArray()) {
                if (row.isJsonObject()) rows.add(gson.fromJson(row,rowType));
            }
            daysData.add(rows);
        }
        int dayCount = Math.max(1, daysData.size());
        if (days != null) {
            java.util.regex.Matcher match = java.util.regex.Pattern.compile("^[1-9][0-9]?(?=\\D|$)").matcher(days.trim());
            if (match.find()) dayCount = Math.max(dayCount, Math.min(30, Integer.parseInt(match.group())));
        }
        while (daysData.size() < dayCount) daysData.add(new ArrayList<>());
        double carbonValue = 0;
        try { if (carbon != null && carbon.isJsonPrimitive()) carbonValue = carbon.getAsDouble(); }
        catch (RuntimeException ignored) {}
        if (!Double.isFinite(carbonValue)) carbonValue = 0;
        FullApiModels.SaveItineraryRequest copy = new FullApiModels.SaveItineraryRequest(copyId, getDisplayTitle() + " (Tùy chỉnh)",
                destination == null || destination.trim().isEmpty() ? "Việt Nam" : destination,
                dayCount, getPriceValue(), carbonValue, daysData);
        copy.imageUrl = getDisplayImage();
        return copy;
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
