package com.malbers.eversignal;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** 1.0.18-beta.3 (device run on the Gen 1, fw 1.6.40, 2026-12-03): B1-B7 + the title-only lyrics search. */
public class Fixes118b3Test {

    private static Track pcm() {
        Track t = new Track();
        t.ownPlayer = true;
        t.container = "FLAC";
        t.rateHz = 96000.0;
        t.bits = 24.0;
        t.outCodec = "PCM";
        t.outRateHz = 96000.0;
        t.volumeOk = true;
        return t;
    }

    // ---- B4: ReplayGain (measured: playingMusic.replayGain is "" with the setting off or an untagged file,
    //      "Gain: -6.00 dB" when it applies, and the meter dropped ~6 dB)

    @Test public void replayGainParses() {
        assertEquals(-6.0, Track.replayGainDb("Gain: -6.00 dB"), 1e-9);
        assertEquals(2.5, Track.replayGainDb("Gain: 2.50 dB"), 1e-9);
        assertNull(Track.replayGainDb(""));
        assertNull(Track.replayGainDb(null));
        assertNull(Track.replayGainDb("Gain: n/a"));
    }

    @Test public void appliedReplayGainIsNeverBitPerfect() {
        Track t = pcm();
        t.computeBadge(true);
        assertEquals("Bit-perfect", t.badgeText);
        t.replayGain = "Gain: -6.00 dB";
        t.computeBadge(true);
        assertEquals(Track.Badge.EQ_ACTIVE, t.badge);
        assertEquals("ReplayGain −6 dB", t.badgeText);
        t.replayGain = "Gain: 0.00 dB";      // a 0 dB gain changes nothing
        t.computeBadge(true);
        assertEquals("Bit-perfect", t.badgeText);
        t.replayGain = "";                   // setting off, or no tag
        t.computeBadge(true);
        assertEquals("Bit-perfect", t.badgeText);
    }

    /** A comma decimal used to read "-7,36 dB" as +36 and "-6,00 dB" as 0, which let the track pass as Bit-perfect. */
    @Test public void replayGainReadsCommaDecimals() {
        assertEquals(-7.36, Track.replayGainDb("Gain: -7,36 dB"), 1e-9);
        assertEquals(2.5, Track.replayGainDb("Gain: 2,50 dB"), 1e-9);
        Track t = pcm();
        t.replayGain = "Gain: -6,00 dB";
        assertTrue(t.replayGainApplied());
        assertEquals("ReplayGain −6 dB", t.replayGainText());
    }

    @Test public void replayGainTextKeepsHalfDecibels() {
        Track t = pcm();
        t.replayGain = "Gain: -7.50 dB";
        assertEquals("ReplayGain −7.5 dB", t.replayGainText());
        t.replayGain = "Gain: 3.00 dB";
        assertEquals("ReplayGain +3 dB", t.replayGainText());
    }

    @Test public void processingLeadsWithReplayGainAndKeepsFourLines() {
        Track t = new Track();
        t.styleKnown = true;
        t.replayGain = "Gain: -6.00 dB";
        assertArrayEquals(new String[]{"PROCESSING", "ReplayGain −6 dB", "EQ off", "DSP off", "Sub off"}, ScreenView.processing(t));
        t.eq = true; t.ownPlayer = true; t.outCodec = "PCM"; t.outRateHz = 44100.0;   // EQ really on: EQ leads, RG second
        assertArrayEquals(new String[]{"PROCESSING", "EQ on", "ReplayGain −6 dB", "DSP off", "Sub off"}, ScreenView.processing(t));
        Track none = new Track();
        none.styleKnown = true;
        assertArrayEquals(new String[]{"PROCESSING", "EQ off", "DSP off", "Sub off", "EVS off"}, ScreenView.processing(none));
    }

    // ---- B5: Passthrough (measured: volumeData.isLock false → true is the only change when Passthrough goes on)

    @Test public void passthroughWording() {
        Track t = new Track();
        t.volume = "0 dB";
        t.volumeLocked = true;
        assertEquals("On (0 dB)", t.passthroughText());
        t.volumeLocked = false;
        t.volume = "-6.0 dB";
        assertEquals("Off (−6.0 dB)", t.passthroughText());
        t.volume = null;
        assertEquals("Off", t.passthroughText());
    }

