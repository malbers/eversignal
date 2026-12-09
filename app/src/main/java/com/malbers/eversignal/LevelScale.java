package com.malbers.eversignal;

import java.util.Locale;

/**
 * 1.0.19-beta.1: how one model's getVuData raw value (0..127) turns into dBFS. The A6 table (MeterScale, Gen 1
 * calibration 2026-11-30) is the default for every model; the DMP-A8 has its own linear scale.
 *
 * DMP-A8 (Rich P., A8 Gen 2, 2026-12-04, 1 kHz tones): -10 dBFS = 102, -20 = 76, -30 = 50, -40 = 25, which is
 * raw = 127 x (1 + dBFS/50) within one count: a straight line over 50 dB, ~2.54 counts per dB. The A8 Gen 1 is
 * unmeasured; it gets the same scale by Michael's call (2026-12-04), as does every model name with "A8" in it.
 *
 * The bar keeps the A6 window (-20..-1 dBFS) on every model (W1, Michael 2026-12-04); on the A8 the PEAK number
 * shows the real reading from -45 to 0 dBFS instead of "below -20" / "-1 or above".
 */
abstract class LevelScale {

    /** dBFS for a raw reading; -infinity below the lowest number this scale shows. */
    abstract double db(int raw);

    /** At the top: the HOT lamp and a HOT count. */
    abstract boolean hot(int raw);

    /** A new HOT counts only after the level dropped to this raw value or lower. */
    abstract int rearm();

    /** True when the meter can't read above its HOT edge, so HOT reads "-1 dB or above" (A6). */
    abstract boolean topsOut();

    /** The lowest number this scale shows, for "below ...". */
    abstract String floorText();

    abstract String peakText(int raw);

    /** Compact per-channel peak for the PEAK note: "−3.6", ">−1", "<−20". */
    abstract String shortText(int raw);

    /** 1.0.19-beta.2 (S1): raw counts per dB, roughly, so the bars fall at the same dB speed on every model. */
    double rawPerDb() { return 5.0; }   // A6 table: raw 29..127 over -20..-1 dBFS

    /** 1.0.19-beta.2: the 20 spectrum column labels. A6: each band's upper edge, 50 Hz-20 kHz. */
    String[] bands() { return MeterScale.BANDS; }

    /**
     * 1.0.19-beta.11: one getSpectrumData value (0..60) as the A6 would show the same level, so a column's height
     * means the same dBFS on every model. A6: unchanged (its own scale is the reference).
     */
    int spectrum(int raw) { return raw; }

    /** Under the bar's window (-20 dBFS): lights nothing, counts as no signal for balance. */
    boolean belowBar(int raw) { return db(raw) < MeterScale.MIN_DB; }

    /** Lit segments of an n-segment bar: 0 below the window, n when HOT, else 1..n-1 linear in dB. */
    int barLit(int raw, int n) {
        if (hot(raw)) return n;
        double d = db(raw);
        if (d < MeterScale.MIN_DB) return 0;
        int lit = (int) Math.round((d - MeterScale.MIN_DB) / (MeterScale.TOP_DB - MeterScale.MIN_DB) * (n - 1));
        return Math.max(1, Math.min(n - 1, lit));
    }

    /** Every DMP-A8 (Gen 1, Gen 2, Master): the A8 scale. Anything else, or unknown: the A6 table. */
    static LevelScale forModel(String model) {
        return model != null && model.toUpperCase(Locale.US).matches("(?s).*\\bA8\\b.*") ? A8 : A6;
    }

