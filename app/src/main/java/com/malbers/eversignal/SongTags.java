package com.malbers.eversignal;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * 1.0.17-beta.5: a track's own title and artist, read from the file. Played from the file browser, the Eversolo titles
 * a track by its file name ("01.Run-Around-Blues Traveler"); the tags hold the real one. Same containers as
 * {@link EmbeddedArt}. Read-only, steps over pictures without loading them, never throws.
 */
final class SongTags {
    static final SongTags NONE = new SongTags(null, null);
    private static final int MAX_TEXT = 64 * 1024, MAX_COMMENTS = 4 * 1024 * 1024, MAX_UNSYNC = 16 * 1024 * 1024;

    /** Either may be null. */
    final String title, artist;

    SongTags(String title, String artist) { this.title = title; this.artist = artist; }

    static SongTags read(File f) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            final long len = r.length();
            return read(new EmbeddedArt.Src() {
                @Override public long length() { return len; }
                @Override public int read(long pos, byte[] b, int off, int n) throws IOException {
                    r.seek(pos);
                    return r.read(b, off, n);
                }
            });
        } catch (IOException | RuntimeException e) {
            return NONE;
        }
    }

    static SongTags read(EmbeddedArt.Src src) {
        Found t = new Found();
        try {
            byte[] h = EmbeddedArt.bytes(src, 0, 12);
            if (h == null) return NONE;
            if (EmbeddedArt.is(h, 0, "fLaC")) flac(src, 4, t);
            else if (EmbeddedArt.is(h, 0, "ID3")) {
                long end = id3(src, 0, t);
                byte[] f = EmbeddedArt.bytes(src, end, 4);
                if (f != null && EmbeddedArt.is(f, 0, "fLaC")) flac(src, end + 4, t);
            }
            else if (EmbeddedArt.is(h, 0, "RIFF") && EmbeddedArt.is(h, 8, "WAVE")) riff(src, false, t);
            else if (EmbeddedArt.is(h, 0, "FORM")) riff(src, true, t);
            else if (EmbeddedArt.is(h, 0, "DSD ")) {
                byte[] p = EmbeddedArt.bytes(src, 20, 8);
                if (p != null) id3(src, EmbeddedArt.le(p, 0, 8), t);
            }
            else if (EmbeddedArt.is(h, 4, "ftyp")) mp4(src, 0, src.length(), null, 0, t);
        } catch (IOException | RuntimeException ignored) {
            // malformed or unreadable: keep what was found
        }
        return new SongTags(t.title, t.artist != null ? t.artist : t.albumArtist);
    }

    private static final class Found {
        String title, artist, albumArtist;

        void put(String key, String value) {
            if (value == null) return;
            int nul = value.indexOf('\0');   // several values: the first one
            String v = (nul >= 0 ? value.substring(0, nul) : value).trim();
            if (v.isEmpty()) return;
            switch (key) {
                case "TITLE": case "TIT2": case "TT2": case "©nam": if (title == null) title = v; break;
                case "ARTIST": case "TPE1": case "TP1": case "©ART": if (artist == null) artist = v; break;
                case "ALBUMARTIST": case "ALBUM ARTIST": case "TPE2": case "TP2": case "aART": if (albumArtist == null) albumArtist = v; break;
                default: break;
            }
        }
    }

    private static void flac(EmbeddedArt.Src src, long pos, Found t) throws IOException {
        for (int guard = 0; guard < 128; guard++) {
            byte[] h = EmbeddedArt.bytes(src, pos, 4);
            if (h == null) return;
            long len = EmbeddedArt.be(h, 1, 3);
            if ((h[0] & 0x7F) == 4 && len <= MAX_COMMENTS) {
                byte[] d = EmbeddedArt.bytes(src, pos + 4, (int) len);
                if (d != null) comments(d, t);
            }
            if ((h[0] & 0x80) != 0 || (h[0] & 0x7F) == 127) return;
            pos += 4 + len;
        }
    }

    private static void comments(byte[] d, Found t) {
        long p = 4 + EmbeddedArt.le(d, 0, 4);
        long count = EmbeddedArt.le(d, (int) p, 4);
        p += 4;
        for (long i = 0; i < count && p + 4 <= d.length; i++) {
            long n = EmbeddedArt.le(d, (int) p, 4);
            p += 4;
            if (p + n > d.length) return;
            if (n <= MAX_TEXT) {
                String c = new String(d, (int) p, (int) n, StandardCharsets.UTF_8);
                int eq = c.indexOf('=');
                if (eq > 0) t.put(c.substring(0, eq).toUpperCase(Locale.ROOT), c.substring(eq + 1));
            }
            p += n;
        }
    }

    /** Frame by frame, so a large picture is never loaded; returns the position just after the tag. */
    private static long id3(EmbeddedArt.Src src, long pos, Found t) throws IOException {
        byte[] h = EmbeddedArt.bytes(src, pos, 10);
        if (pos < 0 || h == null || !EmbeddedArt.is(h, 0, "ID3")) return pos;
        int ver = h[3] & 0xFF, flags = h[5] & 0xFF;
        long size = EmbeddedArt.syncsafe(h, 6), end = pos + 10 + size + ((flags & 0x10) != 0 ? 10 : 0);
        if (ver < 2 || ver > 4) return end;
        EmbeddedArt.Src s = src;
        long p = pos + 10, stop = pos + 10 + size;
        if (ver < 4 && (flags & 0x80) != 0) {   // whole-tag unsynchronisation: undo it first
            byte[] all = size <= MAX_UNSYNC ? EmbeddedArt.bytes(src, p, (int) size) : null;
            if (all == null) return end;
            all = EmbeddedArt.unsync(all, 0, all.length);
            s = EmbeddedArt.of(all);
            p = 0;
            stop = all.length;
        }
        if (ver > 2 && (flags & 0x40) != 0) {
            byte[] e = EmbeddedArt.bytes(s, p, 4);
            if (e == null) return end;
            p += ver == 3 ? 4 + EmbeddedArt.be(e, 0, 4) : EmbeddedArt.syncsafe(e, 0);
        }
        int idLen = ver == 2 ? 3 : 4, hdr = ver == 2 ? 6 : 10;
        for (int guard = 0; guard < 4096 && p + hdr <= stop; guard++) {
            byte[] f = EmbeddedArt.bytes(s, p, hdr);
            if (f == null || f[0] == 0) break;
            long n = ver == 2 ? EmbeddedArt.be(f, 3, 3) : ver == 4 ? EmbeddedArt.syncsafe(f, 4) : EmbeddedArt.be(f, 4, 4);
            p += hdr;
            if (n <= 0 || p + n > stop) break;
            String id = new String(f, 0, idLen, StandardCharsets.US_ASCII);
            if (id.charAt(0) == 'T' && n <= MAX_TEXT) {
                byte[] d = EmbeddedArt.bytes(s, p, (int) n);
                if (d == null) break;
                if (ver == 4 && (f[9] & 0x01) != 0 && d.length > 4) d = Arrays.copyOfRange(d, 4, d.length);
                if (ver == 4 && (f[9] & 0x02) != 0) d = EmbeddedArt.unsync(d, 0, d.length);
                t.put(id, text(d));
            }
            p += n;
        }
        return end;
    }

    private static String text(byte[] d) {
        if (d.length < 2) return null;
        Charset cs = d[0] == 1 ? StandardCharsets.UTF_16 : d[0] == 2 ? StandardCharsets.UTF_16BE
            : d[0] == 3 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
        return new String(d, 1, d.length - 1, cs);
    }

    private static void riff(EmbeddedArt.Src src, boolean bigEndian, Found t) throws IOException {
        long pos = 12;
        for (int guard = 0; guard < 512; guard++) {
            byte[] c = EmbeddedArt.bytes(src, pos, 8);
            if (c == null) return;
            long n = bigEndian ? EmbeddedArt.be(c, 4, 4) : EmbeddedArt.le(c, 4, 4);
            if (new String(c, 0, 4, StandardCharsets.US_ASCII).equalsIgnoreCase("id3 ")) id3(src, pos + 8, t);
            pos += 8 + n + (n & 1);
        }
    }

    private static void mp4(EmbeddedArt.Src src, long pos, long end, String item, int depth, Found t) throws IOException {
        if (depth > 8) return;
        for (int guard = 0; guard < 4096 && pos + 8 <= end; guard++) {
            byte[] a = EmbeddedArt.bytes(src, pos, 8);
            if (a == null) return;
            long size = EmbeddedArt.be(a, 0, 4);
            String type = new String(a, 4, 4, StandardCharsets.ISO_8859_1);
            int hdr = 8;
            if (size == 1) {
                byte[] big = EmbeddedArt.bytes(src, pos + 8, 8);
                if (big == null) return;
                size = EmbeddedArt.be(big, 0, 8);
                hdr = 16;
            } else if (size == 0) size = end - pos;
            if (size < hdr || pos + size > end) return;
            switch (type) {
                case "moov": case "udta": case "ilst": mp4(src, pos + hdr, pos + size, null, depth + 1, t); break;
                case "meta": mp4(src, pos + hdr + 4, pos + size, null, depth + 1, t); break;   // version + flags
                case "©nam": case "©ART": case "aART": mp4(src, pos + hdr, pos + size, type, depth + 1, t); break;
                case "data": {
                    long n = size - hdr - 8;   // type + locale
                    if (item == null || n <= 0 || n > MAX_TEXT) break;
                    byte[] d = EmbeddedArt.bytes(src, pos + hdr + 8, (int) n);
                    if (d != null) t.put(item, new String(d, StandardCharsets.UTF_8));
                    break;
                }
                default: break;
            }
            pos += size;
        }
    }
}
