package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONArray;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/** 1.0.17-beta.6 (B3, Michael 2026-12-01): an untimed exact match must not hide a timed one (Agnes Obel, Aventine). */
public class Fixes117b6Test {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    private static final String PLAIN_REC = "{\"syncedLyrics\":null,\"plainLyrics\":\"Plain words\"}";

    private static final class FakeHttp implements UpdateCheck.Http {
        final List<String> urls = new ArrayList<>();
        final Object[][] replies;
        FakeHttp(Object[]... replies) { this.replies = replies; }
        @Override public Object[] get(String url) { urls.add(url); return replies[urls.size() - 1]; }
    }

    private static Object[] reply(int code, String body) { return new Object[]{code, body.getBytes(StandardCharsets.UTF_8)}; }
    private static String fetch(FakeHttp h) throws Exception { return LrcLib.fetch(h, "Agnes Obel", "Aventine", "Aventine", 248_000); }

    @Test public void anUntimedExactMatchStillSearchesForATimedOne() throws Exception {
        FakeHttp h = new FakeHttp(reply(200, PLAIN_REC),
            reply(200, "[{\"duration\":246,\"plainLyrics\":\"Plain words\"},{\"duration\":248.4,\"syncedLyrics\":\"[00:10.00]Timed\"}]"));
        assertEquals("[00:10.00]Timed", fetch(h));
        assertEquals(2, h.urls.size());
    }

    @Test public void noTimedVersionKeepsTheExactPlainText() throws Exception {
        assertEquals("Plain words", fetch(new FakeHttp(reply(200, PLAIN_REC), reply(200, "[]"))));
        assertEquals("Plain words", fetch(new FakeHttp(reply(200, PLAIN_REC), reply(200, "[{\"duration\":248,\"plainLyrics\":\"Other plain\"}]"))));
        assertEquals("Plain words", fetch(new FakeHttp(reply(200, PLAIN_REC), reply(200, "[{\"duration\":268,\"syncedLyrics\":\"[00:10.00]Too long\"}]"))));
    }

    @Test public void aTimedExactMatchNeedsNoSearch() throws Exception {
        FakeHttp h = new FakeHttp(reply(200, "{\"syncedLyrics\":\"[00:10.00]Timed\"}"));
        assertEquals("[00:10.00]Timed", fetch(h));
        assertEquals(1, h.urls.size());
    }

    @Test(expected = IOException.class) public void aFailedSearchIsAFailureSoItCanBeRetried() throws Exception {
        fetch(new FakeHttp(reply(200, PLAIN_REC), reply(503, "")));
    }

    @Test public void inASearchTimedAlwaysBeatsPlainWithinTheLength() throws Exception {
        assertEquals("[00:01.00]t", LrcLib.fromSearch(new JSONArray(
            "[{\"duration\":248,\"plainLyrics\":\"p\"},{\"duration\":255,\"syncedLyrics\":\"[00:01.00]t\"}]"), 248_000));
        assertEquals("[00:01.00]near", LrcLib.fromSearch(new JSONArray(
            "[{\"duration\":255,\"syncedLyrics\":\"[00:01.00]far\"},{\"duration\":249,\"syncedLyrics\":\"[00:01.00]near\"}]"), 248_000));
    }

    @Test public void anOldUntimedSaveIsForgotten() throws Exception {
        File dir = tmp.newFolder("files");
        File old = LrcLib.cacheFile(dir, "Agnes Obel", "Aventine");
        assertTrue(old.getParentFile().mkdirs());
        Files.write(old.toPath(), "Plain words\nMore words".getBytes(StandardCharsets.UTF_8));
        assertNull(LrcLib.cached(dir, "Agnes Obel", "Aventine"));
    }

    @Test public void aNewUntimedSaveIsKept() throws Exception {
        File dir = tmp.newFolder("files");
        LrcLib.store(dir, "Agnes Obel", "Aventine", "Plain words\nMore words");
        Lrc l = LrcLib.cached(dir, "Agnes Obel", "Aventine");
        assertFalse(l.synced);
        assertEquals("Plain words", l.lines.get(0).text);
    }

    @Test public void timedSavesOldAndNewAreKept() throws Exception {
        File dir = tmp.newFolder("files");
        File old = LrcLib.cacheFile(dir, "Agnes Obel", "The Curse");
        assertTrue(old.getParentFile().mkdirs());
        Files.write(old.toPath(), "[00:45.00]Winter".getBytes(StandardCharsets.UTF_8));
        assertTrue(LrcLib.cached(dir, "Agnes Obel", "The Curse").synced);
        LrcLib.store(dir, "Agnes Obel", "Aventine", "Plain words");
        LrcLib.store(dir, "Agnes Obel", "Aventine", "[00:10.00]Timed");
        assertTrue(LrcLib.cached(dir, "Agnes Obel", "Aventine").synced);
    }
}
