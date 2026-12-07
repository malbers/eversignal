package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.19-beta.10: one booked redraw at a time, so chains can't pile up. */
public class RedrawClockTest {
    /** F1: meters at most ~30 frames a second. */
    @Test public void metersWaitForTheNextSlot() {
        assertEquals(28, RedrawClock.meterWait(1000, 1000));
        assertEquals(8, RedrawClock.meterWait(1000, 1020));
        assertEquals(0, RedrawClock.meterWait(1000, 1028));
        assertEquals(0, RedrawClock.meterWait(1000, 2000));
    }

    /** Meter readings arriving 25 a second plus falling bars asking every vsync: never more than ~30 frames a second. */
    @Test public void metersCapAtThirty() {
        RedrawClock c = new RedrawClock();
        long last = -1000, due = Long.MAX_VALUE;
        int frames = 0;
        for (long t = 0; t < 1000; t++) {
            if (t >= due) { c.fired(); due = Long.MAX_VALUE; last = t; frames++;
                if (c.book(t, RedrawClock.meterWait(last, t))) due = t + RedrawClock.meterWait(last, t); }
            if (t % 40 == 0 || t % 16 == 0) {   // a reading, or a vsync asking to keep the bars falling
                long w = RedrawClock.meterWait(last, t);
                if (c.book(t, w)) due = t + w;
            }
        }
        assertTrue("frames " + frames, frames <= 36 && frames >= 25);   // the test has no vsync grid; on the A6 it snaps to 30
    }

    @Test public void firstBookingPosts() {
        assertTrue(new RedrawClock().book(1000, 200));
    }

    /** The pile-up: a frame every few ms each asking for "200 ms from now" must not add more redraws. */
    @Test public void laterRequestsDoNotAddRedraws() {
        RedrawClock c = new RedrawClock();
        assertTrue(c.book(1000, 200));          // booked for 1200
        assertFalse(c.book(1050, 200));         // 1250 is later: the 1200 one covers it
        assertFalse(c.book(1150, 200));
        int posts = 0;
        for (long t = 1000; t < 1200; t += 16) if (c.book(t, 200)) posts++;
        assertEquals(0, posts);
    }

    @Test public void anEarlierRequestReplacesTheBooking() {
        RedrawClock c = new RedrawClock();
        assertTrue(c.book(1000, 200));          // 1200
        assertTrue(c.book(1010, 50));           // 1060 is sooner: re-post for then
        assertFalse(c.book(1020, 200));         // 1220 is covered by 1060
    }

    @Test public void afterItFiresTheNextBookingPosts() {
        RedrawClock c = new RedrawClock();
        assertTrue(c.book(1000, 200));
        c.fired();
        assertTrue(c.book(1200, 200));
    }

    /** A booking whose time has passed (fired() missed, e.g. the view was detached) never blocks a new one. */
    @Test public void aStaleBookingDoesNotBlock() {
        RedrawClock c = new RedrawClock();
        assertTrue(c.book(1000, 200));
        assertTrue(c.book(5000, 200));
    }

    /** At steady state while playing (frames only from the 200 ms tick, plus a new state twice a second): 5 a second. */
    @Test public void steadyPlayingIsFiveASecond() {
        RedrawClock c = new RedrawClock();
        int fires = 0;
        long due = Long.MAX_VALUE;
        if (c.book(0, 200)) due = 200;
        for (long t = 1; t <= 1000; t++) {
            if (t == due) { c.fired(); fires++; due = Long.MAX_VALUE; if (c.book(t, 200)) due = t + 200; }
            if (t % 500 == 0 && c.book(t, 200)) due = t + 200;
        }
        assertEquals(5, fires);
    }
}
