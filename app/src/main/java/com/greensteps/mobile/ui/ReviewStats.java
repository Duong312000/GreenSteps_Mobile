package com.greensteps.mobile.ui;

import com.greensteps.mobile.data.model.CustomerModels.ReviewItem;
import java.util.List;

final class ReviewStats {
    private final int[] counts = new int[6];
    private int total;
    private int sum;

    ReviewStats(List<ReviewItem> reviews) {
        for (ReviewItem review : reviews) {
            if (review == null || review.rating == null || review.rating < 1 || review.rating > 5) continue;
            counts[review.rating]++;
            total++;
            sum += review.rating;
        }
    }

    int count(int stars) { return counts[stars]; }
    boolean canFilter(int size) {
        if (total == 0 || size < 2) return false;
        for (int count : counts) if (count == size) return false;
        return true;
    }

    int rated() { return total; }
    String average() {
        if (total == 0) return "";
        return new java.text.DecimalFormat("0.##", java.text.DecimalFormatSymbols.getInstance(
                java.util.Locale.forLanguageTag("vi-VN"))).format((double) sum / total);
    }
}
