package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.19-beta.11/12: crash log (Justin's DMP-A8 crash on "swipe for more"). */
public class CrashLogTest {

    private static Throwable at(Throwable t, StackTraceElement... frames) { t.setStackTrace(frames); return t; }
    private static StackTraceElement f(String cls, String m, int line) { return new StackTraceElement(cls, m, cls + ".java", line); }

    @Test public void summaryCarriesTheReportNotJustOneLine() {
        Throwable t = at(new NullPointerException("x"),
            f("java.util.HashMap", "get", 10),
            f("com.malbers.eversignal.ScreenView", "trackPage", 1403),
            f("android.view.View", "draw", 99),
            f("com.malbers.eversignal.ScreenView", "drawStatsPage", 1700));
        assertEquals("NullPointerException: x | at HashMap.get:10 | ScreenView.trackPage:1403 ScreenView.drawStatsPage:1700 | detail p1 cols3",
            CrashLog.summary(t, "detail p1 cols3"));
    }

    @Test public void summaryUsesTheRootCause() {
        Throwable root = at(new IllegalStateException("inner"), f("com.malbers.eversignal.Raw", "bytes", 42), f("com.malbers.eversignal.ScreenView", "trackPage", 7));
        Throwable wrap = at(new RuntimeException(root), f("android.view.View", "draw", 1));
        assertEquals("IllegalStateException: inner | at Raw.bytes:42 | ScreenView.trackPage:7", CrashLog.summary(wrap, null));
    }

    @Test public void summaryWithoutOurFrameKeepsWhereItWasThrown() {
        Throwable t = at(new OutOfMemoryError(), f("android.graphics.Bitmap", "createBitmap", 5));
        assertEquals("OutOfMemoryError | at Bitmap.createBitmap:5 | simple", CrashLog.summary(t, "simple"));
    }

    @Test public void summaryKeepsAtMostSixOfOurLines() {
        StackTraceElement[] fs = new StackTraceElement[10];
        for (int i = 0; i < 10; i++) fs[i] = f("com.malbers.eversignal.ScreenView", "m" + i, i);
        String s = CrashLog.summary(at(new IllegalStateException(), fs), null);
        assertTrue(s.contains("ScreenView.m6:6") && !s.contains("ScreenView.m7:7"));
    }

    @Test public void summaryStaysShortForTheQrCode() {
        Throwable t = at(new IllegalArgumentException(), f("com.malbers.eversignal.AVeryLongClassNameThatGoesOnAndOnAndOn", "aVeryLongMethodNameIndeed", 12345));
        assertTrue(CrashLog.summary(t, "detail p1 cols3 viewer and more words").length() <= CrashLog.SUMMARY_MAX);
    }

    @Test public void feedbackOnlyCarriesACrashFromThisVersion() {
        assertEquals("NPE", CrashLog.forFeedback("NPE", "1.0.19-beta.11", "1.0.19-beta.11"));
        assertNull(CrashLog.forFeedback("NPE", "1.0.18", "1.0.19-beta.11"));
        assertNull(CrashLog.forFeedback(null, "1.0.19-beta.11", "1.0.19-beta.11"));
    }

    @Test public void reportHasTheHeaderAndTheWholeTrace() {
        Throwable t = at(new NullPointerException("boom"), f("com.malbers.eversignal.ScreenView", "trackPage", 1403));
        String r = CrashLog.report(t, 0L, "1.0.19-beta.11", "DMP-A8 / A8, firmware 1.2.15, Android 14", "detail p1 cols3");
        assertTrue(r.startsWith("EverSignal crash report"));
        assertTrue(r.contains("Version: 1.0.19-beta.11"));
        assertTrue(r.contains("Screen: detail p1 cols3"));
        assertTrue(r.contains("java.lang.NullPointerException: boom"));
        assertTrue(r.contains("ScreenView.trackPage(") && r.contains(":1403)"));
    }

    @Test public void fileNameIsUniquePerCrashAndSafe() {
        String n = CrashLog.fileName(0L);
        assertTrue(n.startsWith("EverSignal crash "));
        assertTrue(n.endsWith(".txt"));
        assertTrue(!n.contains(":") && !n.contains("/"));
    }

    @Test public void feedbackDetailsCarryTheCrash() {
        String d = FeedbackLink.details("1.0.19-beta.12", "DMP-A8", null, null, "14", null, null, null, "NullPointerException | at ScreenView.trackPage:1403");
        assertTrue(d.endsWith(" | crash NullPointerException | at ScreenView.trackPage:1403"));
        String none = FeedbackLink.details("1.0.19-beta.11", "DMP-A8", null, null, "14", null, null, null);
        assertTrue(!none.contains("crash"));
    }
}
