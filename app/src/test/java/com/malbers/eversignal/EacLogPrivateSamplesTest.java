package com.malbers.eversignal;

import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.nio.file.Files;
import org.junit.Test;

/**
 * EL2: owners' real logs, checked LOCALLY only. Owners' logs carry their drive, paths and album lists, so they never
 * go in this public repo. Point EVERSIGNAL_PRIVATE_RIPLOGS at a folder of real .log files to run it; otherwise it is
 * skipped. Every file must parse (no log ignored), with a drive, an app version and at least one copy CRC.
 */
public class EacLogPrivateSamplesTest {
    @Test public void everyRealLogParses() throws Exception {
        String dir = System.getenv("EVERSIGNAL_PRIVATE_RIPLOGS");
        assumeTrue("set EVERSIGNAL_PRIVATE_RIPLOGS to run", dir != null && new File(dir).isDirectory());
        File[] logs = new File(dir).listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".log"));
        assertNotNull(logs);
        assertTrue("no .log files in " + dir, logs.length > 0);
        int n = 0;
        for (File f : logs) {
            RipLog.Disc d = EacLog.parse(RipLog.decode(Files.readAllBytes(f.toPath())));
            assertNotNull(f.getName(), d);
            assertNotNull(f.getName() + " app", d.app);
            assertNotNull(f.getName() + " drive", d.drive);
            assertNotNull(f.getName() + " date", d.when);
            assertFalse(f.getName() + " tracks", d.tracks.isEmpty());
            for (RipLog.Track t : d.tracks) {
                assertNotNull(f.getName() + " track " + t.number + " file", t.fileBase);
                assertNotNull(f.getName() + " track " + t.number + " CRC", t.copyCrc);
            }
            if (d.range) assertTrue(f.getName() + " TOC", d.tocTracks > 0);
            RipLog.Match m = new RipLog.Match(d, d.tracks.get(0));
            StringBuilder shown = new StringBuilder(RipText.verdict(m));
            for (String[] r : RipText.rows(m)) shown.append(" | ").append(r[0]).append(": ").append(r[1]);
            System.out.println("EL2 private sample SHOWS: " + shown);
            System.out.println("EL2 private sample OK: " + (d.range ? "range" : d.tracks.size() + " tracks")
                + " · " + d.mode + " · " + (d.english ? "English" : "other language")
                + " · copyOk=" + d.tracks.get(0).copyOk + " · suspicious=" + d.tracks.get(0).suspicious);
            n++;
        }
        assertEquals(logs.length, n);
    }
}
