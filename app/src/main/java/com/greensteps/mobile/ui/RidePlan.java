package com.greensteps.mobile.ui;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import com.greensteps.mobile.data.model.FullApiModels.*;

final class RidePlan {
    static final TimeZone VN = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");
    static SimpleDateFormat format(String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
        f.setTimeZone(VN);
        f.setLenient(false);
        return f;
    }

    static String display(String iso) {
        if (iso == null) return "";
        try {
            Date d = format(iso.contains(".") ? "yyyy-MM-dd'T'HH:mm:ss.SSSX" : "yyyy-MM-dd'T'HH:mm:ssX").parse(iso);
            return format("HH:mm · dd/MM/yyyy").format(d);
        } catch (Exception ignored) { return iso; }
    }

    static String status(String value) {
        if ("CONFIRMED".equals(value)) return "Đã xác nhận";
        if ("PENDING".equals(value)) return "Chờ thanh toán";
        if ("CANCELLED".equals(value)) return "Đã hủy";
        return value == null ? "" : value;
    }

    static double price(TransportItem item, int hours) {
        return hours / 24 * item.pricePerDay + Math.min(hours % 24 * item.pricePerHour, item.pricePerDay);
    }

    static TransportBookingRequest rental(String id, Date start, int hours) {
        TransportBookingRequest r = new TransportBookingRequest();
        r.rental_id = id;
        SimpleDateFormat iso = format("yyyy-MM-dd'T'HH:mm:ssXXX");
        r.rental_start = iso.format(start);
        r.rental_end = iso.format(new Date(start.getTime() + hours * 3600000L));
        return r;
    }
}
