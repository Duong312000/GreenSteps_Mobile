package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.FullApiModels.FoodPlaceItem;
import java.util.Locale;

final class FoodCatalog {
    private FoodCatalog() {}

    static boolean matches(FoodPlaceItem place, String city, String query) {
        if (!city.isEmpty() && !ExploreFilters.normalize(place.destination).equals(ExploreFilters.normalize(city))) return false;
        if (query.isEmpty()) return true;
        String body = ExploreFilters.normalize(place.getDisplayName() + " " + place.getDisplayCategory()
                + " " + clean(place.cuisine) + " " + clean(place.destination) + " " + clean(place.address));
        for (String part : ExploreFilters.normalize(query).split(" ")) if (!body.contains(part)) return false;
        return true;
    }

    private static String clean(String value) { return value == null ? "" : value.trim(); }

    private static boolean valid(Double price) { return price != null && Double.isFinite(price) && price > 0; }

    private static String number(double price) {
        return String.format(Locale.forLanguageTag("vi-VN"), "%,.0f", price);
    }

    static String estimate(FoodPlaceItem place, int guests) {
        if (place == null || guests <= 0 || !"nguoi".equals(ExploreFilters.normalize(place.priceUnit))) return "";
        String total = amount(place, guests);
        return total.isEmpty() ? "" : "Dự kiến cho " + guests + " khách · " + total + " ₫";
    }

    static String price(FoodPlaceItem place) {
        String amount = amount(place, 1);
        if (amount.isEmpty()) return "Hỏi tại quán";
        String unit = clean(place.priceUnit);
        return amount + " ₫" + (unit.isEmpty() ? "" : "\nMỗi " + unit);
    }

    private static String amount(FoodPlaceItem place, int guests) {
        String amount;
        if (valid(place.priceMin) && valid(place.priceMax) && place.priceMin <= place.priceMax) {
            amount = number(place.priceMin * guests);
            if (!place.priceMin.equals(place.priceMax)) amount += "–" + number(place.priceMax * guests);
        } else if (valid(place.avgPrice)) amount = "≈ " + number(place.avgPrice * guests);
        else if (valid(place.priceMin) && !valid(place.priceMax)) amount = "Từ " + number(place.priceMin * guests);
        else return "";
        return amount;
    }
}
