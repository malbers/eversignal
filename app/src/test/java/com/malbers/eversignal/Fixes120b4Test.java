package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20-beta.4: V1, the viewer crashed on a picture too big to draw (Michael's 16-bit In Rainbows cover, Gen 2). */
public class Fixes120b4Test {

    private static final long BUDGET = ArtLoader.MAX_DECODED_BYTES;

    private static long worstCase(int w, int h, int sample) { return (long) (w / sample) * (h / sample) * 8; }

    // The crash: 4000x4000 16-bit PNG, Gen 2 window 2160 wide. The old rule kept sample 1 (4000/2 = 2000 < 2160),
    // so it decoded at 128,000,000 bytes, over Android's ~100 MB draw limit.
    @Test public void inRainbowsCoverIsHalvedOnTheGen2() {
        int s = ArtLoader.sampleFor(4000, 4000, 2160, BUDGET);
        assertEquals(2, s);
        assertTrue(worstCase(4000, 4000, s) <= BUDGET);
        assertTrue(ArtLoader.drawable(worstCase(4000, 4000, s)));
    }

    @Test public void theCrashSizeIsNotDrawable() {
        assertFalse(ArtLoader.drawable(128_000_000L));
        assertTrue(ArtLoader.drawable(32_000_000L));
        assertFalse(ArtLoader.drawable(0));
    }

    // The dimension rule still holds for normal pictures: a 2850x1425 booklet scan at maxDim 2000 stays full size.
    @Test public void normalScansAreUnchanged() {
        assertEquals(1, ArtLoader.sampleFor(2850, 1425, 2000, BUDGET));
        assertEquals(1, ArtLoader.sampleFor(1425, 1425, 2160, BUDGET));
        assertEquals(1, ArtLoader.sampleFor(600, 600, 720, BUDGET));
    }

    // Booklet scans "can be 5000+ px": the old rule already halved these, the budget halves further when needed.
    @Test public void hugeScansFitTheBudget() {
        int[][] sizes = {{5000, 5000}, {8000, 6000}, {12000, 9000}, {20000, 20000}};
        for (int[] d : sizes) {
            int s = ArtLoader.sampleFor(d[0], d[1], 2160, BUDGET);
            assertTrue(d[0] + "x" + d[1], worstCase(d[0], d[1], s) <= BUDGET);
        }
    }
}
