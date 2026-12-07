package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.After;
import org.junit.Test;

/** 1.0.19-beta.3: bigger full-screen lyrics (Michael, from the couch), long lines shrink to fit. */
public class LyricSizeTest {
    @After public void backToDefault() { LyricSize.setLarge(true); }

    @Test public void largeIsTheDefault() {
        assertTrue(LyricSize.large());
    }

    @Test public void largeIsTwiceTheOldSizes() {
        LyricSize.setLarge(true);
        assertEquals(68f, LyricSize.cur(), 0f);
        assertEquals(44f, LyricSize.ctx(), 0f);
        assertEquals(48f, LyricSize.plain(), 0f);
    }

    /** 1.0.19 (Pierre C., reading on a PC mirror): Settings › Large lyrics off = the pre-beta.3 sizes. */
    @Test public void normalIsTheOldSizes() {
        LyricSize.setLarge(false);
        assertFalse(LyricSize.large());
        assertEquals(34f, LyricSize.cur(), 0f);
        assertEquals(22f, LyricSize.ctx(), 0f);
        assertEquals(24f, LyricSize.plain(), 0f);
        assertEquals(8f, LyricSize.pad(), 0f);
    }

    @Test public void neverSmallerThanBefore() {
        for (boolean large : new boolean[] { true, false }) {
            LyricSize.setLarge(large);
            assertTrue(LyricSize.cur() >= LyricSize.CUR_MIN);
            assertTrue(LyricSize.ctx() >= LyricSize.CTX_MIN);
            assertTrue(LyricSize.plain() >= LyricSize.PLAIN_MIN);
        }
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

    /** 1.0.19 (Pierre C.): LYRICS / COVER dims but never disappears, so it can always be tapped. */
    @Test public void buttonsDimButNeverVanish() {
        assertEquals(ViewerChrome.BUTTON_DIM, ViewerChrome.buttonAlpha(0f), 0f);
        assertEquals(1f, ViewerChrome.buttonAlpha(1f), 0f);
        assertEquals(0.8f, ViewerChrome.buttonAlpha(0.8f), 0f);
        assertTrue(ViewerChrome.BUTTON_DIM > 0f && ViewerChrome.BUTTON_DIM < 0.5f);
    }

    @Test public void chromeFirstTrackIsNotANewTrack() {
        ViewerChrome v = new ViewerChrome();
        v.reset(null);
        assertFalse(v.track("a", 1000));
    }

    @Test public void rowsHoldTheirText() {
        for (boolean large : new boolean[] { true, false }) {
            LyricSize.setLarge(large);
            assertTrue(LyricSize.ctxRow() > LyricSize.ctx());
            assertTrue(LyricSize.plainRow() > LyricSize.plain());
            assertTrue(LyricSize.curRow(LyricSize.cur()) > LyricSize.cur());
        }
    }
}
