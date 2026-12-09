package com.malbers.eversignal;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.function.BooleanSupplier;

/**
 * 1.0.19-beta.6 (Michael, 2026-12-05 DR format test: ALAC 16/44.1 and 24/96 "can't read" on the A6): Apple Lossless
 * in .m4a, decoded by EverSignal itself for the DR meter. Plain Java, no native code. A port of Apple's open-source
 * ALAC decoder (Apache 2.0): adaptive Rice/Golomb entropy coding, the adaptive FIR predictor, stereo decorrelation.
 * The MP4 sample table (stsz / stsc / stco / co64) is read here too, so it doesn't depend on the player's extractor.
 */
final class AlacDecoder {

    static final class Info {
        int frameLength, bitDepth, pb, mb, kb, channels, maxRun, rate;
        long[] offsets;      // per packet
        int[] sizes;         // per packet
        int maxPacket;
    }

    // ---------------------------------------------------------------- MP4

    static Info readHeader(File f) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            long[] moov = find(raf, 0, raf.length(), "moov");
            if (moov == null) throw new IOException("no moov");
            // first audio trak whose stsd entry is 'alac'
            long p = moov[0];
            while (p < moov[1]) {
                long[] h = box(raf, p, moov[1]);
                if (h == null) break;
                if (h[2] == fourcc("trak")) {
                    Info i = trak(raf, h[0], h[1]);
                    if (i != null) return i;
                }
                p = h[1];
            }
            throw new IOException("no ALAC track");
        }
    }

    private static Info trak(RandomAccessFile raf, long s, long e) throws IOException {
        long[] stbl = path(raf, s, e, "mdia", "minf", "stbl");
        if (stbl == null) return null;
        long[] stsd = find(raf, stbl[0], stbl[1], "stsd");
        if (stsd == null) return null;
        // stsd: version/flags 4, count 4, then the first entry: size 4, format 4, 28 bytes of AudioSampleEntry fields
        long ent = stsd[0] + 8;
        raf.seek(ent + 4);
        if (raf.readInt() != fourcc("alac")) return null;
        long[] cfg = find(raf, ent + 36, ent + boxSize(raf, ent), "alac");   // the config box inside the sample entry
        if (cfg == null) return null;
        raf.seek(cfg[0] + 4);                     // skip version/flags
        Info i = new Info();
        i.frameLength = raf.readInt();
        raf.readUnsignedByte();                   // compatible version
        i.bitDepth = raf.readUnsignedByte();
        i.pb = raf.readUnsignedByte();
        i.mb = raf.readUnsignedByte();
        i.kb = raf.readUnsignedByte();
        i.channels = raf.readUnsignedByte();
        i.maxRun = raf.readUnsignedShort();
        raf.readInt();                            // max frame bytes
        raf.readInt();                            // avg bit rate
        i.rate = raf.readInt();
        if (i.channels < 1 || i.channels > 8 || i.frameLength < 1 || i.frameLength > 1 << 16
                || (i.bitDepth != 16 && i.bitDepth != 20 && i.bitDepth != 24 && i.bitDepth != 32)) throw new IOException("bad ALAC config");

        // sample sizes
        long[] stsz = find(raf, stbl[0], stbl[1], "stsz");
        if (stsz == null) throw new IOException("no stsz");
        raf.seek(stsz[0] + 4);
        int constSize = raf.readInt(), count = raf.readInt();
        i.sizes = new int[count];
        for (int k = 0; k < count; k++) i.sizes[k] = constSize != 0 ? constSize : raf.readInt();
        for (int sz : i.sizes) i.maxPacket = Math.max(i.maxPacket, sz);
        // chunk offsets
        long[] stco = find(raf, stbl[0], stbl[1], "stco");
        boolean big = false;
        if (stco == null) { stco = find(raf, stbl[0], stbl[1], "co64"); big = true; }
        if (stco == null) throw new IOException("no stco");
        raf.seek(stco[0] + 4);
        int chunks = raf.readInt();
        long[] chunkOff = new long[chunks];
        for (int k = 0; k < chunks; k++) chunkOff[k] = big ? raf.readLong() : raf.readInt() & 0xffffffffL;
        // samples per chunk (runs)
        long[] stsc = find(raf, stbl[0], stbl[1], "stsc");
        if (stsc == null) throw new IOException("no stsc");
        raf.seek(stsc[0] + 4);
        int runs = raf.readInt();
        int[] first = new int[runs], per = new int[runs];
        for (int k = 0; k < runs; k++) { first[k] = raf.readInt(); per[k] = raf.readInt(); raf.readInt(); }
        i.offsets = new long[count];
        int sample = 0;
        for (int c = 0; c < chunks && sample < count; c++) {
            int r = 0;
            while (r + 1 < runs && first[r + 1] <= c + 1) r++;
            long off = chunkOff[c];
            for (int k = 0; k < per[r] && sample < count; k++) { i.offsets[sample] = off; off += i.sizes[sample]; sample++; }
        }
        if (sample < count) throw new IOException("short sample table");
        return i;
    }

    private static int fourcc(String s) { return (s.charAt(0) << 24) | (s.charAt(1) << 16) | (s.charAt(2) << 8) | s.charAt(3); }

    private static long boxSize(RandomAccessFile raf, long at) throws IOException { raf.seek(at); return raf.readInt() & 0xffffffffL; }

    /** {bodyStart, end, type} of the box at p, or null. */
    private static long[] box(RandomAccessFile raf, long p, long end) throws IOException {
        if (p + 8 > end) return null;
        raf.seek(p);
        long size = raf.readInt() & 0xffffffffL;
        int type = raf.readInt();
        long body = p + 8;
        if (size == 1) { size = raf.readLong(); body = p + 16; }
        else if (size == 0) size = end - p;
        if (size < body - p || p + size > end) return null;
        return new long[]{body, p + size, type};
    }

    private static long[] find(RandomAccessFile raf, long s, long e, String type) throws IOException {
        int t = fourcc(type);
        for (long p = s; p < e; ) {
            long[] h = box(raf, p, e);
            if (h == null) return null;
            if (h[2] == t) return h;
            p = h[1];
        }
        return null;
    }

    private static long[] path(RandomAccessFile raf, long s, long e, String... types) throws IOException {
        long[] h = {s, e};
        for (String t : types) { h = find(raf, h[0], h[1], t); if (h == null) return null; }
        return h;
    }

    // ---------------------------------------------------------------- bits

    private static final class Bits {
        byte[] b; int pos, end;   // pos in bits
        void reset(byte[] buf, int len) { b = buf; pos = 0; end = len * 8; }
        int left() { return end - pos; }
        int read(int n) {         // n <= 32, unsigned result in an int (n = 32 returns the raw bits)
            if (n == 0) return 0;
            long v = 0;
            for (int k = 0; k < n; ) {
                int byteIx = pos >> 3, bitIx = pos & 7, take = Math.min(8 - bitIx, n - k);
                int cur = byteIx < b.length ? b[byteIx] & 0xff : 0;
                v = (v << take) | ((cur >> (8 - bitIx - take)) & ((1 << take) - 1));
                pos += take; k += take;
            }
            return (int) v;
        }
        int peek(int n) { int p = pos; int v = read(n); pos = p; return v; }
        void skip(int n) { pos += n; }
        int sread(int n) { int v = read(n); return n == 32 ? v : (v << (32 - n)) >> (32 - n); }
    }

    // ---------------------------------------------------------------- decode

    private static int log2(int v) { return v <= 0 ? 0 : 31 - Integer.numberOfLeadingZeros(v); }
    private static int signExtend(int v, int bits) { return bits >= 32 ? v : (v << (32 - bits)) >> (32 - bits); }
    private static int signOnly(int v) { return v < 0 ? -1 : v > 0 ? 1 : 0; }

    private static int scalar(Bits g, int k, int bps) {
        int x = 0;
        while (x < 9 && g.read(1) == 1) x++;
        if (x > 8) return g.read(bps);
        if (k != 1) {
            int extra = g.peek(k);
            x = (x << k) - x;
            if (extra > 1) { x += extra - 1; g.skip(k); } else g.skip(k - 1);
        }
        return x;
    }

    private static void rice(Bits g, int[] out, int n, int bps, int mult, Info c) {
        long history = c.mb;
        int signMod = 0;
        for (int i = 0; i < n; ) {
            int k = Math.min(log2((int) (history >> 9) + 3), c.kb);
            long x = (scalar(g, k, bps) & 0xffffffffL) + signMod;
            signMod = 0;
            out[i] = (int) ((x >>> 1) ^ -(x & 1));
            if (x > 0xffff) history = 0xffff;
            else history += x * mult - ((history * mult) >> 9);
            i++;
            if (history < 128 && i < n) {
                k = Math.min(7 - log2((int) history) + (int) ((history + 16) >> 6), c.kb);
                int block = scalar(g, k, 16);
                if (block > 0) {
                    if (block >= n - i) block = n - i;
                    java.util.Arrays.fill(out, i, i + block, 0);
                    i += block;
                }
                if (block <= 0xffff) signMod = 1;
                history = 0;
            }
        }
    }

    private static void lpc(int[] err, int[] out, int n, int bps, int[] coefs, int order, int quant) {
        out[0] = err[0];
        if (n <= 1) return;
        if (order == 0) { System.arraycopy(err, 1, out, 1, n - 1); return; }
        if (order == 31) { for (int i = 1; i < n; i++) out[i] = signExtend(out[i - 1] + err[i], bps); return; }
        int i = 1;
        for (; i <= order && i < n; i++) out[i] = signExtend(out[i - 1] + err[i], bps);
        int pred = 0;   // index of the oldest sample in the window
        for (; i < n; i++) {
            int d = out[pred++];
            int val = 0;
            for (int j = 0; j < order; j++) val += (out[pred + j] - d) * coefs[j];
            val = (val + (1 << (quant - 1))) >> quant;
            int errVal = err[i];
            val += d + errVal;
            out[i] = signExtend(val, bps);
            int errSign = signOnly(errVal);
            if (errSign != 0) {
                for (int j = 0; j < order && errVal * errSign > 0; j++) {
                    int v = d - out[pred + j];
                    int sign = signOnly(v) * errSign;
                    coefs[j] -= sign;
                    v *= sign;
                    errVal -= (v >> quant) * (j + 1);
                }
            }
        }
    }

    /** Decodes every packet into the sink (floats in [-1, 1], interleaved). False if cancelled. */
    static boolean decode(File f, Info c, DsdDecoder.Sink sink, BooleanSupplier cancel) throws IOException {
        int n = c.frameLength, ch = c.channels;
        int[][] out = new int[ch][n], err = new int[2][n], extra = new int[2][n];
        int[][] coefs = new int[2][32];
        int[] predType = new int[2], quant = new int[2], mult = new int[2], order = new int[2];
        float[] inter = new float[n * ch];
        float scale = 1f / (1L << (c.bitDepth - 1));
        byte[] pkt = new byte[c.maxPacket + 8];
        Bits g = new Bits();
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            for (int p = 0; p < c.sizes.length; p++) {
                if ((p & 63) == 0 && cancel.getAsBoolean()) return false;
                raf.seek(c.offsets[p]);
                raf.readFully(pkt, 0, c.sizes[p]);
                g.reset(pkt, c.sizes[p]);
                int chBase = 0, frameSamples = -1;
                while (g.left() >= 3) {
                    int el = g.read(3);
                    if (el == 7) break;                           // END
                    if (el != 0 && el != 1 && el != 3) throw new IOException("ALAC element " + el);
                    int nch = el == 1 ? 2 : 1;
                    if (chBase + nch > ch) throw new IOException("ALAC channel count");
                    g.skip(4);                                    // element instance tag
                    g.skip(12);                                   // unused
                    boolean hasSize = g.read(1) == 1;
                    int extraBits = g.read(2) << 3;
                    int bps = c.bitDepth - extraBits + nch - 1;
                    boolean compressed = g.read(1) == 0;
                    int samples = hasSize ? g.read(32) : n;
                    if (samples < 0 || samples > n) throw new IOException("ALAC frame size");
                    frameSamples = samples;
                    int shift = 0, weight = 0;
                    if (compressed) {
                        shift = g.read(8);
                        weight = g.read(8);
                        for (int k = 0; k < nch; k++) {
                            predType[k] = g.read(4);
                            quant[k] = g.read(4);
                            mult[k] = g.read(3);
                            order[k] = g.read(5);
                            for (int j = order[k] - 1; j >= 0; j--) coefs[k][j] = g.sread(16);
                        }
                        if (extraBits > 0)
                            for (int i = 0; i < samples; i++) for (int k = 0; k < nch; k++) extra[k][i] = g.read(extraBits);
                        for (int k = 0; k < nch; k++) {
                            rice(g, err[k], samples, bps, mult[k] * c.pb / 4, c);
                            if (predType[k] == 15) lpc(err[k], err[k], samples, bps, null, 31, 0);
                            lpc(err[k], out[chBase + k], samples, bps, coefs[k], order[k], quant[k]);
                        }
                    } else {
                        for (int i = 0; i < samples; i++) for (int k = 0; k < nch; k++) out[chBase + k][i] = g.sread(c.bitDepth);
                        extraBits = 0;
                    }
                    if (nch == 2 && weight != 0) {
                        int[] a0 = out[chBase], a1 = out[chBase + 1];
                        for (int i = 0; i < samples; i++) {
                            int a = a0[i], b = a1[i];
                            a -= (b * weight) >> shift;
                            b += a;
                            a0[i] = b; a1[i] = a;
                        }
                    }
                    if (extraBits > 0)
                        for (int k = 0; k < nch; k++) { int[] o = out[chBase + k]; for (int i = 0; i < samples; i++) o[i] = (o[i] << extraBits) | extra[k][i]; }
                    chBase += nch;
                }
                if (frameSamples <= 0 || chBase != ch) continue;
                for (int k = 0; k < ch; k++) { int[] o = out[k]; for (int i = 0, j = k; i < frameSamples; i++, j += ch) inter[j] = o[i] * scale; }
                sink.feed(inter, frameSamples * ch);
            }
        }
        return true;
    }

}
