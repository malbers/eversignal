package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.TimeZone;
import org.junit.Test;

/** EL1 (Michael 12/15: "also read the log from eversolo if it has it"): the Eversolo CD Ripper's report.txt. */
public class EversoloReportTest {
    static final TimeZone PT = TimeZone.getTimeZone("America/Los_Angeles");

    static String text() throws Exception { return RipLog.decode(EacLogTest.bytes("/riplogs/eversolo-miles-davis-report.txt")); }

    @Test public void parsesDisc() throws Exception {
        RipLog.Disc d = EversoloReport.parse(text(), PT);
        assertNotNull(d);
        assertEquals(RipLog.Source.EVERSOLO, d.source);
        assertEquals("Standard ripping", d.mode);
        assertEquals("ASUS SDRW-08V1M-U B101", d.drive);
        assertEquals(Integer.valueOf(6), d.offset);
        assertEquals("Eversolo app 1.18", d.app);
        assertEquals(14, d.tracks.size());
        assertEquals("13 Dec 2026", d.when);
        assertTrue(d.noErrors);
        assertTrue(d.summary, d.summary.contains("14 of 14 tracks OK"));
        assertEquals("14 of 14 tracks OK · 0 suspicious · 0 failed", d.summary);
    }

    @Test public void parsesTrack10() throws Exception {
        RipLog.Track t = EacLogTest.track(EversoloReport.parse(text(), PT), 10);
        assertEquals("VERIFIED", t.status);
        assertEquals(0, t.corrected);
        assertEquals(1, t.passes);
        assertEquals("10 Well You Needn’t", t.fileBase);
        assertEquals("EB2A780E", t.copyCrc);
        assertEquals(Integer.valueOf(450), t.ctdbConfidence);
        assertFalse(t.suspicious);
    }

    @Test public void notVerifiedIsSuspicious() throws Exception {
        RipLog.Disc d = EversoloReport.parse(text().replace("Track 04: VERIFIED", "Track 04: SUSPICIOUS"), PT);
        assertTrue(EacLogTest.track(d, 4).suspicious);
        assertEquals("SUSPICIOUS", EacLogTest.track(d, 4).status);
        assertFalse(d.noErrors);
    }

    @Test public void failedCountsMeanErrors() throws Exception {
        RipLog.Disc d = EversoloReport.parse(text().replace("success 14 / suspicious 0 / failed 0", "success 13 / suspicious 0 / failed 1"), PT);
        assertFalse(d.noErrors);
        assertEquals("13 of 14 tracks OK · 0 suspicious · 1 failed", d.summary);
    }

    /** A newer report schema still reads, as long as the lines it uses are there. */
    @Test public void otherSchemaStillReads() throws Exception {
        assertNotNull(EversoloReport.parse(text().replace("Report schema: 2026-05-03.1", "Report schema: 2027-01-01.1"), PT));
    }

    @Test public void notAReport() {
        assertNull(EversoloReport.parse("Exact Audio Copy V1.8 from 15. July 2024\n", PT));
        assertNull(EversoloReport.parse(null, PT));
    }
}
