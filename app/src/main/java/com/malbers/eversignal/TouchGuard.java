package com.malbers.eversignal;

/**
 * 1.0.20-beta.2 (Jos V., DMP-A10, form 17): Android's touch dispatch can throw
 * "IllegalArgumentException: pointerIndex out of range" on a malformed multi-finger event. MainActivity drops that
 * one event instead of crashing. Anything else is still thrown, so real bugs stay visible in crash reports.
 */
final class TouchGuard {
    private TouchGuard() { }

    static boolean isPointerIndexError(Throwable e) {
        if (!(e instanceof IllegalArgumentException)) return false;
        String m = e.getMessage();
        return m != null && m.toLowerCase(java.util.Locale.US).contains("pointerindex out of range");
    }
}
