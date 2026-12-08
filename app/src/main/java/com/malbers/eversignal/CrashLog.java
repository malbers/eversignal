package com.malbers.eversignal;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 1.0.19-beta.11 (Michael, Justin's DMP-A8 crash on "swipe for more", 2026-12-07): when EverSignal closes by itself,
 * keep what went wrong. The full report goes to a text file in Download/EverSignal; a one-line summary rides along in
 * the Feedback QR code (same version only), so an owner sends it with one scan and never has to find a file.
 * Nothing leaves the player on its own. The pure parts live here so they can be tested off the device.
 */
final class CrashLog {
    private CrashLog() {}

    static final String PKG = "com.malbers.eversignal.";
    /**
     * beta.12 (Michael, F1): the Feedback code carries the crash report itself, not a one-liner, so a scan and Submit
     * sends it. Capped: every character in the link makes the QR code's blocks smaller (error correction L).
     */
    static final int SUMMARY_MAX = 360;
    /** How many of EverSignal's own stack lines go in the report. */
    static final int OUR_FRAMES = 6;
    static final int MESSAGE_MAX = 60;

    /** The deepest cause: that's where it actually broke, not the wrapper Android adds around it. */
    static Throwable root(Throwable t) {
        Throwable r = t;
        for (int i = 0; i < 20 && r.getCause() != null && r.getCause() != r; i++) r = r.getCause();
        return r;
    }

    /** The first stack line in EverSignal's own code, as Class.method:line, or null when none is ours. */
    static String ourFrame(Throwable t) {
        for (StackTraceElement e : t.getStackTrace()) {
            if (e.getClassName().startsWith(PKG)) {
                String cls = e.getClassName().substring(PKG.length());
                return cls + "." + e.getMethodName() + ":" + e.getLineNumber();
            }
        }
        return null;
    }

    /** A stack line as Class.method:line, our package prefix dropped, other packages kept short (last class name). */
    static String frame(StackTraceElement e) {
        String c = e.getClassName();
        c = c.startsWith(PKG) ? c.substring(PKG.length()) : c.substring(c.lastIndexOf('.') + 1);
        return c + "." + e.getMethodName() + ":" + e.getLineNumber();
    }

    /**
     * The crash report for the Feedback link: the error, its message, where it was thrown, then EverSignal's own lines
     * that led there, and the screen. E.g.
     * "NullPointerException: x | at HashMap.get:10 | ScreenView.trackPage:1403 ScreenView.drawStatsPage:1700 | detail p1 cols3"
     */
    static String summary(Throwable t, String where) {
        Throwable r = root(t);
        StringBuilder b = new StringBuilder(r.getClass().getSimpleName());
        String msg = r.getMessage();
        if (msg != null && !msg.trim().isEmpty()) {
            msg = msg.trim().replaceAll("\\s+", " ");
            b.append(": ").append(msg.length() > MESSAGE_MAX ? msg.substring(0, MESSAGE_MAX) : msg);
        }
        StackTraceElement[] st = r.getStackTrace();
        if (st.length > 0) b.append(" | at ").append(frame(st[0]));
        StringBuilder ours = new StringBuilder();
        int n = 0;
        for (Throwable x : new Throwable[]{r, t}) {          // our lines from the root cause; if none, from the wrapper
            if (n > 0) break;
            StackTraceElement[] xs = x.getStackTrace();
            for (int i = (x == r ? 1 : 0); i < xs.length && n < OUR_FRAMES; i++) {
                if (!xs[i].getClassName().startsWith(PKG)) continue;
                ours.append(n == 0 ? "" : " ").append(frame(xs[i]));
                n++;
            }
        }
        if (n > 0) b.append(" | ").append(ours);
        if (where != null && !where.isEmpty()) b.append(" | ").append(where);
        String s = b.toString();
        return s.length() > SUMMARY_MAX ? s.substring(0, SUMMARY_MAX) : s;
    }

    /** The full text file: when, which version, on what, which screen, then the whole stack trace. */
    static String report(Throwable t, long whenMs, String version, String device, String where) {
        StringWriter sw = new StringWriter();
        try (PrintWriter pw = new PrintWriter(sw)) {
            pw.println("EverSignal crash report");
            pw.println("Time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(new Date(whenMs)));
            pw.println("Version: " + version);
            if (device != null) pw.println("Device: " + device);
            if (where != null) pw.println("Screen: " + where);
            pw.println("Summary: " + summary(t, where));
            pw.println();
            t.printStackTrace(pw);
        }
        return sw.toString();
    }

    /** File name in Download/EverSignal; one per crash, so a second crash never overwrites the first. */
    static String fileName(long whenMs) {
        return "EverSignal crash " + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(whenMs)) + ".txt";
    }

    /** The summary only counts for the version that crashed: after an update it would point at code that's gone. */
    static String forFeedback(String savedSummary, String savedVersion, String currentVersion) {
        if (savedSummary == null || savedSummary.isEmpty()) return null;
        return currentVersion != null && currentVersion.equals(savedVersion) ? savedSummary : null;
    }
}
