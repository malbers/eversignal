package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.19-beta.11: crash log (Justin's DMP-A8 crash on "swipe for more"). */
public class CrashLogTest {

    private static Throwable at(Throwable t, StackTraceElement... frames) { t.setStackTrace(frames); return t; }
    private static StackTraceElement f(String cls, String m, int line) { return new StackTraceElement(cls, m, cls + ".java", line); }

    @Test public void summaryNamesTheExceptionOurFirstFrameAndTheScreen() {
        Throwable t = at(new NullPointerException("x"),
            f("java.util.HashMap", "get", 10),
            f("com.malbers.eversignal.ScreenView", "trackPage", 1403),
            f("com.malbers.eversignal.ScreenView", "drawStatsPage", 1700));
        assertEquals("NullPointerException at ScreenView.trackPage:1403 (detail p1 cols3)", CrashLog.summary(t, "detail p1 cols3"));
    }

    @Test public void summaryUsesTheRootCause() {
        Throwable root = at(new IllegalStateException("inner"), f("com.malbers.eversignal.Raw", "bytes", 42));
        Throwable wrap = at(new RuntimeException(root), f("android.view.View", "draw", 1));
        assertEquals("IllegalStateException at Raw.bytes:42", CrashLog.summary(wrap, null));
    }

    @Test public void summaryWithoutOurFrameIsJustTheType() {
        Throwable t = at(new OutOfMemoryError(), f("android.graphics.Bitmap", "createBitmap", 5));
        assertEquals("OutOfMemoryError (simple)", CrashLog.summary(t, "simple"));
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
        String d = FeedbackLink.details("1.0.19-beta.11", "DMP-A8", null, null, "14", null, null, null, "NullPointerException at ScreenView.trackPage:1403");
        assertTrue(d.endsWith(" | crash NullPointerException at ScreenView.trackPage:1403"));
        String none = FeedbackLink.details("1.0.19-beta.11", "DMP-A8", null, null, "14", null, null, null);
        assertTrue(!none.contains("crash"));
    }
}
