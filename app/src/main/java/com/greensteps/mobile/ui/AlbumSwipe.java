package com.greensteps.mobile.ui;

/** One change per finger stroke, including a slow drag or a pause before release. */
final class AlbumSwipe {
    private final float threshold;
    private boolean tracking;
    private float x, y;

    AlbumSwipe(float density) { threshold = 48f * density; }

    void start(float x, float y) {
        this.x = x;
        this.y = y;
        tracking = true;
    }

    void cancel() { tracking = false; }

    int finish(float endX, float endY) {
        if (!tracking) return 0;
        tracking = false;
        float dx = endX - x;
        if (Math.abs(dx) < threshold || Math.abs(dx) <= Math.abs(endY-y)) return 0;
        return dx < 0 ? 1 : -1;
    }
}
