package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.10: GPU drawing, the cover shadow as a cached bitmap. */
public class Fixes119b10Test {
    /** The shadow bitmap leaves room for the whole blur on every side (a blur spreads ~2x its radius). */
    @Test public void shadowPadHoldsTheBlur() {
        assertEquals(60f, ScreenView.shadowPad(30f), 0f);
        assertEquals(61f, ScreenView.shadowPad(30.2f), 0f);
        assertTrue(ScreenView.shadowPad(45f) >= 90f);
    }
}
