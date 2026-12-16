package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

/** EL1: a log is used only for the files it names, all of which must be in the folder. */
public class RipLogFindTest {
    @Rule public TemporaryFolder tmp = new TemporaryFolder();

    static final String[] EAC_NAMES = {"01 - Move", "02 - Godchild", "03 - Budo", "04 - Dear Old Stockholm", "05 - Donna",
        "06 - Yesterdays", "07 - Tempus Fugit", "08 - Enigma", "09 - C.T.A.", "10 - Well You Needn't",
        "11 - It Never Entered My Mind", "12 - Weirdo", "13 - Somethin' Else", "14 - Autumn Leaves"};
    static final String[] A6_NAMES = {"01 Move", "02 Godchild", "03 Budo", "04 Dear Old Stockholm", "05 Donna",
        "06 Yesterdays", "07 Tempus Fugit", "08 Enigma", "09 C.T.A.", "10 Well You Needn’t",
        "11 It Never Entered My Mind", "12 Weirdo", "13 Somethin’ Else", "14 Autumn Leaves"};

    File dir() throws Exception { return tmp.newFolder("album"); }

    static void touch(File dir, String name) throws Exception { assertTrue(new File(dir, name).createNewFile()); }

    static void write(File f, byte[] b) throws Exception { try (FileOutputStream o = new FileOutputStream(f)) { o.write(b); } }

    static void eac(File dir) throws Exception {
        for (String n : EAC_NAMES) touch(dir, n + ".flac");
        write(new File(dir, "Miles Davis - The Best of Miles Davis- The Capitol,Blue Note Years.log"), EacLogTest.bytes("/riplogs/eac-miles-davis.log"));
    }

    static void a6(File dir, boolean straightApostrophes) throws Exception {
        for (String n : A6_NAMES) touch(dir, (straightApostrophes ? n.replace('’', '\'') : n) + ".flac");
        write(new File(dir, "Miles Davis - The Best of Miles Davis_ The Capitol_Blue Note Years report.txt"),
            EacLogTest.bytes("/riplogs/eversolo-miles-davis-report.txt"));
    }

    @Test public void findsEacLogForItsFile() throws Exception {
        File d = dir();
        eac(d);
        RipLog.Match m = RipLog.find(d, "01 - Move.flac");
        assertNotNull(m);
        assertEquals(RipLog.Source.EAC, m.disc.source);
        assertEquals(1, m.track.number);
        assertEquals("Miles Davis - The Best of Miles Davis- The Capitol,Blue Note Years.log", m.disc.logName);
        assertEquals(14, RipLog.find(d, "14 - Autumn Leaves.flac").track.number);
    }

    /** Michael 12/15 is putting his EAC rip next to the A6 rip: each file gets its own log, never the other one. */
    @Test public void sideBySide() throws Exception {
        File d = dir();
        eac(d);
        a6(d, false);
        assertEquals(RipLog.Source.EAC, RipLog.find(d, "01 - Move.flac").disc.source);
        assertEquals(RipLog.Source.EVERSOLO, RipLog.find(d, "01 Move.flac").disc.source);
        assertEquals(10, RipLog.find(d, "10 Well You Needn’t.flac").track.number);
    }

    @Test public void staleLogIgnored() throws Exception {
        File d = dir();
        eac(d);
        assertTrue(new File(d, "07 - Tempus Fugit.flac").delete());
        assertNull(RipLog.find(d, "01 - Move.flac"));
    }

    @Test public void apostrophesMatch() throws Exception {
        File d = dir();
        a6(d, true);
        RipLog.Match m = RipLog.find(d, "10 Well You Needn't.flac");
        assertNotNull(m);
        assertEquals(10, m.track.number);
    }

    @Test public void otherLogsSkipped() throws Exception {
        File d = dir();
        eac(d);
        write(new File(d, "rip.log"), new byte[2 * 1024 * 1024]);
        write(new File(d, "cue.log"), "hello".getBytes(StandardCharsets.UTF_8));
        assertEquals(1, RipLog.find(d, "01 - Move.flac").track.number);
    }

    @Test public void fileNotInAnyLog() throws Exception {
        File d = dir();
        eac(d);
        touch(d, "15 - Bonus.flac");
        assertNull(RipLog.find(d, "15 - Bonus.flac"));
    }

    /** Per-folder cache (Michael 12/15): one scan, then every track of the album matches from memory. */
    @Test public void folderScannedOnce() throws Exception {
        File d = dir();
        eac(d);
        RipLog.Folder f = RipLog.scan(d);
        for (File x : d.listFiles()) if (x.getName().endsWith(".log")) assertTrue(x.delete());   // gone from disk
        for (int i = 0; i < EAC_NAMES.length; i++) assertEquals(i + 1, f.match(EAC_NAMES[i] + ".flac").track.number);
        assertEquals("Miles Davis - The Best of Miles Davis- The Capitol,Blue Note Years.log", f.match("01 - Move.flac").disc.logName);
        assertNull(f.match("99 - Not here.flac"));
    }

    // ---- EL2 (12/16): a whole-disc rip's log belongs to the one file it names (an image + .cue album)

    @Test public void rangeLogMatchesItsDiscFile() throws Exception {
        File d = dir();
        touch(d, "Test Artist - Test Album.flac");
        touch(d, "Test Artist - Test Album.cue");
        write(new File(d, "Test Artist - Test Album.log"), EacLogTest.bytes("/riplogs/eac-range-cz.log"));
        RipLog.Match m = RipLog.find(d, "Test Artist - Test Album.flac");
        assertNotNull(m);
        assertTrue(m.disc.range);
        assertEquals(0, m.track.number);
    }

    /** Split into tracks after a whole-disc rip: the log names no track file, so nothing is claimed (safe). */
    @Test public void rangeLogNeverClaimsSplitTracks() throws Exception {
        File d = dir();
        for (int i = 1; i <= 5; i++) touch(d, "0" + i + " Song.flac");
        write(new File(d, "Test Artist - Test Album.log"), EacLogTest.bytes("/riplogs/eac-range-cz.log"));
        assertNull(RipLog.find(d, "01 Song.flac"));
    }

    @Test public void noLogOrNoFolder() throws Exception {
        assertNull(RipLog.find(dir(), "01 - Move.flac"));
        assertNull(RipLog.find(new File(tmp.getRoot(), "missing"), "01 - Move.flac"));
        assertNull(RipLog.find(null, "01 - Move.flac"));
    }
}
