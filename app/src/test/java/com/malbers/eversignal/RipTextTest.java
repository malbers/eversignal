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
        assertEquals("EL3: it was checked, nothing matched", "Not in the AccurateRip database. EAC found no read errors.", RipText.verdict(m));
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
        assertEquals("100.0 %", row(r, "Track quality"));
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

    // ---- EL2 (12/16): any language + whole-disc rips. ⚠ New wording, to be OK'd by Michael before publishing.

    static RipLog.Match any(String res, int track) throws Exception {
        RipLog.Disc d = EacLog.parse(EacLogAnyLanguageTest.res(res));
        d.logName = "album.log";
        return new RipLog.Match(d, track == 0 ? d.tracks.get(0) : EacLogTest.track(d, track));
    }

    @Test public void czechRangeBurst() throws Exception {
        RipLog.Match m = any("eac-range-cz.log", 0);
        assertEquals("Whole CD copied in one fast read (Burst mode). Not checked against AccurateRip.", RipText.verdict(m));
        assertEquals(RipText.NEUTRAL, RipText.tone(m));
        List<String[]> r = RipText.rows(m);
        assertEquals("EAC 1.6 · Burst · TEST DRIVE X1 · 19. Duben 2025", row(r, "Ripped with"));
        assertEquals("Whole CD in one file · 5 tracks", row(r, "Disc"));
        assertEquals("1A2B3C4D", row(r, "Copy CRC"));
        assertNull("Burst: no quality line, so no row", row(r, "Disc quality"));
        assertNull(row(r, "Test & Copy"));
        assertEquals("couldn't be reached during the rip", row(r, "CUETools DB"));
        assertEquals("Nedošlo k žádným chybám", row(r, "Album"));   // the log's own words, not translated
        assertEquals("album.log", row(r, "Log"));
    }

    @Test public void rangeSecureNoAccurateRip() throws Exception {
        String s = EacLogAnyLanguageTest.res("eac-range-cz.log").replace(": Burst", ": Secure");
        RipLog.Disc d = EacLog.parse(s);
        RipLog.Match m = new RipLog.Match(d, d.tracks.get(0));
        assertEquals("Whole CD copied as one file. EAC found no read errors. Not checked against AccurateRip.", RipText.verdict(m));
        assertEquals(RipText.NEUTRAL, RipText.tone(m));
    }

    /** The shape of 3 of Václav's real logs: EAC's own note is shown as written, the verdict points to it. */
    @Test public void rangeFlaggedShowsEacsNote() throws Exception {
        RipLog.Disc d = EacLog.parse(EacLogAnyLanguageTest.czechTimingFinished());
        RipLog.Match m = new RipLog.Match(d, d.tracks.get(0));
        assertEquals("EAC flagged this copy. Its note is below, as written.", RipText.verdict(m));
        assertEquals(RipText.WARN, RipText.tone(m));
        assertEquals("problém s časováním 0:00:26 · kopie dokončena", row(RipText.rows(m), "EAC noted"));
        assertEquals("Nedošlo k žádným chybám", row(RipText.rows(m), "Album"));
    }

    @Test public void rangeTroubleWithoutANote() throws Exception {
        RipLog.Disc d = EacLog.parse(EacLogAnyLanguageTest.res("eac-range-cz.log").replace("     CRC kopie 1A2B3C4D\n     kopie OK\n", "     CRC kopie 1A2B3C4D\n"));
        RipLog.Track t = d.tracks.get(0);
        t.notes.clear();   // a log cut short: no closing line at all
        RipLog.Match m = new RipLog.Match(d, t);
        assertEquals("EAC had trouble reading this disc. Listen for clicks.", RipText.verdict(m));
        assertEquals(RipText.WARN, RipText.tone(m));
    }

    @Test public void englishRangeAccurate() throws Exception {
        RipLog.Match m = any("eac-range-en.log", 0);
        assertEquals("Accurately ripped: all 3 tracks match AccurateRip and the CUETools database", RipText.verdict(m));
        assertEquals(RipText.GOOD, RipText.tone(m));
        assertEquals("CRCs match", row(RipText.rows(m), "Test & Copy"));
        assertEquals("Whole CD in one file · 3 tracks", row(RipText.rows(m), "Disc"));
        assertEquals("100.0 %", row(RipText.rows(m), "Disc quality"));
    }

    @Test public void englishRangeOneTrackNotInAccurateRip() throws Exception {
        String s = EacLogAnyLanguageTest.res("eac-range-en.log")
            .replace("Track  3  accurately ripped (confidence 8)  [3333CCCC]  (AR v2)", "Track  3  not present in AccurateRip database");
        RipLog.Disc d = EacLog.parse(s);
        s = s.substring(0, s.indexOf("---- CUETools DB Plugin"));
        RipLog.Disc d2 = EacLog.parse(s);
        // CUETools still vouches for all 3 → good; without CUETools, 2 of 3 is not "all"
        assertEquals(RipText.GOOD, RipText.tone(new RipLog.Match(d, d.tracks.get(0))));
        assertEquals("Matches the CUETools database: all 3 tracks", RipText.verdict(new RipLog.Match(d, d.tracks.get(0))));
        assertEquals(RipText.NEUTRAL, RipText.tone(new RipLog.Match(d2, d2.tracks.get(0))));
    }

    @Test public void otherLanguagePerTrack() throws Exception {
        RipLog.Match m1 = any("eac-pertrack-xx.log", 1);
        assertEquals("Matches 12 rips in the CUETools database", RipText.verdict(m1));
        assertEquals(RipText.GOOD, RipText.tone(m1));
        assertEquals("Glim (krat 7)", row(RipText.rows(m1), "AccurateRip"));   // as written, without the checksums
        assertEquals("EAC 1.8 · Secure · TEST DRIVE X1 · 3. Ploom 2026", row(RipText.rows(m1), "Ripped with"));

        RipLog.Match m2 = any("eac-pertrack-xx.log", 2);
        assertEquals("EAC flagged this copy. Its note is below, as written.", RipText.verdict(m2));
        assertEquals("Smerp 0:02:20", row(RipText.rows(m2), "EAC noted"));

        String s = EacLogAnyLanguageTest.res("eac-pertrack-xx.log");
        RipLog.Disc d = EacLog.parse(s.substring(0, s.indexOf("---- CUETools DB Plugin")));
        RipLog.Match m3 = new RipLog.Match(d, EacLogTest.track(d, 1));
        assertEquals("EAC found no read errors on this track.", RipText.verdict(m3));
        assertEquals(RipText.NEUTRAL, RipText.tone(m3));
    }

    /** 99.9 % is −0.009 dB: shown as "0.0 dB", never "−0.0 dB" (Michael 12/16). */
    @Test public void nearFullScalePeakHasNoMinusZero() throws Exception {
        assertEquals("0.0 dB", row(RipText.rows(any("eac-range-cz.log", 0)), "Peak"));
    }

    /** House style: no em dashes in anything shown. */
    @Test public void noEmDashes() throws Exception {
        for (RipLog.Match m : new RipLog.Match[]{eac(EacLogTest.text(), 5), a6(EversoloReportTest.text(), 5)}) {
            assertFalse(RipText.verdict(m).contains("—"));
            for (String[] r : RipText.rows(m)) assertFalse(r[1].contains("—"));
        }
    }

    // ---- EL3 (Václav H. 12/16, "EAC Log IV"): a log that HAS an AccurateRip section is never "Not checked"

    /** Václav's Nightwish shape: a Czech whole-disc rip where AccurateRip confirmed every track. Made-up fixture. */
    @Test public void czechRangeAccurateRipConfirmedIsNeverNotChecked() throws Exception {
        RipLog.Match m = any("eac-range-cz-ar.log", 0);
        assertTrue(m.disc.arSeen);
        assertEquals(5, m.disc.rangeArLines.size());
        assertEquals("EAC found no read errors. AccurateRip's result is in the log's own words below.", RipText.verdict(m));
        assertFalse(RipText.verdict(m).contains("Not checked"));
        assertEquals(RipText.NEUTRAL, RipText.tone(m));   // nothing is claimed in a language we don't read
        List<String[]> r = RipText.rows(m);
        assertEquals("Stopa 1 extrahováno správně (spolehlivost 108) · +4 more in the log", row(r, "AccurateRip"));   // as written
        assertEquals("the heading is not part of the log's closing words",
            "Nedošlo k žádným chybám · Všechny stopy byly extrahovány přesně", row(r, "Album"));
    }

    /** Václav's Laudanum shape: every track "není v databázi", lines with no tag and no brand name of their own. */
    @Test public void czechRangeNotInDatabase() throws Exception {
        RipLog.Match m = any("eac-range-cz-notindb.log", 0);
        assertTrue(m.disc.arSeen);
        assertEquals(5, m.disc.rangeArLines.size());
        assertEquals("Stopa 1 není v databázi", m.disc.rangeArLines.get(0));
        assertEquals("EAC found no read errors. AccurateRip's result is in the log's own words below.", RipText.verdict(m));
        assertEquals("Stopa 1 není v databázi · +4 more in the log", row(RipText.rows(m), "AccurateRip"));
        assertEquals("Nedošlo k žádným chybám", row(RipText.rows(m), "Album"));
    }

    /** English whole-disc rip where no track is in the database: it WAS checked. */
    @Test public void englishRangeEveryTrackNotInDatabase() throws Exception {
        String s = EacLogAnyLanguageTest.res("eac-range-en.log")
            .replaceAll("Track\\s+(\\d)\\s+accurately ripped \\(confidence \\d+\\)\\s+\\[\\w+\\]\\s+\\(AR v2\\)", "Track  $1  not present in AccurateRip database")
            .replace("All tracks accurately ripped\n", "");
        s = s.substring(0, s.indexOf("---- CUETools DB Plugin"));   // no CUETools, so only AccurateRip speaks
        RipLog.Disc d = EacLog.parse(s);
        RipLog.Match m = new RipLog.Match(d, d.tracks.get(0));
        assertEquals(3, d.rangeArLines.size());
        assertTrue(d.rangeAr.isEmpty());
        assertEquals("Not in the AccurateRip database. EAC found no read errors.", RipText.verdict(m));
        assertEquals(RipText.NEUTRAL, RipText.tone(m));
        assertNull("the headline already says it", row(RipText.rows(m), "AccurateRip"));
    }

    /** A Secure-mode whole-disc log with no AccurateRip section at all still says so. */
    @Test public void rangeWithNoAccurateRipSectionStillSaysNotChecked() throws Exception {
        RipLog.Disc d = EacLog.parse(EacLogAnyLanguageTest.res("eac-range-cz.log").replace(": Burst", ": Secure"));
        assertFalse(d.arSeen);
        assertEquals("Whole CD copied as one file. EAC found no read errors. Not checked against AccurateRip.",
            RipText.verdict(new RipLog.Match(d, d.tracks.get(0))));
    }

    /** The English whole-disc rip where AccurateRip matched keeps its headline and shows no extra row. */
    @Test public void englishRangeAccurateHasNoAccurateRipRow() throws Exception {
        RipLog.Match m = any("eac-range-en.log", 0);
        assertNull(row(RipText.rows(m), "AccurateRip"));
        assertEquals("Accurately ripped: all 3 tracks match AccurateRip and the CUETools database", RipText.verdict(m));
    }
}
