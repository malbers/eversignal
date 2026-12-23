package com.malbers.eversignal;

/**
 * 1.0.24-beta.4 (LS1, a DMP-T8 owner's feedback form, 12/19): "Reopen on last screen". Off by default: a fresh open starts
 * on Simple (Michael 2026-11-23, landing in Detail was jarring). Settings is never a start screen.
 */
final class StartScreen {
    static final int SIMPLE = -1;

    private StartScreen() { }

    /** The Detail page to open on, or SIMPLE. saved = what remember() stored. */
    static int pageFor(boolean on, int saved) {
        return on && saved >= 0 && saved < ScreenView.FEEDBACK_PAGE ? saved : SIMPLE;
    }

    /** What to store for the screen showing now; previous when that screen isn't one to come back to (Settings). */
    static int remember(boolean detail, int page, int previous) {
        if (!detail) return SIMPLE;
        return page >= 0 && page < ScreenView.FEEDBACK_PAGE ? page : previous;
    }
}