    @Test public void badgeChecklistNamesPassthrough() {
        Track t = pcm();
        t.eq = true;   // any non-Bit-perfect PCM badge shows the "To get Bit-perfect" checklist
        t.volumeLocked = true;
        t.volume = "0 dB";
        String on = String.join("\n", lines(t));
        assertTrue(on, on.contains("•  OK: Passthrough On (0 dB)"));
        Track u = pcm();
        u.volumeOk = false;
        u.volume = "-6.0 dB";
        String off = String.join("\n", lines(u));
        assertTrue(off, off.contains("•  Fix: Passthrough Off (−6.0 dB): turn on volume passthrough and use your amp's volume"));
        Track z = pcm();   // 0 dB, not locked: the volume can't change the samples, but say Passthrough is off
        z.eq = true;
        z.volume = "0 dB";
        String zero = String.join("\n", lines(z));
        assertTrue(zero, zero.contains("•  OK: volume at 0 dB (Passthrough Off)"));
    }

    private static List<String> lines(Track t) { t.computeBadge(true); return BadgeInfo.lines(t); }

    // ---- B6(a): ALAC (measured: both a synthetic and a real ALAC 24/96 fail to decode on the A6)

    @Test public void alacSaysWhyInPlainWords() {
        assertEquals("Apple Lossless (ALAC) can't be decoded on this player", DrScan.whyForCodec("alac"));
        assertEquals("Dolby (E-AC-3) can't be decoded on this player", DrScan.whyForCodec("ec-3"));
        assertEquals("Android couldn't decode this file", DrScan.whyForCodec(null));
        assertEquals("Android couldn't decode this file", DrScan.whyForCodec("flac"));
    }

    // ---- B3: the note names the real path to EQ GAIN

    @Test public void hotNoteNamesThePreset() {
        assertTrue(MeterState.HOT_EQ_NOTE.contains("lower EQ GAIN in your EQ preset (tap EQ, then open the preset)"));
    }

    // ---- B1 / B7: album folder line and per-song names for one-file albums

    @Test public void albumFolderFromThePath() {
        assertEquals("EverSoloMusic › Agnes Obel › Aventine",
            LrcExport.albumFolder("/storage/FEFD-FF57/EverSoloMusic/Agnes Obel/Aventine/03 - Agnes Obel - Dorian.flac"));
        assertEquals("Music › Diva", LrcExport.albumFolder("/storage/emulated/0/Music/Diva/01 Why.flac"));
        assertNull(LrcExport.albumFolder("https://example.com/stream"));
        assertNull(LrcExport.albumFolder(null));
    }

    @Test public void oneFileAlbumsNameEachSong() {
        assertTrue(LrcExport.oneFileAlbum("/storage/X/ISO/Jamie Cullum - Twentysomething.iso", false));
        assertTrue(LrcExport.oneFileAlbum("/storage/X/Album/Album.flac", true));        // Album.cue beside it
        assertTrue(LrcExport.oneFileAlbum("/storage/X/Album/Album.cue", false));
        // beta.4 (B8): an ordinary track is NOT one, whatever the queue's cue index says (Aventine: Arches 13, Dorian 3)
        assertFalse(LrcExport.oneFileAlbum("/storage/X/Album/03 Song.flac", false));
        assertEquals("/storage/X/Album/Album.cue", LrcExport.cuePathFor("/storage/X/Album/Album.flac"));
        assertNull(LrcExport.cuePathFor("https://example.com/a.flac"));
        assertNull(LrcExport.cuePathFor("/storage/X/noext"));
        assertEquals("Jamie Cullum - These Are the Days.lrc",
            LrcExport.fileName("/storage/X/ISO/Jamie Cullum - Twentysomething.iso", "Jamie Cullum", "These Are the Days", true));
        assertEquals("03 - Agnes Obel - Dorian.lrc",
            LrcExport.fileName("/storage/X/Aventine/03 - Agnes Obel - Dorian.flac", "Agnes Obel", "Dorian", false));
        // the beta.3 bug's own case: Fuel to Fire must keep its track number
        assertEquals("02 - Agnes Obel - Fuel to Fire.lrc",
            LrcExport.fileName("/storage/FEFD-FF57/EverSoloMusic/Agnes Obel/Aventine/02 - Agnes Obel - Fuel to Fire.flac",
                "Agnes Obel", "Fuel to Fire", false));
    }

