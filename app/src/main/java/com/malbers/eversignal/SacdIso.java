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
                // the track list lives in one of the area's TOC sectors, tagged SACDTRL1
                for (int s = 1; s <= 32; s++) {
                    byte[] l = sector(raf, start + s);
                    if (!id(l, 0).equals("SACDTRL1")) continue;
                    for (int i = 0; i < 255; i++) {
                        long ts = u32(l, 8 + i * 4), tl = u32(l, 8 + 255 * 4 + i * 4);
                        if (tl == 0) break;
                        a.tracks.add(new long[]{ts, tl});
                    }
                    break;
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

    private static String id(byte[] b, int off) { return new String(b, off, 8, java.nio.charset.StandardCharsets.ISO_8859_1); }

    private static long u32(byte[] b, int off) {
        return ((b[off] & 0xffL) << 24) | ((b[off + 1] & 0xffL) << 16) | ((b[off + 2] & 0xffL) << 8) | (b[off + 3] & 0xffL);
    }
}
