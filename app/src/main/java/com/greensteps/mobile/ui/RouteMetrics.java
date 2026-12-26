package com.greensteps.mobile.ui;

final class RouteMetrics {
    static String describe(double km, double minutes) {
        String distance = km < 1 ? Math.max(1, Math.round(km * 1000)) + " m"
                : String.format(java.util.Locale.forLanguageTag("vi-VN"), "%.1f km", km);
        if (!(minutes > 0)) return distance;
        long total = Math.max(1, Math.round(minutes));
        String time = total < 60 ? total + " phút" : total / 60 + " giờ"
                + (total % 60 == 0 ? "" : " " + total % 60 + " phút");
        return distance + "  ·  " + time;
    }
}
