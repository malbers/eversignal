package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 1.0.16-beta.7 (Michael, 2026-11-27): I1 backup on first launch, I2 import saved DR logs, I4 Fetch lyrics (LRCLIB). */
public class Fixes116b7Test {

    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    @After public void reset() { DrScan.resetForTest(); }

    // ---------------------------------------------------------------- I4 LRCLIB

    @Test public void getUrlCarriesArtistTitleAlbumAndWholeSeconds() {
        assertEquals("https://lrclib.net/api/get?artist_name=Johnny+Cash&track_name=A+Boy+Named+Sue&album_name=At+San+Quentin&duration=225",
            LrcLib.getUrl("Johnny Cash", "A Boy Named Sue", "At San Quentin", 224_600));
    }

    @Test public void getUrlLeavesOutUnknownAlbumAndLength() {
        assertEquals("https://lrclib.net/api/get?artist_name=Enya&track_name=Caribbean+Blue", LrcLib.getUrl("Enya", "Caribbean Blue", null, 0));
    }

    @Test public void syncedWinsOverPlainAndInstrumentalIsNothing() throws Exception {
        assertEquals("[00:01.00]Hi", LrcLib.fromRecord(new JSONObject("{\"syncedLyrics\":\"[00:01.00]Hi\",\"plainLyrics\":\"Hi\"}")));
        assertEquals("Hi", LrcLib.fromRecord(new JSONObject("{\"syncedLyrics\":null,\"plainLyrics\":\"Hi\"}")));
        assertNull(LrcLib.fromRecord(new JSONObject("{\"instrumental\":true,\"syncedLyrics\":null,\"plainLyrics\":null}")));
    }

    @Test public void searchPicksClosestLengthAndSkipsFarOnes() throws Exception {
        JSONArray a = new JSONArray("[{\"duration\":300,\"syncedLyrics\":\"[00:01.00]far\"},"
            + "{\"duration\":226,\"plainLyrics\":\"plain close\"},{\"duration\":224,\"syncedLyrics\":\"[00:01.00]synced close\"}]");
        assertEquals("[00:01.00]synced close", LrcLib.fromSearch(a, 225_000));
        assertNull(LrcLib.fromSearch(new JSONArray("[{\"duration\":300,\"syncedLyrics\":\"[00:01.00]far\"}]"), 225_000));
    }

    private static final class FakeHttp implements UpdateCheck.Http {
        final List<String> urls = new ArrayList<>();
        final Object[][] replies;
        FakeHttp(Object[]... replies) { this.replies = replies; }
        @Override public Object[] get(String url) {
            urls.add(url);
            return replies[urls.size() - 1];
        }
    }

    private static Object[] reply(int code, String body) { return new Object[]{code, body.getBytes(StandardCharsets.UTF_8)}; }

