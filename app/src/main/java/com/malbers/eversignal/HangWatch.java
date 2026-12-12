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
    static String anrMain(String trace, int n) { return anrThread(trace, "main", n); }

    /** "  native: #03 pc 0000… /system/lib64/libhwui.so (android::uirenderer::renderthread::RenderThread::threadLoop()+520)" */
    private static final Pattern NATIVE = Pattern.compile("^\\s*native: #\\d+ pc \\S+\\s+(\\S+?)(?: \\((.*?)(?:\\+\\d+)?\\))?(?: \\(BuildId.*)?$");

    /**
     * 1.0.20-beta.4 (Q5-B, Jos V.'s A10: two "not responding" closes with the main thread idle and the screen black):
     * the first n frames of the named thread in Android's trace, Java frames as "Class.method:line" and native frames
     * as the short function name ("RenderThread::threadLoop") or the library ("libhwui.so"). Null when not found.
     */
    static String anrThread(String trace, String name, int n) {
        if (trace == null) return null;
        String head = "\"" + name + "\"";
        boolean in = false;
        StringBuilder b = new StringBuilder();
        int k = 0;
        for (String line : trace.split("\n")) {
            if (!in) { in = line.startsWith(head); continue; }
            if (line.trim().isEmpty()) break;
            String frame = null;
            Matcher m = AT.matcher(line);
            if (m.find()) {
                String cls = m.group(1);
                frame = cls.substring(cls.lastIndexOf('.') + 1) + '.' + m.group(2) + (m.group(3) != null ? ":" + m.group(3) : "");
            } else {
                Matcher nm = NATIVE.matcher(line);
                if (nm.find()) frame = shortNative(nm.group(1), nm.group(2));
            }
            if (frame == null) continue;
            b.append(k == 0 ? "" : " | ").append(frame);
            if (++k >= n) break;
        }
        return k == 0 ? null : b.toString();
    }

    /** "android::uirenderer::renderthread::RenderThread::threadLoop()" → "RenderThread::threadLoop"; no symbol → "libhwui.so". */
    static String shortNative(String lib, String sym) {
        if (sym == null || sym.isEmpty()) return lib.substring(lib.lastIndexOf('/') + 1);
        int paren = sym.indexOf('(');
        String s = paren > 0 ? sym.substring(0, paren) : sym;
        String[] parts = s.split("::");
        return parts.length >= 2 ? parts[parts.length - 2] + "::" + parts[parts.length - 1] : s;
    }

    /** The first line of Android's reason ("Input dispatching timed out (… Waited 5001ms for MotionEvent)"), at most max. */
    static String anrReason(String description, int max) {
        if (description == null) return null;
        String s = description.trim().split("\\r?\\n")[0].replaceAll("\\s+", " ").trim();
        if (s.isEmpty()) return null;
        return s.length() > max ? s.substring(0, max - 1) + "…" : s;
    }

    /**
     * beta.4 (Q5-B): the Feedback summary for a "not responding" close: Android's reason first, then the main thread,
     * then the drawing thread (RenderThread), so a black-screen hang shows WHAT stalled. Cut to max.
     */
    static String anrSummary(String description, String trace, int max) {
        StringBuilder b = new StringBuilder("ANR: not responding");
        String why = anrReason(description, 130), main = anrThread(trace, "main", 3), rt = anrThread(trace, "RenderThread", 4);
        if (why != null) b.append(" | why: ").append(why);
        if (main != null) b.append(" | main: ").append(main);
        if (rt != null) b.append(" | RenderThread: ").append(rt);
        String s = b.toString();
        return s.length() > max ? s.substring(0, max) : s;
    }
}
