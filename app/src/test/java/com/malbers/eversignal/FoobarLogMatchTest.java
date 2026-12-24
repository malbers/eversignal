package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

/** FL3 (Michael 2026-12-23): logs that sat in the album folder and were ignored. Lines are from his own albums. */
public class FoobarLogMatchTest {
    private static String row(int dr, String time, String track) { return "DR" + dr + "      -9.17 dBFS   -24.46 dBFS      " + time + " " + track + "\r"; }
    private static FoobarLog.Row[] match(List<String> log, List<String> files, int... secs) {
        return FoobarLog.match(FoobarLog.parse(log), files, false, i -> i < secs.length ? secs[i] : -1);
    }

    @Test public void aFileNameCutShortGoesByNumberAndLength() {
        List<String> log = Arrays.asList(row(12, "2:42", "05-I Should Care"), row(13, "3:07", "06-Lover: Love me Tonight: Isn't It Romantic"));
        List<String> files = Arrays.asList("05 I Should Care.dsf", "06 Lover Love me Tonight Isn't It R.dsf");
        FoobarLog.Row[] m = match(log, files, -1, 188);
        assertEquals(12, m[0].dr, 0);
        assertEquals(13, m[1].dr, 0);
        assertNull("another length", match(log, files, 162, 200));
        assertNull("length unknown", match(log, files));
    }

    @Test public void noTrackNumberTag() {
        List<String> log = Arrays.asList(row(13, "4:05", "?-01 - Jeff Beck - You Know What I Mean"), row(12, "4:31", "?-02 - Jeff Beck - She's a Woman"));
        List<String> files = Arrays.asList("01 You Know What I Mean.dsf", "02 She's a Woman.dsf");
        FoobarLog.Row[] m = match(log, files, 245, 271);
        assertEquals(13, m[0].dr, 0);
        assertEquals(12, m[1].dr, 0);
        assertNull(match(log, files, 260, 300));
        m = match(Arrays.asList(row(17, "3:20", "?-Chameleon Day"), row(14, "5:50", "?-April 5th")), Arrays.asList("April 5th.dff", "Chameleon Day.dff"));
        assertEquals(14, m[0].dr, 0);
        assertEquals(17, m[1].dr, 0);
    }

    @Test public void numberOfTotal() {
        FoobarLog.Row[] m = match(Arrays.asList(row(9, "3:12", "01/10-Cherry-Coloured Funk"), row(10, "3:14", "02/10-Pitch The Baby")),
            Arrays.asList("01. - Cherry-Coloured Funk.flac", "02. - Pitch The Baby.flac"));
        assertEquals(9, m[0].dr, 0);
        assertEquals(10, m[1].dr, 0);
    }

    @Test public void filesWithoutNumbersGoByTitle() {
        FoobarLog.Row[] m = match(Arrays.asList(row(12, "4:04", "01-All I Really Want to Do"), row(13, "8:17", "10-Ballad in Plain D")),
            Arrays.asList("Ballad in Plain D-Bob Dylan.flac", "All I Really Want to Do-Bob Dylan.flac"));
        assertEquals(13, m[0].dr, 0);
        assertEquals(12, m[1].dr, 0);
    }

    @Test public void accentsDontCount() {
        assertNotNull(match(Arrays.asList(row(12, "5:06", "03-Pra machucar meu coração")), Arrays.asList("03. Pra machucar meu coracao.flac")));
    }

    /** The Wall in one folder: numbers restart, and "In the Flesh" is there twice. */
    @Test public void theSameTitleTwiceGoesByNumber() {
        List<String> log = Arrays.asList(row(11, "3:22", "01-In the Flesh?"), row(12, "2:04", "08-Empty Spaces"), row(13, "4:44", "01-Hey You"), row(14, "4:15", "08-In the Flesh"));
        FoobarLog.Row[] m = match(log, Arrays.asList("01. Hey You.flac", "01. In the Flesh_.flac", "08. Empty Spaces.flac", "08. In the Flesh.flac"));
        double[] dr = {13, 11, 12, 14};
        for (int i = 0; i < 4; i++) assertEquals(dr[i], m[i].dr, 0);
    }

    @Test public void aWrongLogIsStillIgnored() {
        List<String> log = new ArrayList<>(Arrays.asList(row(12, "4:04", "01-One"), row(13, "8:17", "02-Two")));
        assertNull("other titles, other lengths", match(log, Arrays.asList("01 Red.flac", "02 Blue.flac"), 180, 200));
        assertNull("one track more", match(log, Arrays.asList("01 One.flac", "02 Two.flac", "03 Three.flac"), 244, 497, 100));
        assertNull("no numbers, no titles", match(log, Arrays.asList("Red.flac", "Blue.flac"), 244, 497));
    }
}
