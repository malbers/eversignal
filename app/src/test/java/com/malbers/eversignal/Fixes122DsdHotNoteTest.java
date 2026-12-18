package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.22-beta.1 (Michael 12/15): HOT on a DSD-native track explains why DSD reads hot on this meter. */
public class Fixes122DsdHotNoteTest {
    private static final int[] SPEC = new int[20];

    private static MeterState hotMeter() {
        MeterState m = new MeterState();
        m.update(0, "a", false, 79, 79, SPEC);
        m.update(100, "a", false, 127, 127, SPEC);
        return m;
    }

    @Test public void dsdNoteWhenHotOnDsdOut() {
        String n = hotMeter().hotNote(false, true);
        assertEquals(MeterState.HOT_DSD_NOTE, n);
        assertTrue(MeterState.isDsdNote(n));
        assertTrue(n.contains("6 dB"));
        assertTrue(n.contains("nothing is clipped"));
    }

    @Test public void eqNoteWinsOverDsd() {
        assertEquals(MeterState.HOT_EQ_NOTE, hotMeter().hotNote(true, true));
        assertFalse(MeterState.isDsdNote(MeterState.HOT_EQ_NOTE));
    }

    @Test public void noNoteOnPcmOrWhenNotHot() {
        assertNull(hotMeter().hotNote(false, false));
        MeterState cold = new MeterState();
        cold.update(0, "a", false, 79, 79, SPEC);
        assertNull(cold.hotNote(false, true));
    }

    /** The old one-argument call is unchanged: no DSD note from it. */
    @Test public void oldCallUnchanged() {
        assertNull(hotMeter().hotNote(false));
        assertEquals(MeterState.HOT_EQ_NOTE, hotMeter().hotNote(true));
    }

    /** beta.1-3: DSD out is read from the output codec (like the badge), never from volumeData.isDsdOut. */
    @Test public void dsdOutComesFromTheOutputCodec() {
        Track t = new Track();
        t.dsd = true; t.outCodec = "DSD64"; t.isDsdOut = false;   // what the Gen 1 reports on XLR/RCA
        assertTrue(t.dsdOutNative());
        t.outCodec = "PCM";
        assertFalse("DSD converted to PCM", t.dsdOutNative());
        t.dsd = false; t.outCodec = "DSD64";
        assertFalse("not a DSD source", t.dsdOutNative());
    }

    /** No HOT on the A10, so no note either. */
    @Test public void noNoteOnA10() {
        MeterState m = new MeterState();
        m.setScale(LevelScale.A10);
        m.update(0, "a", false, 127, 127, SPEC);
        assertNull(m.hotNote(false, true));
    }
}
