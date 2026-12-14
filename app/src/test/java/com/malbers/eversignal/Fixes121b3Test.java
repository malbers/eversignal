package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/** 1.0.21-beta.3: IN2 inputs, PD1 dots fade, F7 album measuring time, LY1 album key, TG1 file tags. */
public class Fixes121b3Test {

    private static Track load(String name) throws Exception {
        try (InputStream in = Fixes121b3Test.class.getResourceAsStream("/fixtures/" + name + ".json")) {
            return Track.from(Flat.of(new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8))), true);
        }
    }

    // ---- IN2 (captured 2026-12-13, DMP-A6 Gen 2)

    @Test public void inputsByPlayTypeOrLabel() {
        assertTrue(Track.isInput(2, "Optical In"));
        assertTrue(Track.isInput(11, "ARC In"));
        assertTrue(Track.isInput(-1, "Coaxial In"));
        assertTrue(Track.isInput(-1, "USB-C In"));
        assertTrue(Track.isInput(-1, "Bluetooth In"));
        assertFalse(Track.isInput(3, "AirPlay"));
        assertFalse(Track.isInput(4, "TIDAL Connect"));
        assertFalse(Track.isInput(-1, null));
    }

    /** CD player on Optical In: was "Hi-res stream" with the stale local track underneath. */
    @Test public void opticalInIsAnInputNotAStream() throws Exception {
        Track t = load("input-optical-gen2");
        assertTrue(t.input);
        assertEquals("Optical In", t.inputName);
        assertEquals(Track.Badge.INPUT, t.badge);
        assertEquals("Optical In", t.badgeText);
        assertEquals("PCM 44.1kHz out", t.badgeNote);   // rateCompact, as every badge note
        assertNull(t.title);     // playingMusic still held the last local track
        assertNull(t.service);
        assertNull(t.bits);      // the player reports 0
    }

    @Test public void arcInIsPlayType11() throws Exception {
        Track t = load("input-arc-gen2");
        assertTrue(t.input);
        assertEquals("ARC In", t.inputName);
        assertEquals(Track.Badge.INPUT, t.badge);
        assertFalse(t.badgeText.contains("Hi-res"));
    }

    /** Optical In with nothing connected: output 0, so the note says so instead of going blank. */
    @Test public void noSignalSaysRateNotReported() throws Exception {
        Track t = load("input-optical-nosignal");
        assertTrue(t.input);
        assertEquals(Track.Badge.INPUT, t.badge);
        assertEquals("rate not reported by the player", t.badgeNote);
    }

    @Test public void ownPlayerIsNotAnInput() throws Exception {
        Track t = load("m4a-alac-24-96");
        assertFalse(t.input);
    }

    // ---- PD1

    @Test public void dotsShowFiveSecondsThenFade() {
        assertEquals(1f, ScreenView.dotsAlpha(0), 0.001);
        assertEquals(1f, ScreenView.dotsAlpha(4999), 0.001);
        assertEquals(0.5f, ScreenView.dotsAlpha(5000 + ScreenView.DOTS_FADE_MS / 2), 0.01);
        assertEquals(0f, ScreenView.dotsAlpha(5000 + ScreenView.DOTS_FADE_MS), 0.001);
        assertEquals(0f, ScreenView.dotsAlpha(60000), 0.001);
    }

    // ---- F7

    @Test public void finishedAlbumSaysHowLongItTook() {
        DrScan.Album a = new DrScan.Album("/x");
        a.total = 1; a.done = 1;
        a.items.add(new DrScan.Item("01.flac", 12.4, -0.5, -15));
        a.tookMs = 3 * 60_000 + 28_000;
        assertTrue(ScreenView.albumDrLabel(a, 0).contains("took 3:28"));
        a.tookMs = 0;   // nothing measured this time (cached / foobar)
        assertFalse(ScreenView.albumDrLabel(a, 0).contains("took"));
    }

    // ---- LY1

    @Test public void albumKeyIsNamePlusFolder() {
        assertEquals("Rocks|/m/Aerosmith/Rocks", MainActivity.albumKey("Rocks", "/m/Aerosmith/Rocks/01 Back In The Saddle.flac"));
        // an SACD ISO track: <iso>#<n>, the ISO's folder
        assertEquals("Piano Man|/m/Billy Joel/Piano Man", MainActivity.albumKey("Piano Man", "/m/Billy Joel/Piano Man/pm.iso#3"));
        // the same album on two tracks gives the same key; another album a different one
        assertEquals(MainActivity.albumKey("A", "/m/x/A/1.flac"), MainActivity.albumKey("A", "/m/x/A/2.flac"));
        assertFalse(MainActivity.albumKey("A", "/m/x/A/1.flac").equals(MainActivity.albumKey("B", "/m/x/B/1.flac")));
        assertEquals("Aventine|", MainActivity.albumKey("Aventine", "http://stream"));
        assertNull(MainActivity.albumKey(null, null));
    }

    // ---- TG1

    /** A minimal FLAC: marker, STREAMINFO (last = no), VORBIS_COMMENT (last). */
    private static byte[] flac(String... comments) throws Exception {
        ByteArrayOutputStream vc = new ByteArrayOutputStream();
        le(vc, 0);   // vendor length 0
        le(vc, comments.length);
        for (String c : comments) { byte[] b = c.getBytes(StandardCharsets.UTF_8); le(vc, b.length); vc.write(b); }
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        o.write("fLaC".getBytes(StandardCharsets.US_ASCII));
        o.write(new byte[]{0, 0, 0, 34}); o.write(new byte[34]);
        byte[] v = vc.toByteArray();
        o.write(new byte[]{(byte) 0x84, (byte) (v.length >> 16), (byte) (v.length >> 8), (byte) v.length});
        o.write(v);
        return o.toByteArray();
    }
    private static void le(ByteArrayOutputStream o, int n) { o.write(n); o.write(n >> 8); o.write(n >> 16); o.write(n >> 24); }

    private static File temp(byte[] b) throws Exception {
        File f = File.createTempFile("tg1", ".flac");
        f.deleteOnExit();
        try (FileOutputStream out = new FileOutputStream(f)) { out.write(b); }
        return f;
    }

    @Test public void flacExtrasCommentFirstEmptyDroppedCreditsKept() throws Exception {
        List<String[]> l = SongTags.extras(temp(flac("TITLE=Eat For Two", "ARTIST=10,000 Maniacs", "ENCODER=foobar2000",
            "COMMENT=AAD", "LABEL=Elektra", "EMPTY=", "LYRICS=la la", "RIPPED_BY=Michael", "COMPOSER=Natalie Merchant")));
        assertEquals("COMMENT", l.get(0)[0]);
        assertEquals("AAD", l.get(0)[1]);
        boolean label = false, custom = false, empty = false, lyrics = false, composer = false, title = false;
        int encoderAt = -1;
        for (int i = 0; i < l.size(); i++) {
            String k = l.get(i)[0];
            if (k.equals("LABEL")) label = true;
            if (k.equals("RIPPED_BY")) custom = true;
            if (k.equals("EMPTY")) empty = true;
            if (k.equals("LYRICS")) lyrics = true;
            if (k.equals("Composer")) composer = true;   // under its Credits name, for the N/A rule
            if (k.equals("Title")) title = true;
            if (k.equals("ENCODER")) encoderAt = i;
        }
        assertTrue(label); assertTrue(custom); assertTrue(composer); assertTrue(title);
        assertFalse(empty); assertFalse(lyrics);
        assertEquals(l.size() - 1, encoderAt);   // machine data last
    }

    /** Michael's real .m4a (12/13), only when it's on this machine: never committed (23 MB, his file). */
    @Test public void realM4aWhenPresent() {
        String p = System.getenv("TG1_M4A");
        if (p == null || !new File(p).isFile()) return;
        List<String[]> l = SongTags.extras(new File(p));
        StringBuilder all = new StringBuilder();
        for (String[] kv : l) all.append(kv[0]).append('=').append(kv[1]).append('\n');
        System.out.println(all);
        String s = all.toString();
        assertTrue(s.contains("Composer=Natalie Merchant"));
        assertTrue(s.contains("Year=1989"));
        assertTrue(s.contains("Genre=Pop"));
        assertTrue(s.contains("Track no.=1 / 11"));
        assertTrue(s.contains("Disc=1 / 1"));
        assertTrue(s.contains("iTunes_CDDB_1=8D0A1E0B"));
    }

    /** Michael's Aerosmith "Rocks" SACD ISO (12/13), track 1, only when it's reachable: the disc's own text. */
    @Test public void realIsoWhenPresent() {
        String p = System.getenv("TG1_ISO");
        if (p == null || !new File(p).isFile()) return;
        List<String[]> l = SongTags.isoExtras(new File(p), 1);
        StringBuilder all = new StringBuilder();
        for (String[] kv : l) all.append(kv[0]).append('=').append(kv[1]).append('\n');
        System.out.println(all);
        String s = all.toString();
        assertTrue(s.contains("Title=Back In The Saddle"));
        assertTrue(s.contains("SONGWRITER=S. Tyler, J.Perry"));
        assertTrue(s.contains("Album=Rocks"));
        assertTrue(s.contains("Album artist=Aerosmith"));
        assertTrue(s.contains("CATALOGNUMBER=CS 57363"));
        assertTrue(s.contains("DISC DATE=1999-12-28"));
        assertTrue(s.contains("ISRC=USSM19930826"));
    }
}
