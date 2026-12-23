package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/** 1.0.24-beta.4: EV2 caption, LR1 lyrics files, LS1 start screen, EQ2 EQ with Roon, DP1 DoP, QU3 queue button. */
public class Fixes124b4Test {
    private static String all(List<String> l) { return String.join("\n", l); }

    // ---- EV2
    @Test public void everEqCaptionNamesWhatItDoes() {
        String c = FreeApps.APPS[0].caption;
        assertTrue(c, c.contains("headphones"));
        assertTrue(c, c.contains("hearing test"));
        assertTrue(c, c.contains("tinnitus filter"));
    }

    // ---- LR1: keep the path
    @Test public void pathIsKeptOnlyForTheSameLocalTrack() {
        assertEquals("/a/new.flac", Poller.keepPath("/a/new.flac", "/a/old.flac", true, true));
        assertEquals("/a/old.flac", Poller.keepPath(null, "/a/old.flac", true, true));
        assertNull(Poller.keepPath(null, "/a/old.flac", false, true));   // the next track must not inherit it
        assertNull(Poller.keepPath(null, "/a/old.flac", true, false));   // File access off
        assertNull(Poller.keepPath(null, "http://x/y", true, true));
        assertNull(Poller.keepPath(null, "AirPlay (sent from another device)", true, true));
        assertNull(Poller.keepPath(null, null, true, true));
    }

    // ---- LR1: one name per song
    @Test public void nameIsUnknownOnlyForALocalSongWithoutAPath() {
        assertTrue(LrcExport.nameUnknown(true, null, null));
        assertFalse(LrcExport.nameUnknown(true, "tidal", null));
        assertFalse(LrcExport.nameUnknown(false, null, "AirPlay"));
        assertFalse(LrcExport.nameUnknown(false, null, null));
        assertFalse(LrcExport.nameUnknown(true, null, "/a/b.flac"));
    }
    @Test public void theQueuesFileNameStandsInForAMissingPath() {
        assertEquals("/a/b.flac", LrcExport.namePath(true, null, "/a/b.flac", "z.flac", null));
        assertEquals("/b.flac", LrcExport.namePath(true, null, null, "b.flac", null));
        assertEquals("/b.flac", LrcExport.namePath(true, null, null, null, "/EverSoloMusic/A/b.flac"));
        assertNull(LrcExport.namePath(true, null, null, null, null));
        assertEquals("V23_14 - Belouis Some - Imagination.lrc", LrcExport.fileName(
            LrcExport.namePath(true, null, null, "V23_14 - Belouis Some - Imagination.flac", null), "Belouis Some", "x"));
    }

    // ---- LR1: cleaner title, artist from the file name
    @Test public void aCodeBeforeTheArtistIsDropped() {
        assertEquals("Imagination", LrcLib.cleanTitle("Belouis Some", "V23_14 - Belouis Some - Imagination"));
        assertNull(LrcLib.cleanTitle("Belouis Some", "Live - Belouis Some - Imagination"));
        assertNull(LrcLib.cleanTitle("Belouis Some", "V23_14 - Someone Else - Imagination"));
        assertEquals("Imagination", LrcLib.cleanTitle("Belouis Some", "99 - Belouis Some - Imagination"));
    }
    private static final String V23 = "/storage/X/EverSoloMusic/TestsSongs/LR1 V23 test/V23_16 - Eurythmics - Missionary Man.flac";
    @Test public void anUntaggedCodedFileNamesItsArtist() {
        assertEquals("Eurythmics", LrcLib.artistFor(null, V23));
        assertEquals("Eurythmics", LrcLib.artistFor("", V23));
        assertEquals("Tagged", LrcLib.artistFor("Tagged", V23));   // the player's artist always wins
        List<String[]> c = LrcLib.candidates(null, "V23_16 - Eurythmics - Missionary Man", SongTags.NONE, V23);
        assertArrayEquals(new String[]{"Eurythmics", "Missionary Man"}, c.get(0));
    }
    @Test public void aPlainTrackNumberKeepsTheArtistFolder() {
        assertEquals("Rush", LrcLib.artistFor(null, "/storage/X/Music/Rush/2112/03 - Overture - Part 2.flac"));
    }
    @Test public void theArtistFolderIsStillTriedAfterTheFileName() {
        String p = "/storage/X/Music/Rush/2112/A1 - Overture - Part 2.flac";
        boolean folder = false;
        for (String[] c : LrcLib.candidates(null, "A1 - Overture - Part 2", SongTags.NONE, p)) folder |= c[0].equals("Rush");
        assertTrue(folder);
        assertEquals("Overture", LrcLib.candidates(null, "A1 - Overture - Part 2", SongTags.NONE, p).get(0)[0]);
    }

