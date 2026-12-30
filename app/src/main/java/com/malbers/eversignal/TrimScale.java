package com.malbers.eversignal;

/**
 * 1.0.25 (MZ1, Michael 2026-12-28 "stay true to accurate readings"): the Level page's L/R bars while Meter trim is
 * on. A slider: the right end of the scale grows from -1 dB (extra = 0, today's bars) to +6 dB (extra = 7) while -20
 * stays on the left, and the printed numbers and the colors move WITH the bars: a segment's color is its dB (red from
 * -3), never its position. Nothing lights above what the player reports.
 */
final class TrimScale {
    private TrimScale() {}

    static final double MIN_DB = -20, TOP_DB = -1, MAX_EXTRA = 7;

    static double clamp(double extra) { return extra < 0.15 ? 0 : Math.min(MAX_EXTRA, extra); }

    /** Where a level sits on a scale that runs `extra` dB past -1, 0..1. */
    static double pos(double db, double extra) {
        return Math.max(0, Math.min(1, (db - MIN_DB) / (TOP_DB + extra - MIN_DB)));
    }

    /** The slider: the -1 dB point sat at startExtra when the finger went down and has moved by dx of width w. */
    static double drag(double startExtra, double dx, double w) {
        double span = TOP_DB - MIN_DB, at = pos(TOP_DB, startExtra) + dx / w;
        return at >= 1 ? 0 : clamp(span / Math.max(at, 0.01) - span);
    }

    /** Lit segments: 0 below the window, else at least 1. Never past the player's own reading. */
    static int lit(LevelScale s, int raw, int n, double extra) {
        if (s.belowBar(raw)) return 0;
        return Math.max(1, (int) Math.round(pos(Math.min(0, s.db(raw)), extra) * (n - 1)));
    }

    /** 1.0.25 (AV1): lit segments of the AVG bar, same scale as lit(). 0 with no average or below the window. */
    static int litAvg(double db, int n, double extra) {
        if (Double.isNaN(db) || db < MIN_DB) return 0;
        return Math.max(1, (int) Math.round(pos(Math.min(0, db), extra) * (n - 1)));
    }

    /** AV1: where a channel's thin peak line sits on the scale, 0..1; -1 = below the window, no line. */
    static double peakPos(LevelScale s, int hold, double extra) {
        return s.belowBar(hold) ? -1 : pos(Math.min(0, s.db(hold)), extra);
    }

    /** The peak mark's segment, or -1 when it would sit inside the lit bar. */
    static int hold(LevelScale s, int hold, int bar, int n, double extra) {
        int h = lit(s, hold, n, extra) - 1;
        return h >= lit(s, bar, n, extra) ? h : -1;
    }

    /** 0 green, 1 amber, 2 red (the untrimmed zones, by dB), 3 above 0 dB: empty room, digital audio ends at 0. */
    static int zone(int seg, int n, double extra) {
        double top = MIN_DB + (TOP_DB + extra - MIN_DB) * (seg + 1) / (double) (n - 1);
        return top > 0.5 ? 3 : top >= MeterScale.RED_DB ? 2 : top >= MeterScale.AMBER_DB ? 1 : 0;
    }

    /** The scale's right end, "+4 dB". */
    static String topText(double extra) {
        long v = Math.round(TOP_DB + extra);
        return (v < 0 ? "−" : v > 0 ? "+" : "") + Math.abs(v) + " dB";
    }

    // ---------------------------------------------------------------- AVG est.

    /**
     * The average level, ESTIMATED from the 20 spectrum bands (LEFT channel only: the player sends no more), added as
     * power. Not from getVuData: that is a peak reading, and an average of it was squashed (see LevelStats, E1).
     * raw = 64 + 1.1 x dBFS is the A6's 1 kHz calibration (2026-11-30), assumed alike for every band. NaN: no signal.
     * AVG_FIX_DB: against the true left-channel RMS of 8 songs on a Gen 1 the sum reads 0.8 dB low on average (-2.0 to
     * +0.5; tones 0.6-0.9 low), so 1 dB is added. Pink noise still reads about 2.7 low. Plain RMS: the DR page's RMS
     * follows foobar and reads 3 dB higher.
     */
    static final double AVG_FIX_DB = 1;
    static double power(int[] spec) {
        double sum = 0;
        for (int v : spec) if (v > 0) sum += Math.pow(10, (v - 64) / 1.1 / 10);
        return sum;
    }
    static double db(double power) { return power <= 0 ? Double.NaN : 10 * Math.log10(power) + AVG_FIX_DB; }

    /** Smoothing, in power. 300 ms (VU) read as "jumping" on the A6 (Michael 12/28); 1 s hardly moved on a loud track. */
    static final double TAU_MS = 600;
    static double smooth(double prev, double now, long dtMs) {
        return prev < 0 ? now : prev + (now - prev) * (1 - Math.exp(-dtMs / TAU_MS));
    }

    /** "AVG est. (left) −10 dB", or null with nothing to show. */
    static String avgText(double db) {
        if (Double.isNaN(db) || db < MIN_DB) return null;
        long v = Math.round(Math.min(0, db));
        return "AVG est. (left) " + (v < 0 ? "−" : "") + Math.abs(v) + " dB";
    }
}
