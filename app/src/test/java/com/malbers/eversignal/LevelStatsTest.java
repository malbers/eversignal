package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/** 1.0.21 (R1, Rich P.'s "monitor mode"): the Level page's NUMBERS view. */
public class LevelStatsTest {
    private static final int[] SPEC = new int[20];
    private static final LevelScale A6 = LevelScale.A6, A8 = LevelScale.A8;

    /** Expected power average of raw readings, in dBFS, worked out here independently. */
    private static double powerAvg(LevelScale s, int... raws) {
        double sum = 0;
        for (int r : raws) sum += Math.pow(10, s.db(r) / 10);
        return 10 * Math.log10(sum / raws.length);
    }

    /** n readings 40 ms apart from t0, alternating a and b, both channels. Returns the next time. */
    private static long feed(LevelStats st, LevelScale s, long t0, int n, int a, int b) {
        for (int i = 0; i < n; i++) st.read(t0 + i * 40L, false, i % 2 == 0 ? a : b, i % 2 == 0 ? a : b, s);
        return t0 + n * 40L;
    }

    // ---------------------------------------------------------------- estimators

    @Test public void rmsIsThePowerAverageOfTheReadings() {
        LevelStats st = new LevelStats();
        feed(st, A8, 0, 50, 127, 64);   // 0 dBFS and -24.8 dBFS, half each
        assertEquals(powerAvg(A8, 127, 64), st.rmsL(), 1e-9);
        assertEquals(st.rmsL(), st.rmsR(), 1e-9);
        assertEquals(-2.99, st.rmsL(), 0.02);   // hand check: (1 + 0.0033) / 2 = 0.5017 -> -3.0 dB
    }

    @Test public void rmsNeedsEnoughReadings() {
        LevelStats st = new LevelStats();
        feed(st, A8, 0, LevelStats.MIN_RMS_READINGS - 1, 100, 100);
        assertTrue(Double.isNaN(st.rmsL()));
        feed(st, A8, 10_000, 1, 100, 100);
        assertFalse(Double.isNaN(st.rmsL()));
    }

    @Test public void crestIsMaxMinusRms() {
        assertEquals(13.8, LevelStats.crest(-1.3, -15.1), 1e-9);
        assertTrue(Double.isNaN(LevelStats.crest(-1.3, Double.NaN)));
        assertTrue(Double.isNaN(LevelStats.crest(Double.NEGATIVE_INFINITY, -15)));
    }

    /** Same method as DrMeter: RMS of the loudest 20% of blocks vs the SECOND-highest block peak. */
    @Test public void drUsesTheDrMeterMethod() {
        double[] rms = {-10, -12, -14, -16, -18}, peak = {-1, -2, -3, -4, -5};
        double[] ra = new double[5], pa = new double[5];
        for (int i = 0; i < 5; i++) { ra[i] = Math.pow(10, rms[i] / 20); pa[i] = Math.pow(10, peak[i] / 20); }
        // 5 blocks: top 20% = the -10 block; second-highest peak = -2; DR = -2 - (-10) = 8
        assertEquals(8.0, LevelStats.dr(ra, pa, 5), 1e-9);
        // 10 blocks: top 20% = two blocks, RMS of their amplitudes
        double[] r10 = new double[10], p10 = new double[10];
        for (int i = 0; i < 10; i++) { r10[i] = Math.pow(10, (-10 - i) / 20.0); p10[i] = Math.pow(10, -1 / 20.0); }
        double top = Math.sqrt((Math.pow(r10[0], 2) + Math.pow(r10[1], 2)) / 2);
        assertEquals(-1 - 20 * Math.log10(top), LevelStats.dr(r10, p10, 10), 1e-9);
    }

    @Test public void readingsFallIntoThreeSecondBlocks() {
        LevelStats st = new LevelStats();
        for (int i = 0; i <= 375; i++) st.read(i * 40L, false, 100, 100, A8);   // 0 .. 15.0 s
        assertEquals(5, st.blocks());
        assertFalse(Double.isNaN(st.drL()));
    }

