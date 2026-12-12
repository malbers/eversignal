package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/**
 * 1.0.20-beta.5 (Pierre C. 12/12 "Beta 4", "Beta 4 (suite)", "DR lazy"; Jos V.'s A10 dumps; Michael's decisions):
 * C1-A + E2 the LRCLIB result as a 5 s line in the row, C2-A LYRICS SAVED, P1 the number pattern compiled once,
 * F6 foobar DR Meter logs (foo_dr*.txt) in the album folder.
 */
public class Fixes120b5Test {

    // Michael's own log, 12/12: foobar 2.24.3 / DR Meter 1.0.8 ("dBFS"), Windows line endings
    static final List<String> MICHAEL = Arrays.asList(
        "foobar2000 v2.24.3 / DR Meter v1.0.8\r",
        "log date: 2026-12-12 10:18:08\r",
        "--------------------------------------------------------------------------------\r",
        "Analyzed: Dire Straits / Brothers In Arms\r",
        "DR         Peak           RMS       Duration Track\r",
        "DR18      -5.16 dBFS   -24.73 dBFS      5:12 01-So Far Away\r",
        "DR16      -5.84 dBFS   -24.12 dBFS      8:26 02-Money For Nothing\r",
        "DR13      -8.62 dBFS   -23.68 dBFS      4:12 03-Walk Of Life\r",
        "DR14      -8.26 dBFS   -24.71 dBFS      6:34 04-Your Latest Trick\r",
        "DR13     -10.26 dBFS   -24.94 dBFS      8:31 05-Why Worry\r",
        "DR15      -5.91 dBFS   -23.72 dBFS      6:58 06-Ride Across The River\r",
        "DR14      -5.85 dBFS   -23.97 dBFS      4:40 07-The Man's Too Strong\r",
        "DR16      -6.03 dBFS   -24.31 dBFS      3:41 08-One World\r",
        "DR14      -6.74 dBFS   -24.27 dBFS      7:01 09-Brothers In Arms\r",
        "Number of tracks:  9\r",
        "Official DR value: DR15\r");

    static final List<String> FLAC_NAMES = Arrays.asList(
        "01 - So Far Away.flac", "02 - Money For Nothing.flac", "03 - Walk Of Life.flac", "04 - Your Latest Trick.flac",
        "05 - Why Worry.flac", "06 - Ride Across The River.flac", "07 - The Man's Too Strong.flac", "08 - One World.flac",
        "09 - Brothers In Arms [1].flac");

    @Test public void readsMichaelsDbfsLog() {
        List<FoobarLog.Row> rows = FoobarLog.parse(MICHAEL);
        assertEquals(9, rows.size());
        FoobarLog.Row r = rows.get(4);
        assertEquals(5, r.number); assertEquals("Why Worry", r.title);
        assertEquals(13, r.dr, 0); assertEquals(-10.26, r.peakDb, 1e-9); assertEquals(-24.94, r.rmsDb, 1e-9);
    }

    /** Pierre's log, 12/12: foobar 1.6.10 / DR Meter 1.1.1 writes "dB", and a 19:57 track. */
    @Test public void readsPierresDbLog() {
        List<FoobarLog.Row> rows = FoobarLog.parse(Arrays.asList(
            "DR12      -3.40 dB   -21.22 dB      6:49 01-Highway Star",
            "DR13      -2.13 dB   -22.69 dB     19:57 07-Space Truckin'"));
        assertEquals(2, rows.size());
        assertEquals("Space Truckin'", rows.get(1).title);
        assertEquals(-22.69, rows.get(1).rmsDb, 1e-9);
    }

    @Test public void matchesFlacFilesByNumberAndTitle() {
        FoobarLog.Row[] m = FoobarLog.match(FoobarLog.parse(MICHAEL), FLAC_NAMES, false);
        assertNotNull(m);
        assertEquals(14, m[8].dr, 0);   // "09 - Brothers In Arms [1].flac" still matches its title
    }

    @Test public void allOrNothing() {
        List<FoobarLog.Row> rows = FoobarLog.parse(MICHAEL);
        assertNull("one track short", FoobarLog.match(rows, FLAC_NAMES.subList(0, 8), false));
        List<String> wrong = new java.util.ArrayList<>(FLAC_NAMES);
        wrong.set(2, "03 - Something Else.flac");
        assertNull("a title that doesn't match", FoobarLog.match(rows, wrong, false));
    }

    @Test public void isoMatchesByNumberOnly() {
        List<String> iso = Arrays.asList("01 Track 1", "02 Track 2", "03 Track 3", "04 Track 4", "05 Track 5",
            "06 Track 6", "07 Track 7", "08 Track 8", "09 Track 9");
        assertNotNull(FoobarLog.match(FoobarLog.parse(MICHAEL), iso, true));
        assertNull(FoobarLog.match(FoobarLog.parse(MICHAEL), iso, false));
    }

    @Test public void anyFooDrTxtCounts() {
        assertTrue(FoobarLog.isLogName("foo_dr.txt"));
        assertTrue(FoobarLog.isLogName("foo_dr-brothers-in-arms.txt"));   // Michael: renamed copies too
        assertTrue(FoobarLog.isLogName("FOO_DR.TXT"));
        assertFalse(FoobarLog.isLogName("DR Brothers In Arms.txt"));
        assertFalse(FoobarLog.isLogName("foo_dr.txt.bak"));
    }

    @Test public void foobarResultIsLabelled() {
        DrScan.Item i = new DrScan.Item("01 - So Far Away.flac", 18, -5.16, -24.73, true);
        assertTrue(ScreenView.trackDrLabel(false, i, null, null, "FLAC", null, -1, 0).startsWith("FLAC · foobar log · DR18"));
        DrScan.Item own = new DrScan.Item("01 - So Far Away.flac", 18, -5.16, -24.73);
        assertFalse(ScreenView.trackDrLabel(false, own, null, null, "FLAC", null, -1, 0).contains("foobar"));
    }

    // ---- C1-A + E2: the result line shows for 5 s, then the row is just its note
    @Test public void resultLineForFiveSeconds() {
        assertTrue(ScreenView.fetchResultShowing(ScreenView.FETCH_NOT_FOUND, 1000, 1000 + 4999));
        assertFalse(ScreenView.fetchResultShowing(ScreenView.FETCH_NOT_FOUND, 1000, 1000 + 5000));
        assertTrue(ScreenView.fetchResultShowing(ScreenView.FETCH_NO_TIMED, 0, 10));
        assertFalse("not a result", ScreenView.fetchResultShowing(ScreenView.FETCH_BUSY, 0, 10));
        assertEquals("Lyrics not found on LRCLIB", ScreenView.fetchResultText(ScreenView.FETCH_NOT_FOUND));
        assertEquals("No timed lyrics on LRCLIB", ScreenView.fetchResultText(ScreenView.FETCH_NO_TIMED));
        assertNull(ScreenView.fetchResultText(ScreenView.FETCH_READY));
    }

    // ---- C2-A
    @Test public void saveButtonSaysSaved() {
        assertEquals("SAVE LYRICS", ScreenView.saveLyricsLabel(false));
        assertEquals("LYRICS SAVED", ScreenView.saveLyricsLabel(true));
    }

    // ---- P1: the pattern is compiled once; the answers are unchanged
    @Test public void numStillReads() {
        assertEquals(1.44, Flat.num("1,44 Mbps"), 1e-9);
        assertEquals(192000, Flat.num("192000"), 0);
        assertEquals(-3.5, Flat.num("-3.5 dB"), 1e-9);
        assertNull(Flat.num("none"));
        assertNull(Flat.num(null));
    }
}
