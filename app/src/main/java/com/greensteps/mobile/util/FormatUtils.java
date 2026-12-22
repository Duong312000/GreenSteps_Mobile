package com.greensteps.mobile.util;

import java.text.NumberFormat;
import java.util.Locale;

public final class FormatUtils {
    private static final Locale VI_LOCALE = new Locale("vi", "VN");

    private FormatUtils() {}

    public static String formatVnd(double amount) {
        if (amount <= 0) return "Liên hệ";
        return money(amount);
    }

    public static String money(double amount) {
        NumberFormat nf = NumberFormat.getInstance(VI_LOCALE);
        nf.setMaximumFractionDigits(0);
        return nf.format(Math.round(amount)) + " ₫";
    }

    public static String safeText(String value, String fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }
}
