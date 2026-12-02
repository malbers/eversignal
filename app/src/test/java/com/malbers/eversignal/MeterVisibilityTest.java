package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** The meter is polled only while it is on screen (the player measures on demand). */
public class MeterVisibilityTest {
    private static boolean vis(boolean supported, boolean detail, int page, boolean viewer, boolean settings, boolean fg) {
        return ScreenView.meterVisible(supported, detail, page, viewer, settings, fg);
    }

    @Test public void visibleOnSimpleForeground() { assertTrue(vis(true, false, 0, false, false, true)); }
    @Test public void hiddenWhenViewerOpen() { assertFalse(vis(true, false, 0, true, false, true)); }
    @Test public void hiddenOnSettings() { assertFalse(vis(true, true, ScreenView.LEVEL_PAGE, false, true, true)); }
    @Test public void hiddenInBackground() { assertFalse(vis(true, false, 0, false, false, false)); }
    @Test public void hiddenOnOtherDetailPages() { assertFalse(vis(true, true, 0, false, false, true)); }
    @Test public void hiddenWhenUnsupported() { assertFalse(vis(false, false, 0, false, false, true)); }
    @Test public void visibleOnLevelPage() { assertTrue(vis(true, true, ScreenView.LEVEL_PAGE, false, false, true)); }

    @Test public void levelPageSitsBeforeSettings() {
        assertEquals("Level", ScreenView.PAGES[ScreenView.LEVEL_PAGE]);
        assertEquals(ScreenView.LEVEL_PAGE + 1, ScreenView.FEEDBACK_PAGE);
        assertEquals("Settings & about", ScreenView.PAGES[ScreenView.FEEDBACK_PAGE]);
    }

    @Test public void carouselSkipsLevelWhenUnsupported() {
        assertEquals(6, ScreenView.carousel(true));
        assertEquals(5, ScreenView.carousel(false));
    }

    @Test public void nextPageWraps() {
        assertEquals(5, ScreenView.nextPage(4, true, 1));
        assertEquals(0, ScreenView.nextPage(5, true, 1));
        assertEquals(5, ScreenView.nextPage(0, true, -1));
        assertEquals(0, ScreenView.nextPage(4, false, 1));
        assertEquals(4, ScreenView.nextPage(0, false, -1));
    }

    @Test public void fromSettingsSwipeGoesToEnds() {
        assertEquals(0, ScreenView.nextPage(ScreenView.FEEDBACK_PAGE, true, 1));
        assertEquals(5, ScreenView.nextPage(ScreenView.FEEDBACK_PAGE, true, -1));
        assertEquals(4, ScreenView.nextPage(ScreenView.FEEDBACK_PAGE, false, -1));
    }
}
