package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * 1.0.21 (R1, Rich P.'s "monitor mode", 12/11; mock 2026-12-12): the numbers behind the Level page's NUMBERS view,
 * per channel, for the current track. Fed the same raw getVuData readings as the bars (~25 a second), through the
 * model's LevelScale. Pure logic, tested in LevelStatsTest. MeterState owns one and resets it with the track (and
 * on tap to clear).
 *
 * MEASURED: NOW (the reading, refreshed ~4x a second so it can be read), MAX (= PEAK, kept by MeterState), MIN
 * (the lowest reading while music plays). ESTIMATED, from the readings, not the samples: RMS (power average),
 * CREST (MAX - RMS) and DR (DrMeter's method on 3 s blocks of readings). Only readings above the scale's floor count
 * toward the estimates; a reading at the floor is shown as the floor ("below −20"), never as a number.
 */
final class LevelStats {
    /** No reading (paused, or nothing yet). A raw 0 is a real reading on the A8. */
    static final int NONE = -1;
    static final long NOW_MS = 250;
    /** After a track starts or play resumes, the player's meter is still rising: MIN waits this long. */
    static final long SETTLE_MS = 1000;
    static final long BLOCK_MS = 3000;
    /** A gap between readings longer than this (a stall) counts as this much time in a block. */
    static final long MAX_DT_MS = 200;
    static final int MIN_RMS_READINGS = 25, MIN_DR_BLOCKS = 2;
    static final String PREF = "level_numbers";

    /** One channel. */
    private static final class Chan {
        int now = NONE, min = NONE, pendingFloor = NONE;
        double powSum; int n;
        double blockPow, blockPeak; int blockN;
        final List<double[]> blocks = new ArrayList<>();   // {rms, peak} as amplitudes

        void reset() {
            now = min = pendingFloor = NONE;
            clear();
        }

        void clear() {
            min = pendingFloor = NONE;
            powSum = 0; n = 0;
            blockPow = 0; blockPeak = 0; blockN = 0;
            blocks.clear();
        }

        void read(int raw, LevelScale s, boolean settled) {
            double d = s.db(raw);
            boolean floor = Double.isInfinite(d);
            if (settled) {
                if (floor) {
                    // silence: real if music follows in this track, the gap before the next one if not
                    if (pendingFloor == NONE || raw < pendingFloor) pendingFloor = raw;
                } else {
                    if (pendingFloor != NONE) { min = min == NONE ? pendingFloor : Math.min(min, pendingFloor); pendingFloor = NONE; }
                    min = min == NONE ? raw : Math.min(min, raw);
                }
            }
            if (floor) return;
            double p = Math.pow(10, d / 10);
            powSum += p; n++;
            blockPow += p; blockN++;
            blockPeak = Math.max(blockPeak, Math.pow(10, d / 20));
        }

        void closeBlock() {
            if (blockN > 0) blocks.add(new double[]{Math.sqrt(blockPow / blockN), blockPeak});
            blockPow = 0; blockPeak = 0; blockN = 0;
        }

        double rms() { return n < MIN_RMS_READINGS ? Double.NaN : 10 * Math.log10(powSum / n); }

        double dr() {
            int k = blocks.size();
            if (k < MIN_DR_BLOCKS) return Double.NaN;
            double[] r = new double[k], p = new double[k];
            for (int i = 0; i < k; i++) { r[i] = blocks.get(i)[0]; p[i] = blocks.get(i)[1]; }
            return LevelStats.dr(r, p, k);
        }
    }

    private final Chan l = new Chan(), r = new Chan();
    private long last = -1, blockMs, nowAt = -1, settleUntil = -1;
    private boolean playing;

    /** One reading. paused: not playing (paused, stopped, or between states): it counts for nothing. */
    void read(long now, boolean paused, int rawL, int rawR, LevelScale s) {
        if (paused) {
            playing = false;
            last = -1; nowAt = -1;
            l.now = r.now = NONE;
            l.pendingFloor = r.pendingFloor = NONE;   // the meter falling into a pause is not music
            return;
        }
        if (!playing) { playing = true; settleUntil = now + SETTLE_MS; }
        if (nowAt < 0 || now - nowAt >= NOW_MS) { l.now = rawL; r.now = rawR; nowAt = now; }
        boolean settled = now >= settleUntil;
        l.read(rawL, s, settled);
        r.read(rawR, s, settled);
        if (last >= 0) blockMs += Math.min(MAX_DT_MS, Math.max(0, now - last));
        last = now;
        if (blockMs >= BLOCK_MS) { l.closeBlock(); r.closeBlock(); blockMs = 0; }
    }

    /** A new track (or a new scale): everything starts over. */
    void reset() {
        l.reset(); r.reset();
        last = -1; blockMs = 0; nowAt = -1; settleUntil = -1;
        playing = false;
    }

    /** Tap to clear: MIN and the estimates start over (MAX is PEAK, cleared by MeterState). NOW carries on. */
    void clear() {
        l.clear(); r.clear();
        blockMs = 0;
    }

    int nowL() { return l.now; }
    int nowR() { return r.now; }
    int minL() { return l.min; }
    int minR() { return r.min; }
    double rmsL() { return l.rms(); }
    double rmsR() { return r.rms(); }
    double drL() { return l.dr(); }
    double drR() { return r.dr(); }
    int blocks() { return l.blocks.size(); }

    /**
     * DrMeter's method on block RMS / peak amplitudes: RMS of the loudest 20% of blocks against the SECOND-highest
     * block peak, 20 log10(peak2 / rmsTop). The readings are already levels (a steady sine reads its own level), so
     * no sqrt(2) here: a steady tone is DR 0, as in DrMeter.
     */
    static double dr(double[] rms, double[] peak, int k) {
        double[] rs = Arrays.copyOf(rms, k), ps = Arrays.copyOf(peak, k);
        Arrays.sort(rs); Arrays.sort(ps);   // ascending: the loudest last
        int top = Math.max(1, (int) Math.floor(k * 0.2));
        double s = 0;
        for (int i = 0; i < top; i++) s += rs[k - 1 - i] * rs[k - 1 - i];
        double rmsTop = Math.sqrt(s / top);
        double peak2 = k > 1 ? ps[k - 2] : ps[k - 1];
        return rmsTop > 0 && peak2 > 0 ? 20 * Math.log10(peak2 / rmsTop) : Double.NaN;
    }

    /** CREST = MAX - RMS, dB; NaN when either is unknown. */
    static double crest(double maxDb, double rmsDb) {
        return Double.isNaN(rmsDb) || Double.isInfinite(maxDb) || Double.isNaN(maxDb) ? Double.NaN : maxDb - rmsDb;
    }

    // ---------------------------------------------------------------- text

    /**
     * One measured value as {small word, number}: "—" with nothing read, {"below", "−20"} at the scale's floor
     * (the way PEAK says "below −20 dB"), "≥−1" at the A6's top ("−1 dB or above"), else the dBFS to 0.1.
     */
    static String[] levelCell(LevelScale s, int raw) {
        if (raw < 0) return new String[]{"", "—"};
        if (s.topsOut() && s.hot(raw)) return new String[]{"", "≥−1"};
        double d = s.db(raw);
        if (Double.isInfinite(d)) return new String[]{"below", s.floorText().replace(" dB", "")};
        return new String[]{"", dbText(d)};
    }

    static String dbText(double d) {
        if (Double.isNaN(d)) return "—";
        String v = String.format(Locale.US, "%.1f", Math.abs(d));
        return d < 0 && !v.equals("0.0") ? "−" + v : v;
    }

    /** CREST from the channel's MAX (raw) and RMS est; "≥" when the A6's meter topped out, so MAX was higher. */
    static String crestText(LevelScale s, int maxRaw, double rmsDb) {
        if (maxRaw <= 0) return "—";
        double c = crest(s.db(maxRaw), rmsDb);
        if (Double.isNaN(c)) return "—";
        return (s.topsOut() && s.hot(maxRaw) ? "≥" : "") + dbText(c);
    }

    static String drText(double dr) { return Double.isNaN(dr) ? "—" : "DR" + Math.round(dr); }

    // ---------------------------------------------------------------- the BARS | NUMBERS switch (remembered)

    /** Where the choice is kept: the app's prefs (MainActivity), a map in tests. */
    interface Store {
        boolean get(String key, boolean def);
        void put(String key, boolean value);
    }

    /** True = NUMBERS. BARS is the default. */
    static boolean numbers(Store s) { return s.get(PREF, false); }

    static boolean toggle(Store s) {
        boolean on = !numbers(s);
        s.put(PREF, on);
        return on;
    }
}
