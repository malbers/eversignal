package com.malbers.eversignal;

import static org.junit.Assert.*;
import org.junit.Test;

/** 1.0.25 (MZ1): the trimmed Level bars stay true to the player's readings. */
public class TrimScaleTest {
    private static final int N = 48;
    private static final double[] SLIDE = {0.2, 1, 2.5, 4, 7};
    private static double topOf(int lit, double x) { return TrimScale.MIN_DB + (19 + x) * lit / (N - 1); }

    @Test public void aPinnedTrackEndsAtMinusOneNotAtTheEnd() {
        assertEquals(34, TrimScale.lit(LevelScale.A6, 127, N, 7));
        for (double x : SLIDE) assertEquals(-1, topOf(TrimScale.lit(LevelScale.A6, 127, N, x), x), 0.3);
    }
    @Test public void everyReadingLandsOnItsOwnNumberAllAlongTheSlide() {
        for (double x : SLIDE)
            for (int i = 0; i < MeterScale.RAW.length; i++)
                assertEquals(MeterScale.DB[i], topOf(TrimScale.lit(LevelScale.A6, MeterScale.RAW[i], N, x), x), i == 0 ? 0.6 : 0.3);
    }
    @Test public void nothingLightsAboveZeroOnAnyModel() {
        for (double x : SLIDE)
            for (LevelScale s : new LevelScale[]{LevelScale.A6, LevelScale.A8, LevelScale.A10})
                for (int raw = 0; raw <= 127; raw++) {
                    int lit = TrimScale.lit(s, raw, N, x);
                    if (lit > 0) assertNotEquals(3, TrimScale.zone(lit - 1, N, x));
                }
    }
    @Test public void belowTheWindowIsDark() { assertEquals(0, TrimScale.lit(LevelScale.A6, 25, N, 7)); }
    @Test public void colorFollowsTheDbNotThePosition() {
        for (double x : SLIDE) {
            assertEquals(2, TrimScale.zone(TrimScale.lit(LevelScale.A6, 127, N, x) - 1, N, x));   // pinned stays red
            assertEquals(1, TrimScale.zone((int) Math.round(TrimScale.pos(-4.5, x) * (N - 1)) - 1, N, x));
            assertEquals(0, TrimScale.zone((int) Math.round(TrimScale.pos(-10, x) * (N - 1)) - 1, N, x));
        }
        assertEquals(3, TrimScale.zone(N - 1, N, 7));
    }
    @Test public void holdMarkOnlyShowsAboveTheBar() {
        assertEquals(-1, TrimScale.hold(LevelScale.A6, 79, 79, N, 7));
        assertTrue(TrimScale.hold(LevelScale.A6, 127, 79, N, 7) >= TrimScale.lit(LevelScale.A6, 79, N, 7));
    }
    @Test public void theBarsEndFollowsTheFinger() {
        double w = 600;
        for (double from : new double[]{0, 2, 7})
            for (double dx : new double[]{-150, -60, -10, 40, 100}) {
                double want = Math.max(19 / 26.0, Math.min(1, TrimScale.pos(-1, from) + dx / w));
                assertEquals(want, TrimScale.pos(-1, TrimScale.drag(from, dx, w)), 0.009);   // 0.009: the snap to 0
            }
        assertEquals(7, TrimScale.drag(0, -5000, w), 1e-9);
        assertEquals(0, TrimScale.drag(7, 5000, w), 1e-9);
    }
    @Test public void theBadgeNamesTheScalesEnd() {
        assertEquals("+6 dB", TrimScale.topText(7));
        assertEquals("0 dB", TrimScale.topText(1));
        assertEquals("−1 dB", TrimScale.topText(0.2));
    }
    @Test public void oneBandReadsItsCalibratedLevelPlusTheMusicFixAndTwoEqualBandsAddThreeDb() {
        int[] s = new int[20];
        s[10] = 53;   // 64 + 1.1 x -10
        assertEquals(-9, TrimScale.db(TrimScale.power(s)), 0.01);   // +1 dB, checked on 8 songs
        s[4] = 53;
        assertEquals(-6, TrimScale.db(TrimScale.power(s)), 0.02);
    }
    @Test public void silenceHasNoAverage() {
        assertTrue(Double.isNaN(TrimScale.db(TrimScale.power(new int[20]))));
        assertNull(TrimScale.avgText(Double.NaN));
        assertNull(TrimScale.avgText(-25));
        assertEquals("AVG est. (left) −10 dB", TrimScale.avgText(-9.8));
        assertEquals("AVG est. (left) 0 dB", TrimScale.avgText(1.2));
    }
    @Test public void smoothingStartsAtTheReadingAndSettlesOnIt() {
        assertEquals(0.2, TrimScale.smooth(-1, 0.2, 40), 1e-9);
        double v = 0.2;
        for (int i = 0; i < 400; i++) v = TrimScale.smooth(v, 0.1, 40);
        assertEquals(0.1, v, 1e-4);
    }
    @Test public void averageOnlyWhereTheSpectrumIsCalibrated() {
        int[] s = new int[20]; s[10] = 53;
        for (LevelScale sc : new LevelScale[]{LevelScale.A6, LevelScale.A8, LevelScale.A10}) {
            MeterState m = new MeterState(); m.setScale(sc);
            m.update(0, "k", false, 100, 100, s);
            assertEquals(sc == LevelScale.A6, !Double.isNaN(m.avgDb()));
        }
    }
    /** AV1: the AVG bar sits on the same numbers as the peak bars, plain and stretched, and never lights above 0. */
    @Test public void avgBarLandsOnItsOwnNumber() {
        for (double x : new double[]{0, 0.2, 1, 4, 7}) {
            for (double db : new double[]{-19, -15, -10, -6, -3, -1}) assertEquals(db, topOf(TrimScale.litAvg(db, N, x), x), 0.3);
            assertNotEquals(3, TrimScale.zone(TrimScale.litAvg(3, N, x) - 1, N, x));
            assertEquals(0, TrimScale.litAvg(Double.NaN, N, x));
            assertEquals(0, TrimScale.litAvg(-20.5, N, x));
        }
    }
    @Test public void peakLinesSitAtThePlayersReading() {
        for (double x : new double[]{0, 7}) {
            assertEquals(TrimScale.pos(-1, x), TrimScale.peakPos(LevelScale.A6, 127, x), 1e-9);
            assertEquals(-1, TrimScale.peakPos(LevelScale.A6, 25, x), 1e-9);
        }
    }
    @Test public void avgOnDsdSaysItReadsHighEvenWithHotDark() {
        MeterState m = new MeterState();
        assertEquals(MeterState.AVG_DSD_NOTE, m.levelNote(false, true, true));
        assertTrue(MeterState.isDsdNote(MeterState.AVG_DSD_NOTE));
        assertNull(m.levelNote(false, true, false));
        assertNull(m.levelNote(false, false, true));
        m.update(0, "k", false, 127, 127, new int[20]);
        assertEquals(MeterState.AVG_DSD_NOTE, m.levelNote(false, true, true));
        assertEquals(m.hotNote(false, true), m.levelNote(false, true, false));
        assertEquals(m.hotNote(true, true), m.levelNote(true, true, true));   // the EQ warning still wins
    }
    @Test public void switchOnlyWhereThereIsAnAverage() {
        for (LevelScale sc : new LevelScale[]{LevelScale.A6, LevelScale.A8, LevelScale.A10}) {
            MeterState m = new MeterState(); m.setScale(sc);
            assertEquals(sc == LevelScale.A6, m.hasAvg());
        }
    }
    @Test public void averageClearsOnPauseAndNewTrack() {
        int[] s = new int[20]; s[10] = 53;
        MeterState m = new MeterState();
        m.update(0, "a", false, 100, 100, s);
        assertEquals(-9, m.avgDb(), 0.01);
        m.update(40, "a", true, null, null, null);
        assertTrue(Double.isNaN(m.avgDb()));
        m.update(80, "a", false, 100, 100, s);
        m.update(120, "b", false, 100, 100, null);
        assertTrue(Double.isNaN(m.avgDb()));
    }
}
