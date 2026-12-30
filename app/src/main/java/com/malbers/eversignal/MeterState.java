package com.malbers.eversignal;

import java.util.Arrays;
import java.util.Locale;

/**
 * Everything the level meter shows for the current track, fed one reading at a time (raw getVuData /
 * getSpectrumData values). Pure logic, no Android: tested in MeterStateTest. A track change resets it.
 */
final class MeterState {
    static final int OFF = 25;                 // the meter's floor (silence, or below -20 dBFS)
    static final long SILENT_MS = 3000;
    /**
     * 1.0.19-beta.10 (S2, Michael 2026-12-06, his side-by-side video "spectrum-nice-drop": the stock screen is "way
     * smoother especially the drop from peak down"): peak marks hold briefly, then DRIFT down at a steady speed
     * instead of snapping to the bar (beta.2 tune 7 held L/R 0.9 s and the spectrum 0.6 s, then snapped). Read off the
     * stock video at 15 fps: the caps fall ~45% of the bar height a second, still visible a second after the music stops.
     */
    static final long HOLD_MS = 300, SPEC_HOLD_MS = 300;
    static final double SPEC_PEAK_FALL_PER_MS = 0.027;     // raw 0..60: ~45% of the height a second
    static final double BAR_PEAK_FALL_DB_PER_MS = 0.009;   // the -20..-1 window in ~2 s
    /** S1: how fast a drawn bar falls back once the level drops (it rises at once). Spectrum: raw units per ms
     *  (0..60 in 0.15 s); level bars: dB per ms (the -20..-1 window in about 0.15 s). */
    // F1 tune 3 (Michael: 5x "too jumpy" on the spectrum; his "bar dropping" was the L/R bars): spectrum back to the
    // first F1 build (3x, 0..60 in 0.25 s), L/R bars keep tune 2 (5x, ~0.15 s).
    // Tune 4 (Michael: 3x "feels close. A slight speed improvement possible?"): spectrum 4x, 0..60 in ~0.19 s.
    // Tune 5 (Michael: "L/R bars slightly slow still"): bars 7x, the -20..-1 window in ~0.11 s.
    // Tune 6 (Michael: rise on drums good, spectrum drop "slightly too fast"): spectrum 3.5x, 0..60 in ~0.21 s.
    // Tune 7 (Michael: spectrum "still drop slightly too fast. L/R still slow"): spectrum 3.25x, 0..60 in ~0.27 s;
    // L/R 9x, and the L/R peak mark holds 0.9 s (was 1.5 s: the lingering mark likely read as a slow drop).
    // Tune 8 (Michael: "Close! Slight more delay on drop. Just a tad."): both a tad slower.
    // Tune 9 (Michael: spectrum "good let's leave it"; L/R "slow down drop"): L/R 6x.
    static final double SPEC_FALL_PER_MS = 0.2, BAR_FALL_DB_PER_MS = 0.14;
    /**
     * F1 (Michael 2026-12-04, "almost feels like 500ms behind"): measured with 100 ms beeps, the player's own data
     * rises in ~80 ms but falls over ~0.5 s (spectrum: rises up to 43 per read, falls p95 4 per read). While a
     * value is falling, the bar is drawn falling SPEC_/BAR_TAIL_SPEED times as far from where the fall began; once the value
     * stops falling, the bar shows it again. PEAK, HOT and the dB readout always use the player's raw numbers.
     */
    // 1.0.19-beta.10 (S2): 1 = follow the player's own fall (~0.4-0.5 s, the stock screen's speed), drawn smoothly.
    // beta.2 tunes 1-9 raced ahead (3x / 6x) at the old CPU-bound ~14 frames a second, before the GPU switch.
    static final double SPEC_TAIL_SPEED = 1, BAR_TAIL_SPEED = 1;
    /**
     * 1.0.20-beta.3 (E1, Rich P.'s A8 Gen 2, 12/07: on a steady tone the bars dipped 2-4 dB for a moment, peak mark
     * still up): a poll that comes back with no level (an error, a timeout, available:false) dropped the bars to the
     * floor until the next reading, so our own fall animation drew a dip. The A8's real data falls far too slowly for
     * that (a 1 s silence dips it only 3-5 dB). A miss is "no new reading" now: the bars stay put, and only more than
     * MISS_GRACE misses in a row (~150 ms at 40 ms polls) go dark. A real drop is a reading, so it still shows.
     */
    static final int MISS_GRACE = 3;
    private int levelMisses, specMisses;
    static final int MIN_BALANCE_READINGS = 20;
    static final double SILENT_OTHER_DB = -15;

