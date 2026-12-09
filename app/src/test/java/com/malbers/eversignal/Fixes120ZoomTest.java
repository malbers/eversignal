package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20-beta.1 A1/A2: the ZOOM button and a tap that shows the controls instead of closing. */
public class Fixes120ZoomTest {

    private static final float[] F = {100, 12, 800, 408};   // a fitted picture
    private static final float[] A = {0, 0, 900, 480};      // the whole screen

    // A1: one tap on ZOOM = 2x on the centre of the picture
    @Test public void zoomButtonDoublesOnTheCentre() {
        Zoom z = new Zoom();
        z.zoomCentre(F, A);
        assertTrue(z.zoomed());
        assertEquals(Zoom.BUTTON, z.scale(), 1e-4f);
        float[] d = z.shown(F);
        assertEquals((F[0] + F[2]) / 2, (d[0] + d[2]) / 2, 0.01f);
        assertEquals((F[1] + F[3]) / 2, (d[1] + d[3]) / 2, 0.01f);
    }

    @Test public void zoomButtonAgainGoesBackToTheWholePicture() {
        Zoom z = new Zoom();
        z.zoomCentre(F, A);
        z.reset();   // what the shrink-arrows tap does
        assertFalse(z.zoomed());
        assertEquals(F[0], z.shown(F)[0], 1e-4f);
    }

    // A2: buttons dim when left alone, come up on a tap, and the ✕ only closes when they are up
    @Test public void neverWokenButtonsFollowTheChrome() {
        long never = Long.MAX_VALUE / 2;
        assertEquals(1f, ViewerChrome.buttonsAlpha(1f, never), 1e-4f);
        assertEquals(ViewerChrome.BUTTON_DIM, ViewerChrome.buttonsAlpha(0f, never), 1e-4f);
    }

    @Test public void aTapWakesTheButtonsThenTheyDimAgain() {
        assertEquals(1f, ViewerChrome.buttonsAlpha(0f, 0), 1e-4f);
        assertEquals(1f, ViewerChrome.buttonsAlpha(0f, ViewerChrome.BAR_SHOW_MS - 1), 1e-4f);
        assertEquals(ViewerChrome.BUTTON_DIM,
            ViewerChrome.buttonsAlpha(0f, ViewerChrome.BAR_SHOW_MS + ViewerChrome.FADE_MS), 1e-4f);
    }

    @Test public void dimmedCloseDoesNotClose() {
        assertFalse(ViewerChrome.live(ViewerChrome.BUTTON_DIM));
        assertTrue(ViewerChrome.live(1f));
    }

    // the touch areas from the design page: ✕ (0..74) and LYRICS (from 80) never overlap
    @Test public void closeAndLyricsTouchAreasDoNotOverlap() {
        float closeRight = 0 + 68 + 6;                       // hit rect 68 wide, plus the handler's 6
        float lyricsLeft = ScreenView.VB_LYRICS_X - 4 - 6;   // hit rect starts 4 left of the button, minus 6
        assertTrue(lyricsLeft > closeRight);
    }
}
