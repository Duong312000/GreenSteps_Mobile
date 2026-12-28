package com.greensteps.mobile.data.model;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.annotations.SerializedName;
import com.greensteps.mobile.config.AppConfig;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.Serializable;
import java.util.List;

public class CatalogItem implements Serializable {
    public String id;
    public String title;
    public String name;
    @SerializedName("name_service")
    public String nameService;
    public String destination;
    @SerializedName(value = "latitude", alternate = {"lat"})
    public Double latitude;
    @SerializedName(value = "longitude", alternate = {"lng"})
    public Double longitude;
    public String days;
    public String type;
    public String style;
    public String description;
    public String image;
    @com.google.gson.annotations.JsonAdapter(ServiceAddressAdapter.class) public String address;
    @SerializedName("current_data") public ServiceInfo currentData;
    public ServiceInfo.FlashSale flashSale;

    @SerializedName("image_url")
    public String imageUrl;

    public JsonElement cost;
    public JsonElement carbon;
    public Double rating;

    @SerializedName("votes_count")
    public Integer votesCount;

    @SerializedName("reviews_count")
    public Integer reviewsCount;

    public List<String> tags;
    public List<String> badges;
    public List<String> highlights;
    public Boolean bookingEnabled;
    @SerializedName("is_partner") public Boolean isPartner;
    @SerializedName("vender_id") public String venderId;
    @SerializedName("catalog_status") public String catalogStatus;
    public String source,status,priceStatus;

    public boolean isTour;
    public List<String> pilotDepartures;

    public boolean isLodging() {
        if (isTour || type == null) return false;
        String normalized = type.trim().toLowerCase(java.util.Locale.ROOT);
        return "lodging".equals(normalized) || "stay".equals(normalized) || "lưu trú".equals(normalized);
    }
    public boolean canBook() {
        return !Boolean.FALSE.equals(bookingEnabled)
                && (currentData == null || !Boolean.FALSE.equals(currentData.bookingEnabled)
                && !Boolean.TRUE.equals(currentData.catalogHidden));
    }
    public ServiceInfo.Room roomById(String roomId) {
        if (currentData == null || roomId == null) return null;
        for (ServiceInfo.Room room : currentData.roomList()) if (room != null && roomId.equals(room.id)) return room;
        return null;
    }
    public String flashSaleId() { return flashSale == null ? null : flashSale.id; }
    public Double actualLatitude() { return latitude != null ? latitude : currentData == null ? null : currentData.lat; }
    public Double actualLongitude() { return longitude != null ? longitude : currentData == null ? null : currentData.lng; }

    public String getDisplayTitle() {
        if (title != null && !title.trim().isEmpty()) return title.trim();
        if (name != null && !name.trim().isEmpty()) return name.trim();
        if (nameService != null && !nameService.trim().isEmpty()) return nameService.trim();
        return "Dịch vụ GreenSteps";
    }

    public String getDisplayImage() {
        String raw = (image != null && !image.trim().isEmpty()) ? image : imageUrl;
        return AppConfig.resolveImageUrl(raw);
    }

    public double getPriceValue() {
        if (cost == null || cost.isJsonNull()) return 0;
        try {
            if (cost.isJsonPrimitive()) {
                if (cost.getAsJsonPrimitive().isNumber()) return validPrice(cost.getAsDouble());
                if (cost.getAsString().contains("-")) return 0;
                String s = cost.getAsString().trim().replaceAll("[^0-9.,]", "");
                if (s.matches("[0-9]{1,3}([.,][0-9]{3})+")) s = s.replaceAll("[.,]", "");
                else s = s.replace(',', '.');
                return s.isEmpty() ? 0 : validPrice(Double.parseDouble(s));
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private static double validPrice(double value) {
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    public double getSortPrice(boolean descending) {
        double price = getPriceValue();
        if (price <= 0) return Double.POSITIVE_INFINITY;
        return descending ? -price : price;
    }

    private static String displayBadge(String value){
        if(value==null||value.trim().isEmpty())return "";
        String raw=value.trim(),key=raw.toUpperCase(java.util.Locale.ROOT);
        return switch(key){
            case "NET-ZERO VERIFIED","NET ZERO VERIFIED" -> "Xác minh Net Zero";
            case "GREEN","ECO","ECO_TRAVEL","BADGE_ECO_GREEN" -> "Du l\u1ecbch xanh";
            case "BADGE_ECO_LOWCO2","LOWCO2","LOW_CO2" -> "Ph\u00e1t th\u1ea3i CO\u2082 th\u1ea5p";
            default -> key.startsWith("BADGE_")?"":raw;
        };
    }
    public String getGstcBadgeText() {
        for(List<String> list:java.util.Arrays.asList(badges,tags))if(list!=null)for(String value:list){String label=displayBadge(value);if(!label.isEmpty())return label;}
        return "";
    }
    static String displayServiceType(String type) {
        if(type==null||type.trim().isEmpty())return "Tr\u1ea3i nghi\u1ec7m xanh";
        return switch(type.trim().toLowerCase(java.util.Locale.ROOT)){
            case "stay","lodging","hotel","accommodation" -> "L\u01b0u tr\u00fa";
            case "attraction","experience","activity" -> "Tham quan";
            case "food","restaurant","dining" -> "\u1ea8m th\u1ef1c";
            case "transport","transfer" -> "Di chuy\u1ec3n";
            case "tour" -> "Tour xanh";
            default -> type.trim();
        };
    }
    public String getMetaLine() {
        String dest=(destination!=null&&!destination.trim().isEmpty())?destination.trim():"Vi\u1ec7t Nam";
        String duration=(days!=null&&!days.trim().isEmpty())?days.trim():displayServiceType(type);
        if(duration.matches("[0-9]+"))duration+=" ng\u00e0y";
        return dest+" \u2022 "+duration;
    }
    private void writeObject(ObjectOutputStream out) throws IOException {
        out.writeObject(new Gson().toJson(this));
    }

    private void readObject(ObjectInputStream in) throws IOException, ClassNotFoundException {
        String json = (String) in.readObject();
        CatalogItem parsed = new Gson().fromJson(json, CatalogItem.class);
        if (parsed != null) {
            this.id = parsed.id;
            this.title = parsed.title;
            this.name = parsed.name;
            this.nameService = parsed.nameService;
            this.destination = parsed.destination;
            this.latitude = parsed.latitude;
            this.longitude = parsed.longitude;
            this.address = parsed.address;
            this.currentData = parsed.currentData;
            this.flashSale = parsed.flashSale;
            this.days = parsed.days;
            this.type = parsed.type;
            this.style = parsed.style;
            this.description = parsed.description;
            this.image = parsed.image;
            this.imageUrl = parsed.imageUrl;
            this.cost = parsed.cost;
            this.carbon = parsed.carbon;
            this.rating = parsed.rating;
            this.votesCount = parsed.votesCount;
            this.reviewsCount = parsed.reviewsCount;
            this.tags = parsed.tags;
            this.badges = parsed.badges;
            this.highlights = parsed.highlights;
            this.bookingEnabled = parsed.bookingEnabled;
            this.isPartner=parsed.isPartner;this.venderId=parsed.venderId;this.catalogStatus=parsed.catalogStatus;
            this.source=parsed.source;this.status=parsed.status;this.priceStatus=parsed.priceStatus;
            this.isTour = parsed.isTour;this.pilotDepartures=parsed.pilotDepartures;
        }
    }
}
