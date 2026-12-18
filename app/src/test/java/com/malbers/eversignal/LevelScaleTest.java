package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.1: the A8's linear 50 dB meter scale next to the A6 table (Rich P.'s A8 Gen 2 data, 2026-12-04). */
public class LevelScaleTest {

    /** Rich P., A8 Gen 2, EverSignal 1.0.17, 1 kHz tones, getVuData raw (L = R). */
    @Test public void a8ReadsRichsFourTones() {
        assertEquals(-10, LevelScale.A8.db(102), 0.5);
        assertEquals(-20, LevelScale.A8.db(76), 0.5);
        assertEquals(-30, LevelScale.A8.db(50), 0.5);
        assertEquals(-40, LevelScale.A8.db(25), 0.5);
        assertEquals(0, LevelScale.A8.db(127), 1e-9);
        assertEquals("never above 0", 0, LevelScale.A8.db(140), 1e-9);
    }

    @Test public void a8FloorAt45() {
        assertFalse(Double.isInfinite(LevelScale.A8.db(13)));   // -44.9
        assertTrue(Double.isInfinite(LevelScale.A8.db(12)));    // -45.3
        assertTrue(Double.isInfinite(LevelScale.A8.db(0)));
        assertEquals("below −45 dB", LevelScale.A8.peakText(5));
        assertEquals("<−45", LevelScale.A8.shortText(5));
    }

    /** HOT: the same dBFS edge as the A6 (about -2 dBFS): raw 122 = -1.97 dBFS. Re-arms at raw 119 (-3.1 dBFS). */
    @Test public void a8HotEdge() {
        assertTrue(LevelScale.A8.hot(127));
        assertTrue(LevelScale.A8.hot(122));
        assertFalse(LevelScale.A8.hot(121));
        assertEquals(119, LevelScale.A8.rearm());
        assertTrue(LevelScale.A8.db(122) >= -2.0);
        assertTrue(LevelScale.A8.db(121) < -2.0);
    }

    /** W1 (Michael): the A8 shows its real number, -45..0, never "or above" or "below -20". */
    @Test public void a8PeakTextIsTheNumber() {
        assertEquals("−9.8 dB", LevelScale.A8.peakText(102));
        assertEquals("−30.3 dB", LevelScale.A8.peakText(50));
        assertEquals("0.0 dB", LevelScale.A8.peakText(127));
        assertEquals("−0.4 dB", LevelScale.A8.peakText(126));
        assertEquals("−0.4", LevelScale.A8.shortText(126));
        assertEquals("−30.3", LevelScale.A8.shortText(50));
        assertFalse(LevelScale.A8.topsOut());
        assertEquals("−45 dB", LevelScale.A8.floorText());
    }

    /** W1: the bar window stays -20..-1 on the A8; HOT fills it, under -20 lights nothing. */
    @Test public void a8BarKeepsTheA6Window() {
        int n = 30;
        assertEquals(n, LevelScale.A8.barLit(122, n));
        assertEquals(0, LevelScale.A8.barLit(75, n));           // -20.5
        assertTrue(LevelScale.A8.belowBar(75));
        assertTrue(LevelScale.A8.belowBar(76));                 // -20.08
        assertFalse(LevelScale.A8.belowBar(77));                // -19.69
        assertEquals(LevelScale.A6.barLit(64, n), LevelScale.A8.barLit(102, n), 1);   // both about -10 dB
    }

    /** Every DMP-A8 (Michael, 2026-12-04: Gen 1 too); every other model keeps the A6 table. */
    @Test public void scaleByModel() {
        assertSame(LevelScale.A8, LevelScale.forModel("DMP-A8"));
        assertSame(LevelScale.A8, LevelScale.forModel("dmp-a8 gen 2"));
        assertSame(LevelScale.A8, LevelScale.forModel("DMP-A8 Master"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-A6"));
        assertSame("1.0.22-beta.1: the A10 has its own scale", LevelScale.A10, LevelScale.forModel("DMP-A10"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-T8"));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-T10"));
        assertSame(LevelScale.A6, LevelScale.forModel("Eversolo Play"));
        assertSame(LevelScale.A6, LevelScale.forModel(null));
        assertSame(LevelScale.A6, LevelScale.forModel(""));
    }

    /** The A6 must not change by one count: LevelScale.A6 is the old MeterScale, raw 0..140, every method. */
    @Test public void a6IsUnchanged() {
        for (int raw = 0; raw <= 140; raw++) {
            assertEquals(MeterScale.db(raw), LevelScale.A6.db(raw), 0);
            assertEquals(MeterScale.hot(raw), LevelScale.A6.hot(raw));
            assertEquals(MeterScale.peakText(raw), LevelScale.A6.peakText(raw));
            assertEquals(raw < MeterScale.RAW[0], LevelScale.A6.belowBar(raw));
            for (int n : new int[] {30, 48}) assertEquals(MeterScale.barLit(raw, n), LevelScale.A6.barLit(raw, n));
        }
        assertEquals(MeterScale.HOT_REARM, LevelScale.A6.rearm());
        assertTrue(LevelScale.A6.topsOut());
        assertEquals("−20 dB", LevelScale.A6.floorText());
        assertEquals(">−1", LevelScale.A6.shortText(127));
        assertEquals("<−20", LevelScale.A6.shortText(20));
        assertEquals("−10.0", LevelScale.A6.shortText(64));
    }

    // ---- MeterState on the A8 ----

    private static final int[] SPEC = new int[20];

    @Test public void meterStateDefaultsToA6() {
        assertSame(LevelScale.A6, new MeterState().scale());
    }

    @Test public void a8HotCountUsesTheA8Edge() {
        MeterState m = new MeterState();
        m.setScale(LevelScale.A8);
        m.update(0, "a", false, 112, 112, SPEC);     // -6 dBFS
        assertFalse(m.hot());
        m.update(100, "a", false, 124, 112, SPEC);   // -1.2 dBFS: HOT on the A8 (on the A6 table it is not)
        assertTrue(m.hotL());
        assertEquals(1, m.hotCountL());
        m.update(200, "a", false, 121, 112, SPEC);   // jitter just under the edge: not re-armed
        m.update(300, "a", false, 124, 112, SPEC);
        assertEquals(1, m.hotCountL());
        m.update(400, "a", false, 119, 112, SPEC);   // -3.1: re-armed
        m.update(500, "a", false, 124, 112, SPEC);
        assertEquals(2, m.hotCountL());
    }

    @Test public void a8BalanceAndSilenceUseDb() {
        MeterState m = new MeterState();
        m.setScale(LevelScale.A8);
        // L -10 dBFS, R -40 dBFS (below the bar window) for over 3 s: R silent, as on the A6
        for (int i = 0; i <= 40; i++) m.update(i * 100L, "a", false, 102, 25, SPEC);
        assertEquals("R silent", m.balanceText());
        MeterState c = new MeterState();
        c.setScale(LevelScale.A8);
        for (int i = 0; i < 30; i++) c.update(i * 100L, "a", false, 102, 102, SPEC);
        assertTrue(c.balanceText().startsWith("Centred"));
    }

    @Test public void scaleChangeResets() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, SPEC);
        assertTrue(m.hot());
        m.setScale(LevelScale.A8);
        assertFalse("a new scale starts clean", m.hot());
        m.setScale(LevelScale.A8);
        m.update(100, "a", false, 124, 124, SPEC);
        m.setScale(LevelScale.A8);
        assertTrue("same scale again keeps state", m.hot());
    }
}
