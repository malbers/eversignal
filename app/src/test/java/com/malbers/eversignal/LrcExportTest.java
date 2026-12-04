package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.18-beta.2 (Pierre C. / Michael): Save lyrics writes to Download/EverSignal/Lyrics/<Artist - Album>/<song>.lrc. */
public class LrcExportTest {

    @Test public void localFileKeepsTheSongsOwnName() {
        assertEquals("01 Boogie Wonderland.lrc",
            LrcExport.fileName("/storage/FEFD-FF57/EverSoloMusic/EWF/I Am/01 Boogie Wonderland.flac", "Earth, Wind & Fire", "Boogie Wonderland"));
    }

    @Test public void streamUsesArtistAndTitle() {
        assertEquals("Eagles - Hotel California.lrc", LrcExport.fileName(null, "Eagles", "Hotel California"));
        assertEquals("Eagles - Hotel California.lrc", LrcExport.fileName("https://example.com/stream?id=1", "Eagles", "Hotel California"));
    }

    @Test public void unsafeCharactersBecomeUnderscores() {
        assertEquals("AC_DC - What_ Me Worry_.lrc", LrcExport.fileName(null, "AC/DC", "What? Me Worry*"));
    }

    @Test public void folderIsArtistAndAlbum() {
        assertEquals("Agnes Obel - Aventine", LrcExport.folder("Agnes Obel", "Aventine"));
        assertEquals("Agnes Obel", LrcExport.folder("Agnes Obel", null));
        assertEquals("Aventine", LrcExport.folder(null, "Aventine"));
        assertEquals("Unknown album", LrcExport.folder(null, "  "));
        assertEquals("AC_DC - Back in Black", LrcExport.folder("AC/DC", "Back in Black"));
    }

    @Test public void cachedTextGivesBackWhatWasFetched() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("lrcx").toFile();
        assertNull(LrcLib.cachedText(dir, "Eagles", "Hotel California"));
        String timed = "[00:01.00]On a dark desert highway\n[00:05.00]Cool wind in my hair\n";
        LrcLib.store(dir, "Eagles", "Hotel California", timed);
        assertEquals(timed, LrcLib.cachedText(dir, "Eagles", "Hotel California"));
        String plain = "Line one\nLine two\n";
        LrcLib.store(dir, "Agnes Obel", "Fivefold", plain);
        assertEquals(plain, LrcLib.cachedText(dir, "Agnes Obel", "Fivefold"));
    }

    @Test public void longNamesAreCut() {
        String t = new String(new char[300]).replace('\0', 'x');
        assertTrue(LrcExport.fileName(null, "A", t).length() <= 124);
        assertTrue(LrcExport.fileName(null, "A", t).endsWith(".lrc"));
        assertTrue(LrcExport.folder("A", t).length() <= 120);
    }
}
