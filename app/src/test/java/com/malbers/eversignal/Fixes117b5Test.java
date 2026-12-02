package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

/** 1.0.17-beta.5 (Michael's library, 2026-12-01): lyrics lookup by tags, numbers off first, artist from the folder. */
public class Fixes117b5Test {
    private static final String MUSIC = "/storage/7B89-E149/EverSoloMusic/";
    private static final String K = MUSIC + "Black Keys/El Camino/01.Lonely Boy.flac";

    private static List<String> q(String artist, String title, SongTags tags, String path) {
        List<String> out = new ArrayList<>();
        for (String[] c : LrcLib.candidates(artist, title, tags, path)) out.add(c[0] + "|" + c[1]);
        return out;
    }

    @Test public void everyRipStyle() {
        assertEquals("Flume", LrcLib.cleanTitle("Bon Iver", "01 Flume"));
        assertEquals("Lonely Boy", LrcLib.cleanTitle("Black Keys", "01.Lonely Boy"));
        assertEquals("Lonely Boy", LrcLib.cleanTitle("Black Keys", "01. Lonely Boy"));
        assertEquals("Run-Around", LrcLib.cleanTitle("Blues Traveler", "01-Run-Around-Blues Traveler"));
        assertEquals("Run-Around", LrcLib.cleanTitle("Blues Traveler", "01.Run-Around-Blues Traveler"));
        assertEquals("Once Upon A Time In The West", LrcLib.cleanTitle("Dire Straits", "01 - Once Upon A Time In The West"));
        assertEquals("Title", LrcLib.cleanTitle("Some Band", "12 Title"));
        assertEquals("Title", LrcLib.cleanTitle("Some Band", "1-03 Title"));
        assertEquals("Black Sabbath", LrcLib.cleanTitle("Black Sabbath", "01 - Black Sabbath - Black Sabbath"));
    }

    @Test public void tagsFirstThenRaw() {
        assertEquals(List.of("Bon Iver|Flume", "Bon Iver|01 Flume"),
            q("Bon Iver", "01 Flume", new SongTags("Flume", "Bon Iver"), MUSIC + "Bon Iver/x/01 Flume.dsf"));
    }

    @Test public void aTagWithANumberIsCleanedToo() {
        assertEquals(List.of("Band|02 Song", "Band|Song"),
            q("Band", "02 Song", new SongTags("02 Song", "Band"), MUSIC + "Band/x/02 Song.flac"));
    }

    @Test public void noTagsNumberComesOffFirst() {
        assertEquals(List.of("Bon Iver|Flume", "Bon Iver|01 Flume"), q("Bon Iver", "01 Flume", SongTags.NONE, K));
        assertEquals(List.of("Nena|Luftballons", "Nena|99 Luftballons"), q("Nena", "99 Luftballons", SongTags.NONE, K));
    }

    @Test public void streamsGoAsTheyAreFirst() {
        assertEquals(List.of("Nena|99 Luftballons", "Nena|Luftballons"), q("Nena", "99 Luftballons", SongTags.NONE, null));
        assertEquals(List.of("Nena|X"), q("Nena", "X", SongTags.NONE, "http://host/x"));
    }

    @Test public void missingArtistComesFromTheFolder() {
        assertEquals(List.of("Black Keys|Lonely Boy", "Black Keys|01.Lonely Boy"), q(null, "01.Lonely Boy", new SongTags("Lonely Boy", null), K));
        assertEquals("Black Keys", LrcLib.artistFor("", K));
        assertEquals("Black Keys", LrcLib.artistFor("Unknown Artist", K));
        assertEquals("The Black Keys", LrcLib.artistFor("The Black Keys", K));
    }

    @Test public void folderArtistSkipsDiscFoldersAndStorageNames() {
        assertEquals("Bob Marley", LrcLib.artistFor(null, MUSIC + "Bob Marley/Songs of Freedom/Disc 1/01 x.flac"));
        assertNull(LrcLib.artistFor(null, MUSIC + "Album/01 x.flac"));
        assertNull(LrcLib.artistFor(null, "/storage/7B89-E149/Album/01 x.flac"));
        assertNull(LrcLib.artistFor(null, "/storage/emulated/0/Download/x.flac"));
        assertNull(LrcLib.artistFor(null, "/storage/emulated/0/Music/Compilations/Hits/x.flac"));
        assertNull(LrcLib.artistFor(null, "x.flac"));
        assertNull(LrcLib.artistFor(null, null));
        assertNull(LrcLib.artistFor(null, "http://host/Artist/Album/x.flac"));
    }

    @Test public void nothingToAskWithoutArtistOrTitle() {
        assertTrue(q(null, "Song", SongTags.NONE, null).isEmpty());
        assertTrue(q("Band", " ", SongTags.NONE, null).isEmpty());
    }

    @Test public void theFirstHitStops() throws Exception {
        List<String> urls = new ArrayList<>();
        UpdateCheck.Http h = u -> { urls.add(u); return new Object[]{200, "{\"syncedLyrics\":\"[00:01.00]x\"}".getBytes()}; };
        assertEquals("[00:01.00]x", LrcLib.fetch(h, LrcLib.candidates(null, "01.Lonely Boy", new SongTags("Lonely Boy", null), K), "El Camino", 193_000));
        assertEquals(1, urls.size());
        assertTrue(urls.get(0).contains("artist_name=Black+Keys&track_name=Lonely+Boy&"));
    }
}
