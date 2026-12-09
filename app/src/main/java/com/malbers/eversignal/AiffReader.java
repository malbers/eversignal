package com.malbers.eversignal;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.function.BooleanSupplier;

/**
 * 1.0.19-beta.6 (Michael, 2026-12-05 DR format test: AIFF 16/44.1 "can't read"): the A6 has no AIFF extractor, but
 * AIFF is plain PCM in a simple wrapper, so EverSignal reads it itself. Plain Java, no decoder.
 * Handles AIFF and AIFF-C with NONE (big-endian), sowt (little-endian) and fl32/FL32 (float), 8 to 32 bits.
 */
final class AiffReader {

    static final class Info {
        int channels, bits, rate;
        long frames, dataStart;
        boolean littleEndian, isFloat;
    }

    static Info readHeader(File f) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(f), 1 << 16))) {
            if (!id(in).equals("FORM")) throw new IOException("not AIFF");
            in.readInt();
            String type = id(in);
            if (!type.equals("AIFF") && !type.equals("AIFC")) throw new IOException("not AIFF");
            Info i = new Info();
            long pos = 12;
            boolean comm = false;
            while (true) {
                String c = id(in);
                long size = in.readInt() & 0xffffffffL;
                pos += 8;
                if (c.equals("COMM")) {
                    i.channels = in.readUnsignedShort();
                    i.frames = in.readInt() & 0xffffffffL;
                    i.bits = in.readUnsignedShort();
                    i.rate = (int) Math.round(extended(in));
                    long used = 18;
                    if (type.equals("AIFC")) {
                        String comp = id(in);
                        used += 4;
                        if (comp.equals("sowt")) i.littleEndian = true;
                        else if (comp.equalsIgnoreCase("fl32")) { i.isFloat = true; i.bits = 32; }
                        else if (!comp.equals("NONE") && !comp.equals("twos")) throw new IOException("compressed AIFF-C (" + comp + ")");
                    }
                    skip(in, size - used + (size & 1));
                    comm = true;
                } else if (c.equals("SSND")) {
                    long offset = in.readInt() & 0xffffffffL;
                    in.readInt();                              // block size
                    i.dataStart = pos + 8 + offset;
                    if (!comm) throw new IOException("SSND before COMM");
                    if (i.channels < 1 || i.bits < 8 || i.bits > 32 || i.rate <= 0) throw new IOException("bad AIFF header");
                    return i;
                } else {
                    skip(in, size + (size & 1));
                }
                pos += size + (size & 1);
            }
        }
    }

    /** Streams the PCM into the sink as floats in [-1, 1]; count = interleaved samples. False if cancelled. */
    static boolean decode(File f, Info info, DsdDecoder.Sink sink, BooleanSupplier cancel) throws IOException {
        int bps = (info.bits + 7) / 8, frameBytes = bps * info.channels;
        int framesPerChunk = 16384;
        byte[] buf = new byte[framesPerChunk * frameBytes];
        float[] out = new float[framesPerChunk * info.channels];
        long left = info.frames;
        double scale = 1.0 / (1L << (bps * 8 - 1));
        try (BufferedInputStream in = new BufferedInputStream(new FileInputStream(f), 1 << 16)) {
            long s = info.dataStart;
            while (s > 0) { long k = in.skip(s); if (k <= 0) throw new IOException("short AIFF"); s -= k; }
            while (left > 0) {
                if (cancel.getAsBoolean()) return false;
                int want = (int) Math.min(framesPerChunk, left) * frameBytes, got = 0;
                while (got < want) { int k = in.read(buf, got, want - got); if (k < 0) break; got += k; }
                int frames = got / frameBytes;
                if (frames == 0) break;
                int n = frames * info.channels;
                for (int i = 0, p = 0; i < n; i++, p += bps) {
                    int v = 0;
                    if (info.littleEndian) for (int b = bps - 1; b >= 0; b--) v = (v << 8) | (buf[p + b] & 0xff);
                    else for (int b = 0; b < bps; b++) v = (v << 8) | (buf[p + b] & 0xff);
                    if (info.isFloat) { out[i] = Float.intBitsToFloat(v); continue; }
                    v = (v << (32 - bps * 8)) >> (32 - bps * 8);   // sign-extend
                    out[i] = (float) (v * scale);
                }
                sink.feed(out, n);
                left -= frames;
            }
        }
        return true;
    }

    private static String id(DataInputStream in) throws IOException {
        byte[] b = new byte[4];
        in.readFully(b);
        return new String(b, "US-ASCII");
    }

    /** 80-bit IEEE extended (the AIFF sample rate). */
    private static double extended(DataInputStream in) throws IOException {
        int exp = in.readUnsignedShort();
        long mant = in.readLong();
        int sign = (exp & 0x8000) != 0 ? -1 : 1;
        exp &= 0x7fff;
        if (exp == 0 && mant == 0) return 0;
        return sign * (mant >>> 11) * Math.pow(2, exp - 16383 - 52);
    }

    private static void skip(DataInputStream in, long n) throws IOException {
        while (n > 0) { long k = in.skip(n); if (k <= 0) { if (in.read() < 0) throw new IOException("short AIFF"); k = 1; } n -= k; }
    }
}
