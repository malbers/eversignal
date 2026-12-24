package com.malbers.eversignal;

/**
 * 1.0.24-beta.4 (LS1, a DMP-T8 owner's feedback form, 12/19): "Reopen on last screen". Off by default: a fresh open starts
 * on Simple (Michael 2026-11-23, landing in Detail was jarring). Settings is never a start screen.
 */
final class StartScreen {
    static final int SIMPLE = -1;

    /** The full-screen view on top of Simple or a Detail page (Michael 2026-12-23: Album art and Lyrics reopen too). */
    static final int NO_VIEWER = 0, ART = 1, LYRICS = 2;
    /** How long after the start the full-screen view may still open by itself; after that it would be a surprise. */
    static final long RESTORE_MS = 15_000;

    private StartScreen() { }

    /** The Detail page to open on, or SIMPLE. saved = what remember() stored. */
    static int pageFor(boolean on, int saved) {
        int under = under(saved);
        return on && under >= 0 && under < ScreenView.FEEDBACK_PAGE ? under : SIMPLE;
    }

    /** The full-screen view to open on top of pageFor(), or NO_VIEWER. */
    static int viewerFor(boolean on, int saved) {
        int v = saved / 100;
        return on && (v == ART || v == LYRICS) ? v : NO_VIEWER;
    }

    /** One stored number: the screen underneath, or 100 (art) / 200 (lyrics) + that screen + 1. */
    private static int under(int saved) { return saved >= 100 ? saved % 100 - 1 : saved; }

    /** remember() with the full-screen view: viewer = ART, LYRICS or NO_VIEWER. */
    static int remember(boolean detail, int page, int viewer, int previous) {
        int under = remember(detail, page, under(previous));
        return viewer == NO_VIEWER ? under : viewer * 100 + under + 1;
    }

    /** Is the wait for the picture or the lyrics over (then the app stays on the screen underneath)? */
    static boolean gaveUp(long sinceStartMs) { return sinceStartMs < 0 || sinceStartMs > RESTORE_MS; }

    /** Can the saved view open now? Art needs a cover, lyrics need lyrics; never over a dialog, never with nothing playing. */
    static boolean ready(int viewer, boolean track, boolean dialog, boolean cover, boolean lyrics) {
        return track && !dialog && (viewer == ART ? cover : viewer == LYRICS && lyrics);
    }

    /** What to store for the screen showing now; previous when that screen isn't one to come back to (Settings). */
    static int remember(boolean detail, int page, int previous) {
        if (!detail) return SIMPLE;
        return page >= 0 && page < ScreenView.FEEDBACK_PAGE ? page : previous;
    }
}
