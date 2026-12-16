package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/** EL1: the Rip section's words, as Michael approved them 12/15 ("wording ok"). */
public class RipTextTest {

    static RipLog.Match eac(String text, int track) {
        RipLog.Disc d = EacLog.parse(text);
        d.logName = "Miles Davis.log";
        return new RipLog.Match(d, EacLogTest.track(d, track));
    }

    static RipLog.Match a6(String text, int track) {
        RipLog.Disc d = EversoloReport.parse(text, EversoloReportTest.PT);
        d.logName = "report.txt";
        return new RipLog.Match(d, EacLogTest.track(d, track));
    }

    static List<String> keys(List<String[]> rows) {
        List<String> k = new java.util.ArrayList<>();
        for (String[] r : rows) k.add(r[0]);
        return k;
    }

    static String row(List<String[]> rows, String key) {
        for (String[] r : rows) if (r[0].equals(key)) return r[1];
        return null;
    }

    @Test public void eacAccurateWithCtdb() throws Exception {
        RipLog.Match m = eac(EacLogTest.text(), 1);
        assertEquals("Accurately ripped: matches 17 other rips in AccurateRip and 424 in the CUETools database", RipText.verdict(m));
        assertEquals(RipText.GOOD, RipText.tone(m));
    }

    @Test public void eacAccurateWithoutCtdb() throws Exception {
        String t = EacLogTest.text();
        t = t.substring(0, t.indexOf("---- CUETools DB Plugin"));
        RipLog.Match m = eac(t, 1);
        assertEquals("Accurately ripped: matches 17 other rips in AccurateRip", RipText.verdict(m));
    }

    @Test public void eacNoAccurateRip() throws Exception {
        RipLog.Match m = eac(EacLogTest.text().replace("Accurately ripped (confidence 16)  [3A956A7D]  (AR v2)",
            "Track not present in AccurateRip database"), 12);
        assertEquals("Not checked against AccurateRip. EAC found no read errors.", RipText.verdict(m));
        assertEquals(RipText.NEUTRAL, RipText.tone(m));
    }

    @Test public void eacTrouble() throws Exception {
        RipLog.Match m = eac(EacLogTest.text().replace("Copy CRC 133A2BF4", "Copy CRC 00000000"), 3);
        assertEquals("EAC had trouble reading this track. Listen for clicks.", RipText.verdict(m));
        assertEquals(RipText.WARN, RipText.tone(m));
        assertEquals("CRCs differ", row(RipText.rows(m), "Test & Copy"));
    }

    @Test public void eacRows() throws Exception {
        List<String[]> r = RipText.rows(eac(EacLogTest.text(), 1));
        // P1 (Michael 12/15: "do the drive and date rows… add mode too… and app… so P1 is right"): one line,
        // app · mode · drive · date, in the same order for both rippers
        assertEquals("EAC 1.8 · Secure · ASUS SDRW-08V1M-U · 15 Dec 2026", row(r, "Ripped with"));
        assertEquals("CRCs match", row(r, "Test & Copy"));
        assertEquals("−1.1 dB", row(r, "Peak"));
        assertEquals("All tracks accurately ripped · No errors occurred", row(r, "Album"));
        assertEquals("Miles Davis.log", row(r, "Log"));
    }

    @Test public void eversoloVerifiedWithCtdb() throws Exception {
        RipLog.Match m = a6(EversoloReportTest.text(), 1);
        assertEquals("Ripped on the Eversolo and verified: matches the CUETools database", RipText.verdict(m));
        assertEquals(RipText.GOOD, RipText.tone(m));
    }

    @Test public void eversoloVerifiedWithoutCtdb() throws Exception {
        String t = EversoloReportTest.text();
        t = t.substring(0, t.indexOf("CTDB exact verification details"));
        assertEquals("Ripped on the Eversolo and verified", RipText.verdict(a6(t, 1)));
    }

    @Test public void eversoloMarked() throws Exception {
        RipLog.Match m = a6(EversoloReportTest.text().replace("Track 04: VERIFIED", "Track 04: SUSPICIOUS"), 4);
        assertEquals("The Eversolo marked this track SUSPICIOUS", RipText.verdict(m));
        assertEquals(RipText.WARN, RipText.tone(m));
    }

    @Test public void eversoloRows() throws Exception {
        List<String[]> r = RipText.rows(a6(EversoloReportTest.text(), 1));
        assertEquals("Eversolo app 1.18 · Standard ripping · ASUS SDRW-08V1M-U B101 · 13 Dec 2026", row(r, "Ripped on"));
        assertEquals("Verified · 1 pass · 0 corrected · 0 suspicious", row(r, "This track"));
        assertEquals("exact match, confidence 450", row(r, "CUETools DB"));
        assertEquals("14 of 14 tracks OK · 0 suspicious · 0 failed", row(r, "Album"));
        assertEquals("report.txt", row(r, "Log"));
    }

    /** House style: no em dashes in anything shown. */
    @Test public void noEmDashes() throws Exception {
        for (RipLog.Match m : new RipLog.Match[]{eac(EacLogTest.text(), 5), a6(EversoloReportTest.text(), 5)}) {
            assertFalse(RipText.verdict(m).contains("—"));
            for (String[] r : RipText.rows(m)) assertFalse(r[1].contains("—"));
        }
    }
}
