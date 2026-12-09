package com.malbers.eversignal;

/**
 * 1.0.6: the badge only changes once the new verdict has been steady for STEADY_MS. Switching EQ or starting an
 * MQA file makes the A6 pass through in-between outputs for a second or two (seen 2026-11-16: Bit-perfect, then
 * MQA ×8, then Resampled, then EQ active), and each of those would otherwise flash as a verdict. Until the first
 * steady verdict for a track (START_MS, which covers the A6's MQA detection) no badge is shown. Paused shows at once.
 * Runs after OutputHold and never changes what it holds; it only decides when the badge may change.
 */
final class VerdictSettle {
    static final long STEADY_MS = 2000, START_MS = 3000;
    /**
     * 1.0.19-beta.11 (B5, Michael: "Checking…" never settled on the test-tone FLACs): if the verdict keeps changing,
     * nothing was ever steady for START_MS and the badge said Checking forever. After MAX_WAIT_MS of waiting with
     * nothing shown, the latest verdict is shown anyway. Why it kept changing on those files is not yet known.
     */
    static final long MAX_WAIT_MS = 6000;

    private String key;
    private Track.Badge shown, pending;
    private String shownText, shownNote, pendingText;
    private boolean shownMqa;
    private long pendingSince, waitingSince = -1;

    Track apply(Track t, long now) {
        if (key == null || !key.equals(t.key)) { key = t.key; shown = null; pending = null; waitingSince = -1; }
        if (t.badge == Track.Badge.PAUSED) { show(t); return t; }

        boolean same = t.badge == pending && eq(t.badgeText, pendingText);
        if (!same) { pending = t.badge; pendingText = t.badgeText; pendingSince = now; }
        // starting playback (nothing shown yet, or coming from Paused) waits for the A6's MQA detection
        boolean starting = shown == null || shown == Track.Badge.PAUSED || shown == Track.Badge.NONE;
        long need = starting ? START_MS : STEADY_MS;
        if (starting) { if (waitingSince < 0) waitingSince = now; } else waitingSince = -1;
        boolean alreadyShown = t.badge == shown && eq(t.badgeText, shownText);
        boolean waitedTooLong = starting && now - waitingSince >= MAX_WAIT_MS;
        if (alreadyShown || now - pendingSince >= need || waitedTooLong) { show(t); return t; }

        // 1.0.8: the wait shows a grey "Checking…" pill (pulsing dot) instead of a blank, so it never looks broken
        if (shown == null || shown == Track.Badge.PAUSED) { t.badge = Track.Badge.CHECKING; t.badgeText = "Checking…"; t.badgeNote = ""; t.mqaOut = false; }
        else { t.badge = shown; t.badgeText = shownText; t.badgeNote = shownNote; t.mqaOut = shownMqa; }
        return t;
    }

    /**
     * 1.0.12-2: forget the shown verdict, so the badge says Checking until a fresh one is steady (START_MS).
     * Called when EverSignal comes back to the front: Michael (2026-11-20) turned EQ on in the stock screen,
     * came back, and saw the old Bit-perfect for a moment before EQ active popped in.
     */
    void reset() { shown = null; pending = null; waitingSince = -1; }

    private void show(Track t) { waitingSince = -1; shown = t.badge; shownText = t.badgeText; shownNote = t.badgeNote; shownMqa = t.mqaOut; }

    private static boolean eq(String a, String b) { return a == null ? b == null : a.equals(b); }
}
