package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import org.junit.Test;

/** EL1 (Michael 12/15): EAC .log files, from his expert-mode rip of the Miles Davis CD (EAC 1.8, UTF-16 LE). */
public class EacLogTest {

    static byte[] bytes(String res) throws Exception {
        try (InputStream in = EacLogTest.class.getResourceAsStream(res)) {
            assertNotNull(res, in);
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            for (int n; (n = in.read(b)) > 0; ) o.write(b, 0, n);
            return o.toByteArray();
        }
    }

    static String text() throws Exception { return RipLog.decode(bytes("/riplogs/eac-miles-davis.log")); }

    static RipLog.Track track(RipLog.Disc d, int n) {
        for (RipLog.Track t : d.tracks) if (t.number == n) return t;
        throw new AssertionError("no track " + n);
    }

    @Test public void decodeUtf16Bom() throws Exception {
        String t = text();
        assertTrue(t.startsWith("Exact Audio Copy V1.8"));
        assertFalse(t.contains("\r"));
    }

    @Test public void parsesHeader() throws Exception {
        RipLog.Disc d = EacLog.parse(text());
        assertNotNull(d);
        assertEquals(RipLog.Source.EAC, d.source);
        assertEquals("EAC 1.8", d.app);
        assertEquals("ASUS SDRW-08V1M-U", d.drive);
        assertEquals("Secure", d.mode);
        assertEquals(Integer.valueOf(6), d.offset);
        assertEquals("15 Dec 2026", d.when);   // "EAC extraction logfile from 15. December 2026, 17:19"
        assertEquals(14, d.tracks.size());
    }

    @Test public void parsesTrack1() throws Exception {
        RipLog.Track t = track(EacLog.parse(text()), 1);
        assertEquals("01 - Move", t.fileBase);
        assertEquals(Integer.valueOf(17), t.arConfidence);
        assertTrue(t.arAccurate);
        assertEquals("97DBEB9F", t.testCrc);
        assertEquals("97DBEB9F", t.copyCrc);
        assertEquals(88.0, t.peakPercent, 1e-9);
        assertEquals("EAC's own quality line (Václav 12/15: 'along with the percentage')", 100.0, t.qualityPercent, 1e-9);
        assertTrue(t.copyOk);
        assertFalse(t.suspicious);
        assertEquals(Integer.valueOf(424), t.ctdbMatched);
        assertEquals(Integer.valueOf(451), t.ctdbTotal);
    }

    @Test public void parsesTrack14() throws Exception {
        RipLog.Track t = track(EacLog.parse(text()), 14);
        assertEquals("14 - Autumn Leaves", t.fileBase);
        assertEquals(Integer.valueOf(14), t.arConfidence);
        assertEquals("76E5A63D", t.copyCrc);
        assertEquals(Integer.valueOf(407), t.ctdbMatched);
    }

    @Test public void summary() throws Exception {
        RipLog.Disc d = EacLog.parse(text());
        assertTrue(d.allAccurate);
        assertTrue(d.noErrors);
        assertEquals("All tracks accurately ripped · No errors occurred", d.summary);
    }

    /** EL2 (12/16, Václav's Czech logs): a log in another language is read from its structure (was: ignored in v1). */
    @Test public void nonEnglishReadByStructure() throws Exception {
        RipLog.Disc d = EacLog.parse(text().replace("EAC extraction logfile from", "EAC Auslese-Logdatei vom"));
        assertNotNull(d);
        assertFalse(d.english);
        assertEquals(14, d.tracks.size());
        assertEquals("15 Dec 2026", d.when);
        assertFalse("AccurateRip is only understood in English", track(d, 1).arAccurate);
        assertEquals(Integer.valueOf(424), track(d, 1).ctdbMatched);
    }

    @Test public void englishFlagged() throws Exception {
        assertTrue(EacLog.parse(text()).english);
        assertFalse(EacLog.parse(text()).range);
    }

    @Test public void notEacIgnored() {
        assertNull(EacLog.parse("hello\nworld\n"));
        assertNull(EacLog.parse(""));
        assertNull(EacLog.parse(null));
    }

    @Test public void testCopyMismatchIsSuspicious() throws Exception {
        RipLog.Disc d = EacLog.parse(text().replace("Copy CRC 133A2BF4", "Copy CRC 00000000"));
        assertTrue(track(d, 3).suspicious);
        assertFalse(track(d, 2).suspicious);
        assertFalse(d.noErrors);
    }

    @Test public void suspiciousPositionLine() throws Exception {
        String t = text().replace("     Peak level 88.3 %\n     Extraction speed 2.8 X\n     Track quality 99.9 %",
            "     Peak level 88.3 %\n     Suspicious position 0:02:20\n     Extraction speed 2.8 X\n     Track quality 99.9 %");
        assertNotEquals(text(), t);
        RipLog.Disc d = EacLog.parse(t);
        assertTrue(track(d, 5).suspicious);
        assertFalse(d.noErrors);
    }

    @Test public void missingCopyOk() throws Exception {
        String t = text().replace("Accurately ripped (confidence 17)  [4AD07250]  (AR v2)\n     Copy OK",
            "Accurately ripped (confidence 17)  [4AD07250]  (AR v2)");
        assertNotEquals(text(), t);
        RipLog.Track t2 = track(EacLog.parse(t), 2);
        assertFalse(t2.copyOk);
        assertTrue(t2.suspicious);
    }

    /** A track with no AccurateRip match keeps the line as EAC wrote it. */
    @Test public void otherAccurateRipLineKeptRaw() throws Exception {
        RipLog.Track t = track(EacLog.parse(text().replace("Accurately ripped (confidence 16)  [3A956A7D]  (AR v2)",
            "Track not present in AccurateRip database")), 12);
        assertFalse(t.arAccurate);
        assertNull(t.arConfidence);
        assertEquals("Track not present in AccurateRip database", t.arLine);
    }
}
