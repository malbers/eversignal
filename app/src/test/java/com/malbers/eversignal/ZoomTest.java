package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.3: pinch to zoom in the full-screen viewer (Michael, on the couch). */
public class ZoomTest {
    // a square cover fitted in a 900 x 480 screen: 456 x 456, centred
    private static final float[] F = {222, 12, 678, 468};
    private static final float[] A = {0, 0, 900, 480};

    @Test public void startsFittedAndShowsF() {
        Zoom z = new Zoom();
        assertFalse(z.zoomed());
        assertArrayEquals(F, z.shown(F), 0.001f);
    }

    @Test public void pinchKeepsThePointUnderTheFingers() {
        Zoom z = new Zoom();
        z.pinch(2f, 450, 240, F, A);   // centre of the picture
        float[] d = z.shown(F);
        assertEquals(2f, z.scale(), 0.001f);
        assertEquals(450, (d[0] + d[2]) / 2, 0.01f);
        assertEquals(240, (d[1] + d[3]) / 2, 0.01f);
        assertEquals(912, d[2] - d[0], 0.01f);
    }

    @Test public void zoomStopsAtMaxAndNeverShrinksBelowFitted() {
        Zoom z = new Zoom();
        z.pinch(100f, 450, 240, F, A);
        assertEquals(Zoom.maxFor(F, A), z.scale(), 0.001f);   // beta.4-3 (Z1-B): 6x past filling the height
        z.pinch(0.001f, 450, 240, F, A);
        assertEquals(1f, z.scale(), 0.001f);
        assertFalse(z.zoomed());
    }

    @Test public void aTinyZoomSnapsBackWhenThePinchEnds() {
        Zoom z = new Zoom();
        z.pinch(1.03f, 450, 240, F, A);
        assertTrue(z.zoomed());
        z.settle(F, A);
        assertFalse(z.zoomed());
        assertArrayEquals(F, z.shown(F), 0.001f);
    }

    @Test public void panStopsAtTheEdgesOfThePicture() {
        Zoom z = new Zoom();
        z.pinch(3f, 450, 240, F, A);   // 1368 x 1368: bigger than the screen both ways
        z.pan(10_000, 10_000, F, A);
        float[] d = z.shown(F);
        assertEquals("left edge stops at the screen's left", 0, d[0], 0.01f);
        assertEquals("top edge stops at the screen's top", 0, d[1], 0.01f);
        z.pan(-10_000, -10_000, F, A);
        d = z.shown(F);
        assertEquals(900, d[2], 0.01f);
        assertEquals(480, d[3], 0.01f);
    }

    @Test public void aSideSmallerThanTheScreenStaysCentred() {
        Zoom z = new Zoom();
        z.pinch(1.5f, 300, 240, F, A);   // 684 wide: narrower than 900, taller than 480
        z.pan(500, 0, F, A);
        float[] d = z.shown(F);
        assertEquals(450, (d[0] + d[2]) / 2, 0.01f);
    }

    @Test public void panDoesNothingWhenFitted() {
        Zoom z = new Zoom();
        z.pan(100, 100, F, A);
        assertArrayEquals(F, z.shown(F), 0.001f);
    }

    @Test public void doubleTapZoomsInThenBackOut() {
        Zoom z = new Zoom();
        z.toggle(450, 240, F, A);
        assertEquals(Zoom.DOUBLE_TAP, z.scale(), 0.001f);
        z.toggle(450, 240, F, A);
        assertFalse(z.zoomed());
    }

    @Test public void visibleSourceMapsTheScreenToSourcePixels() {
        // a 2778 px scan shown 1824 units wide, the left half of it off screen to the left
        float[] d = {-912, -672, 912, 1152};
        int[] src = Zoom.visibleSource(d, A, 2778, 2778);
        assertNotNull(src);
        assertEquals(1389, src[0], 1);     // starts halfway across
        assertTrue(src[2] <= 2778);
        assertTrue(src[3] > src[1]);
    }

    @Test public void visibleSourceIsNullWhenNothingShows() {
        assertNull(Zoom.visibleSource(new float[]{1000, 0, 1200, 100}, A, 100, 100));
        assertNull(Zoom.visibleSource(F, A, 0, 0));
    }

    @Test public void sampleKeepsAtLeastScreenResolution() {
        assertEquals(1, Zoom.sampleFor(1000, 900));
        assertEquals(2, Zoom.sampleFor(2000, 900));
        assertEquals(4, Zoom.sampleFor(5000, 1000));
        assertTrue(5000 / Zoom.sampleFor(5000, 1000) >= 1000);
    }

    // beta.4-3 (Z1-B): a fold-out fitted to the width is a thin strip, so its ceiling is 6x past FILLING the height
    @Test public void foldOutGetsSixTimesPastFillingTheHeight() {
        float[] fold = {0, 200, 900, 280};                 // 900 x 80 strip in the 900 x 480 area: 6x to fill the height
        assertEquals(36f, Zoom.maxFor(fold, A), 0.001f);  // 6 (to fill) x 6 (past it)
        Zoom z = new Zoom();
        z.pinch(100f, 450, 240, fold, A);
        assertEquals(36f, z.scale(), 0.001f);
    }

    @Test public void aPictureThatFillsTheHeightKeepsSix() {
        float[] full = {210, 0, 690, 480};
        assertEquals(Zoom.MAX, Zoom.maxFor(full, A), 0.001f);
        assertEquals(Zoom.MAX, Zoom.maxFor(new float[] {0, 0, 0, 0}, A), 0.001f);   // nothing drawn: no division by zero
    }

    @Test public void doubleTapAndButtonAreUnchanged() {
        assertEquals(2.5f, Zoom.DOUBLE_TAP, 0.001f);
        assertEquals(2f, Zoom.BUTTON, 0.001f);
    }
}
