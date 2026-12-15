package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * 1.0.22-beta.1: the DMP-A10 scale, from Jos V.'s meter-calibration run (A10, fw 1.6.40, DSP off, 2026-12-15):
 * raw = 148 + 2.5 x dBFS, the A8 line moved up 8.4 dB; the meter tops out at about -8.4 dBFS, so no HOT.
 */
public class LevelScaleA10Test {
    private static final LevelScale A10 = LevelScale.A10;

    /** Jos's four readable steps (raw inferred from the bars through the A6 table, about ±3 counts). */
    @Test public void readsJosSteps() {
        assertEquals(-10, A10.db(123), 1.5);
        assertEquals(-20, A10.db(98), 1.5);
        assertEquals(-30, A10.db(73), 1.5);
        assertEquals(-40, A10.db(48), 1.5);
    }

    /** The same slope as the A8, 8.4 dB lower, for any raw value below the top. */
    @Test public void isTheA8LineShifted() {
        for (int raw = 20; raw < 127; raw++) {
            if (Double.isInfinite(A10.db(raw))) continue;
            assertEquals(LevelScale.A8.db(raw) - 8.4, A10.db(raw), 1e-9);
        }
    }

    /** Michael 12/15: the top reads "−8 dB or above", and there is no HOT on an A10. */
    @Test public void topIsMinus8OrAboveAndNoHot() {
        assertTrue(A10.pinned(127));
        assertTrue(A10.pinned(140));
        assertFalse(A10.pinned(126));
        assertEquals("−8 dB or above", A10.peakText(127));
        assertEquals(">−8", A10.shortText(127));
        assertEquals("−8", A10.topText());
        for (int raw = 0; raw <= 140; raw++) assertFalse("no HOT at raw " + raw, A10.hot(raw));
        assertFalse(A10.hasHot());
        assertTrue(LevelScale.A6.hasHot());
        assertTrue(LevelScale.A8.hasHot());
    }

    @Test public void numbersBelowTheTop() {
        assertEquals("−10.0 dB", A10.peakText(123));
        assertEquals("−19.8", A10.shortText(98));
        assertArrayEquals(new String[]{"", "≥−8"}, LevelStats.levelCell(A10, 127));
        assertArrayEquals(new String[]{"", "−19.8"}, LevelStats.levelCell(A10, 98));
    }

    @Test public void floorAt45() {
        assertTrue(Double.isInfinite(A10.db(0)));
        assertTrue(Double.isInfinite(A10.db(34)));    // -45.01
        assertFalse(Double.isInfinite(A10.db(35)));   // -44.6
        assertEquals("below −45 dB", A10.peakText(20));
        assertEquals("<−45", A10.shortText(20));
    }

    /** The bar keeps the A6 window: pinned lights to about -8.4, never the last segment. */
    @Test public void barNeverFillsOnA10() {
        int n = 48;
        int top = A10.barLit(127, n);
        assertTrue(top > 0 && top < n - 1);
        assertEquals(0, A10.barLit(90, n));   // -21.5 dBFS: under the bar's -20 window
    }

    /** Only A10 model names get the A10 scale; A8 and the rest keep theirs. */
    @Test public void modelRouting() {
        assertSame(LevelScale.A10, LevelScale.forModel("DMP-A10"));
        assertSame(LevelScale.A10, LevelScale.forModel("dmp-a10"));
        assertSame(LevelScale.A8, LevelScale.forModel("DMP-A8"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-T10"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-A6"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-A100"));
        assertSame(LevelScale.A6, LevelScale.forModel(null));
    }

    /** The A6 still reads "−1 dB or above" through the new pinned/topText path. */
    @Test public void a6TopUnchanged() {
        assertTrue(LevelScale.A6.pinned(127));
        assertEquals("−1", LevelScale.A6.topText());
        assertArrayEquals(new String[]{"", "≥−1"}, LevelStats.levelCell(LevelScale.A6, 127));
        assertFalse(LevelScale.A8.pinned(127));
    }
}
