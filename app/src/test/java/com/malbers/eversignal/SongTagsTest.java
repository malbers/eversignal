package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/** 1.0.17-beta.5: title and artist from the file's own tags, for the lyrics lookup. */
public class SongTagsTest {
    private static void be(ByteArrayOutputStream o, long v, int n) { for (int i = n - 1; i >= 0; i--) o.write((int) (v >>> (8 * i)) & 0xFF); }
    private static void le(ByteArrayOutputStream o, long v, int n) { for (int i = 0; i < n; i++) o.write((int) (v >>> (8 * i)) & 0xFF); }
    private static void str(ByteArrayOutputStream o, String s) { o.writeBytes(s.getBytes(StandardCharsets.ISO_8859_1)); }
    private static byte[] cat(byte[]... p) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] x : p) o.writeBytes(x); return o.toByteArray(); }
    private static SongTags read(byte[] b) { return SongTags.read(EmbeddedArt.of(b)); }

    private static byte[] flac(String... comments) {
        ByteArrayOutputStream v = new ByteArrayOutputStream();
        le(v, 3, 4); str(v, "enc"); le(v, comments.length, 4);
        for (String c : comments) { byte[] b = c.getBytes(StandardCharsets.UTF_8); le(v, b.length, 4); v.writeBytes(b); }
        ByteArrayOutputStream f = new ByteArrayOutputStream();
        str(f, "fLaC"); f.write(0); be(f, 34, 3); f.writeBytes(new byte[34]);
        f.write(6); be(f, 50_000, 3); f.writeBytes(new byte[50_000]);   // a picture to step over
        f.write(0x84); be(f, v.size(), 3); f.writeBytes(v.toByteArray());
        return f.toByteArray();
    }

    private static byte[] frame(int ver, String id, int enc, String s) {
        Charset cs = enc == 1 ? StandardCharsets.UTF_16 : enc == 3 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
        byte[] t = s.getBytes(cs);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        str(o, id);
        if (ver == 2) be(o, t.length + 1, 3); else { be(o, t.length + 1, 4); be(o, 0, 2); }
        o.write(enc); o.writeBytes(t);
        return o.toByteArray();
    }

    private static byte[] id3(int ver, byte[]... frames) {
        byte[] b = cat(cat(frames), new byte[20]);
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        str(o, "ID3"); o.write(ver); o.write(0); o.write(0);
        int n = b.length;
        o.write((n >> 21) & 0x7F); o.write((n >> 14) & 0x7F); o.write((n >> 7) & 0x7F); o.write(n & 0x7F);
        o.writeBytes(b);
        return o.toByteArray();
    }

    private static byte[] atom(String type, byte[] body) {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        be(o, body.length + 8, 4); str(o, type); o.writeBytes(body);
        return o.toByteArray();
    }
    private static byte[] data(String s) { return atom("data", cat(new byte[]{0, 0, 0, 1, 0, 0, 0, 0}, s.getBytes(StandardCharsets.UTF_8))); }

    @Test public void flacTagsPastAPicture() {
        SongTags t = read(flac("ARTIST=Blues Traveler", "title=Run-Around", "ALBUM=four"));
        assertEquals("Run-Around", t.title);
        assertEquals("Blues Traveler", t.artist);
    }

    @Test public void flacWithoutAnArtist() {
        SongTags t = read(flac("TITLE=Lonely Boy", "ALBUM=El Camino"));
        assertEquals("Lonely Boy", t.title);
        assertNull(t.artist);
    }

    @Test public void flacAlbumArtistStandsIn() { assertEquals("The Black Keys", read(flac("TITLE=x", "ALBUMARTIST=The Black Keys")).artist); }

    @Test public void id3Versions() {
        for (int enc : new int[]{0, 1, 3}) {
            SongTags t = read(id3(3, frame(3, "TIT2", enc, "Flume"), frame(3, "TPE1", enc, "Bon Iver")));
            assertEquals("Flume", t.title);
            assertEquals("Bon Iver", t.artist);
        }
        SongTags two = read(id3(2, frame(2, "TT2", 0, "Flume"), frame(2, "TP1", 0, "Bon Iver")));
        assertEquals("Flume", two.title);
        assertEquals("Bon Iver", two.artist);
    }

    @Test public void dsfReadsTheTagAtTheEnd() {
        byte[] tag = id3(3, frame(3, "TIT2", 0, "Flume"), frame(3, "TPE1", 0, "Bon Iver"));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        str(o, "DSD "); le(o, 28, 8); le(o, 128 + tag.length, 8); le(o, 128, 8); o.writeBytes(new byte[100]); o.writeBytes(tag);
        assertEquals("Flume", read(o.toByteArray()).title);
    }

    @Test public void mp4() {
        byte[] ilst = atom("ilst", cat(atom("covr", data("picture")), atom("©nam", data("Slay")), atom("©ART", data("Kenia Os"))));
        byte[] file = cat(atom("ftyp", new byte[8]), atom("moov", atom("udta", atom("meta", cat(new byte[4], ilst)))));
        SongTags t = read(file);
        assertEquals("Slay", t.title);
        assertEquals("Kenia Os", t.artist);
    }

    @Test public void wav() {
        byte[] tag = id3(3, frame(3, "TIT2", 0, "Abcd"), frame(3, "TPE1", 0, "Ef"));
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        str(o, "RIFF"); le(o, 100, 4); str(o, "WAVE"); str(o, "data"); le(o, 8, 4); o.writeBytes(new byte[8]);
        str(o, "id3 "); le(o, tag.length, 4); o.writeBytes(tag);
        assertEquals("Abcd", read(o.toByteArray()).title);
    }

    @Test public void badFilesGiveNothing() {
        byte[] f = flac("TITLE=x");
        for (int n = 0; n < f.length; n += 97) read(java.util.Arrays.copyOf(f, n));   // must not throw
        assertNull(read(new byte[]{1, 2, 3}).title);
        assertNull(SongTags.read(new File("does-not-exist.flac")).title);
    }
}