    private String key;
    /** 1.0.21 (R1): NOW / MIN / RMS est / CREST est / DR est for the Level page's NUMBERS view. */
    private final LevelStats stats = new LevelStats();
    /** 1.0.19-beta.1: the model's raw-to-dB scale (A6 table unless the player is a DMP-A8). */
    private LevelScale scale = LevelScale.A6;
    private long last = -1;
    private int barL = OFF, barR = OFF;
    private double holdL = OFF, holdR = OFF;   // S2: drifting peak marks
    private long timerL, timerR;
    private int peakL, peakR, prevL, prevR, hotCountL, hotCountR;
    private boolean hotL, hotR, armedL = true, armedR = true;
    private final int[] spec = new int[20], specHoldOut = new int[20];
    private final double[] specHold = new double[20];
    private final long[] specTimer = new long[20];
    /** S1: what is drawn, which chases the readings at screen rate (rise at once, smooth fall). */
    private final double[] specShown = new double[20];
    private double shownL = OFF, shownR = OFF;
    /** 1.0.25 (MZ1): the smoothed spectrum power behind AVG est.; -1 = nothing yet. */
    private double avgPower = -1;
    private long frameAt = -1;
    /** F1: per value, where the drawn bar is heading (the reading, or lower during the player's slow fall). */
    private final Tail[] specTail = new Tail[20];
    private final Tail tailL = new Tail(0, BAR_TAIL_SPEED), tailR = new Tail(0, BAR_TAIL_SPEED);   // 0: below every bar window
    {
        for (int i = 0; i < 20; i++) specTail[i] = new Tail(0, SPEC_TAIL_SPEED);
    }

    /** F1: follows one value reading by reading. While it falls, aims `speed` times as far down. */
    static final class Tail {
        private final int floor;
        private final double speed;
        private int prev, from, target;
        private boolean falling;

        Tail(int floor, double speed) { this.floor = floor; this.speed = speed; prev = from = target = floor; }

        void read(int v) {
            if (v < prev) {
                if (!falling) { falling = true; from = prev; }
                target = Math.max(Math.min(floor, v), (int) Math.round(from - speed * (from - v)));
            } else {
                falling = false;
                target = v;
            }
            prev = v;
        }

        int target() { return target; }

        void reset() { prev = from = target = floor; falling = false; }
    }

    private void readTails() {
        for (int i = 0; i < 20; i++) specTail[i].read(spec[i]);
        tailL.read(barL);
        tailR.read(barR);
    }
    private double sumL, sumR;
    private int balanceN;
    private long silentLSince = -1, silentRSince = -1;
    private boolean silentL, silentR;

    static String keyFor(Track t) { return t.key != null ? t.key : "title:" + t.title; }

