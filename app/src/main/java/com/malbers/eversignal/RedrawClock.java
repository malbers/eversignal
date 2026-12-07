package com.malbers.eversignal;

/**
 * 1.0.19-beta.10: at most ONE delayed redraw booked at a time. Before, every frame drawn while music played booked
 * another redraw 200 ms out (postInvalidateDelayed), and nothing cancelled the earlier ones, so each extra redraw (a
 * new player state, a tap) started another chain that never stopped. They piled up to ~26 frames a second on the
 * GPU (~14 on the old CPU drawing) on pages where nothing moves: 36% of a core and 66 °C on the DMP-A6 (heat check,
 * Michael 2026-12-06). Pure Java, no Android: the view keeps one Runnable and asks here whether to (re)post it.
 */
final class RedrawClock {
    private long at = Long.MAX_VALUE;   // when the booked redraw fires (uptime ms); MAX = none booked

    /** A redraw is wanted delayMs from now. True = (re)post the one Runnable for that time; false = one is already booked as soon or sooner. */
    boolean book(long now, long delayMs) {
        long t = now + Math.max(0, delayMs);
        if (at != Long.MAX_VALUE && at >= now && at <= t) return false;
        at = t;
        return true;
    }

    /** The booked redraw ran. */
    void fired() { at = Long.MAX_VALUE; }

    /** 1.0.19-beta.10 (F1): the meters animate at most this far apart. 28, not 33: the request then lands just before
     *  every second 60 Hz refresh (33.3 ms) instead of just after it, which measured ~23 frames a second, not 30. */
    static final long METER_FRAME_MS = 28;

    /** How long until the meters may draw again, given when the last frame was drawn. */
    static long meterWait(long lastFrameAt, long now) { return Math.max(0, lastFrameAt + METER_FRAME_MS - now); }
}
