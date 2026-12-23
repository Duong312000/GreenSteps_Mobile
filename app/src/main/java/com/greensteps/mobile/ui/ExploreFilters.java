package com.greensteps.mobile.ui;

import java.text.Normalizer;
import java.util.Locale;

final class ExploreFilters {
    private ExploreFilters() {}
    static String normalize(String text) {
        if (text == null) return "";
        return Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ','d').replaceAll("\\s+", " ");
    }

    static boolean withinBudget(double cost, int range) {
        if (range == 0) return true;
        if (!Double.isFinite(cost) || cost <= 0) return false;
        if (range == 1) return cost < 1_000_000;
        if (range == 2) return cost >= 1_000_000 && cost <= 3_000_000;
        return cost > 3_000_000;
    }
}
