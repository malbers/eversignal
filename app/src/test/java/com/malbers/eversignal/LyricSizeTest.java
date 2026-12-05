package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.3: bigger full-screen lyrics (Michael, from the couch), long lines shrink to fit. */
public class LyricSizeTest {
    @Test public void twiceTheOldSizes() {
        assertEquals(68f, LyricSize.CUR, 0f);
        assertEquals(44f, LyricSize.CTX, 0f);
        assertEquals(48f, LyricSize.PLAIN, 0f);
    }

    @Test public void neverSmallerThanBefore() {
        assertTrue(LyricSize.CUR >= LyricSize.CUR_MIN);
        assertTrue(LyricSize.CTX >= LyricSize.CTX_MIN);
        assertTrue(LyricSize.PLAIN >= LyricSize.PLAIN_MIN);
    }

    @Test public void aLineThatFitsKeepsItsSize() {
        assertEquals(66f, LyricSize.fit(66, 22, 500, 760), 0f);
        assertEquals(66f, LyricSize.fit(66, 22, 760, 760), 0f);
    }

    @Test public void aLongLineShrinksInProportion() {
        float sz = LyricSize.fit(66, 22, 1520, 760);   // twice too wide → half the size
        assertEquals(33f, sz, 0f);
        assertTrue(1520 * sz / 66 <= 760);
    }

    @Test public void shrinkingStopsAtTheFloor() {
        assertEquals(22f, LyricSize.fit(66, 22, 10000, 760), 0f);
    }

    @Test public void emptyTextIsLeftAlone() {
        assertEquals(66f, LyricSize.fit(66, 22, 0, 760), 0f);
    }

    /** The lyrics chrome comes back on a new track: track() says when that happened, so the hide timer restarts. */
    @Test public void chromeTrackReportsANewTrack() {
        ViewerChrome v = new ViewerChrome();
        v.reset("a");
        assertFalse("same track", v.track("a", 1000));
        v.hide(2000);
        assertFalse(v.shown());
        assertTrue("new track", v.track("b", 3000));
        assertTrue(v.shown());
        assertFalse("no key", v.track(null, 4000));
    }

    @Test public void chromeFirstTrackIsNotANewTrack() {
        ViewerChrome v = new ViewerChrome();
        v.reset(null);
        assertFalse(v.track("a", 1000));
    }

    @Test public void rowsHoldTheirText() {
        assertTrue(LyricSize.CTX_ROW > LyricSize.CTX);
        assertTrue(LyricSize.PLAIN_ROW > LyricSize.PLAIN);
        assertTrue(LyricSize.curRow(LyricSize.CUR) > LyricSize.CUR);
    }
}
