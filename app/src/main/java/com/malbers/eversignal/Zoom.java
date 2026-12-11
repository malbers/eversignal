package com.malbers.eversignal;

/**
 * 1.0.19-beta.3 (Michael 2026-12-04, on the couch: "On cover art is pinch to zoom possible?" ... "P1", EverSignal's
 * full-screen viewer): pinch, drag and double-tap zoom for the picture. Pure Java, no Android.
 *
 * Rects are {left, top, right, bottom} in the viewer's design units. F = the picture fitted to the screen (zoom 1),
 * A = the area the picture may use. The shown picture is D = F scaled by z about the origin, moved by (tx, ty);
 * at z = 1 it is exactly F. Clamping keeps D covering A on any side where it is bigger than A, and centred in A
 * where it is smaller, so you can never drag the picture off the screen.
 */
final class Zoom {
    static final float MAX = 6f, DOUBLE_TAP = 2.5f;
    /** Below this a pinch-out snaps back to the fitted picture. */
    static final float SNAP = 1.05f;

    private float z = 1, tx, ty;

    float scale() { return z; }
    boolean zoomed() { return z > 1.001f; }
    void reset() { z = 1; tx = 0; ty = 0; }

    /** The picture as shown now. */
    float[] shown(float[] f) {
        return new float[]{f[0] * z + tx, f[1] * z + ty, f[2] * z + tx, f[3] * z + ty};
    }

    /**
     * beta.4-3 (Z1-B, Michael 12/11, the In Utero fold-out at the old 6x ceiling: "I can't zoom in further to see lyrics
     * 'bigger'"): the pinch ceiling counts from the picture FILLING THE SCREEN HEIGHT, not from the fitted picture. A
     * wide page fitted to the width is a thin strip, so a fixed 6x spent most of its zoom just filling the screen. Now
     * every picture gets MAX past full height: a cover that already fills the height keeps ~6x, a fold-out a third of the
     * screen tall goes to ~18x of fitted. Double tap (2.5x) and the ZOOM button (2x) are unchanged.
     */
    static float maxFor(float[] f, float[] a) {
        float fh = f[3] - f[1], ah = a[3] - a[1];
        return fh > 0 && ah > fh ? MAX * (ah / fh) : MAX;
    }

    /** Pinch by factor k about the point (px, py), which stays under the fingers. */
    void pinch(float k, float px, float py, float[] f, float[] a) {
        float nz = Math.max(1f, Math.min(maxFor(f, a), z * k)), kk = nz / z;
        tx = (tx - px) * kk + px;
        ty = (ty - py) * kk + py;
        z = nz;
        clamp(f, a);
    }

    /** A pinch ended: a barely-zoomed picture goes back to fitted. */
    void settle(float[] f, float[] a) {
        if (z < SNAP) reset(); else clamp(f, a);
    }

    /** Drag by (dx, dy). Does nothing when not zoomed (a drag then is a swipe). */
    void pan(float dx, float dy, float[] f, float[] a) {
        if (!zoomed()) return;
        tx += dx; ty += dy;
        clamp(f, a);
    }

    /** 1.0.20 (A1, the ZOOM button): one step in, on the centre of the fitted picture. */
    static final float BUTTON = 2f;

    void zoomCentre(float[] f, float[] a) {
        pinch(BUTTON, (f[0] + f[2]) / 2, (f[1] + f[3]) / 2, f, a);
    }

    /** Double tap: zoom in on the point, or back to fitted when already zoomed. */
    void toggle(float px, float py, float[] f, float[] a) {
        if (zoomed()) reset();
        else pinch(DOUBLE_TAP, px, py, f, a);
    }

    void clamp(float[] f, float[] a) {
        if (!zoomed()) { reset(); return; }
        float[] d = shown(f);
        tx += fix(d[0], d[2], a[0], a[2]);
        ty += fix(d[1], d[3], a[1], a[3]);
    }

    /** How far to move [lo, hi] so it covers [alo, ahi] (when bigger) or sits centred in it (when smaller). */
    static float fix(float lo, float hi, float alo, float ahi) {
        float len = hi - lo, alen = ahi - alo;
        if (len <= alen) return (alo + ahi) / 2 - (lo + hi) / 2;
        if (lo > alo) return alo - lo;
        if (hi < ahi) return ahi - hi;
        return 0;
    }

    /**
     * The visible part of the picture in the source image's own pixels, {left, top, right, bottom}, for a sharp
     * re-decode; null when nothing is visible. d = shown rect, a = visible area, srcW/srcH = the image's size.
     */
    static int[] visibleSource(float[] d, float[] a, int srcW, int srcH) {
        float l = Math.max(d[0], a[0]), t = Math.max(d[1], a[1]), r = Math.min(d[2], a[2]), b = Math.min(d[3], a[3]);
        float dw = d[2] - d[0], dh = d[3] - d[1];
        if (r <= l || b <= t || dw <= 0 || dh <= 0 || srcW <= 0 || srcH <= 0) return null;
        int sl = clampInt((int) Math.floor((l - d[0]) / dw * srcW), 0, srcW);
        int st = clampInt((int) Math.floor((t - d[1]) / dh * srcH), 0, srcH);
        int sr = clampInt((int) Math.ceil((r - d[0]) / dw * srcW), 0, srcW);
        int sb = clampInt((int) Math.ceil((b - d[1]) / dh * srcH), 0, srcH);
        return sr > sl && sb > st ? new int[]{sl, st, sr, sb} : null;
    }

    /** The largest power-of-two sample size that still gives at least screenPx pixels across srcPx source pixels. */
    static int sampleFor(int srcPx, float screenPx) {
        int sample = 1;
        while (srcPx / (sample * 2) >= screenPx) sample *= 2;
        return sample;
    }

    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
