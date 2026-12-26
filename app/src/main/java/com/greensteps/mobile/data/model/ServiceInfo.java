package com.greensteps.mobile.data.model;

import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;

/** The service detail API exposes actual provider data in current_data. */
public final class ServiceInfo {
    public String address, areaDescription, contactPhone, nearbyCheckedAt, nearbyOrigin, sourceCheckedAt;
    public Double lat, lng;
    public Boolean bookingEnabled, catalogHidden;
    public List<Room> rooms;
    public List<JsonElement> popularAmenities;
    public List<AmenityGroup> amenityGroups;
    public List<PolicyGroup> policyGroups;
    public List<String> policies, nearby, sourceUrls;
    public JsonElement policy;
    public List<NearbyGroup> nearbyGroups;
    public List<GreenFeature> greenFeatures;

    public static class Room {
        public String id, name, beds;
        public List<String> images, amenities, policies;
        public JsonElement area, capacity;
        @SerializedName("price_per_night") public JsonElement pricePerNight;
        @SerializedName("available_rooms") public JsonElement availableRooms;

        public Long nightlyPrice() { return integer(pricePerNight, 0, 9007199254740991L); }
        public int capacity() {
            Long value = integer(capacity, 1, Integer.MAX_VALUE);
            return value == null ? 0 : value.intValue();
        }
        public int available() {
            Long value = integer(availableRooms, 0, Integer.MAX_VALUE);
            return value == null ? 0 : value.intValue();
        }
        public boolean bookable() {
            return id != null && !id.trim().isEmpty() && nightlyPrice() != null && capacity() > 0 && available() > 0;
        }
        public int maxGuests(int rooms) {
            return (int)Math.min(100L, (long)capacity() * Math.max(0, rooms));
        }
        public boolean validSelection(int rooms, int guests) {
            return bookable() && rooms >= 1 && rooms <= available() && guests >= 1 && guests <= maxGuests(rooms);
        }
        private static Long integer(JsonElement value, long min, long max) {
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
            try {
                double n = value.getAsDouble();
                return Double.isFinite(n) && n == Math.rint(n) && n >= min && n <= max ? (long)n : null;
            } catch (RuntimeException error) { return null; }
        }
    }
    public static class AmenityGroup { public String name; public List<JsonElement> items; }
    public static class PolicyGroup { public String title; public List<String> lines; }
    public static class NearbyGroup { public String name; public List<NearbyPlace> items; }
    public static class NearbyPlace {
        public String name, distance, travelMode, distanceBasis, mapQuery, sourceUrl;
        public Double distanceKm, travelMinutes;
    }
    public static class GreenFeature { public String title, description; }
    public static class FlashSale { public String id; }

    public List<Room> roomList() { return rooms == null ? Collections.emptyList() : rooms; }
    public static String amenityLabel(JsonElement item) {
        if (item == null || item.isJsonNull()) return "";
        if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) return item.getAsString();
        if (!item.isJsonObject()) return "";
        var obj = item.getAsJsonObject();
        String name = string(obj.get("name"));
        if (name.isEmpty()) return "";
        String fee = string(obj.get("fee"));
        String note = string(obj.get("note"));
        if (obj.has("available") && obj.get("available").isJsonPrimitive()
                && obj.get("available").getAsJsonPrimitive().isBoolean()
                && !obj.get("available").getAsBoolean()) name += " · Không có";
        if ("paid".equals(fee)) name += " · Có phí";
        if ("free".equals(fee)) name += " · Miễn phí";
        if (!note.isEmpty()) name += " · " + note;
        return name;
    }
    private static String string(JsonElement e) {
        return e != null && e.isJsonPrimitive() && e.getAsJsonPrimitive().isString() ? e.getAsString().trim() : "";
    }
}
