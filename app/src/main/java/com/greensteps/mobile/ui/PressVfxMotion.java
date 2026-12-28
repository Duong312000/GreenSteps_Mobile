package com.greensteps.mobile.ui;

/** Pure, bounded timing for the decorative press surface; independent of clicks. */
final class PressVfxMotion {
    static final long INGRESS_MS = 210L;
    static final long RELEASE_MS = 520L;
    private long downAt = -1L;
    private long upAt = -1L;
    private float releaseForce;

    void down(long now) {
        downAt = now;
        upAt = -1L;
        releaseForce = 0f;
    }
    void up(long now) {
        if (downAt < 0L || upAt >= 0L) return;
        releaseForce = force(now);
        upAt = now;
    }
    void cancel() {
        downAt = upAt = -1L;
        releaseForce = 0f;
    }
    boolean active(long now) {
        return downAt >= 0L && (upAt < 0L || now - upAt < RELEASE_MS);
    }
    boolean needsFrame(long now) {
        return active(now) && (upAt >= 0L || now - downAt < INGRESS_MS);
    }
    float ingress(long now) {
        return downAt < 0L ? 0f : clamp((now - downAt) / (float) INGRESS_MS);
    }
    float release(long now) {
        return upAt < 0L ? 0f : clamp((now - upAt) / (float) RELEASE_MS);
    }
    boolean released() { return upAt >= 0L; }
    float force(long now) {
        if (downAt < 0L) return 0f;
        if (upAt < 0L) return easeOut(ingress(now));
        float rest = 1f - release(now);
        return releaseForce * rest * rest * rest;
    }
    float impact(long now) {
        if (!active(now)) return 0f;
        if (upAt < 0L) {
            float t = ingress(now);
            return .84f * (float) Math.sin(Math.PI * t);
        }
        float t = release(now);
        // Quick taps remain tactile, but long presses keep a single bounded release.
        // Build quickly, sustain through the visible travel, then gently decay.
        float crest = smooth(0f,.15f,t)*(1f-smooth(.58f,1f,t));
        return crest * (.72f + .28f * releaseForce);
    }
    static boolean isLightSurface(double luminance){return luminance>=.48;}
    static float frontTravel(float phase){
        float t=clamp(phase);
        return .06f+.88f*(.15f*easeOut(t)+.85f*t);
    }
    private static float smooth(float a,float b,float x){
        float v=clamp((x-a)/(b-a));return v*v*(3f-2f*v);
    }
    static float easeOut(float t) {
        float rest = 1f - clamp(t);
        return 1f - rest * rest * rest;
    }
    private static float clamp(float t) { return Math.max(0f, Math.min(1f, t)); }
}