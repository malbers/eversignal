package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.2: tap to clear PEAK + HOT COUNT (Rich P.), and the DMP-A8's own spectrum labels (Rich's sweep video). */
public class Fixes119b2Test {
    private static final int[] SPEC = new int[20];

    @Test public void clearPeakEmptiesPeakAndHotCount() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 100, SPEC);
        m.update(100, "a", false, 79, 79, SPEC);
        assertEquals(127, m.peak());
        assertEquals(1, m.hotCountL());
        assertTrue(m.hotL());
        m.clearPeak();
        assertEquals(0, m.peak());
        assertEquals(0, m.peakL());
        assertEquals(0, m.peakR());
        assertEquals(0, m.hotCountL() + m.hotCountR());
        assertFalse(m.hot());
        // counting starts again from the next reading
        m.update(200, "a", false, 90, 80, SPEC);
        assertEquals(90, m.peak());
        m.update(300, "a", false, 127, 80, SPEC);
        assertEquals("re-armed: a new HOT counts", 1, m.hotCountL());
    }

    @Test public void clearPeakKeepsTheTrackAndTheBars() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 100, 100, SPEC);
        m.clearPeak();
        assertEquals("bars still show the live level", 100, m.barL());
        m.update(100, "a", false, 80, 80, SPEC);
        assertEquals("same track, so no reset: the new peak is the new reading", 80, m.peak());
    }

    @Test public void a6BandsUnchanged() {
        assertSame(MeterScale.BANDS, LevelScale.A6.bands());
        assertEquals("50", LevelScale.A6.bands()[0]);
        assertEquals("20k", LevelScale.A6.bands()[19]);
    }

    /** Rich P.'s sweep video, 2026-12-04: the A8 Gen 2's 20 bands run ~40 Hz to ~1 kHz, about 4 per octave. */
    @Test public void a8BandsFromTheSweep() {
        String[] b = LevelScale.A8.bands();
        assertEquals(20, b.length);
        // tones seen in the video, and the column each one peaked in
        assertNear(100, b[5]);
        assertNear(200, b[10]);
        assertNear(400, b[14]);
        assertNear(800, b[18]);
        assertNear(1000, b[19]);
        // rising, never the A6's 20k
        for (int i = 1; i < 20; i++) assertTrue(hz(b[i]) > hz(b[i - 1]));
        assertTrue(hz(b[19]) < 1200);
    }

    private static void assertNear(double toneHz, String label) {
        double r = hz(label) / toneHz;
        assertTrue(label + " vs " + toneHz + " Hz", r > 0.8 && r < 1.25);
    }

    private static double hz(String s) {
        return s.endsWith("k") ? Double.parseDouble(s.substring(0, s.length() - 1)) * 1000 : Double.parseDouble(s);
    }
    // ---- S1 (Michael 2026-12-04): the spectrum felt laggy next to the stock one. Rise at once, fall smoothly.

    private static int[] spec(int v) { int[] a = new int[20]; java.util.Arrays.fill(a, v); return a; }

    @Test public void spectrumRisesAtOnceAndFallsSmoothly() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, spec(60));
        m.frame(0);
        assertEquals("rise is instant", 60, m.shownSpec(3));
        m.update(40, "a", false, 79, 79, spec(0));
        assertTrue("still falling, keep drawing", m.frame(100));
        int mid = m.shownSpec(3);
        assertTrue("part way down after 100 ms: " + mid, mid > 0 && mid < 60);
        assertFalse("down by 1 s", m.frame(1000));
        assertEquals(0, m.shownSpec(3));
    }

    @Test public void barsRiseAtOnceAndFallSmoothly() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, SPEC);
        m.frame(0);
        assertEquals(127, m.shownBarL());
        m.update(40, "a", false, 29, 29, SPEC);
        assertTrue(m.frame(60));   // tune 7: the L/R bars fall in ~0.1 s, so look early
        assertTrue("part way down: " + m.shownBarL(), m.shownBarL() > 29 && m.shownBarL() < 127);
        m.update(80, "a", false, 29, 29, SPEC);   // the level settles: the bar shows it
        m.frame(2000);
        assertEquals(29, m.shownBarL());
        assertEquals("PEAK still reads the raw top", 127, m.peak());
    }

    @Test public void spectrumPeakMarkHoldsShorterThanTheBars() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, spec(50));
        m.update(500, "a", false, 79, 79, spec(10));
        assertEquals(50, m.specHold()[0]);
        m.update(700, "a", false, 79, 79, spec(10));
        assertEquals("spectrum mark gone after ~0.6 s", 10, m.specHold()[0]);
        assertEquals("level bar mark still held", 127, m.holdL());
    }

    @Test public void idleFrameDoesNotAskForMore() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, spec(20));
        m.frame(0);
        assertFalse("nothing falling: no extra redraws", m.frame(16));
    }

    // ---- F1 (Michael 2026-12-04): the player's own data falls slowly (~0.5 s tail, measured with beeps). While
    // its value is falling, EverSignal drops the bar 3x as fast; once it stops falling, the bar shows it again.

    @Test public void tailFallsFasterThanThePlayersData() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, spec(60));
        m.frame(0);
        m.update(47, "a", false, 79, 79, spec(56));   // the player's slow tail, ~4 per read
        m.update(94, "a", false, 79, 79, spec(52));
        m.update(141, "a", false, 79, 79, spec(48));
        m.frame(300);
        assertTrue("well below the player's 48: " + m.shownSpec(0), m.shownSpec(0) <= 24);
    }

    @Test public void heldNoteStaysPut() {
        MeterState m = new MeterState();
        for (int i = 0; i < 6; i++) { m.update(i * 47, "a", false, 79, 79, spec(40)); m.frame(i * 47); }
        assertEquals(40, m.shownSpec(0));
        assertFalse(m.frame(400));
    }

    @Test public void tailEndsAndTheBarComesBackToTheData() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, spec(50));
        m.update(47, "a", false, 79, 79, spec(40));
        m.frame(47);
        m.frame(400);
        assertTrue("dropped during the tail", m.shownSpec(0) < 40);
        m.update(447, "a", false, 79, 79, spec(40));   // the level held: no longer a tail
        m.frame(447);
        assertEquals(40, m.shownSpec(0));
    }

    @Test public void levelBarTailFallsFasterToo() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 100, 100, SPEC);
        m.frame(0);
        m.update(47, "a", false, 95, 95, SPEC);
        m.update(94, "a", false, 90, 90, SPEC);
        m.frame(300);
        assertTrue("below the player's 90: " + m.shownBarL(), m.shownBarL() < 85);
        assertEquals("PEAK untouched", 100, m.peak());
    }
}
