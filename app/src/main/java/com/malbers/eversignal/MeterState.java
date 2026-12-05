package com.malbers.eversignal;

import java.util.Arrays;
import java.util.Locale;

/**
 * Everything the level meter shows for the current track, fed one reading at a time (raw getVuData /
 * getSpectrumData values). Pure logic, no Android: tested in MeterStateTest. A track change resets it.
 */
final class MeterState {
    static final int OFF = 25;                 // the meter's floor (silence, or below -20 dBFS)
    static final long HOLD_MS = 1500, SILENT_MS = 3000;
    static final int MIN_BALANCE_READINGS = 20;
    static final double SILENT_OTHER_DB = -15;

    private String key;
    /** 1.0.19-beta.1: the model's raw-to-dB scale (A6 table unless the player is a DMP-A8). */
    private LevelScale scale = LevelScale.A6;
    private long last = -1;
    private int barL = OFF, barR = OFF, holdL = OFF, holdR = OFF;
    private long timerL, timerR;
    private int peakL, peakR, prevL, prevR, hotCountL, hotCountR;
    private boolean hotL, hotR, armedL = true, armedR = true;
    private final int[] spec = new int[20], specHold = new int[20];
    private final long[] specTimer = new long[20];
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
            barL = barR = holdL = holdR = OFF;
            timerL = timerR = 0;
            Arrays.fill(spec, 0); Arrays.fill(specHold, 0); Arrays.fill(specTimer, 0);
            silentLSince = silentRSince = -1;
            return;
        }
        if (rawL == null || rawR == null) {
            barL = barR = OFF;
        } else {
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
        }
        long[] t = {timerL};
        holdL = hold(holdL, barL, t, dt); timerL = t[0];
        t[0] = timerR;
        holdR = hold(holdR, barR, t, dt); timerR = t[0];
        if (spectrum == null || spectrum.length != 20) Arrays.fill(spec, 0);
        else System.arraycopy(spectrum, 0, spec, 0, 20);
        for (int i = 0; i < 20; i++) {
            t[0] = specTimer[i];
            specHold[i] = hold(specHold[i], spec[i], t, dt);
            specTimer[i] = t[0];
        }
    }

    private static int hold(int hold, int v, long[] timer, long dt) {
        if (v >= hold) { timer[0] = HOLD_MS; return v; }
        if (timer[0] > 0) { timer[0] -= dt; if (timer[0] > 0) return hold; }
        return v;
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
        barL = barR = holdL = holdR = OFF; timerL = timerR = 0;
        peakL = peakR = prevL = prevR = hotCountL = hotCountR = 0;
        hotL = hotR = false;
        armedL = armedR = true;
        Arrays.fill(spec, 0); Arrays.fill(specHold, 0); Arrays.fill(specTimer, 0);
        sumL = sumR = 0; balanceN = 0;
        silentLSince = silentRSince = -1; silentL = silentR = false;
    }

    /** 1.0.19-beta.1: set before update(); a different scale starts the track over. */
    void setScale(LevelScale s) {
        if (s == null) s = LevelScale.A6;
        if (s != scale) { scale = s; reset(); }
    }

    LevelScale scale() { return scale; }

    int barL() { return barL; }
    int barR() { return barR; }
    int holdL() { return holdL; }
    int holdR() { return holdR; }
    int peakL() { return peakL; }
    int peakR() { return peakR; }
    int peak() { return Math.max(peakL, peakR); }
    boolean hotL() { return hotL; }
    boolean hotR() { return hotR; }
    boolean hot() { return hotL || hotR; }
    int hotCountL() { return hotCountL; }
    int hotCountR() { return hotCountR; }
    int[] spec() { return spec; }
    int[] specHold() { return specHold; }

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
        return hot() && eqApplied ? HOT_EQ_NOTE : null;
    }

    /** -6..+6, positive = R louder; one segment per dB, 0 when centred or unknown. */
    int balanceSegments() {
        if (silentR) return -6;
        if (silentL) return 6;
        double d = diff();
        if (Double.isNaN(d) || Math.abs(d) < 0.5) return 0;
        return (int) Math.max(-6, Math.min(6, Math.round(-d)));
    }
}