    void update(long now, String trackKey, boolean paused, Integer rawL, Integer rawR, int[] spectrum) {
        if (key == null || !key.equals(trackKey)) { reset(); key = trackKey; }
        long dt = last < 0 ? 0 : Math.max(0, now - last);
        last = now;
        if (paused) {
            barL = barR = OFF; holdL = holdR = OFF;
            timerL = timerR = 0;
            Arrays.fill(spec, 0); Arrays.fill(specHold, 0); Arrays.fill(specTimer, 0);
            silentLSince = silentRSince = -1;
            levelMisses = specMisses = 0;
            avgPower = -1;
            stats.read(now, true, 0, 0, scale);
            readTails();
            return;
        }
        if (rawL == null || rawR == null) {
            if (++levelMisses > MISS_GRACE) barL = barR = OFF;   // E1: within the grace, keep the last bars
        } else {
            levelMisses = 0;
            barL = rawL; barR = rawR;
            peakL = Math.max(peakL, rawL); peakR = Math.max(peakR, rawR);
            // 1.0.18 (M1, measured 12/04): above -1.75 dBFS the raw value jitters 123-127, so counting every
            // not-hot -> hot step ran to hundreds on one steady tone ("160 hot count and going", Michael). A new HOT
            // counts only after the level has dropped to the next meter step (raw <= 116, about -2 dBFS) or lower.
            if (scale.hot(rawL)) { if (armedL) { hotCountL++; armedL = false; } hotL = true; }
            else if (rawL <= scale.rearm()) armedL = true;
            if (scale.hot(rawR)) { if (armedR) { hotCountR++; armedR = false; } hotR = true; }
            else if (rawR <= scale.rearm()) armedR = true;
            prevL = rawL; prevR = rawR;
            balance(now, rawL, rawR);
            stats.read(now, false, rawL, rawR, scale);
        }
        long[] t = {timerL};
        double barPeakFall = BAR_PEAK_FALL_DB_PER_MS * scale.rawPerDb();
        holdL = hold(holdL, barL, t, dt, HOLD_MS, barPeakFall); timerL = t[0];
        t[0] = timerR;
        holdR = hold(holdR, barR, t, dt, HOLD_MS, barPeakFall); timerR = t[0];
        if (spectrum == null || spectrum.length != 20) { if (++specMisses > MISS_GRACE) { Arrays.fill(spec, 0); avgPower = -1; } }   // E1
        else { specMisses = 0; for (int i = 0; i < 20; i++) spec[i] = scale.spectrum(spectrum[i]);   // 1.0.19-beta.11: A8 heights
            avgPower = TrimScale.smooth(avgPower, TrimScale.power(spec), dt); }
        for (int i = 0; i < 20; i++) {
            t[0] = specTimer[i];
            specHold[i] = hold(specHold[i], spec[i], t, dt, SPEC_HOLD_MS, SPEC_PEAK_FALL_PER_MS);
            specTimer[i] = t[0];
        }
        readTails();
    }

    /** S2: a peak mark. A higher value takes it at once; it holds holdMs, then drifts down at fallPerMs, never below v. */
    static double hold(double hold, int v, long[] timer, long dt, long holdMs, double fallPerMs) {
        if (v >= hold) { timer[0] = holdMs; return v; }
        long fallMs = dt;
        if (timer[0] > 0) {
            timer[0] -= dt;
            if (timer[0] > 0) return hold;
            fallMs = -timer[0];   // only the time past the hold counts
            timer[0] = 0;
        }
        return Math.max(v, hold - fallPerMs * fallMs);
    }

    private void balance(long now, int l, int r) {
        boolean lIn = !scale.belowBar(l) && !scale.hot(l), rIn = !scale.belowBar(r) && !scale.hot(r);
        if (lIn && rIn) { sumL += scale.db(l); sumR += scale.db(r); balanceN++; }
        // review I2: "silent" holds only while it lasts; a hard-panned passage is not a dead channel
        // "the other side is alive" = -15 dBFS or more (raw 45 on the A6 table)
        if (scale.belowBar(r) && scale.db(l) >= SILENT_OTHER_DB) { if (silentRSince < 0) silentRSince = now; silentR = now - silentRSince >= SILENT_MS; }
        else if (!scale.belowBar(r)) { silentRSince = -1; silentR = false; }
        if (scale.belowBar(l) && scale.db(r) >= SILENT_OTHER_DB) { if (silentLSince < 0) silentLSince = now; silentL = now - silentLSince >= SILENT_MS; }
        else if (!scale.belowBar(l)) { silentLSince = -1; silentL = false; }
    }