    /** The DMP-A6 Gen 1 table, unchanged: every call goes to MeterScale. */
    static final LevelScale A6 = new LevelScale() {
        @Override double db(int raw) { return MeterScale.db(raw); }
        @Override boolean hot(int raw) { return MeterScale.hot(raw); }
        @Override int rearm() { return MeterScale.HOT_REARM; }
        @Override boolean topsOut() { return true; }
        @Override String floorText() { return "−20 dB"; }
        @Override String peakText(int raw) { return MeterScale.peakText(raw); }
        @Override int barLit(int raw, int n) { return MeterScale.barLit(raw, n); }
        @Override boolean belowBar(int raw) { return raw < MeterScale.RAW[0]; }
        @Override String shortText(int raw) {
            if (hot(raw)) return ">−1";
            double d = db(raw);
            if (Double.isInfinite(d)) return "<−20";
            return "−" + String.format(Locale.US, "%.1f", Math.abs(d));
        }
    };

    static final String[] A8_BANDS = {"40", "46", "54", "64", "76", "90", "105", "125", "150", "175",
            "205", "245", "290", "340", "405", "480", "565", "670", "790", "935"};

    /** The DMP-A8: dBFS = 50 x (raw/127 - 1). */
    static final LevelScale A8 = new LevelScale() {
        static final double RANGE = 50, FLOOR = -45;
        /** HOT from raw 122 (-1.97 dBFS), the A6's edge in dBFS; re-arms at raw 119 (-3.1 dBFS). */
        static final int HOT_RAW = 122, REARM = 119;

        @Override double db(int raw) {
            double d = RANGE * (Math.min(raw, 127) / 127.0 - 1);
            return d < FLOOR ? Double.NEGATIVE_INFINITY : d;
        }
        @Override boolean hot(int raw) { return raw >= HOT_RAW; }
        @Override int rearm() { return REARM; }
        /**
         * 1.0.19-beta.2, from Rich P.'s sweep video (A8 Gen 2, 2026-12-04, -12 dBFS tones, Level page): the A8's 20
         * bands run ~40 Hz to ~1 kHz, about 4 per octave (log fit over 13 tones, every one within one column).
         * Labels are the fitted band CENTRES, rounded; the A6's are upper edges. Bar height: see spectrum() below
         * (1.0.19-beta.11). Detail: hifi sweep-video-read.md in the COS repo.
         */
        @Override String[] bands() { return A8_BANDS; }

        /**
         * 1.0.19-beta.11, from Rich P.'s 250 Hz ladder (A8 Gen 2, 2026-12-07, getSpectrumData of the 250 Hz column):
         * -20/-30/-40/-50 dBFS = 48/34/20/6, so raw = 1.4 x dBFS + 76 (exact on all four), top 60 at about -11 dBFS,
         * 0 at or below about -54. The A6 (calibration 2026-11-30, 1 kHz) reads about 64 + 1.1 x dBFS. So: A8 raw ->
         * dBFS -> the A6 height for that level. A full A8 column (60) lands at 51: its data stops near -11 dBFS,
         * so the top of the column can't be reached on an A8. One frequency on one unit; other bands assumed alike.
         */
        static final double SPEC_PER_DB = 1.4, SPEC_AT_0 = 76, A6_SPEC_PER_DB = 1.1, A6_SPEC_AT_0 = 64;
        @Override int spectrum(int raw) {
            if (raw <= 0) return 0;
            double d = (Math.min(raw, 60) - SPEC_AT_0) / SPEC_PER_DB;
            long h = Math.round(A6_SPEC_AT_0 + A6_SPEC_PER_DB * d);
            return (int) Math.max(0, Math.min(60, h));
        }
        @Override double rawPerDb() { return 127 / RANGE; }   // 2.54
        @Override boolean topsOut() { return false; }
        @Override String floorText() { return "−45 dB"; }
        @Override String peakText(int raw) {
            double d = db(raw);
            if (Double.isInfinite(d)) return "below " + floorText();
            return num(d) + " dB";
        }
        @Override String shortText(int raw) {
            double d = db(raw);
            return Double.isInfinite(d) ? "<−45" : num(d);
        }
        private String num(double d) {
            String v = String.format(Locale.US, "%.1f", Math.abs(d));
            return v.equals("0.0") ? v : "−" + v;
        }
    };
}
