package com.malbers.eversignal;

import java.util.Locale;

/**
 * 1.0.21 (R1, Rich P.'s "monitor mode", 12/11; mock 2026-12-12): the numbers behind the Level page's NUMBERS view,
 * per channel, for the current track. Fed the same raw getVuData readings as the bars (~25 a second), through the
 * model's LevelScale. Pure logic, tested in LevelStatsTest. MeterState owns one and resets it with the track (and
 * on tap to clear).
 *
 * MEASURED only: NOW (the reading, refreshed ~4x a second so it can be read), MAX (= PEAK, kept by MeterState) and
 * MIN (the lowest reading while music plays). A reading at the scale's floor shows as the floor ("below −20"),
 * never as a number.
 *
 * 1.0.21-beta.1-3 (Michael 2026-12-12, E1): beta.1-2 also showed RMS / CREST / DR "est" worked out from the readings.
 * On the Gen 2 they read CREST 2-4 and DR2 next to the file's DR13 (Walk Of Life): the player's readings are a
 * smoothed PEAK level, so their average sits near their maximum and any estimate from them is squashed, not just
 * rough. Dropped; the file's own DR scan (FROM THE FILE) is the dynamic range the page shows.
 */
final class LevelStats {
    /** No reading (paused, or nothing yet). A raw 0 is a real reading on the A8. */
    static final int NONE = -1;
    static final long NOW_MS = 250;
    /** After a track starts or play resumes, the player's meter is still rising: MIN waits this long. */
    static final long SETTLE_MS = 1000;
    static final String PREF = "level_numbers";

    /** One channel. */
    private static final class Chan {
        int now = NONE, min = NONE, pendingFloor = NONE;

        void read(int raw, LevelScale s) {
            if (Double.isInfinite(s.db(raw))) {
                // silence: real if music follows in this track, the gap before the next one if not
                if (pendingFloor == NONE || raw < pendingFloor) pendingFloor = raw;
                return;
            }
            if (pendingFloor != NONE) { min = min == NONE ? pendingFloor : Math.min(min, pendingFloor); pendingFloor = NONE; }
            min = min == NONE ? raw : Math.min(min, raw);
        }
    }

    private final Chan l = new Chan(), r = new Chan();
    private long nowAt = -1, settleUntil = -1;
    private boolean playing;

    /** One reading. paused: not playing (paused, stopped, or between states): it counts for nothing. */
    void read(long now, boolean paused, int rawL, int rawR, LevelScale s) {
        if (paused) {
            playing = false;
            nowAt = -1;
            l.now = r.now = NONE;
            l.pendingFloor = r.pendingFloor = NONE;   // the meter falling into a pause is not music
            return;
        }
        if (!playing) { playing = true; settleUntil = now + SETTLE_MS; }
        if (nowAt < 0 || now - nowAt >= NOW_MS) { l.now = rawL; r.now = rawR; nowAt = now; }
        if (now >= settleUntil) { l.read(rawL, s); r.read(rawR, s); }
    }

    /** A new track (or a new scale): everything starts over. */
    void reset() {
        l.now = r.now = NONE;
        clear();
        nowAt = -1; settleUntil = -1;
        playing = false;
    }

    /** Tap to clear: MIN starts over (MAX is PEAK, cleared by MeterState). NOW carries on. */
    void clear() {
        l.min = r.min = NONE;
        l.pendingFloor = r.pendingFloor = NONE;
    }

    int nowL() { return l.now; }
    int nowR() { return r.now; }
    int minL() { return l.min; }
    int minR() { return r.min; }

    // ---------------------------------------------------------------- text

    /**
     * One measured value as {small word, number}: "—" with nothing read, {"below", "−20"} at the scale's floor
     * (the way PEAK says "below −20 dB"), "≥−1" at the A6's top ("−1 dB or above"), else the dBFS to 0.1.
     */
    static String[] levelCell(LevelScale s, int raw) {
        if (raw < 0) return new String[]{"", "—"};
        if (s.pinned(raw)) return new String[]{"", "≥" + s.topText()};   // 1.0.22-beta.1: "≥−8" on the A10
        double d = s.db(raw);
        if (Double.isInfinite(d)) return new String[]{"below", s.floorText().replace(" dB", "")};
        return new String[]{"", dbText(d)};
    }

    static String dbText(double d) {
        if (Double.isNaN(d)) return "—";
        String v = String.format(Locale.US, "%.1f", Math.abs(d));
        return d < 0 && !v.equals("0.0") ? "−" + v : v;
    }

    // ---------------------------------------------------------------- FROM THE FILE on DSD

    /**
     * 1.0.21-beta.1-4 (Michael 2026-12-12, D1). Device test on the Gen 2: on PCM the meter's MAX matched the file's
     * peak (Arches: -1.1 vs -1.0); on DSD native it read 3-5.4 dB above it (Walk Of Life, Your Latest Trick). A DR
     * scan of DSD (DsdDecoder, and foobar's) is on the PCM scale where SACD's 0 dB reads about -6 dBFS; the player's
     * meter is not. DR, a ratio, is unaffected. Only for DSD sent native: DSD converted to PCM is untested.
     */
    static final String DSD_FILE_NOTE = "DSD: the file's peak and rms are on the PCM scale, about 6 dB below the meter.";

    /** The note under FROM THE FILE, or null. */
    static String fileNote(boolean dsdSource, String outCodec, boolean hasResult) {
        return dsdSource && hasResult && Track.carriesDsd(outCodec) ? DSD_FILE_NOTE : null;
    }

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
