package com.malbers.eversignal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1.0.20-beta.3 (Q5, Jos V.'s DMP-A10, 12/10: the Detail page stops responding while scrolling and needs a reset; no
 * crash box, and nothing in the code explains it): notice when EverSignal's screen thread is stuck, and keep WHERE.
 * No thread of its own: the Poller, which wakes about twice a second anyway, posts one tiny "ping" to the screen thread
 * and checks that the last one ran. Stuck for STUCK_MS = the screen thread's stack goes into a report, offered through
 * Feedback like a crash. Nothing is written unless that happens. Times come from SystemClock.uptimeMillis (MainActivity),
 * which stops while the player sleeps, so waking up never looks like a hang. Pure logic, tested in Fixes120b3Test.
 */
final class HangWatch {
    static final long STUCK_MS = 3000;
    /** A stall that keeps coming back writes this many reports a session at most. */
    static final int MAX_REPORTS = 3;

    private long pingedAt = -1;   // when the ping that's still out was posted; -1 = none out
    private boolean reported;      // this hang already has its report
    private int reports;

    /** Poller thread, every cycle: true = post a ping now (one out at a time). */
    synchronized boolean shouldPing(long now) {
        if (pingedAt >= 0) return false;
        pingedAt = now;
        return true;
    }

    /** Screen thread: the ping ran. */
    synchronized void answered() { pingedAt = -1; reported = false; }

    /** Poller thread: true once per hang, when the ping that's out has waited STUCK_MS. */
    synchronized boolean stuck(long now) {
        if (pingedAt < 0 || reported || reports >= MAX_REPORTS || now - pingedAt < STUCK_MS) return false;
        reported = true;
        reports++;
        return true;
    }

    synchronized long stuckFor(long now) { return pingedAt < 0 ? 0 : now - pingedAt; }

    /** The report's "error": named Hang so CrashLog's summary reads "Hang: the screen was stuck 4 s | at …". */
    static final class Hang extends Throwable {
        Hang(String msg) { super(msg); }
    }

    static Throwable asThrowable(long stuckMs, StackTraceElement[] mainStack) {
        Hang h = new Hang("the screen was stuck " + Math.round(stuckMs / 1000.0) + " s");
        h.setStackTrace(mainStack == null ? new StackTraceElement[0] : mainStack);
        return h;
    }

    private static final Pattern AT = Pattern.compile("^\\s*at ([\\w$.]+)\\.([\\w$<>-]+)\\((?:[^:)]*:(\\d+)|[^)]*)\\)");

    /**
     * Android's own "not responding" trace (ApplicationExitInfo, API 30+): the first n lines of the "main" thread, as
     * "Class.method:line | …", or null when the trace has no main thread.
     */
    static String anrMain(String trace, int n) {
        if (trace == null) return null;
        boolean inMain = false;
        StringBuilder b = new StringBuilder();
        int k = 0;
        for (String line : trace.split("\n")) {
            if (!inMain) { inMain = line.startsWith("\"main\""); continue; }
            if (line.trim().isEmpty()) break;
            Matcher m = AT.matcher(line);
            if (!m.find()) continue;
            String cls = m.group(1);
            cls = cls.substring(cls.lastIndexOf('.') + 1);
            b.append(k == 0 ? "" : " | ").append(cls).append('.').append(m.group(2));
            if (m.group(3) != null) b.append(':').append(m.group(3));
            if (++k >= n) break;
        }
        return k == 0 ? null : b.toString();
    }
}
