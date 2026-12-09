package com.malbers.eversignal;

/**
 * 1.0.15: Full-Screen Album Mode goes truly full screen (Michael 2026-11-25: "Just want to see album art"; "when you
 * carousel it comes back till next auto rotate"). The reduced stats line, the picture dots/count and the LYRICS
 * button (the "chrome") show when the viewer opens and on a new track, fade out when the slideshow next flips on its
 * own (or, for a single picture, when it would have), and come back on a manual step (swipe, remote, wheel) until the
 * next auto flip. Lyrics keep the line. Pure Java, no Android.
 */
final class ViewerChrome {
    static final long FADE_MS = 600;
    /**
     * 1.0.19 (Pierre C. + Michael 2026-12-06: the LYRICS / COVER button vanished, and a tap then left the view): the
     * buttons never fade out completely. They dim to this and stay tappable; the stats line and dots still go.
     */
    static final float BUTTON_DIM = 0.35f;

    /** The buttons' alpha for a chrome alpha: never below BUTTON_DIM. */
    static float buttonAlpha(float chromeAlpha) { return Math.max(BUTTON_DIM, chromeAlpha); }

    /**
     * 1.0.20 (A2, Michael 12/09): a tap on the picture "wakes" the buttons for BAR_SHOW_MS, also while zoomed, where
     * the stats line stays hidden. Their alpha is the brighter of the chrome's and the wake's.
     * Q3 (Michael, device test of beta.1: "we now have an opportunity to hide them entirely so they don't get in the
     * way of your artwork"): left alone they fade right out, no longer to BUTTON_DIM. That floor existed because a tap
     * on empty screen used to close full screen; now a tap brings the buttons back. (The lyrics seek bar still dims.)
     */
    static float buttonsAlpha(float chromeAlpha, long sinceWake) {
        return Math.max(chromeAlpha, wakeAlpha(sinceWake));
    }

    /** 1 for BAR_SHOW_MS after a wake, then out to 0 over FADE_MS. */
    static float wakeAlpha(long sinceWake) {
        if (sinceWake < BAR_SHOW_MS) return 1f;
        float k = (sinceWake - BAR_SHOW_MS) / (float) FADE_MS;
        return k >= 1f ? 0f : 1f - k;
    }

    /**
     * 1.0.20: buttons take taps only while showing. Fading or gone, a tap there goes to the picture and brings them
     * back, so a tap in the top-left corner never leaves full screen by accident.
     */
    static boolean live(float buttonsAlpha) { return buttonsAlpha > 0.5f; }

    /**
     * 1.0.19-beta.9 (Pierre C. 12/02: "doesn't stay on the screen long enough"; Michael 12/03: "thicker and keeping it
     * on screen longer"): the lyrics seek bar shows BAR_SHOW_MS after a touch, then fades to BUTTON_DIM, never gone.
     */
    static final long BAR_SHOW_MS = 6000;

    static float barAlpha(long sinceTouch) {
        if (sinceTouch < BAR_SHOW_MS) return 1f;
        float k = (sinceTouch - BAR_SHOW_MS) / (float) FADE_MS;
        if (k >= 1f) return BUTTON_DIM;   // exact, so the redraw loop sees it settled
        return 1f - k * (1f - BUTTON_DIM);
    }

    private boolean shown = true;
    private long changedAt;          // 0 = long ago: fully shown, no fade-in on open
    private String trackKey;

    /** Viewer opened (or reloaded for a new album): shown at once. */
    void reset(String key) { shown = true; changedAt = 0; trackKey = key; }

    /** Manual step: back until the next auto flip. */
    void show(long now) { if (!shown) { shown = true; changedAt = now; } }

    /** The slideshow flipped (or would have) on its own. */
    void hide(long now) { if (shown) { shown = false; changedAt = now; } }

    /** Called every frame with the playing track: a new track shows the line again (true = it just did). */
    boolean track(String key, long now) {
        if (key == null || key.equals(trackKey)) return false;
        boolean changed = trackKey != null;
        if (changed) show(now);
        trackKey = key;
        return changed;
    }

    boolean shown() { return shown; }

    /** 0..1, fading in or out over FADE_MS. */
    float alpha(long now) {
        float k = Math.max(0f, Math.min(1f, (now - changedAt) / (float) FADE_MS));
        return shown ? k : 1f - k;
    }

    boolean fading(long now) { return now - changedAt < FADE_MS; }
}