    @Test public void drOnASteadyPatternMatchesTheBlockMaths() {
        LevelStats st = new LevelStats();
        // L: loud 0 dBFS reading then three at -24.8, over and over; R: steady -24.8 (DR 0)
        for (int i = 0; i < 400; i++) st.read(i * 40L, false, i % 4 == 0 ? 127 : 64, 64, A8);
        double blockRms = powerAvg(A8, 127, 64, 64, 64);   // every block holds the same mix (75 readings, close enough)
        assertEquals(0 - blockRms, st.drL(), 0.15);
        assertEquals(0, st.drR(), 1e-9);
    }

    @Test public void drNeedsTwoBlocks() {
        LevelStats st = new LevelStats();
        for (int i = 0; i <= 74; i++) st.read(i * 40L, false, 100, 100, A8);
        assertTrue(Double.isNaN(st.drL()));
        for (int i = 75; i <= 150; i++) st.read(i * 40L, false, 100, 100, A8);
        assertEquals(2, st.blocks());
        assertFalse(Double.isNaN(st.drL()));
    }

    // ---------------------------------------------------------------- floor

    @Test public void readingsAtTheFloorDoNotCount() {
        LevelStats st = new LevelStats();
        feed(st, A6, 0, 60, 79, 20);   // A6: raw 79 = -6 dBFS, raw 20 = below -20 (the floor)
        assertEquals(-6.0, st.rmsL(), 1e-9);   // only the -6 readings count
        LevelStats silent = new LevelStats();
        feed(silent, A6, 0, 200, 20, 20);
        assertTrue("too few above the floor", Double.isNaN(silent.rmsL()));
        assertTrue(Double.isNaN(silent.drL()));
    }

