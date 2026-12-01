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
}
