package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** 1.0.22-beta.2 (Michael 12/15, his design Settings v4a/v4b): Settings › More › My free apps. */
public class FreeAppsTest {

    @Test public void threeAppsEverEqFirst() {
        assertEquals(3, FreeApps.APPS.length);
        assertEquals("EverEQ", FreeApps.APPS[0].name);
        assertEquals("AddMyCoverArt", FreeApps.APPS[1].name);
        assertEquals("FixMyRips", FreeApps.APPS[2].name);
    }

    /** Michael's rule: each app's QR goes to its README, never the bare repo URL. */
    @Test public void everyAppLinksToItsReadme() {
        for (FreeApps.App a : FreeApps.APPS) {
            assertTrue(a.url, a.url.startsWith("https://github.com/malbers/"));
            assertTrue(a.url, a.url.endsWith("#readme"));
        }
        assertEquals("https://github.com/malbers/evereq#readme", FreeApps.APPS[0].url);
        assertEquals("https://github.com/malbers/addmycoverart#readme", FreeApps.APPS[1].url);
        assertEquals("https://github.com/malbers/fixmyrips#readme", FreeApps.APPS[2].url);
    }

    /** beta.2-2 (Michael: "have the first one selected too by default so it's a clear selector"). */
    @Test public void selectorStartsOnEverEqAndAlwaysHasOne() {
        assertEquals(0, FreeApps.FIRST);
        assertEquals(FreeApps.APPS[0].url, FreeApps.qrUrl(FreeApps.FIRST));
        assertEquals(FreeApps.APPS[1].url, FreeApps.qrUrl(1));
        assertEquals(FreeApps.APPS[0].url, FreeApps.qrUrl(-1));   // out of range: EverEQ, never crashes
        assertEquals(FreeApps.APPS[0].url, FreeApps.qrUrl(7));
        for (int i = 0; i < FreeApps.APPS.length; i++) assertFalse(FreeApps.qrUrl(i).contains("also-from-me"));
    }

    @Test public void captionUnderQrNamesTheApp() {
        assertEquals("Scan to open EverEQ on your phone, with install steps.", FreeApps.qrCaption(0));
        assertEquals("Scan to open FixMyRips on your phone, with install steps.", FreeApps.qrCaption(2));
        assertEquals("Tap an app for its own code.", FreeApps.HINT);
    }

    /** Michael-approved wording 12/15, captions rewritten during his device pass. */
    @Test public void approvedWording() {
        assertEquals("Free apps I made for the Eversolo", FreeApps.LABEL);
        assertEquals("Tunes your Eversolo to your headphones or your hearing test. New in beta: a tinnitus filter. Import and export EQs too, even across your network!",
            FreeApps.APPS[0].caption);
        assertEquals("Fills in missing covers on your rips, plus back covers, booklets and disc art from MusicBrainz and the Cover Art Archive.",
            FreeApps.APPS[1].caption);
        assertEquals("Fixes the broken tags and track numbers the Eversolo CD Ripper leaves, and adds real song titles and file names to discs it didn't recognise.",
            FreeApps.APPS[2].caption);
    }

    /** One-time What's new line, the last bullet of 1.0.23 before the holiday greeting that closes it (Michael 12/18). Never a pop-up or banner. */
    @Test public void whatsNewLineIsLastOf123() {
        String[] n = null;
        for (String[] x : ReleaseNotes.NOTES) if (x[0].equals("1.0.23")) n = x;
        assertNotNull(n);
        assertEquals("New free app from me: EverEQ! Your hearing test, turned into an EQ for your player. Find it in Settings › My free apps.",
            n[n.length - 2]);
        assertEquals("Happy Holidays to everyone! Thanks for your support and feedback.", n[n.length - 1]);
    }

    /** A sub-panel open (Feedback or My free apps) is one Back step, same as Feedback since 1.0.12-3. */
    @Test public void backClosesTheAppsPanelFirst() {
        assertEquals(BackStep.Step.CLOSE_FEEDBACK, BackStep.of(false, false, true, true, false));
    }
}
