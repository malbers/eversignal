package com.malbers.eversignal;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.function.BooleanSupplier;

/**
 * 1.0.19-beta.4 (Michael, 2026-12-05: "DSD is the one I'm keen on"): DSD (.dsf, .dff) to PCM for the DR meter,
 * in plain Java, no native decoder. Android has no DSD decoder, so DrScan couldn't measure DSD at all.
 *
 * DSD -> PCM: a 96-tap low-pass FIR on the 1-bit stream, run 8 bits at a time through lookup tables and
 * decimated by 16 (DSD64 -> 176.4 kHz), then half-band stages down to 44.1 kHz (DSD128 one more, ...).
 * The last stage passes 20 kHz and cuts above ~22 kHz, so DSD's ultrasonic noise stays out of the DR numbers.
 * Gain: the full 1-bit swing maps to +-1.0, so SACD's 0 dB reference (50% modulation) reads about -6 dBFS.
 * DR is a peak/RMS ratio, so that offset doesn't change it.
 *
 * Plain DSD only: DST-compressed DFF (and SACD ISO) are not handled.
 */
final class DsdDecoder {

    static final class Info {
        int channels, dsdRate, outRate;
        boolean lsbFirst;       // DSF with 1 bit per sample stores the oldest bit in the LSB
        long dataStart, dataBytes;
        int blockPerChannel;    // DSF: bytes per channel block (4096); DFF: 1 (byte-interleaved)
        long bytesPerChannel;   // real audio per channel; DSF pads the last block with zeros (= full negative swing)
    }

    // ---------------------------------------------------------------- headers