    private void reset() {
        last = -1;
        barL = barR = OFF; holdL = holdR = OFF; timerL = timerR = 0;
        peakL = peakR = prevL = prevR = hotCountL = hotCountR = 0;
        hotL = hotR = false;
        armedL = armedR = true;
        levelMisses = specMisses = 0;
        Arrays.fill(spec, 0); Arrays.fill(specHold, 0); Arrays.fill(specTimer, 0);
        Arrays.fill(specShown, 0); shownL = shownR = OFF; frameAt = -1; avgPower = -1;
        for (Tail tl : specTail) tl.reset();
        tailL.reset(); tailR.reset();
        sumL = sumR = 0; balanceN = 0;
        silentLSince = silentRSince = -1; silentL = silentR = false;
        stats.reset();
    }

    /**
     * 1.0.19-beta.2 (S1, Michael: the stock spectrum is "way more responsive… ours feels laggy"): called once per
     * drawn frame. Drawn values jump up to a new reading at once and fall back smoothly between readings, so the
     * meter moves at screen rate instead of in steps at the poll rate. Returns true while anything is still
     * falling, so the view keeps asking for frames only then.
     */
    boolean frame(long now) {
        long dt = frameAt < 0 ? 0 : Math.max(0, now - frameAt);
        frameAt = now;
        boolean moving = false;
        for (int i = 0; i < 20; i++) {
            int aim = specTail[i].target();   // F1: lower than the reading while the player's value falls
            specShown[i] = chase(specShown[i], aim, SPEC_FALL_PER_MS * dt);
            moving |= specShown[i] > aim;
        }
        double barFall = BAR_FALL_DB_PER_MS * scale.rawPerDb() * dt;
        shownL = chase(shownL, tailL.target(), barFall);
        shownR = chase(shownR, tailR.target(), barFall);
        return moving || shownL > tailL.target() || shownR > tailR.target();
    }

    private static double chase(double shown, int target, double fall) {
        return target >= shown ? target : Math.max(target, shown - fall);
    }

    int shownSpec(int i) { return (int) Math.round(specShown[i]); }
    int shownBarL() { return (int) Math.round(shownL); }
    int shownBarR() { return (int) Math.round(shownR); }

    /**
     * 1.0.19-beta.2 (Rich P.): tap PEAK on the Level page to start PEAK and HOT COUNT over without leaving the
     * track. The live bars, spectrum and balance carry on.
     */
    void clearPeak() {
        peakL = peakR = 0;
        hotCountL = hotCountR = 0;
        hotL = hotR = false;
        armedL = armedR = true;
        stats.clear();   // 1.0.21 (R1): MIN and the estimates start over too
    }

    /** 1.0.19-beta.1: set before update(); a different scale starts the track over. */
    void setScale(LevelScale s) {
        if (s == null) s = LevelScale.A6;
        if (s != scale) { scale = s; reset(); }
    }

    LevelScale scale() { return scale; }

    LevelStats stats() { return stats; }

    /** 1.0.25 (MZ1): the estimated average level in dBFS (left channel), NaN with none. A6 spectrum only: the A8's
     *  bands stop near 1 kHz and the A10's heights are unmeasured, so an average there would be a guess. */
    double avgDb() { return scale != LevelScale.A6 || avgPower < 0 ? Double.NaN : TrimScale.db(avgPower); }

    /** 1.0.25 (AV1): whether this model has an average at all (see avgDb), so the PEAK / AVG switch can show. */
    boolean hasAvg() { return scale == LevelScale.A6; }

    int barL() { return barL; }
    int barR() { return barR; }
    int holdL() { return (int) Math.round(holdL); }
    int holdR() { return (int) Math.round(holdR); }
    int peakL() { return peakL; }
    int peakR() { return peakR; }
    int peak() { return Math.max(peakL, peakR); }
    boolean hotL() { return hotL; }
    boolean hotR() { return hotR; }
    boolean hot() { return hotL || hotR; }
    int hotCountL() { return hotCountL; }
    int hotCountR() { return hotCountR; }
    int[] spec() { return spec; }
    int[] specHold() { for (int i = 0; i < 20; i++) specHoldOut[i] = (int) Math.round(specHold[i]); return specHoldOut; }

    /** L minus R in dB over this track, or NaN with too few readings inside the window. */
    private double diff() { return balanceN < MIN_BALANCE_READINGS ? Double.NaN : (sumL - sumR) / balanceN; }