    @Test public void untimedLyricsSaveAsText() {   // beta.4 (B10)
        assertEquals("21 - Agnes Obel - Dorian (Daniel Matz Rework).txt",
            LrcExport.fileName("/storage/X/Aventine/21 - Agnes Obel - Dorian (Daniel Matz Rework).flac",
                "Agnes Obel", "Dorian (Daniel Matz Rework)", false, false));
        assertEquals("21 - Agnes Obel - Dorian (Daniel Matz Rework).lrc",
            LrcExport.fileName("/storage/X/Aventine/21 - Agnes Obel - Dorian (Daniel Matz Rework).flac",
                "Agnes Obel", "Dorian (Daniel Matz Rework)", false, true));
    }

    @Test public void untimedLyricsSaySo() {   // beta.4 (B9)
        assertEquals("These lyrics aren't timed, so they don't follow the song.", ScreenView.UNTIMED_NOTE);
    }

    // ---- B1: Back closes the save dialog before the full-screen viewer

    @Test public void backClosesTheDialogBeforeTheViewer() {
        assertEquals(BackStep.Step.CLOSE_DIALOG, BackStep.of(true, true, false, false, false));
        assertEquals(BackStep.Step.CLOSE_VIEWER, BackStep.of(true, false, false, false, false));
    }

    // ---- (a) title-only search as the last try (Pierre C., Leo Sayer on lrclib.net, 2026-12-03)

    private static final class FakeHttp implements UpdateCheck.Http {
        final List<String> urls = new ArrayList<>();
        final Object[][] replies;
        FakeHttp(Object[]... replies) { this.replies = replies; }
        @Override public Object[] get(String url) {
            urls.add(url);
            return urls.size() <= replies.length ? replies[urls.size() - 1] : reply(404, "");
        }
    }

    private static Object[] reply(int code, String body) { return new Object[]{code, body.getBytes(StandardCharsets.UTF_8)}; }

    @Test public void titleOnlySearchIsTheLastTry() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, ""), reply(200, "[]"),
            reply(200, "[{\"artistName\":\"Leo Sayer\",\"duration\":215,\"syncedLyrics\":\"[00:10.00]Dancing\"},"
                + "{\"artistName\":\"Someone Else\",\"duration\":215,\"syncedLyrics\":\"[00:10.00]Wrong\"}]"));
        assertEquals("[00:10.00]Dancing", LrcLib.fetch(h, "Leo Sayer", "You Make Me Feel Like Dancing", "Endless Flight", 215_000));
        assertEquals(3, h.urls.size());
        assertTrue(h.urls.get(2), h.urls.get(2).contains("/api/search?track_name=") && !h.urls.get(2).contains("artist_name"));
    }

    @Test public void titleOnlySearchNeedsTheSameArtist() throws Exception {
        FakeHttp h = new FakeHttp(reply(404, ""), reply(200, "[]"),
            reply(200, "[{\"artistName\":\"Someone Else\",\"duration\":215,\"syncedLyrics\":\"[00:10.00]Wrong\"}]"));
        assertNull(LrcLib.fetch(h, "Leo Sayer", "You Make Me Feel Like Dancing", "Endless Flight", 215_000));
    }

    @Test public void artistMatchIgnoresCaseAndThePrefix() {
        assertTrue(LrcLib.sameArtist("Leo Sayer", "leo sayer"));
        assertTrue(LrcLib.sameArtist("The Police", "Police"));
        assertTrue(LrcLib.sameArtist("Earth, Wind & Fire", "Earth Wind and Fire"));
        assertFalse(LrcLib.sameArtist("Leo Sayer", "Someone Else"));
        assertFalse(LrcLib.sameArtist(null, "Leo Sayer"));
    }
}