    @Test public void exactMatchFirstThenSearchOn404() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, "{}"), reply(200, "[{\"duration\":225,\"syncedLyrics\":\"[00:02.00]Sue\"}]"));
        assertEquals("[00:02.00]Sue", LrcLib.fetch(h, "Johnny Cash", "A Boy Named Sue", "At San Quentin", 225_000));
        assertTrue(h.urls.get(0).contains("/api/get?"));
        assertTrue(h.urls.get(1).contains("/api/search?"));
    }

    @Test public void exactMatchNeedsNoSearch() throws Exception {
        FakeHttp h = new FakeHttp(reply(200, "{\"syncedLyrics\":\"[00:02.00]Sue\"}"));
        assertEquals("[00:02.00]Sue", LrcLib.fetch(h, "Johnny Cash", "A Boy Named Sue", null, 225_000));
        assertEquals(1, h.urls.size());
    }

    @Test(expected = java.io.IOException.class) public void serverErrorIsAFailureNotANotFound() throws Exception {
        LrcLib.fetch(new FakeHttp(reply(503, "")), "A", "B", null, 0);
    }

    @Test public void noArtistOrTitleSendsNothing() throws Exception {
        FakeHttp h = new FakeHttp();
        assertNull(LrcLib.fetch(h, "", "Title", null, 0));
        assertTrue(h.urls.isEmpty());
    }

    @Test public void cacheRoundTripIgnoresCase() throws Exception {
        File dir = tmp.newFolder("files");
        LrcLib.store(dir, "Johnny Cash", "A Boy Named Sue", "[00:02.00]Sue");
        Lrc l = LrcLib.cached(dir, "johnny cash ", "a boy named sue");
        assertNotNull(l);
        assertTrue(l.synced);
        assertEquals("Sue", l.lines.get(0).text);
        assertNull(LrcLib.cached(dir, "Johnny Cash", "Folsom Prison Blues"));
    }

    // ---------------------------------------------------------------- I1 / I2 DR

    private static File audio(File dir, String name) throws Exception {
        File f = new File(dir, name);
        Files.write(f.toPath(), new byte[]{1, 2, 3});
        return f;
    }

    private static File log(File dir, String name, String folder, String... rows) throws Exception {
        StringBuilder b = new StringBuilder("EverSignal 1.0.15 DR log (same method as foobar's DR Meter)\nFolder: ")
            .append(folder).append("\nSaved: 2026-11-27 20:00\n----\nDR       Peak         RMS    Track\n----\n");
        for (String r : rows) b.append(r).append('\n');
        File f = new File(dir, name);
        Files.write(f.toPath(), b.toString().getBytes(StandardCharsets.UTF_8));
        return f;
    }

    @Test public void importTakesResultsForFilesThatExist() throws Exception {
        File music = tmp.newFolder("music", "Black Sabbath", "Paranoid");
        File t1 = audio(music, "01 - War Pigs 4.0.flac");
        audio(music, "02 - Paranoid 4.0.flac");
        File dl = tmp.newFolder("dl");
        log(dl, "DR Paranoid 20261127-2000.txt", music.getPath(),
            "DR10      -1.50 dB   -16.00 dB    01 - War Pigs 4.0.flac",
            "DR10      -2.30 dB   -16.30 dB    02 - Paranoid 4.0.flac",
            "DR9       -1.00 dB   -14.00 dB    03 - Gone Missing.flac",
            "can't read                         04 - Dolby.m4a");
        DrScan.init(tmp.newFolder("files"));
        assertEquals(2, DrScan.importLogs(dl, null));
        DrScan.Item i = DrScan.cached(t1);
        assertNotNull(i);
        assertEquals(10, i.rounded());
        assertEquals(-1.5, i.peakDb, 0.001);
        assertEquals(0, DrScan.importLogs(dl, null));   // a second run adds nothing
    }

    @Test public void importFindsTheSameLibraryOnAnotherEversolosDrive() throws Exception {
        File gen2 = tmp.newFolder("storage", "7B89-E149");
        File album = new File(gen2, "EverSoloMusic/Enya/Watermark");
        assertTrue(album.mkdirs());
        File t = audio(album, "01 - Watermark.flac");
        File dl = tmp.newFolder("dl");
        log(dl, "DR Watermark.txt", "/storage/FEFD-FF57/EverSoloMusic/Enya/Watermark",
            "DR12      -3.10 dB   -19.20 dB    01 - Watermark.flac");
        DrScan.init(tmp.newFolder("files"));
        assertEquals(1, DrScan.importLogs(dl, new File[]{gen2}));
        assertEquals(12, DrScan.cached(t).rounded());
    }

    @Test public void backupNeededOnlyWhenResultsExistAndNoBackupDoes() throws Exception {
        File dl = tmp.newFolder("dl");
        DrScan.init(tmp.newFolder("files"));
        assertFalse(DrScan.needBackupNow(dl));            // nothing measured yet
        File music = tmp.newFolder("m");
        File t = audio(music, "a.flac");
        DrScan.put(t, new DrScan.Item("a.flac", 11, -1, -15));
        DrScan.backedUp();
        assertTrue(DrScan.needBackupNow(dl));             // results, no backup file: back up now
        assertTrue(DrScan.backupDue());
        DrScan.backedUp();
        Files.write(new File(dl, DrScan.BACKUP_PREFIX + ".json").toPath(), "{}".getBytes(StandardCharsets.UTF_8));
        assertFalse(DrScan.needBackupNow(dl));            // a backup exists: nothing to do
    }
}
