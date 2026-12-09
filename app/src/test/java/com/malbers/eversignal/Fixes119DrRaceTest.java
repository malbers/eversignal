package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 1.0.19 RC (Michael, 2026-12-08, Blood, Sweat & Tears, crashed on track 7): IndexOutOfBoundsException
 * "Index: 5, Size: 5" at ScreenView.drSection. While an album measures, the measuring thread adds results to the
 * same lists the screen draws. drSection built the short names from 5 items, a 6th landed, and the row loop read
 * the live size and asked for a 6th name. The lists are now thread-safe and the screen draws from one snapshot.
 */
public class Fixes119DrRaceTest {

    private static DrScan.Item item(String name, double dr) { return new DrScan.Item(name, dr, -1.0, -15.0); }

    /** The mechanism, proven: the old drSection loop throws when a track lands between its two reads. */
    @Test(expected = IndexOutOfBoundsException.class) public void theOldLoopCrashedWhenATrackLandedMidDraw() {
        List<DrScan.Item> items = new ArrayList<>();
        for (int k = 1; k <= 5; k++) items.add(item("0" + k + " - Song " + k + ".flac", 12));
        List<String> names = new ArrayList<>();
        for (DrScan.Item i : items) names.add(i.name);
        List<String> shortN = DrScan.shortNames(names);
        items.add(item("06 - Song 6.flac", 12));               // the measuring thread, mid-draw
        for (int k = 0; k < items.size(); k++) shortN.get(k);    // k = 5: Index 5, Size 5
    }

    /** The fix: one snapshot per draw, so the names always match the rows, whatever lands meanwhile. */
    @Test public void rowsAreOneSnapshot() {
        DrScan.Album a = new DrScan.Album("/music/BST");
        a.total = 10;
        for (int k = 1; k <= 5; k++) a.items.add(item("0" + k + " - Song " + k + ".flac", 12));
        a.failedNames.add("07 - Broken.flac");
        DrScan.Album.Rows r = a.rows();
        a.items.add(item("06 - Song 6.flac", 12));
        a.failedNames.add("08 - Broken too.flac");
        assertEquals(5, r.items.size());
        assertEquals(1, r.failedNames.size());
        assertEquals(6, r.shortNames.size());
    }

    @Test public void valueIsNullUntilAllAreInThenTheRoundedAverage() {
        DrScan.Album a = new DrScan.Album("/music/BST");
        a.total = 3;
        a.items.add(item("01.flac", 11.4));
        a.items.add(item("02.flac", 12.6));
        assertNull(a.value());
        a.items.add(item("03.flac", 13.0));
        assertEquals(Integer.valueOf(12), a.value());   // (11 + 13 + 13) / 3 = 12.33 → 12
    }

    /** Drawing while the scanner inserts (in file order, as measureAlbum does) never throws. */
    @Test public void drawingWhileTheScannerAddsNeverThrows() throws Exception {
        DrScan.Album a = new DrScan.Album("/music/BST");
        a.total = 4000;
        AtomicReference<Throwable> err = new AtomicReference<>();
        Thread scanner = new Thread(() -> {
            try {
                for (int k = 0; k < 4000; k++) {
                    DrScan.Item i = item(String.format(java.util.Locale.US, "%04d - Track.flac", (k * 7919) % 4000), 12);
                    a.items.add(DrScan.slot(a.items, i.name), i);
                    if (k % 10 == 0) a.failedNames.add("x" + k + ".flac");
                }
            } catch (Throwable t) { err.set(t); }
        });
        scanner.start();
        while (scanner.isAlive()) {
            DrScan.Album.Rows r = a.rows();
            assertEquals(r.items.size() + r.failedNames.size(), r.shortNames.size());
            a.value();
        }
        scanner.join();
        if (err.get() != null) throw new AssertionError(err.get());
        assertEquals(4000, a.items.size());
    }
}
