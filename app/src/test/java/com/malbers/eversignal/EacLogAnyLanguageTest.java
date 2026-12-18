package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * EL2 (Václav H. 12/16, "EAC Log II": his Czech logs showed no Rip section; Michael 12/16: "Given my international
 * audience, I want to make sure that EAC logs are not just English", then "for display purposes rather than
 * translating it, we just read and display the field"). A log in any language is read from its STRUCTURE, never its
 * words, and its own text is shown as written. The fixtures are made up (no real rip data): a Czech whole-disc rip in
 * the shape of Václav's 16 logs, a per-track log with NONSENSE labels, and an English whole-disc rip.
 */
public class EacLogAnyLanguageTest {

    static String res(String name) throws Exception { return RipLog.decode(EacLogTest.bytes("/riplogs/" + name)); }

    // ---- Czech, whole-disc ("range") rip: Václav's shape

    @Test public void czechRangeRip() throws Exception {
        RipLog.Disc d = EacLog.parse(res("eac-range-cz.log"));
        assertNotNull("a Czech log is read, not ignored", d);
        assertEquals(RipLog.Source.EAC, d.source);
        assertFalse(d.english);
        assertTrue(d.range);
        assertEquals("EAC 1.6", d.app);
        assertEquals("TEST DRIVE X1", d.drive);
        assertEquals("Burst", d.mode);
        assertEquals("19. Duben 2025", d.when);   // as written: the month is the log's own word
        assertEquals(5, d.tocTracks);
        assertEquals(1, d.tracks.size());
        RipLog.Track t = d.tracks.get(0);
        assertEquals(0, t.number);
        assertEquals("Test Artist - Test Album", t.fileBase);
        assertNull(t.testCrc);
        assertEquals("1A2B3C4D", t.copyCrc);
        assertEquals(99.9, t.peakPercent, 1e-9);
        assertNull("Burst mode writes no quality line", t.qualityPercent);
        assertTrue(t.copyOk);
        assertFalse(t.suspicious);
        assertFalse(t.arAccurate);
        assertEquals("Nedošlo k žádným chybám", d.summary);   // the log's own verdict line, untranslated
        assertTrue(d.ctdbError);
    }

    @Test public void czechRangeWithoutCopyOkIsSuspicious() throws Exception {
        String s = res("eac-range-cz.log").replace("     kopie OK\n", "");
        assertNotEquals(res("eac-range-cz.log"), s);
        RipLog.Track t = EacLog.parse(s).tracks.get(0);
        assertFalse(t.copyOk);
        assertTrue(t.suspicious);
    }

    @Test public void czechRangeSuspiciousPosition() throws Exception {
        String s = res("eac-range-cz.log").replace("     špičková úroveň 99.9 %\n",
            "     špičková úroveň 99.9 %\n     podezřelá pozice 0:12:34\n");
        assertTrue(EacLog.parse(s).tracks.get(0).suspicious);
    }

    /** 3 of Václav's 16 real logs (12/16): a timing note and "kopie dokončena" (Copy finished) instead of "kopie OK". */
    static String czechTimingFinished() throws Exception {
        return res("eac-range-cz.log")
            .replace("Test Album.wav\n\n", "Test Album.wav\n\n     problém s časováním 0:00:26\n\n")
            .replace("     kopie OK\n", "     kopie dokončena\n");
    }

    @Test public void czechTimingProblemAndCopyFinished() throws Exception {
        assertNotEquals(res("eac-range-cz.log"), czechTimingFinished());
        RipLog.Disc d = EacLog.parse(czechTimingFinished());
        RipLog.Track t = d.tracks.get(0);
        assertFalse(t.copyOk);
        assertTrue(t.suspicious);
        assertEquals(java.util.Arrays.asList("problém s časováním 0:00:26", "kopie dokončena"), t.notes);   // as written
        assertEquals("1A2B3C4D", t.copyCrc);
        assertEquals("the block closes on its own last line, so the log's verdict still shows",
            "Nedošlo k žádným chybám", d.summary);
    }

    /** A line naming AccurateRip (untranslated brand) after the CRCs is not the block's closing line. */
    @Test public void accurateRipLineNeverClosesABlock() throws Exception {
        String s = res("eac-pertrack-xx.log").replace("Glim (krat 7)  [0A0B0C01]  (AR v2)", "Glim nix AccurateRip blah");
        RipLog.Track t = EacLogTest.track(EacLog.parse(s), 1);
        assertTrue(t.copyOk);
        assertFalse(t.suspicious);
        assertEquals("Glim nix AccurateRip blah", t.arLine);
    }

    // ---- per-track log with nonsense labels: no word of any language is needed

    @Test public void nonsenseLabelsStillRead() throws Exception {
        RipLog.Disc d = EacLog.parse(res("eac-pertrack-xx.log"));
        assertNotNull(d);
        assertFalse(d.english);
        assertFalse(d.range);
        assertEquals("EAC 1.8", d.app);
        assertEquals("TEST DRIVE X1", d.drive);
        assertEquals("Secure", d.mode);
        assertEquals("3. Ploom 2026", d.when);
        assertEquals(3, d.tocTracks);
        assertEquals(3, d.tracks.size());

        RipLog.Track t1 = EacLogTest.track(d, 1);
        assertEquals("01 - One", t1.fileBase);
        assertEquals("11111111", t1.testCrc);
        assertEquals("11111111", t1.copyCrc);
        assertEquals(88.0, t1.peakPercent, 1e-9);
        assertEquals("the second % line is EAC's quality", 100.0, t1.qualityPercent, 1e-9);
        assertTrue(t1.copyOk);
        assertFalse("a pre-gap time (0:00:02.01) is not a suspicious position", t1.suspicious);
        assertFalse("AccurateRip wording isn't understood outside English, so never claimed", t1.arAccurate);
        assertEquals("Glim (krat 7)  [0A0B0C01]  (AR v2)", t1.arLine);   // kept as written
        assertEquals(Integer.valueOf(12), t1.ctdbMatched);   // the CUETools DB plugin writes English everywhere
        assertEquals(Integer.valueOf(13), t1.ctdbTotal);

        assertTrue("0:02:20 on its own line = suspicious position", EacLogTest.track(d, 2).suspicious);
        assertEquals("33333333", EacLogTest.track(d, 3).copyCrc);
        assertEquals(Integer.valueOf(11), EacLogTest.track(d, 3).ctdbMatched);

        assertEquals("Glim gloom · Nix flux", d.summary);   // the log's own closing lines, minus "end of report"
        assertFalse(d.ctdbError);
    }

    @Test public void testCopyMismatchAnyLanguage() throws Exception {
        String s = res("eac-pertrack-xx.log").replace("     Frob 33333333\n     Frob 33333333", "     Frob 33333333\n     Frob 99999999");
        RipLog.Track t = EacLogTest.track(EacLog.parse(s), 3);
        assertEquals("33333333", t.testCrc);
        assertEquals("99999999", t.copyCrc);
        assertTrue(t.suspicious);
    }

    // ---- English whole-disc rip

    @Test public void englishRangeRip() throws Exception {
        RipLog.Disc d = EacLog.parse(res("eac-range-en.log"));
        assertNotNull(d);
        assertTrue(d.english);
        assertTrue(d.range);
        assertEquals("2 Mar 2026", d.when);
        assertEquals("Secure", d.mode);
        assertEquals(Integer.valueOf(6), d.offset);
        assertEquals(3, d.tocTracks);
        RipLog.Track t = d.tracks.get(0);
        assertEquals("Test Artist - Test Album", t.fileBase);
        assertEquals("5E6F7A8B", t.testCrc);
        assertEquals("5E6F7A8B", t.copyCrc);
        assertEquals(100.0, t.peakPercent, 1e-9);   // the first "%" line; "Range quality 100.0 %" comes after
        assertEquals(100.0, t.qualityPercent, 1e-9);
        assertTrue(t.copyOk);
        assertEquals(3, d.rangeAr.size());
        assertEquals(Integer.valueOf(8), d.rangeAr.get(3));
        assertEquals(3, d.rangeCtdb.size());
        assertEquals(19, d.rangeCtdb.get(3)[0]);
        assertTrue(d.allAccurate);
        assertTrue(d.noErrors);
        assertEquals("All tracks accurately ripped · No errors occurred", d.summary);
    }

    // ---- the structure reader agrees with the English reader on a real log (Michael's Miles Davis rip)

    @Test public void structureMatchesEnglishOnARealLog() throws Exception {
        RipLog.Disc e = EacLog.parse(EacLogTest.text());
        RipLog.Disc s = EacLog.structural(EacLogTest.text());
        assertNotNull(s);
        assertTrue(e.english);
        assertEquals(e.app, s.app);
        assertEquals(e.drive, s.drive);
        assertEquals(e.mode, s.mode);
        assertEquals(e.when, s.when);
        assertEquals(14, s.tocTracks);
        assertEquals(e.tracks.size(), s.tracks.size());
        for (RipLog.Track a : e.tracks) {
            RipLog.Track b = EacLogTest.track(s, a.number);
            assertEquals(a.fileBase, b.fileBase);
            assertEquals(a.testCrc, b.testCrc);
            assertEquals(a.copyCrc, b.copyCrc);
            assertEquals(a.peakPercent, b.peakPercent);
            assertEquals(a.qualityPercent, b.qualityPercent);
            assertEquals(a.copyOk, b.copyOk);
            assertEquals("track " + a.number, a.suspicious, b.suspicious);
            assertEquals(a.ctdbMatched, b.ctdbMatched);
        }
    }

    @Test public void stillIgnoresWhatIsNotAnEacLog() {
        assertNull(EacLog.parse("Exact Audio Copy V1.8 from 15. July 2024\n\nnothing else\n"));
        assertNull(EacLog.structural("hello\nworld\n"));
        assertNull(EacLog.structural(null));
    }
}
