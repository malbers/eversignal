package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20-beta.2: B3 VU message model name (Jos V.), B4 touch guard (Jos V.), B5 DSP button (Rich P.). */
public class Fixes120b2Test {

    private static Track track(String model, String iface) {
        Track t = new Track();
        t.model = model;
        t.ifaceRaw = iface;
        return t;
    }

    // B5: the A8 family and the A10 on their analog outputs get DSP; digital outputs keep EQ.
    @Test public void a8AndA10OnAnalogGetDsp() {
        assertTrue(track("DMP-A8 Gen 2", "XLR/RCA").dspButton());
        assertTrue(track("DMP-A8", "XLR").dspButton());
        assertTrue(track("DMP-A8 Master Gen 2", "RCA").dspButton());
        assertTrue(track("DMP-A10", "XLR/RCA").dspButton());
    }

    @Test public void digitalOutputsKeepEq() {
        assertFalse(track("DMP-A8 Gen 2", "USB").dspButton());
        assertFalse(track("DMP-A8 Gen 2", "HDMI").dspButton());
        assertFalse(track("DMP-A10", "OPT").dspButton());
        assertFalse(track("DMP-A10", "COAX").dspButton());
    }

    @Test public void a6FamilyAndOthersAlwaysEq() {
        assertFalse(track("DMP-A6", "XLR/RCA").dspButton());
        assertFalse(track("DMP-A6 Master Gen 2", "XLR/RCA").dspButton());
        assertFalse(track("DMP-T10", "USB").dspButton());
        assertFalse(track("Play", null).dspButton());
        assertFalse(track(null, "XLR/RCA").dspButton());
    }

    // B3: the VU message names the player in use, never a hardcoded "DMP-A6".
    @Test public void playerNameUsesTheModel() {
        assertEquals("DMP-A10", Track.playerName("DMP-A10"));
        assertEquals("DMP-A8 Gen 2", Track.playerName(" DMP-A8 Gen 2 "));
        assertEquals("player", Track.playerName(null));
        assertEquals("player", Track.playerName("  "));
    }

    // B1/B2 (Pierre C., design 2c): a tick every minute, every 5 minutes past half an hour
    @Test public void minuteTicksThinOutOnLongTracks() {
        assertEquals(1, ScreenView.tickStepMinutes(7 * 60_000L));
        assertEquals(1, ScreenView.tickStepMinutes(30 * 60_000L));
        assertEquals(5, ScreenView.tickStepMinutes(31 * 60_000L));
    }

    // B1: H1 (top right) is the shipped header position; H3 stays one switch away
    @Test public void lyricsHeaderDefaultsToTopRight() {
        assertEquals(ScreenView.HEADER_RIGHT, ScreenView.lyrHeader);
    }

    // B4: only the pointer-index error is swallowed; any other IllegalArgumentException still surfaces.
    @Test public void touchGuardMatchesOnlyThePointerIndexError() {
        assertTrue(TouchGuard.isPointerIndexError(new IllegalArgumentException("pointerIndex out of range")));
        assertFalse(TouchGuard.isPointerIndexError(new IllegalArgumentException("something else")));
        assertFalse(TouchGuard.isPointerIndexError(new IllegalArgumentException()));
        assertFalse(TouchGuard.isPointerIndexError(new IllegalStateException("pointerIndex out of range")));
    }
}
