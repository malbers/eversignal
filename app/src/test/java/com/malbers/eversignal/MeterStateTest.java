package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

public class MeterStateTest {
    private static final int[] SPEC = {30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30};

    @Test public void peakAndHotLatch() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, SPEC);
        m.update(100, "a", false, 127, 79, SPEC);
        m.update(200, "a", false, 79, 79, SPEC);
        assertEquals(127, m.peak());
        assertTrue(m.hot()); assertTrue(m.hotL()); assertFalse(m.hotR());
        assertEquals(1, m.hotCountL());
        m.update(300, "a", false, 127, 79, SPEC);
        assertEquals(2, m.hotCountL());
        m.update(400, "a", false, 127, 79, SPEC);   // still up: not a new rising edge
        assertEquals(2, m.hotCountL());
    }

    /** 1.0.18-beta.1: the meter reads AFTER the EQ (measured 2026-12-02), so HOT with EQ on points at EQ GAIN. */
    @Test public void hotNoteOnlyWhenHotAndEqApplied() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, SPEC);
        assertNull("not hot", m.hotNote(true));
        m.update(100, "a", false, 127, 79, SPEC);
        assertNull("hot, EQ off", m.hotNote(false));
        String n = m.hotNote(true);
        assertNotNull("hot, EQ on", n);
        assertTrue(n.contains("EQ GAIN"));
        m.update(200, "a", false, 79, 79, SPEC);
        assertNotNull("HOT latches for the track", m.hotNote(true));
        m.update(300, "b", false, 79, 79, SPEC);
        assertNull("new track resets", m.hotNote(true));
    }

    /** 1.0.19-beta.10 (S2): the L/R peak mark holds 0.3 s, then drifts down (~9 dB a second), never below the bar. */
    @Test public void holdDriftsAfterHoldMs() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, SPEC);
        m.update(200, "a", false, 79, 79, SPEC);
        assertEquals(127, m.holdL());
        m.update(1000, "a", false, 79, 79, SPEC);
        assertTrue("drifting, not snapped: " + m.holdL(), m.holdL() > 79 && m.holdL() < 127);
        m.update(10000, "a", false, 79, 79, SPEC);
        assertEquals(79, m.holdL());
    }

    @Test public void resetsOnTrackChange() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, SPEC);
        m.update(100, "b", false, 79, 79, SPEC);
        assertFalse(m.hot());
        assertEquals(0, m.hotCountL());
        assertEquals(79, m.peak());
    }

    @Test public void nullKeyUsesTitle() {
        Track t = new Track();
        t.title = "X";
        assertEquals("title:X", MeterState.keyFor(t));
        t.key = "k1";
        assertEquals("k1", MeterState.keyFor(t));
    }

    @Test public void pauseBlanksKeepsNumbers() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 127, 127, SPEC);
        m.update(100, "a", true, 25, 25, SPEC);
        assertEquals(25, m.barL());
        for (int v : m.spec()) assertEquals(0, v);
        for (int v : m.specHold()) assertEquals(0, v);
        assertEquals(127, m.peak());
        assertTrue(m.hot());
    }

    @Test public void noReadingIsOff() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, SPEC);
        // 1.0.20-beta.3 (E1): dark only after more than MISS_GRACE misses in a row (was: the first miss)
        for (int i = 1; i <= MeterState.MISS_GRACE + 1; i++) m.update(100 * i, "a", false, null, null, null);
        assertEquals(25, m.barL());
        assertEquals(79, m.peak());
        for (int v : m.spec()) assertEquals(0, v);
    }

    @Test public void balanceWeakRight() {
        MeterState m = new MeterState();
        for (int i = 0; i < 200; i++) m.update(i * 100L, "a", false, 79, 57, SPEC);
        assertTrue(m.balanceText(), m.balanceText().startsWith("R weak"));
        assertTrue(m.balanceWarn());
        assertTrue(m.balanceSegments() < 0);
    }

    @Test public void balanceCentred() {
        MeterState m = new MeterState();
        for (int i = 0; i < 200; i++) m.update(i * 100L, "a", false, 79, 79, SPEC);
        assertEquals("Centred · 0.0 dB", m.balanceText());
        assertFalse(m.balanceWarn());
        assertEquals(0, m.balanceSegments());
    }

    @Test public void balanceTooFewReadings() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, SPEC);
        assertEquals("—", m.balanceText());
    }

    @Test public void silentClearsWhenTheChannelReturns() {   // review I2: a hard-panned intro is not a dead channel
        MeterState m = new MeterState();
        int i = 0;
        for (; i <= 31; i++) m.update(i * 100L, "a", false, 79, 25, SPEC);
        assertEquals("R silent", m.balanceText());
        for (int k = 0; k < 40; k++, i++) m.update(i * 100L, "a", false, 79, 79, SPEC);
        assertNotEquals("R silent", m.balanceText());
    }

    @Test public void weakNoteNamesThePlayerNotTheCable() {   // review I2: the meter reads the player's output
        MeterState m = new MeterState();
        for (int i = 0; i < 200; i++) m.update(i * 100L, "a", false, 79, 57, SPEC);
        String note = m.balanceNote();
        assertNotNull(note);
        assertFalse(note, note.toLowerCase().contains("cable"));
        assertTrue(note, note.contains("player"));
        MeterState c = new MeterState();
        for (int i = 0; i < 200; i++) c.update(i * 100L, "a", false, 79, 79, SPEC);
        assertNull(c.balanceNote());
    }

    @Test public void balanceRightSilent() {
        MeterState m = new MeterState();
        for (int i = 0; i <= 31; i++) m.update(i * 100L, "a", false, 79, 25, SPEC);
        assertEquals("R silent", m.balanceText());
        assertTrue(m.balanceWarn());
    }
}