    @Test public void floorReadingShowsTheScalesFloorTextNeverANumber() {
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, 20));
        assertArrayEquals(new String[]{"below", "−45"}, LevelStats.levelCell(A8, 5));
        assertArrayEquals(new String[]{"", "−6.0"}, LevelStats.levelCell(A6, 79));
        assertArrayEquals(new String[]{"", "—"}, LevelStats.levelCell(A6, LevelStats.NONE));   // nothing read yet
    }

    /** The A6 meter tops out at -1: its HOT reads "-1 or above", the A8 reads on to 0. */
    @Test public void a6VsA8Scale() {
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, 26));
        assertArrayEquals(new String[]{"", "−39.8"}, LevelStats.levelCell(A8, 26));
        assertArrayEquals(new String[]{"", "≥−1"}, LevelStats.levelCell(A6, 127));
        assertArrayEquals(new String[]{"", "0.0"}, LevelStats.levelCell(A8, 127));
        // crest on a topped-out A6 is a lower bound
        assertEquals("≥13.8", LevelStats.crestText(A6, 127, -14.8));
        assertEquals("13.8", LevelStats.crestText(A8, 127, -13.8));
        assertEquals("—", LevelStats.crestText(A6, 20, -14.8));
    }

    @Test public void estimateTexts() {
        assertEquals("−15.1", LevelStats.dbText(-15.08));
        assertEquals("—", LevelStats.dbText(Double.NaN));
        assertEquals("DR13", LevelStats.drText(12.6));
        assertEquals("—", LevelStats.drText(Double.NaN));
    }

    // ---------------------------------------------------------------- MIN

    @Test public void minIsTheLowestLevelWhilePlaying() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 64);   // -6 and -10
        t = feed(st, A6, t, 10, 45, 79);        // -15
        feed(st, A6, t, 10, 79, 79);
        assertEquals(45, st.minL());
    }

    @Test public void minIgnoresPausedReadings() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 79);
        for (int i = 0; i < 20; i++) st.read(t + i * 40L, true, 30, 30, A6);   // paused: the meter falls
        assertEquals(79, st.minL());
    }

    /** Right after a track starts or play resumes, the player's meter is still rising: not music yet. */
    @Test public void minIgnoresTheFirstMomentAfterStartOrResume() {
        LevelStats st = new LevelStats();
        st.read(0, false, 35, 35, A6);    // rising
        st.read(40, false, 57, 57, A6);
        long t = feed(st, A6, 80, 60, 79, 79);
        assertEquals(79, st.minL());
        for (int i = 0; i < 5; i++) st.read(t + i * 40L, true, 25, 25, A6);   // pause
        t += 400;
        st.read(t, false, 30, 30, A6);    // resume: rising again
        feed(st, A6, t + 40, 60, 79, 79);
        assertEquals(79, st.minL());
    }

    /** Silence inside a track is real; silence the track ENDS in is the gap before the next one. */
    @Test public void floorCountsForMinOnlyWhenMusicFollows() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 79);
        t = feed(st, A6, t, 20, 20, 20);   // a silent passage
        assertEquals("not yet: could be the gap", 79, st.minL());
        feed(st, A6, t, 5, 79, 79);        // music again: it was inside the track
        assertTrue(Double.isInfinite(A6.db(st.minL())));

        LevelStats end = new LevelStats();
        t = feed(end, A6, 0, 50, 79, 79);
        feed(end, A6, t, 20, 20, 20);      // the end of the track, then the key changes (reset)
        assertEquals(79, end.minL());
    }

    @Test public void minFloorTextComesFromTheScale() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 79);
        t = feed(st, A6, t, 10, 20, 20);
        feed(st, A6, t, 5, 79, 79);
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, st.minL()));
    }

    // ---------------------------------------------------------------- NOW

    @Test public void nowUpdatesAboutFourTimesASecond() {
        LevelStats st = new LevelStats();
        st.read(0, false, 79, 64, A6);
        assertEquals(79, st.nowL()); assertEquals(64, st.nowR());
        st.read(40, false, 45, 45, A6);
        assertEquals("held", 79, st.nowL());
        st.read(240, false, 57, 57, A6);
        assertEquals("held", 79, st.nowL());
        st.read(250, false, 105, 105, A6);
        assertEquals(105, st.nowL());
        st.read(300, true, 25, 25, A6);
        assertEquals("paused: nothing", LevelStats.NONE, st.nowL());
    }

    // ---------------------------------------------------------------- resets, via MeterState

    @Test public void trackChangeResetsEverything() {
        MeterState m = new MeterState();
        for (int i = 0; i < 400; i++) m.update(i * 40L, "a", false, 79, 64, SPEC);
        assertFalse(Double.isNaN(m.stats().rmsL()));
        assertFalse(Double.isNaN(m.stats().drL()));
        m.update(16_000, "b", false, 79, 64, SPEC);
        assertTrue(Double.isNaN(m.stats().rmsL()));
        assertTrue(Double.isNaN(m.stats().drL()));
        assertEquals(LevelStats.NONE, m.stats().minL());
        assertEquals(0, m.stats().blocks());
    }

    @Test public void tapToClearClearsMaxMinAndEstimates() {
        MeterState m = new MeterState();
        for (int i = 0; i < 400; i++) m.update(i * 40L, "a", false, i == 300 ? 105 : 79, 64, SPEC);
        assertEquals(105, m.peakL());
        m.clearPeak();
        assertEquals("MAX = PEAK, cleared", 0, m.peakL());
        assertEquals(LevelStats.NONE, m.stats().minL());
        assertTrue(Double.isNaN(m.stats().rmsL()));
        assertEquals(0, m.stats().blocks());
        m.update(16_040, "a", false, 79, 64, SPEC);
        assertEquals("NOW carries on", 79, m.stats().nowL());
    }

    @Test public void statsFollowTheMeterScale() {
        MeterState m = new MeterState();
        m.setScale(A8);
        for (int i = 0; i < 50; i++) m.update(i * 40L, "a", false, 26, 26, SPEC);   // -39.8 on the A8
        assertEquals(A8.db(26), m.stats().rmsL(), 1e-9);
        m.setScale(A6);   // a different scale starts the track over
        for (int i = 0; i < 50; i++) m.update(2000 + i * 40L, "a", false, 26, 26, SPEC);   // below -20 on the A6
        assertTrue(Double.isNaN(m.stats().rmsL()));
    }

    // ---------------------------------------------------------------- the BARS | NUMBERS switch

    @Test public void barsByDefaultAndTheChoiceIsRemembered() {
        Map<String, Boolean> saved = new HashMap<>();
        LevelStats.Store store = new LevelStats.Store() {
            @Override public boolean get(String k, boolean d) { return saved.getOrDefault(k, d); }
            @Override public void put(String k, boolean v) { saved.put(k, v); }
        };
        assertFalse("bars by default", LevelStats.numbers(store));
        assertTrue(LevelStats.toggle(store));
        assertTrue("remembered", LevelStats.numbers(store));
        assertEquals(Boolean.TRUE, saved.get(LevelStats.PREF));
        assertFalse(LevelStats.toggle(store));
        assertFalse(LevelStats.numbers(store));
    }
}