    @Test public void anArtistWithADigitIsNotACode() {
        assertEquals("UB40", LrcLib.artistFor(null, "/storage/X/Music/UB40/Labour of Love/UB40 - Labour of Love - Red Red Wine.flac"));
    }

    // ---- LS1
    @Test public void startScreen() {
        assertEquals(-1, StartScreen.pageFor(false, 6));
        assertEquals(6, StartScreen.pageFor(true, 6));
        assertEquals(0, StartScreen.pageFor(true, 0));
        assertEquals(-1, StartScreen.pageFor(true, -1));
        assertEquals(-1, StartScreen.pageFor(true, ScreenView.FEEDBACK_PAGE));
        assertEquals(-1, StartScreen.pageFor(true, 99));
    }
    @Test public void settingsIsNeverRemembered() {
        assertEquals(-1, StartScreen.remember(false, 3, 5));
        assertEquals(3, StartScreen.remember(true, 3, -1));
        assertEquals(-1, StartScreen.remember(true, ScreenView.FEEDBACK_PAGE, -1));
        assertEquals(4, StartScreen.remember(true, ScreenView.FEEDBACK_PAGE, 4));
    }

    // ---- F1 (Michael 12/23): Album art and Lyrics reopen too
    @Test public void artAndLyricsAreRemembered() {
        for (int under : new int[]{-1, 0, 6}) for (int v : new int[]{StartScreen.ART, StartScreen.LYRICS}) {
            int saved = StartScreen.remember(under >= 0, Math.max(under, 0), v, -1);
            assertEquals(v, StartScreen.viewerFor(true, saved));
            assertEquals(under, StartScreen.pageFor(true, saved));
            assertEquals(StartScreen.NO_VIEWER, StartScreen.viewerFor(false, saved));   // switch off = Simple
            assertEquals(-1, StartScreen.pageFor(false, saved));
            // the view closed again: only the screen underneath is left
            assertEquals(under, StartScreen.remember(under >= 0, Math.max(under, 0), StartScreen.NO_VIEWER, saved));
            // Settings after it: back to the screen underneath, never Settings
            assertEquals(under, StartScreen.remember(true, ScreenView.FEEDBACK_PAGE, StartScreen.NO_VIEWER, saved));
        }
    }
    @Test public void olderSavedScreensOpenNoViewer() {
        for (int saved : new int[]{-1, 0, 6, 7, 99, 300}) assertEquals(StartScreen.NO_VIEWER, StartScreen.viewerFor(true, saved));
    }
    @Test public void viewerOpensOnlyWithSomethingToShow() {
        assertTrue(StartScreen.ready(StartScreen.ART, true, false, true, false));
        assertFalse(StartScreen.ready(StartScreen.ART, true, false, false, true));      // no cover
        assertTrue(StartScreen.ready(StartScreen.LYRICS, true, false, false, true));
        assertFalse(StartScreen.ready(StartScreen.LYRICS, true, false, true, false));   // no lyrics
        assertFalse(StartScreen.ready(StartScreen.ART, false, false, true, true));      // nothing playing
        assertFalse(StartScreen.ready(StartScreen.LYRICS, true, true, true, true));     // a dialog is up
        assertFalse(StartScreen.ready(StartScreen.NO_VIEWER, true, false, true, true));
        assertFalse(StartScreen.gaveUp(0));
        assertFalse(StartScreen.gaveUp(StartScreen.RESTORE_MS));
        assertTrue(StartScreen.gaveUp(StartScreen.RESTORE_MS + 1));
    }

