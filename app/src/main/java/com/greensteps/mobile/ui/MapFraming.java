package com.greensteps.mobile.ui;

final class MapFraming {
    private MapFraming() {}

    static double focusRadius(double[] distances) {
        if (distances.length < 4) return Double.POSITIVE_INFINITY;
        double[] sorted = distances.clone();
        java.util.Arrays.sort(sorted);
        double median = sorted[sorted.length / 2];
        return Math.max(900, 3 * median);
    }
}
