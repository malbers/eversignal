package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;

/**
 * 1.0.21-beta.4-6 (FL2, Michael 12/13): a two-disc album in one folder. The tags restart at track 1 on disc 2, so
 * foobar's log lists 01-09 twice; the log was ignored as "two albums in one log". Now: repeated numbers fall back to
 * matching by title, just as strictly. Log and file names are Michael's Physical Graffiti, read off the Gen 2.
 */
public class Fixes121b4Test {

    static final List<String> GRAFFITI_LOG = Arrays.asList(
        "foobar2000 v2.24.3 / DR Meter v1.0.8\r",
        "Analyzed: Led Zeppelin / Physical Graffiti (HD Remastered Edition) (Remaster)\r",
        "DR9       -0.01 dBFS   -11.84 dBFS      4:16 01-Custard Pie  (Remaster)\r",
        "DR10      -0.06 dBFS   -14.11 dBFS      8:48 01-In the Light  (Remaster)\r",
        "DR10      -0.06 dBFS   -11.98 dBFS      5:39 02-The Rover  (Remaster)\r",
        "DR12      -2.29 dBFS   -18.04 dBFS      2:07 02-Bron-Yr-Aur  (Remaster)\r",
        "DR10      -0.01 dBFS   -12.40 dBFS     11:08 03-In My Time of Dying  (Remaster)\r",
        "DR11      -0.41 dBFS   -13.81 dBFS      5:16 03-Down by the Seaside  (Remaster)\r",
        "DR11      -0.12 dBFS   -12.83 dBFS      4:05 04-Houses of the Holy  (Remaster)\r",
        "DR11      -0.43 dBFS   -15.62 dBFS      6:35 04-Ten Years Gone  (Remaster)\r",
        "DR9       -0.01 dBFS   -10.63 dBFS      5:37 05-Trampled Under Foot  (Remaster)\r",
        "DR10      -0.03 dBFS   -12.27 dBFS      3:38 05-Night Flight  (Remaster)\r",
        "DR10      -0.01 dBFS   -12.37 dBFS      8:37 06-Kashmir  (Remaster)\r",
        "DR10      -0.01 dBFS   -12.09 dBFS      4:09 06-The Wanton Song  (Remaster)\r",
        "DR10      -0.63 dBFS   -12.57 dBFS      3:53 07-Boogie with Stu  (Remaster)\r",
        "DR11      -0.14 dBFS   -15.05 dBFS      4:25 08-Black Country Woman  (Remaster)\r",
        "DR10      -0.01 dBFS   -11.72 dBFS      4:42 09-Sick Again  (Remaster)\r",
        "Official DR value: DR10\r");

    static final List<String> GRAFFITI_FILES = Arrays.asList(
        "01 Custard Pie (Remaster).flac", "02 The Rover (Remaster).flac", "03 In My Time of Dying (Remaster).flac",
        "04 Houses of the Holy (Remaster).flac", "05 Trampled Under Foot (Remaster).flac", "06 Kashmir (Remaster).flac",
        "07 In the Light (Remaster).flac", "08 Bron-Yr-Aur (Remaster).flac", "09 Down by the Seaside (Remaster).flac",
        "10 Ten Years Gone (Remaster).flac", "11 Night Flight (Remaster).flac", "12 The Wanton Song (Remaster).flac",
        "13 Boogie with Stu (Remaster).flac", "14 Black Country Woman (Remaster).flac", "15 Sick Again (Remaster).flac");

    @Test public void twoDiscsInOneFolderMatchByTitle() {
        FoobarLog.Row[] m = FoobarLog.match(FoobarLog.parse(GRAFFITI_LOG), GRAFFITI_FILES, false);
        assertNotNull("Physical Graffiti's log is used", m);
        assertEquals(9, m[0].dr, 0);       // Custard Pie
        assertEquals(10, m[6].dr, 0);      // In the Light (disc 2 track 1)
        assertEquals(-14.11, m[6].rmsDb, 1e-9);
        assertEquals(12, m[7].dr, 0);      // Bron-Yr-Aur (disc 2 track 2)
        assertEquals(10, m[14].dr, 0);     // Sick Again
    }

    @Test public void byTitleIsStillAllOrNothing() {
        List<FoobarLog.Row> rows = FoobarLog.parse(GRAFFITI_LOG);
        assertNull("one track short", FoobarLog.match(rows, GRAFFITI_FILES.subList(0, 14), false));
        List<String> wrong = new ArrayList<>(GRAFFITI_FILES);
        wrong.set(10, "11 Something Else (Remaster).flac");
        assertNull("a file no log line names", FoobarLog.match(rows, wrong, false));
        List<String> twice = new ArrayList<>(GRAFFITI_FILES);
        twice.set(1, "02 Custard Pie (Remaster).flac");
        assertNull("one log line can't fill two files", FoobarLog.match(rows, twice, false));
    }

    @Test public void longestTitleWins() {
        List<FoobarLog.Row> rows = FoobarLog.parse(Arrays.asList(
            "DR8 -0.10 dBFS -10.00 dBFS 3:00 01-Sick",
            "DR9 -0.20 dBFS -11.00 dBFS 4:00 01-Sick Again"));
        FoobarLog.Row[] m = FoobarLog.match(rows, Arrays.asList("01 Sick.flac", "02 Sick Again.flac"), false);
        assertNotNull(m);
        assertEquals(8, m[0].dr, 0);
        assertEquals(9, m[1].dr, 0);
    }

    @Test public void isoWithRepeatedNumbersStaysIgnored() {
        List<String> iso = new ArrayList<>();
        for (int i = 1; i <= 15; i++) iso.add(String.format("%02d Track %d", i, i));
        assertNull(FoobarLog.match(FoobarLog.parse(GRAFFITI_LOG), iso, true));
    }
}