    static Info readHeader(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16))) {
            byte[] id = new byte[4];
            in.readFully(id);
            String s = new String(id, "US-ASCII");
            if (s.equals("DSD ")) return dsf(in);
            if (s.equals("FRM8")) return dff(in);
            throw new IOException("not DSF or DFF");
        }
    }

    private static long le64(DataInputStream in) throws IOException { return Long.reverseBytes(in.readLong()); }
    private static int le32(DataInputStream in) throws IOException { return Integer.reverseBytes(in.readInt()); }

    private static Info dsf(DataInputStream in) throws IOException {
        long dsdChunk = le64(in);                 // 28
        le64(in); le64(in);                       // total size, metadata pointer
        skip(in, dsdChunk - 28);
        byte[] id = new byte[4];
        in.readFully(id);
        if (!new String(id, "US-ASCII").equals("fmt ")) throw new IOException("no fmt");
        long fmtSize = le64(in);
        le32(in);                                 // format version
        if (le32(in) != 0) throw new IOException("DSF not raw DSD");
        le32(in);                                 // channel type
        Info i = new Info();
        i.channels = le32(in);
        i.dsdRate = le32(in);
        int bits = le32(in);
        long samples = le64(in);                  // sample count per channel (bits)
        i.blockPerChannel = le32(in);
        skip(in, fmtSize - 48);
        i.lsbFirst = bits == 1;
        i.bytesPerChannel = (samples + 7) / 8;
        in.readFully(id);
        if (!new String(id, "US-ASCII").equals("data")) throw new IOException("no data");
        long dataSize = le64(in);
        i.dataStart = dsdChunk + fmtSize + 12;
        i.dataBytes = dataSize - 12;
        return check(i);
    }

    private static Info dff(DataInputStream in) throws IOException {
        long frm = in.readLong();
        byte[] id = new byte[4];
        in.readFully(id);
        if (!new String(id, "US-ASCII").equals("DSD ")) throw new IOException("not DSDIFF");
        Info i = new Info();
        i.blockPerChannel = 1;
        i.lsbFirst = false;
        long pos = 16;
        while (pos < frm + 12) {
            in.readFully(id);
            String c = new String(id, "US-ASCII");
            long size = in.readLong();
            pos += 12;
            if (c.equals("PROP")) {
                in.readFully(id);                 // "SND "
                long end = pos + size, p = pos + 4;
                while (p < end) {
                    in.readFully(id);
                    String sc = new String(id, "US-ASCII");
                    long ss = in.readLong();
                    p += 12;
                    if (sc.equals("FS  ")) { i.dsdRate = in.readInt(); skip(in, ss - 4); }
                    else if (sc.equals("CHNL")) { i.channels = in.readUnsignedShort(); skip(in, ss - 2); }
                    else if (sc.equals("CMPR")) {
                        in.readFully(id);
                        if (!new String(id, "US-ASCII").equals("DSD ")) throw new IOException("DST-compressed DFF");
                        skip(in, ss - 4);
                    } else skip(in, ss);
                    p += ss + (ss & 1);
                    if ((ss & 1) != 0) skip(in, 1);
                }
                pos = end + (size & 1);
            } else if (c.equals("DSD ")) {
                i.dataStart = pos;
                i.dataBytes = size;
                return check(i);
            } else {
                skip(in, size + (size & 1));
                pos += size + (size & 1);
            }
        }
        throw new IOException("no DSD data chunk");
    }

    private static Info check(Info i) throws IOException {
        if (i.channels < 1 || i.channels > 8 || i.dsdRate < 2_822_400 || i.dataBytes <= 0) throw new IOException("bad DSD header");
        if (i.bytesPerChannel <= 0) i.bytesPerChannel = i.dataBytes / i.channels;
        int r = i.dsdRate / 8;
        while (r > 48_000) r /= 2;
        i.outRate = r;
        return i;
    }

    private static void skip(InputStream in, long n) throws IOException {
        while (n > 0) {
            long k = in.skip(n);
            if (k <= 0) { if (in.read() < 0) throw new IOException("short file"); k = 1; }
            n -= k;
        }
    }

    // ---------------------------------------------------------------- filters

    private static final int TAPS1 = 96, BYTES1 = TAPS1 / 8;
    /** LUT[k][b]: contribution of byte b (oldest bit first) at byte position k of the stage-1 FIR. */
    private static final float[][] LUT = new float[BYTES1][256];
    /** Same table, flat (index j * 256 + byte): one array lookup in the hot loop. */
    private static final float[] LUTF = new float[BYTES1 * 256];
    /** Half-band filters (odd length, centre tap 0.5, every other tap zero). */
    private static final float[] HB_SOFT = halfband(31), HB_SHARP = halfband(127);

    static {
        double[] h = new double[TAPS1];
        double fc = 70_000.0 / 2_822_400.0, sum = 0;   // cutoff relative to the DSD64 rate (scales with the rate)
        for (int n = 0; n < TAPS1; n++) {
            double m = n - (TAPS1 - 1) / 2.0;
            double sinc = m == 0 ? 2 * fc : Math.sin(2 * Math.PI * fc * m) / (Math.PI * m);
            h[n] = sinc * kaiser(n, TAPS1, 8.0);
            sum += h[n];
        }
        for (int n = 0; n < TAPS1; n++) h[n] /= sum;
        for (int k = 0; k < BYTES1; k++)
            for (int b = 0; b < 256; b++) {
                double v = 0;
                for (int bit = 0; bit < 8; bit++) v += h[k * 8 + bit] * (((b >> (7 - bit)) & 1) != 0 ? 1 : -1);
                LUT[k][b] = (float) v;
                LUTF[k * 256 + b] = (float) v;
            }
    }

    private static float[] halfband(int n) {
        float[] h = new float[n];
        double sum = 0;
        double[] t = new double[n];
        for (int i = 0; i < n; i++) {
            int m = i - (n - 1) / 2;
            double sinc = m == 0 ? 0.5 : Math.sin(Math.PI * m / 2) / (Math.PI * m);
            t[i] = sinc * kaiser(i, n, n > 63 ? 9.0 : 7.0);
            sum += t[i];
        }
        for (int i = 0; i < n; i++) h[i] = (float) (t[i] / sum);
        return h;
    }

    private static double kaiser(int n, int len, double beta) {
        double r = 2.0 * n / (len - 1) - 1;
        return i0(beta * Math.sqrt(Math.max(0, 1 - r * r))) / i0(beta);
    }

    private static double i0(double x) {
        double s = 1, t = 1;
        for (int k = 1; k < 30; k++) { t *= (x / (2 * k)) * (x / (2 * k)); s += t; }
        return s;
    }

    private static final int[] REV = new int[256];
    static { for (int b = 0; b < 256; b++) REV[b] = Integer.reverse(b) >>> 24; }

    /** One channel's chain: stage-1 byte history (doubled, so the window is contiguous), then /2 half-bands. */
    private static final class Chain {
        final int[] hist = new int[BYTES1 * 2];
        int hp;
        boolean odd;
        final Halver[] halvers;
        Chain(int stages) {
            java.util.Arrays.fill(hist, 0x55);   // DSD's neutral 0101... pattern; zero bytes = full negative swing, a start-up thump
            halvers = new Halver[stages];
            for (int s = 0; s < stages; s++) halvers[s] = new Halver(s == stages - 1 ? HB_SHARP : HB_SOFT);
        }

        /** 1.0.19-beta.5: a whole block of this channel's bytes (oldest bit in the MSB) in one tight loop. Returns outputs written. */
        int process(byte[] src, int n, float[] out) {
            int[] h = hist;
            float[] lut = LUTF;
            Halver[] hv = halvers;
            int w = 0, p = hp;
            boolean o = odd;
            for (int i = 0; i < n; i++) {
                int b = src[i] & 0xff;
                h[p] = b; h[p + BYTES1] = b;
                p = p + 1 == BYTES1 ? 0 : p + 1;
                if ((o = !o)) continue;   // only every 2nd byte makes an output
                float y = 0;
                for (int j = 0, q = p, base = 0; j < BYTES1; j++, q++, base += 256) y += lut[base + h[q]];
                boolean keep = true;
                for (Halver x : hv) { y = x.push(y); if (Float.isNaN(y)) { keep = false; break; } }
                if (keep) out[w++] = y;
            }
            hp = p; odd = o;
            return w;
        }
    }

    private static final class Halver {
        final float[] h, buf;
        int pos, phase;
        Halver(float[] h) { this.h = h; buf = new float[h.length * 2]; }
        /** Push one sample; returns NaN on the dropped phase, else the filtered output. */
        float push(float x) {
            int n = h.length;
            buf[pos] = x; buf[pos + n] = x;
            pos = pos + 1 == n ? 0 : pos + 1;
            phase ^= 1;
            if (phase == 0) return Float.NaN;
            float acc = 0;
            for (int i = 0, j = pos; i < n; i += 2, j += 2) acc += h[i] * buf[j];
            return acc + h[n / 2] * buf[pos + n / 2];
        }
    }

    // ---------------------------------------------------------------- decode

    /** count = interleaved samples (frames x channels), as DrMeter.feed expects. */
    interface Sink { void feed(float[] interleaved, int count); }

    /** Decodes the whole file into the sink at info.outRate. Returns false if cancelled.
     *  1.0.19-beta.5 (A6: 64 s for a 3:41 DSD64 track on beta.4): channels are split into their own byte arrays
     *  per chunk and run in parallel (up to 3 threads), each in one tight loop. */
    static boolean decode(File f, Info info, Sink sink, BooleanSupplier cancel) throws IOException {
        final int ch = info.channels;
        int stages = 0;
        for (int r = info.dsdRate / 16; r > info.outRate; r /= 2) stages++;   // stage 1 decimates by 16 (every 2nd byte)
        final Chain[] chains = new Chain[ch];
        for (int c = 0; c < ch; c++) chains[c] = new Chain(stages);
        int bpc = info.blockPerChannel, frameBytes = bpc * ch;
        int framesPerChunk = Math.max(1, (1 << 18) / bpc);              // ~256 KB per channel per chunk
        byte[] chunk = new byte[framesPerChunk * frameBytes];
        final byte[][] chBytes = new byte[ch][framesPerChunk * bpc];
        final float[][] chOut = new float[ch][framesPerChunk * bpc / 2 + 1];
        final int[] chN = new int[ch], chW = new int[ch];
        float[] inter = new float[0];
        int threads = Math.min(ch, Math.min(3, Math.max(1, Runtime.getRuntime().availableProcessors() - 1)));
        java.util.concurrent.ExecutorService pool = threads > 1 ? java.util.concurrent.Executors.newFixedThreadPool(threads, r -> {
            Thread th = new Thread(r, "dsd-dr"); th.setDaemon(true); th.setPriority(Thread.MIN_PRIORITY); return th;
        }) : null;
        long bytesDone = 0;
        try (InputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16)) {
            skip(in, info.dataStart);
            long left = info.dataBytes;
            while (left > 0 && bytesDone < info.bytesPerChannel) {
                if (cancel.getAsBoolean()) return false;
                int got = readFully(in, chunk, (int) Math.min(chunk.length, left));
                if (got <= 0) break;
                left -= got;
                int frames = got / frameBytes;
                int perCh = (int) Math.min((long) frames * bpc, info.bytesPerChannel - bytesDone);   // drop block padding
                bytesDone += perCh;
                for (int c = 0; c < ch; c++) {
                    byte[] dst = chBytes[c];
                    int k = 0;
                    for (int fr = 0; fr < frames && k < perCh; fr++) {
                        int base = fr * frameBytes + c * bpc;
                        for (int i = 0; i < bpc && k < perCh; i++) {
                            int b = chunk[base + i] & 0xff;
                            dst[k++] = (byte) (info.lsbFirst ? REV[b] : b);
                        }
                    }
                    chN[c] = k;
                }
                if (pool == null) {
                    for (int c = 0; c < ch; c++) chW[c] = chains[c].process(chBytes[c], chN[c], chOut[c]);
                } else {
                    java.util.List<java.util.concurrent.Callable<Void>> jobs = new java.util.ArrayList<>();
                    for (int c = 0; c < ch; c++) {
                        final int cc = c;
                        jobs.add(() -> { chW[cc] = chains[cc].process(chBytes[cc], chN[cc], chOut[cc]); return null; });
                    }
                    try {
                        for (java.util.concurrent.Future<Void> fu : pool.invokeAll(jobs)) fu.get();
                    } catch (Exception e) {
                        throw new IOException("DSD decode failed", e);
                    }
                }
                int w = chW[0];
                for (int c = 1; c < ch; c++) w = Math.min(w, chW[c]);   // all channels see the same byte count
                if (w == 0) continue;
                if (inter.length < w * ch) inter = new float[w * ch];
                for (int c = 0; c < ch; c++) { float[] src = chOut[c]; for (int i = 0, j = c; i < w; i++, j += ch) inter[j] = src[i]; }
                sink.feed(inter, w * ch);
            }
        } finally {
            if (pool != null) pool.shutdownNow();
        }
        return true;
    }

    /**
     * 1.0.19-beta.8: the same chain for a DSD stream that isn't a DSF/DFF file (SACD ISO audio sectors):
     * byte-interleaved channels, oldest bit in the MSB. push() any amount, then finish().
     */
    static final class Engine implements AutoCloseable {
        final int ch, outRate;
        private final Chain[] chains;
        private final Sink sink;
        private final byte[][] chBytes;
        private final float[][] chOut;
        private final int[] chN, chW;
        private float[] inter = new float[0];
        private final byte[] carry;
        private int carryN;
        private final java.util.concurrent.ExecutorService pool;

        Engine(int channels, int dsdRate, Sink sink) {
            ch = channels;
            int r = dsdRate / 8;
            while (r > 48_000) r /= 2;
            outRate = r;
            int stages = 0;
            for (int x = dsdRate / 16; x > outRate; x /= 2) stages++;
            chains = new Chain[ch];
            for (int c = 0; c < ch; c++) chains[c] = new Chain(stages);
            this.sink = sink;
            int per = 1 << 18;
            chBytes = new byte[ch][per];
            chOut = new float[ch][per / 2 + 1];
            chN = new int[ch]; chW = new int[ch];
            carry = new byte[ch];
            int threads = Math.min(ch, Math.min(3, Math.max(1, Runtime.getRuntime().availableProcessors() - 1)));
            pool = threads > 1 ? java.util.concurrent.Executors.newFixedThreadPool(threads, q -> {
                Thread th = new Thread(q, "dsd-dr"); th.setDaemon(true); th.setPriority(Thread.MIN_PRIORITY); return th;
            }) : null;
        }

        /** Interleaved bytes (L R L R ... for stereo). A partial frame at the end is kept for the next push. */
        void push(byte[] b, int off, int n) throws IOException {
            int i = off, end = off + n;
            while (i < end) {
                int k = 0;
                int room = chBytes[0].length;
                while (i < end && k < room) {
                    carry[carryN++] = b[i++];
                    if (carryN == ch) { for (int c = 0; c < ch; c++) chBytes[c][k] = carry[c]; k++; carryN = 0; }
                }
                if (k == 0) continue;
                for (int c = 0; c < ch; c++) chN[c] = k;
                run();
            }
        }

        private void run() throws IOException {
            if (pool == null) {
                for (int c = 0; c < ch; c++) chW[c] = chains[c].process(chBytes[c], chN[c], chOut[c]);
            } else {
                java.util.List<java.util.concurrent.Callable<Void>> jobs = new java.util.ArrayList<>();
                for (int c = 0; c < ch; c++) { final int cc = c; jobs.add(() -> { chW[cc] = chains[cc].process(chBytes[cc], chN[cc], chOut[cc]); return null; }); }
                try { for (java.util.concurrent.Future<Void> fu : pool.invokeAll(jobs)) fu.get(); }
                catch (Exception e) { throw new IOException("DSD decode failed", e); }
            }
            int w = chW[0];
            for (int c = 1; c < ch; c++) w = Math.min(w, chW[c]);
            if (w == 0) return;
            if (inter.length < w * ch) inter = new float[w * ch];
            for (int c = 0; c < ch; c++) { float[] src = chOut[c]; for (int i = 0, j = c; i < w; i++, j += ch) inter[j] = src[i]; }
            sink.feed(inter, w * ch);
        }

        @Override public void close() { if (pool != null) pool.shutdownNow(); }
    }

    private static int readFully(InputStream in, byte[] b, int len) throws IOException {
        int n = 0;
        while (n < len) {
            int k = in.read(b, n, len - n);
            if (k < 0) break;
            n += k;
        }
        return n;
    }
}
