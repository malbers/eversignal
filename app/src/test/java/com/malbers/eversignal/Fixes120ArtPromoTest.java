package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20 More art card (M1/M3/M4/M5): when a swipe shows it, and what it hands AddMyCoverArt. */
public class Fixes120ArtPromoTest {

    @Test public void swipeShowsTheCardOnlyOnAOnePictureLocalAlbum() {
        assertTrue(ScreenView.promoSwipe(1, true, false, false));
        assertFalse(ScreenView.promoSwipe(2, true, false, false));    // more pictures: a swipe steps them
        assertFalse(ScreenView.promoSwipe(0, true, false, false));    // no art: the card is already up (M5)
        assertFalse(ScreenView.promoSwipe(1, false, false, false));   // a stream's cover: nothing to fill
        assertFalse(ScreenView.promoSwipe(1, true, true, false));     // lyrics up
        assertFalse(ScreenView.promoSwipe(1, true, false, true));     // zoomed: a drag pans
    }

    @Test public void hintAndLinkName() {
        assertTrue(ScreenView.PROMO_HINT.contains("swipe for more art"));
        assertEquals("https://github.com/malbers/addmycoverart", ScreenView.AMCA_URL);
    }

    @Test public void extrasAreNamespacedToAddMyCoverArt() {
        assertEquals("com.malbers.addmycoverart", MainActivity.AMCA);
        assertTrue(MainActivity.AMCA_ALBUM_DIR.startsWith(MainActivity.AMCA + ".extra."));
        assertTrue(MainActivity.AMCA_TRACK_PATH.startsWith(MainActivity.AMCA + ".extra."));
    }
}
