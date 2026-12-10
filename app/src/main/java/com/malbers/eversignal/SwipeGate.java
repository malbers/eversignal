package com.malbers.eversignal;

/**
 * 1.0.20-beta.3-2 (B4, Jos V.'s DMP-A10, 12/10: a left swipe from the first Detail page landed on the LAST page, and a
 * right swipe then went back to the first: both went the opposite way to his finger, since the pages wrap). Leading
 * guess: the touch-down of that swipe never reached the screen (the A10's touch stream is the one that threw
 * "pointerIndex out of range", and TouchGuard drops such events), so the swipe was measured from an OLD touch-down.
 * A move or lift now counts only after its own touch-down; a cancelled touch starts over. Pure logic, tested.
 */
final class SwipeGate {
    private boolean down;

    /** ACTION_DOWN: a new touch starts here. */
    void down() { down = true; }

    /** ACTION_CANCEL: Android took the touch away; nothing about it counts. */
    void cancel() { down = false; }

    /** ACTION_MOVE: true only while this touch's own down was seen. */
    boolean moving() { return down; }

    /** ACTION_UP: true when this lift belongs to a touch-down that was seen; either way the touch is over. */
    boolean up() {
        boolean ok = down;
        down = false;
        return ok;
    }
}
