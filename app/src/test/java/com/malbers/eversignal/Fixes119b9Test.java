package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.9: small DR fixes (Michael 2026-12-06). */
public class Fixes119b9Test {
    /** Václav H.'s screenshot: the album row read "(1 tracks)". */
    @Test public void oneTrackIsSingular() {
        assertEquals("1 track", DrScan.trackCount(1));
        assertEquals("0 tracks", DrScan.trackCount(0));
        assertEquals("10 tracks", DrScan.trackCount(10));
    }

    /** Pierre C. 12/02 (Michael promised 12/03): the lyrics seek bar stays longer, then dims but never vanishes. */
    @Test public void lyricsBarStaysThenDims() {
        assertEquals(1f, ViewerChrome.barAlpha(0), 0f);
        assertEquals(1f, ViewerChrome.barAlpha(ViewerChrome.BAR_SHOW_MS - 1), 0f);
        assertTrue(ViewerChrome.BAR_SHOW_MS >= 6000);
        assertEquals(ViewerChrome.BUTTON_DIM, ViewerChrome.barAlpha(ViewerChrome.BAR_SHOW_MS + ViewerChrome.FADE_MS), 0.001f);
        assertEquals(ViewerChrome.BUTTON_DIM, ViewerChrome.barAlpha(600_000), 0f);
        float mid = ViewerChrome.barAlpha(ViewerChrome.BAR_SHOW_MS + ViewerChrome.FADE_MS / 2);
        assertTrue(mid < 1f && mid > ViewerChrome.BUTTON_DIM);
    }
}