    // ---- EQ2: as the Gen 1 reports it (2026-12-23)
    private static Track cast(String label, int in, int out, boolean eq) {
        Map<String, String> s = new HashMap<>();
        s.put("playType", "6"); s.put("state", "3"); s.put("eqActive", String.valueOf(eq));
        s.put("everSoloPlayInfo.playTypeSubtitle", label);
        s.put("everSoloPlayInfo.everSoloPlayAudioInfo.audioSampleRate", "" + in);
        s.put("everSoloPlayInfo.everSoloPlayAudioInfo.audioBitsPerSample", "24");
        s.put("everSoloPlayInfo.everSoloPlayAudioInfo.audioChannels", "2");
        s.put("everSoloPlayInfo.everSoloPlayAudioInfo.audioDecodec", "PCM");
        s.put("everSoloPlayInfo.everSoloPlayOutputInfo.outPutDecodec", "PCM");
        s.put("everSoloPlayInfo.everSoloPlayOutputInfo.outPutSampleRate", "" + out);
        s.put("volumeData.display", "0 dB"); s.put("volumeData.volumeTag", "XLR");
        s.put("volumeData.currenttVolume", "200"); s.put("volumeData.maxVolume", "200");
        return Track.from(s, true);
    }
    @Test public void eqAppliesToRoon() {
        Track t = cast("Roon Ready", 96000, 96000, true);
        assertEquals(t.badgeText, Track.Badge.EQ_ACTIVE, t.badge);
        assertFalse(t.eqSkipped());
        assertEquals(Track.Badge.BIT_PERFECT, cast("Roon Ready", 96000, 96000, false).badge);
        assertTrue(cast("Roon Ready", 352800, 352800, true).eqSkipped());
        Track mc = cast("Roon Ready", 48000, 48000, true); mc.channels = 6.0;
        assertTrue(mc.eqSkipped());
        Track d = cast("Roon Ready", 2822400, 2822400, true); d.outCodec = "DSD64";
        assertTrue(d.eqSkipped());
    }
    @Test public void otherSourcesStayAsTheyWere() {   // same playType 6; not measured with EQ
        assertTrue(cast("AirPlay", 44100, 44100, true).eqSkipped());
    }

    // ---- DP1: as the Gen 1 reports it over USB (2026-12-23)
    private static Track dsd(String codec, double out, boolean eq) {
        Track t = new Track();
        t.ownPlayer = true; t.dsd = true; t.rateHz = 2822400.0; t.outCodec = codec; t.outRateHz = out; t.eq = eq;
        t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        return t;
    }
    @Test public void dopIsNotAConversion() {
        Track t = dsd("DOP64", 2822400, false);
        assertEquals(Track.Badge.DSD_DOP, t.badge);
        assertEquals("DSD via DoP", t.badgeText);
        assertEquals("DSD64 in → DoP64 out", t.badgeNote);
        assertEquals("", t.outputNote());
        assertTrue(t.dsdOutNative());
        String panel = all(BadgeInfo.lines(t));
        assertFalse(panel, panel.contains("converted"));
        assertTrue(panel, panel.startsWith("DSD via DoP"));
        assertEquals(LevelStats.DSD_FILE_NOTE, LevelStats.fileNote(true, "DOP64", true));
    }
    @Test public void dopSkipsEqAndHasNoPcmReason() {
        Track t = dsd("DOP64", 2822400, true);
        assertTrue(t.eqSkipped());
        assertTrue(t.badgeNote, t.badgeNote.endsWith("· EQ skipped"));
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, "DOP64", "HDMI", false, null, null));
    }
    @Test public void realDsdAndRealConversionReadAsBefore() {
        assertEquals(Track.Badge.DSD_NATIVE, dsd("DSD64", 2822400, false).badge);
        assertEquals(Track.Badge.DSD_TO_PCM, dsd("PCM", 176400, false).badge);
    }
    @Test public void pcmConvertedToDsdOverDop() {
        Track t = new Track();
        t.ownPlayer = true; t.rateHz = 44100.0; t.outCodec = "DOP128"; t.outRateHz = 5644800.0; t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        assertEquals("Converted to DSD", t.badgeText);
        assertTrue(t.badgeNote, t.badgeNote.endsWith("DoP128 out"));
    }

    // ---- QU3
    @Test public void queueButtonStaysOnTheLastSong() {
        assertArrayEquals(new String[]{"UP NEXT", "Song"}, ScreenView.queuePill(true, "Song", 1, 3));
        assertArrayEquals(new String[]{"QUEUE", "Last song"}, ScreenView.queuePill(true, null, 3, 3));
        assertArrayEquals(new String[]{"QUEUE", "Last song"}, ScreenView.queuePill(true, null, 1, 1));
        assertArrayEquals(new String[]{"QUEUE", "Show all songs"}, ScreenView.queuePill(true, null, -1, -1));   // the read failed
        assertArrayEquals(new String[]{"QUEUE", "Show all songs"}, ScreenView.queuePill(true, null, 2, -1));   // no total
        assertNull(ScreenView.queuePill(true, null, -1, 0));      // empty
        assertNull(ScreenView.queuePill(false, null, 3, 3));      // Roon, AirPlay, an input
        assertNull(ScreenView.queuePill(false, "Song", 1, 3));
    }
}
