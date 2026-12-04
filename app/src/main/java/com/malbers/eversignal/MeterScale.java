package com.malbers.eversignal;

import java.util.Locale;

/**
 * The player's level meter (getVuData, fw 1.6.40+) in dB, from the 2026-11-30 calibration on a Gen 1:
 * 1 kHz sine steps, read raw. The meter responds to PEAK, covers about -20 to -1 dBFS, reads 25 below
 * that and 127 (the top, "HOT") from about -1 dBFS up. 127 is the top of the meter's scale, not clipping.
 */
final class MeterScale {
    private MeterScale() {}

    static final int[] RAW = {29, 45, 57, 64, 79, 105, 127};
    static final double[] DB = {-20, -15, -12, -10, -6, -3, -1};
    static final double MIN_DB = -20, TOP_DB = -1, AMBER_DB = -6, RED_DB = -3;

    /** getSpectrumData: 20 bands, left channel only, labels are each band's upper edge. */
    static final String[] BANDS = {"50", "69", "94", "129", "176", "241", "331", "453", "620", "850",
            "1.2k", "1.6k", "2.2k", "3.0k", "4.1k", "5.6k", "7.7k", "11k", "14k", "20k"};
    static final int SPEC_SEGMENTS = 16, SPEC_TOP = 60;

    /** dBFS for a raw reading; -infinity below the meter's window, -1 at the top. */
    static double db(int raw) {
        if (raw < RAW[0]) return Double.NEGATIVE_INFINITY;
        if (raw >= RAW[RAW.length - 1]) return DB[DB.length - 1];
        for (int i = 1; i < RAW.length; i++)
            if (raw <= RAW[i]) return DB[i - 1] + (DB[i] - DB[i - 1]) * (raw - RAW[i - 1]) / (double) (RAW[i] - RAW[i - 1]);
        return DB[DB.length - 1];
    }

    static boolean hot(int raw) { return raw >= RAW[RAW.length - 1]; }

    /** 1.0.18: HOT re-arms at or below this raw value: the next meter step under 127 (-2.0 to -2.75 dBFS read 113-116, M1 12/04). */
    static final int HOT_REARM = 116;

    static String peakText(int raw) {
        if (hot(raw)) return "−1 dB or above";
        double d = db(raw);
        if (Double.isInfinite(d)) return "below −20 dB";
        return (d < 0 ? "−" : "") + String.format(Locale.US, "%.1f", Math.abs(d)) + " dB";
    }

    /** Lit segments of an n-segment bar: 0 below the window, n when HOT, else 1..n-1 linear in dB. */
    static int barLit(int raw, int n) {
        if (hot(raw)) return n;
        double d = db(raw);
        if (Double.isInfinite(d)) return 0;
        int lit = (int) Math.round((d - MIN_DB) / (TOP_DB - MIN_DB) * (n - 1));
        return Math.max(1, Math.min(n - 1, lit));
    }

    /** 0 green, 1 amber, 2 red, from the dB at the top of segment seg; the last segment is always red. */
    static int zone(int seg, int n) {
        if (seg >= n - 1) return 2;
        double d = MIN_DB + (TOP_DB - MIN_DB) * (seg + 1) / (double) (n - 1);
        return d >= RED_DB ? 2 : d >= AMBER_DB ? 1 : 0;
    }

    /** Lit segments of a spectrum column (raw 0..60, about 1.1 per dB). */
    static int specLit(int raw) {
        return Math.max(0, Math.min(SPEC_SEGMENTS, (int) Math.round(raw / (double) SPEC_TOP * SPEC_SEGMENTS)));
    }
}
