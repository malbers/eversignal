package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * 1.0.19-beta.11: A8 spectrum column heights on the A6's scale (Rich P.'s 250 Hz ladder, A8 Gen 2, 2026-12-07:
 * -20/-30/-40/-50 dBFS read 48/34/20/6). The A6 itself is unchanged.
 */
public class Fixes119b11Test {

    /** Rich's ladder lands where the A6 draws the same levels (A6 1 kHz, 2026-11-30: -20 → 42, -30 → 31, -40 → 20, -50 → 9). */
    @Test public void a8LadderMatchesA6Heights() {
        assertEquals(42, LevelScale.A8.spectrum(48));
        assertEquals(31, LevelScale.A8.spectrum(34));
        assertEquals(20, LevelScale.A8.spectrum(20));
        assertEquals(9, LevelScale.A8.spectrum(6));
    }

    /** A full A8 column (about -11 dBFS) stops short of the top; silence stays empty; nothing goes past 60. */
    @Test public void a8EdgesAndClamp() {
        assertEquals(51, LevelScale.A8.spectrum(60));
        assertEquals("values above the A8's 60 treated as 60", 51, LevelScale.A8.spectrum(75));
        assertEquals(0, LevelScale.A8.spectrum(0));
        assertEquals(0, LevelScale.A8.spectrum(-3));
        for (int raw = 1; raw <= 60; raw++) {
            int h = LevelScale.A8.spectrum(raw);
            assertTrue("in range at " + raw, h >= 0 && h <= 60);
            if (raw > 1) assertTrue("rises with the reading at " + raw, h >= LevelScale.A8.spectrum(raw - 1));
        }
    }

    /** The A6 (and every non-A8 model) draws the player's values as before. */
    @Test public void a6Unchanged() {
        for (int raw = 0; raw <= 60; raw++) assertEquals(raw, LevelScale.A6.spectrum(raw));
        assertSame(LevelScale.A6, LevelScale.forModel("DMP-T10"));
    }

    private static Track verdict(Track.Badge b, String text) {
        Track t = new Track();
        t.key = "own|7|250Hz minus10dB|null"; t.state = 3; t.badge = b; t.badgeText = text; t.badgeNote = "";
        return t;
    }

    /** B5: a verdict that never holds still for 3 s no longer leaves the badge on Checking forever. */
    @Test public void flappingVerdictStillSettlesAfterSixSeconds() {
        VerdictSettle v = new VerdictSettle();
        long now = 0;
        Track.Badge last = null;
        for (int i = 0; i <= 12; i++, now += 500) {   // 0 … 6000 ms
            Track.Badge b = i % 2 == 0 ? Track.Badge.BIT_PERFECT : Track.Badge.EQ_ACTIVE;
            last = v.apply(verdict(b, b.name()), now).badge;
            if (now < VerdictSettle.MAX_WAIT_MS) assertEquals("waiting at " + now, Track.Badge.CHECKING, last);
        }
        assertTrue("a real verdict by ~6 s, got " + last, last == Track.Badge.BIT_PERFECT || last == Track.Badge.EQ_ACTIVE);
        Track.Badge after = v.apply(verdict(Track.Badge.EQ_ACTIVE, "EQ_ACTIVE"), now).badge;
        assertNotEquals(Track.Badge.CHECKING, after);
    }

    /** B5: a steady verdict still shows after START_MS, as before. */
    @Test public void steadyVerdictUnchanged() {
        VerdictSettle v = new VerdictSettle();
        assertEquals(Track.Badge.CHECKING, v.apply(verdict(Track.Badge.BIT_PERFECT, "Bit-perfect"), 0).badge);
        assertEquals(Track.Badge.CHECKING, v.apply(verdict(Track.Badge.BIT_PERFECT, "Bit-perfect"), 2500).badge);
        assertEquals(Track.Badge.BIT_PERFECT, v.apply(verdict(Track.Badge.BIT_PERFECT, "Bit-perfect"), 3000).badge);
    }

    /** MeterState draws the scaled heights: A6 as reported, A8 remapped. */
    @Test public void meterStateUsesTheModelsScale() {
        int[] in = new int[20];
        in[13] = 48;
        MeterState a6 = new MeterState();
        a6.update(0, "t", false, 80, 80, in);
        assertEquals(48, a6.spec()[13]);

        MeterState a8 = new MeterState();
        a8.setScale(LevelScale.A8);
        a8.update(0, "t", false, 80, 80, in);
        assertEquals(42, a8.spec()[13]);
        assertEquals(0, a8.spec()[0]);
    }
}
