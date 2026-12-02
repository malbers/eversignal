package com.malbers.eversignal;

/**
 * Decides whether the player has the level meter (review I1). Until the first valid answer, ANY failure counts
 * toward giving up (older firmware may answer a 404, an error page, a non-JSON 200 or time out); after a valid
 * answer, only "not there" twice gives up, and other failures just slow polling down.
 */
final class MeterProbe {
    enum Outcome { VALID, NOT_THERE, UNREADABLE, ERROR }

    static final int TRIES_BEFORE_VALID = 4;

    private boolean everValid, supported = true;
    private int badBeforeValid, notThere, errors;

    void cycle(Outcome o) {
        if (o == Outcome.VALID) {
            everValid = true;
            notThere = errors = 0;
            return;
        }
        if (o == Outcome.NOT_THERE) {
            if (++notThere >= MeterPoller.UNSUPPORTED_AFTER) supported = false;
        } else {
            notThere = 0;
            errors++;
        }
        if (!everValid && ++badBeforeValid >= TRIES_BEFORE_VALID) supported = false;
    }

    boolean supported() { return supported; }

    boolean slow() { return errors >= MeterPoller.SLOW_AFTER_ERRORS; }
}
