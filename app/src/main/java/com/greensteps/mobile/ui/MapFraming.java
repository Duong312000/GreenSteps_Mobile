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

    /** Native map padding cannot describe a negative or zero usable viewport. */
    static int[] sheetPadding(int height, int exposed, int controls, int minimumVisible) {
        int safeHeight = Math.max(1, height);
        int visible = Math.max(0, Math.min(safeHeight, exposed));
        int minimum = Math.max(1, Math.min(safeHeight, minimumVisible));
        int top = Math.max(0, Math.min(controls, Math.max(0, visible-minimum)));
        int bottom = Math.min(safeHeight-visible, Math.max(0, safeHeight-top-minimum));
        return new int[] {top, bottom};
    }
}
