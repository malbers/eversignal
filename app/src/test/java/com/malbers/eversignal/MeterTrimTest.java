package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** 1.0.24 (RZ1): meter trim lowers the DRAWN bars only; this pins the arithmetic. */
public class MeterTrimTest {
    @Test public void trimIsClampedToZeroThroughMax() {
        assertEquals(0, ScreenView.clampTrim(-3));
        assertEquals(6, ScreenView.clampTrim(6));
        assertEquals(ScreenView.METER_TRIM_MAX, ScreenView.clampTrim(99));
    }

    @Test public void segmentsScaleWithTheBarLengthAndZeroIsZero() {
        assertEquals(0, ScreenView.trimSegments(0, 48));
        // the -20..-1 window is 19 dB over n-1 segments: 6 dB on a 48-segment bar is ~15 segments, on a 30-segment bar ~9
        assertEquals(15, ScreenView.trimSegments(6, 48));
        assertEquals(9, ScreenView.trimSegments(6, 30));
    }

    @Test public void litAndHoldNeverGoBelowZeroAndNoHoldStaysNoHold() {
        assertEquals(20, ScreenView.trimmedLit(30, 10));
        assertEquals(0, ScreenView.trimmedLit(4, 10));
        assertEquals(-1, ScreenView.trimmedHold(-1, 10));
        assertEquals(0, ScreenView.trimmedHold(5, 10));
        assertEquals(12, ScreenView.trimmedHold(22, 10));
    }

    @Test public void notchIsWhiteForFiveSecondsAfterTheLastTouchThenGray() {
        assertEquals(true, ScreenView.trimNotchBright(1_000, 1_000));
        assertEquals(true, ScreenView.trimNotchBright(5_999, 1_000));
        assertEquals(false, ScreenView.trimNotchBright(6_000, 1_000));
        assertEquals(false, ScreenView.trimNotchBright(60_000, 0));   // restored from a saved setting: starts gray
    }
}
