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

    /** Nothing tapped: the big QR is the README's "Also from me" list (no apps page yet, Michael 12/15). */
    @Test public void defaultQrIsAlsoFromMe() {
        assertEquals("https://github.com/malbers/eversignal#also-from-me", FreeApps.ALL_URL);
        assertEquals(FreeApps.ALL_URL, FreeApps.qrUrl(-1));
        assertEquals(FreeApps.APPS[1].url, FreeApps.qrUrl(1));
        assertEquals(FreeApps.ALL_URL, FreeApps.qrUrl(7));   // out of range falls back, never crashes
    }

    /** Tap a tile to pick it, tap it again to go back to all of them. */
    @Test public void tapTogglesSelection() {
        assertEquals(0, FreeApps.tap(-1, 0));
        assertEquals(2, FreeApps.tap(0, 2));
        assertEquals(-1, FreeApps.tap(2, 2));
    }

    @Test public void captionUnderQrNamesTheApp() {
        assertEquals("Scan to see all of them on your phone.", FreeApps.qrCaption(-1));
        assertEquals("Scan to open EverEQ on your phone, with install steps.", FreeApps.qrCaption(0));
        assertEquals("Tap an app for its own code.", FreeApps.qrHint(-1));
        assertEquals("Tap EverEQ again for all of them.", FreeApps.qrHint(0));
    }

    /** Michael-approved wording 12/15. */
    @Test public void approvedWording() {
        assertEquals("Free apps I made for the Eversolo", FreeApps.LABEL);
        assertEquals("Turns your hearing test into an EQ made for your ears, and puts it on your player. Backs up and copies EQs too.",
            FreeApps.APPS[0].caption);
        assertEquals("Fills in missing covers on your rips, and finds back covers, booklets and disc art, right on the player.",
            FreeApps.APPS[1].caption);
        assertEquals("Fixes the broken tags and track numbers the Eversolo CD Ripper leaves, and tells you which discs to re-rip.",
            FreeApps.APPS[2].caption);
    }

    /** One-time What's new line, last bullet of 1.0.22 (Michael 12/15). Never a pop-up or banner. */
    @Test public void whatsNewLineIsLastOf122() {
        String[] n = ReleaseNotes.NOTES[0];
        assertEquals("1.0.22", n[0]);
        assertEquals("New free app from me: EverEQ! Your hearing test, turned into an EQ for your player. Find it in Settings › My free apps.",
            n[n.length - 1]);
    }

    /** A sub-panel open (Feedback or My free apps) is one Back step, same as Feedback since 1.0.12-3. */
    @Test public void backClosesTheAppsPanelFirst() {
        assertEquals(BackStep.Step.CLOSE_FEEDBACK, BackStep.of(false, false, true, true, false));
    }
}
