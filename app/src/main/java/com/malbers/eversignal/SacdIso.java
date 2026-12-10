package com.malbers.eversignal;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * 1.0.19-beta.8 (Michael, 2026-12-05: "let's add ISO"): SACD ISO for the DR meter. Reads the disc's own tables
 * (Master TOC at sector 510, the area TOC, its SACDTRL1 track list), pulls the DSD out of each audio sector's
 * packets and hands it to DsdDecoder.Engine. Plain DSD areas only (frame format "3 in 14" / "3 in 16");
 * DST-compressed areas are reported as such, not decoded.
 */
final class SacdIso {
    static final int SECTOR = 2048;

    static final class Area {
        boolean stereo, dst;
        int channels, dsdRate;
        long tocStart;
        final List<long[]> tracks = new ArrayList<>();   // {start sector, length in sectors}
        /** 1.0.20-beta.3-3: each track's title from the disc's own track text (SACDTTxt); null where it has none. */
        final List<String> titles = new ArrayList<>();
    }

    /** The disc's areas (stereo first, then multichannel), or an exception if it isn't an SACD ISO. */
    static List<Area> areas(File f) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            byte[] m = sector(raf, 510);
            if (!id(m, 0).equals("SACDMTOC")) throw new IOException("not an SACD ISO");
            List<Area> out = new ArrayList<>();
            for (int k = 0; k < 2; k++) {
                long start = u32(m, 64 + k * 8);
                if (start == 0) continue;
                byte[] t = sector(raf, start);
                String id = id(t, 0);
                if (!id.equals("TWOCHTOC") && !id.equals("MULCHTOC")) continue;
                Area a = new Area();
                a.stereo = id.equals("TWOCHTOC");
                a.tocStart = start;
                int fs = t[20] & 0xff;
                a.dsdRate = fs == 4 ? 2_822_400 : fs == 8 ? 5_644_800 : 2_822_400;
                int fmt = t[21] & 0x0f;
                a.dst = fmt == 0;
                a.channels = t[32] & 0xff;
                if (a.channels < 1 || a.channels > 6) a.channels = a.stereo ? 2 : 6;
                // the track list lives in one of the area's TOC sectors, tagged SACDTRL1; 1.0.20-beta.3-3: the track
                // text (titles) in another, tagged SACDTTxt
                long textAt = -1;
                for (int s = 1; s <= 32; s++) {
                    byte[] l = sector(raf, start + s);
                    String sid = id(l, 0);
                    if (sid.equals("SACDTTxt") && textAt < 0) textAt = start + s;
                    if (!sid.equals("SACDTRL1") || !a.tracks.isEmpty()) continue;
                    for (int i = 0; i < 255; i++) {
                        long ts = u32(l, 8 + i * 4), tl = u32(l, 8 + 255 * 4 + i * 4);
                        if (tl == 0) break;
                        a.tracks.add(new long[]{ts, tl});
                    }
                }
                if (textAt >= 0 && !a.tracks.isEmpty()) {
                    try {   // the text can run over a few sectors; a disc without it just keeps the queue / "Track n"
                        byte[] block = new byte[SECTOR * 8];
                        raf.seek(textAt * SECTOR);
                        int got = raf.read(block);
                        if (got > 0) a.titles.addAll(trackTitles(block, a.tracks.size()));
                    } catch (IOException ignored) { }
                }
                if (!a.tracks.isEmpty()) out.add(a);
            }
            if (out.isEmpty()) throw new IOException("no SACD areas");
            return out;
        }
    }

    /** The area DR measures: stereo when the disc has it (what most people play), else the first one. */
    static Area pick(List<Area> areas) {
        for (Area a : areas) if (a.stereo) return a;
        return areas.get(0);
    }

    /** Decodes one track's DSD into the sink (via DsdDecoder.Engine). False if cancelled. */
    static boolean decodeTrack(File f, Area a, int track, DsdDecoder.Engine eng, BooleanSupplier cancel) throws IOException {
        if (a.dst) throw new IOException("DST-compressed SACD");
        long[] t = a.tracks.get(track);
        byte[] buf = new byte[SECTOR * 64];
        byte[] audio = new byte[SECTOR * 64];
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long s = t[0], end = t[0] + t[1];
            while (s < end) {
                if (cancel.getAsBoolean()) return false;
                int n = (int) Math.min(64, end - s);
                raf.seek(s * SECTOR);
                raf.readFully(buf, 0, n * SECTOR);
                int w = 0;
                for (int k = 0; k < n; k++) w += audioPackets(buf, k * SECTOR, audio, w);
                eng.push(audio, 0, w);
                s += n;
            }
        }
        return true;
    }

    /**
     * One audio sector: a 1-byte header (packet count, frame-info count, DST flag), 2-byte packet infos
     * (frame start, data type, length), 3-byte frame infos (4 with DST), then the packets. Copies the audio
     * packets (type 2) to dst and returns how many bytes it copied.
     */
    static int audioPackets(byte[] b, int off, byte[] dst, int at) {
        int h = b[off] & 0xff;
        int packets = (h >> 5) & 7, frames = (h >> 2) & 7;
        boolean dstEnc = (h & 1) != 0;
        int p = off + 1;
        int[] type = new int[packets], len = new int[packets];
        for (int i = 0; i < packets; i++) {
            int v = ((b[p] & 0xff) << 8) | (b[p + 1] & 0xff);
            type[i] = (v >> 11) & 7;
            len[i] = v & 0x7ff;
            p += 2;
        }
        p += frames * (dstEnc ? 4 : 3);
        int w = 0, limit = off + SECTOR;
        for (int i = 0; i < packets; i++) {
            int l = Math.min(len[i], limit - p);
            if (l <= 0) break;
            if (type[i] == 2) { System.arraycopy(b, p, dst, at + w, l); w += l; }
            p += len[i];
        }
        return w;
    }

    private static byte[] sector(RandomAccessFile raf, long n) throws IOException {
        byte[] s = new byte[SECTOR];
        raf.seek(n * SECTOR);
        raf.readFully(s);
        return s;
    }

    /**
     * 1.0.20-beta.3-3 (Michael: the Dire Straits ISO listed "Track 1, Track 2…"): titles from a "SACDTTxt" block. After
     * the tag, one big-endian offset per track (from the block start); at each, an item count, 3 bytes, then items
     * {type, 1 byte, text ending in 0x00, padding 0x00}; type 1 = title. Text read as ISO 8859-1; anything unreadable
     * (control characters, a non-Latin disc) gives null rather than garbage. Empty list = not a text block.
     */
    static List<String> trackTitles(byte[] b, int trackCount) {
        List<String> out = new ArrayList<>();
        if (b == null || b.length < 8 + 2 * trackCount || !id(b, 0).equals("SACDTTxt")) return out;
        for (int i = 0; i < trackCount; i++) {
            int pos = ((b[8 + 2 * i] & 0xff) << 8) | (b[9 + 2 * i] & 0xff);
            String title = null;
            if (pos > 0 && pos < b.length) {
                int amount = b[pos] & 0xff, p = pos + 4;
                for (int j = 0; j < amount && p + 2 < b.length; j++) {
                    int type = b[p] & 0xff;
                    p += 2;
                    int e = p;
                    while (e < b.length && b[e] != 0) e++;
                    if (type == 1 && title == null && e > p) title = readable(new String(b, p, e - p, java.nio.charset.StandardCharsets.ISO_8859_1));
                    p = e;
                    while (p < b.length && b[p] == 0) p++;
                }
            }
            out.add(title);
        }
        return out;
    }

    private static String readable(String t) {
        t = t.trim();
        if (t.isEmpty()) return null;
        for (int k = 0; k < t.length(); k++) if (t.charAt(k) < 0x20 || (t.charAt(k) >= 0x7f && t.charAt(k) < 0xa0)) return null;
        return t;
    }

    private static String id(byte[] b, int off) { return new String(b, off, 8, java.nio.charset.StandardCharsets.ISO_8859_1); }

    private static long u32(byte[] b, int off) {
        return ((b[off] & 0xffL) << 24) | ((b[off + 1] & 0xffL) << 16) | ((b[off + 2] & 0xffL) << 8) | (b[off + 3] & 0xffL);
    }
}
