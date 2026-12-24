package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** 1.0.24-beta.3: the loaded-ahead part of a stream's seek bar. */
public class BufferBarTest {
    @Test public void localFilesReadZeroAndDrawNothing() {
        assertEquals(0f, ScreenView.bufferFrac(0, 30_000, 200_000), 0f);
    }
    @Test public void aStreamTwoMinutesAheadIsAFraction() {
        assertEquals(0.5f, ScreenView.bufferFrac(120_000, 0, 240_000), 0.001f);
    }
    @Test public void aBufferNotAheadOfThePositionDrawsNothing() {
        assertEquals(0f, ScreenView.bufferFrac(30_000, 30_000, 200_000), 0f);
        assertEquals(0f, ScreenView.bufferFrac(20_000, 30_000, 200_000), 0f);
    }
    @Test public void noLengthOrAPastTheEndBufferIsClamped() {
        assertEquals(0f, ScreenView.bufferFrac(50_000, 0, 0), 0f);
        assertEquals(1f, ScreenView.bufferFrac(300_000, 0, 200_000), 0f);
    }
}
