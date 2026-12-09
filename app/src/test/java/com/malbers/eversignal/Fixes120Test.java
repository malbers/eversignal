package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** 1.0.20-beta.1 small fixes: B1 DST row label, B3 crash-report fallback note. */
public class Fixes120Test {

    // B1 (Václav H., Era "The Mass", DST64): a DST file's row says so, a real failure keeps "can't read".
    @Test public void dstReasonGivesDstRowLabel() {
        assertEquals("DST not supported", DrScan.rowLabel("DST-compressed SACD can't be measured yet"));
        assertEquals("DST not supported", DrScan.rowLabel("DST-compressed DSD can't be measured yet"));
    }

    @Test public void otherReasonsKeepCantRead() {
        assertEquals("can't read", DrScan.rowLabel("Couldn't read this SACD track"));
        assertEquals("can't read", DrScan.rowLabel(null));
    }

    @Test public void rowsCarryOneLabelPerFailedFile() {
        DrScan.Album a = new DrScan.Album("/x");
        a.failedNames.add("01 - Kyrie.iso#1");
        a.failedLabel.put("01 - Kyrie.iso#1", "DST not supported");
        a.failedNames.add("02 - Broken.flac");   // no label recorded: a plain read failure
        DrScan.Album.Rows r = a.rows();
        List<String> l = r.failedLabels;
        assertEquals(2, l.size());
        assertEquals("DST not supported", l.get(0));
        assertEquals("can't read", l.get(1));
    }

    // B3 (Michael's 12/08 crash report landed in plain Download): a fallback says why.
    @Test public void fallbackNoteNamesTheError() {
        String n = CrashLog.fallbackNote(new java.io.FileNotFoundException("ENOENT (No such file or directory)"));
        assertTrue(n.contains("Download/EverSignal failed"));
        assertTrue(n.contains("FileNotFoundException: ENOENT"));
    }

    @Test public void fallbackNoteNeverThrows() {
        assertTrue(CrashLog.fallbackNote(null).contains("unknown"));
        assertTrue(CrashLog.fallbackNote(new RuntimeException()).contains("RuntimeException"));
    }
}
