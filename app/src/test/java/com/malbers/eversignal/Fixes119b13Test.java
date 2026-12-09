package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * 1.0.19-beta.13: Justin's DMP-A8 crash (crash report: NullPointerException at ScreenView.trackPage:2168, detail p1).
 * A lossless stream (Qobuz, Spotify Lossless) with no library entry and no bitrate from the player made the
 * Compression row's ternary unbox a null. The bitrate pick now lives in a helper that returns null instead.
 */
public class Fixes119b13Test {

    /** The mechanism, proven: the beta.11 expression throws on exactly Justin's case (both null). */
    @Test(expected = NullPointerException.class) public void theOldExpressionUnboxedANull() {
        Double exactBps = null, bitrateBps = null;
        Double br = exactBps != null ? exactBps / 1e6 : bitrateBps == null ? null : bitrateBps / 1e6;
        assertNull(br);
    }

    /** beta.13 (Michael): the crash report says what was playing; Justin's case would have read like this. */
    @Test public void playingDescribesAJustinStyleStream() {
        assertEquals("Qobuz FLAC 24/96 lossless, no library entry, no bitrate | Smells Like Teen Spirit - Nirvana",
            CrashLog.playing("Qobuz", "FLAC", 96000.0, 24.0, false, false, false, null, "Smells Like Teen Spirit", "Nirvana"));
    }

    @Test public void playingForALibraryFileAndALossyStream() {
        assertEquals("Local library FLAC 16/44.1 lossless, 927 kbps | Track - Band",
            CrashLog.playing("Local library", "FLAC", 44100.0, 16.0, false, false, true, 927060.0, "Track", "Band"));
        assertEquals("Spotify OGG lossy, no library entry, 320 kbps",
            CrashLog.playing("Spotify", "OGG", null, null, false, true, false, 320000.0, null, null));
    }

    @Test public void playingCutsALongTitleAndTheReportStaysCapped() {
        String p = CrashLog.playing("TIDAL", "FLAC", 192000.0, 24.0, false, false, false, null,
            "A Very Long Song Title That Goes On And On Forever", "Artist");
        assertTrue(p.endsWith("…"));
        String all = CrashLog.withPlaying(new String(new char[400]).replace('\0', 'x'), p);
        assertTrue(all.length() <= CrashLog.SUMMARY_MAX + 100);
        assertEquals("abc", CrashLog.withPlaying("abc", null));
    }

    @Test public void noLibraryEntryAndNoPlayerBitrateGivesNullNotACrash() {
        assertNull(ScreenView.bitrateMbps(null, null));
    }

    @Test public void theLibrarysExactFigureWins() {
        assertEquals(0.92706, ScreenView.bitrateMbps(927060.0, 529710.0), 1e-9);
    }

    @Test public void thePlayersFigureWhenThereIsNoLibraryEntry() {
        assertEquals(0.52971, ScreenView.bitrateMbps(null, 529710.0), 1e-9);
    }
}