    String balanceText() {
        if (silentR) return "R silent";
        if (silentL) return "L silent";
        double d = diff();
        if (Double.isNaN(d)) return "—";
        double a = Math.abs(d);
        String v = String.format(Locale.US, "%.1f", a);
        if (a < 0.5) return "Centred · " + v + " dB";
        if (a < 3) return (d > 0 ? "L" : "R") + " +" + v + " dB";
        return (d > 0 ? "R" : "L") + " weak · " + v + " dB lower";
    }

    boolean balanceWarn() {
        if (silentL || silentR) return true;
        double d = diff();
        return !Double.isNaN(d) && Math.abs(d) >= 3;
    }

    /**
     * The plain-words note under a balance warning, or null. The meter reads what the PLAYER sends (before any
     * cable or amp), so it points at the recording or the player's settings, never at a cable (review I2).
     */
    String balanceNote() {
        if (!balanceWarn()) return null;
        if (silentR || silentL) {
            String s = silentR ? "R" : "L";
            return "No signal on " + s + " in what the player is sending right now. If it lasts, check the recording or the player's balance settings.";
        }
        String side = balanceText().substring(0, 1);
        return side + " is lower for the whole track in what the player is sending: the recording itself, or a balance or EQ setting.";
    }

    static final String HOT_EQ_NOTE = "EQ is on, and the meter reads after it, so a boost can push the output to the top. For headroom, lower EQ GAIN in your EQ preset (tap EQ, then open the preset).";

    /**
     * 1.0.18-beta.1: the note under the Level page readouts when this track went HOT while the EQ was really
     * changing the samples, or null. Measured 2026-12-02 (fw 1.6.40): the meter follows the EQ curve, and the
     * EQ's own EQ GAIN does not move when a band is boosted, so it is the setting to point at.
     */
    String hotNote(boolean eqApplied) {
        return hotNote(eqApplied, false);
    }

    static final String HOT_DSD_NOTE = "DSD reads about 6 dB hot on this meter, so a loud SACD reaches the top. It goes to your DAC as DSD, untouched, so nothing is clipped.";

    /**
     * 1.0.22-beta.1 (Michael 12/15, Toys In The Attic SACD, HOT COUNT 57 in a minute): on DSD sent out as DSD, the
     * player's meter reads about 6 dB above foobar's 0 dB DSD conversion (measured: foobar peak -4.1 dB pins this
     * meter), so a loud SACD lights HOT on most peaks while nothing in the audio path can clip. The EQ note wins
     * when the EQ is really changing the samples (DSD can't leave as DSD then anyway).
     */
    String hotNote(boolean eqApplied, boolean dsdOut) {
        if (!hot()) return null;
        if (eqApplied) return HOT_EQ_NOTE;
        return dsdOut ? HOT_DSD_NOTE : null;
    }

    /** 1.0.25 (AV1): the average reads high on DSD too (Gen 1 log 12/23, "Gouge Away": about 8 dB over PCM, rough). */
    static final String AVG_DSD_NOTE = "DSD reads about 6 dB hot on this meter, so the average reads high too. It goes to your DAC as DSD, untouched.";

    /** The Level page's note: the HOT ones first; in AVG on DSD, that the average reads high even with HOT dark. */
    String levelNote(boolean eqApplied, boolean dsdOut, boolean avgMode) {
        String n = hotNote(eqApplied, dsdOut);
        if (avgMode && dsdOut && (n == null || HOT_DSD_NOTE.equals(n))) return AVG_DSD_NOTE;
        return n;
    }

    /** True when the note is a reassuring DSD one, drawn quieter than the amber EQ warning. */
    static boolean isDsdNote(String note) { return HOT_DSD_NOTE.equals(note) || AVG_DSD_NOTE.equals(note); }

    /** -6..+6, positive = R louder; one segment per dB, 0 when centred or unknown. */
    int balanceSegments() {
        if (silentR) return -6;
        if (silentL) return 6;
        double d = diff();
        if (Double.isNaN(d) || Math.abs(d) < 0.5) return 0;
        return (int) Math.max(-6, Math.min(6, Math.round(-d)));
    }
}
