package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** Values from the 2026-11-30 calibration on the Gen 1 (fw 1.6.40): sine steps read through getVuData. */
public class MeterScaleTest {
    @Test public void dbAtCalibrationPoints() {
        assertEquals(-20.0, MeterScale.db(29), 1e-9);
        assertEquals(-6.0, MeterScale.db(79), 1e-9);
        assertEquals(-1.0, MeterScale.db(127), 1e-9);
    }
    @Test public void dbInterpolatesBetweenPoints() { assertEquals(-4.5, MeterScale.db(92), 0.05); }
    @Test public void dbBelowWindowIsMinusInfinity() { assertTrue(Double.isInfinite(MeterScale.db(25)) && MeterScale.db(25) < 0); }
    @Test public void hotOnlyAtTop() { assertFalse(MeterScale.hot(126)); assertTrue(MeterScale.hot(127)); }
    @Test public void peakText() {
        assertEquals("below −20 dB", MeterScale.peakText(25));
        assertEquals("−6.0 dB", MeterScale.peakText(79));
        assertEquals("−1 dB or above", MeterScale.peakText(127));
    }
    @Test public void barLit() {
        assertEquals(0, MeterScale.barLit(25, 30));
        assertEquals(1, MeterScale.barLit(29, 30));
        assertEquals(30, MeterScale.barLit(127, 30));
        assertTrue(MeterScale.barLit(126, 30) <= 29);
    }
    @Test public void zones() { assertEquals(2, MeterScale.zone(29, 30)); assertEquals(0, MeterScale.zone(0, 30)); }
    @Test public void specLit() {
        assertEquals(0, MeterScale.specLit(0));
        assertEquals(16, MeterScale.specLit(60));
        assertEquals(16, MeterScale.specLit(80));
        assertEquals(8, MeterScale.specLit(30));
    }
    @Test public void bands() { assertEquals(20, MeterScale.BANDS.length); assertEquals("1.2k", MeterScale.BANDS[10]); }
}
