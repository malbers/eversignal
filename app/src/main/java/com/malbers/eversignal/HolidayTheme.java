package com.malbers.eversignal;

/**
 * 1.0.23 (Michael 12/18): the temporary holiday decoration on the Simple screen. ONE gate decides everything:
 * the date window (Dec 21 to 27 inclusive, device local date), the user's "Seasonal decoration" switch, and a
 * build-time force flag for previews. Pure Java, no Android, so the window is unit tested.
 */
final class HolidayTheme {
    private HolidayTheme() {}

    static final int MONTH = java.util.Calendar.DECEMBER;
    static final int FIRST_DAY = 21, LAST_DAY = 27;

    /** True on Dec 21 to 27 of any year, by the date the caller read from the device clock. */
    static boolean inWindow(int month, int dayOfMonth) {
        return month == MONTH && dayOfMonth >= FIRST_DAY && dayOfMonth <= LAST_DAY;
    }

    /** The window is open for this moment (or a preview build forces it open). The switch is only shown when true. */
    static boolean windowOpen(long nowMs, boolean force) {
        if (force) return true;
        java.util.Calendar cal = java.util.Calendar.getInstance();
        cal.setTimeInMillis(nowMs);
        return inWindow(cal.get(java.util.Calendar.MONTH), cal.get(java.util.Calendar.DAY_OF_MONTH));
    }

    /** Decorate the Simple screen: window open AND the user's switch on. Forced mode never writes and grants nothing. */
    static boolean isActive(long nowMs, boolean switchOn, boolean force) {
        return switchOn && windowOpen(nowMs, force);
    }
}
