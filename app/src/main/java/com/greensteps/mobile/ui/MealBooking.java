package com.greensteps.mobile.ui;

import java.text.SimpleDateFormat;
import java.util.Locale;
import java.util.TimeZone;

final class MealBooking {
    static final TimeZone VIETNAM = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");

    static boolean validArrival(String date, String time, long now) {
        if (!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || !time.matches("[0-9]{2}:[0-9]{2}")) return false;
        var format = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        format.setTimeZone(VIETNAM);
        format.setLenient(false);
        try {
            long arrival = format.parse(date + " " + time).getTime();
            return arrival > now && arrival <= now + 365L * 86400000;
        } catch (java.text.ParseException invalid) {
            return false;
        }
    }

    static String cleanPhone(String value) {
        String number = value.replaceAll("[ ()-]", "");
        return number.matches("([+]84|0)[0-9]{9,10}") ? number : "";
    }
}
