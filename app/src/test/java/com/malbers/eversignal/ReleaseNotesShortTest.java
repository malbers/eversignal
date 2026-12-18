package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

/**
 * RN1, 1.0.22-beta.2-2 (Michael 12/15, on the update dialog): "ensure the headlines are bolded and let's keep the
 * details on this screen somewhat shorter… Bold the punch line at the beginning, let's do 2.5 sentences max";
 * "on the site readme, or read via phone we can be a bit more verbose!"
 */
public class ReleaseNotesShortTest {

    @Test public void headlineEndsAtFirstBang() {
        String b = "DMP-A10 level meter, read right! The A10 meters about 8 dB higher.";
        assertEquals("DMP-A10 level meter, read right!", b.substring(0, ReleaseNotes.headlineEnd(b)));
    }

    /** "?" then "!": the punch line is both sentences. */
    @Test public void questionThenBangBoldsBoth() {
        String b = "Why does DSD light HOT so often? Now the Level page tells you! The player meters DSD hot.";
        assertEquals("Why does DSD light HOT so often? Now the Level page tells you!", b.substring(0, ReleaseNotes.headlineEnd(b)));
    }

    @Test public void questionOnly() {
        String b = "Want lyrics? Tap the button. It just works.";
        assertEquals("Want lyrics?", b.substring(0, ReleaseNotes.headlineEnd(b)));
    }

    @Test public void noHeadlineNoBold() {
        assertEquals(0, ReleaseNotes.headlineEnd("Smaller fixes: DTS tracks show as Lossy; ISO DR says why."));
        assertEquals(0, ReleaseNotes.headlineEnd(ReleaseNotes.WHY_FILES_NOTE));
        assertEquals(0, ReleaseNotes.headlineEnd(null));
        // a "!" deep in a long plain line is not a headline
        assertEquals(0, ReleaseNotes.headlineEnd("Smaller fixes: the quality word in orange, the Eversolo's generic music-note picture counts as no cover, wow!"));
    }

    /** Every bullet the app shows from 1.0.22 on: at most the headline plus 2.5 sentences' worth (~3 sentence ends). */
    @Test public void shortBulletsStayShort() {
        int checked = 0;
        for (String[] n : ReleaseNotes.NOTES) {
            if (n[0].equals("1.0.21")) break;   // short bullets start at 1.0.22 (now part of 1.0.23)
            for (int i = 2; i < n.length; i++) {
                assertTrue(n[i], ReleaseNotes.headlineEnd(n[i]) > 0);
                assertTrue(n[i] + " is " + n[i].length(), n[i].length() <= 190);
                checked++;
            }
        }
        assertTrue(checked >= 4);
    }

    /** The release page keeps the fuller text, one long bullet per short one, same headline. */
    @Test public void longNotesMatchShortOnes() {
        for (String[] l : ReleaseNotes.LONG) {
            String[] s = null;
            for (String[] n : ReleaseNotes.NOTES) if (n[0].equals(l[0])) s = n;
            assertNotNull("no short notes for " + l[0], s);
            assertEquals(l[0], s.length - 2, l.length - 1);
            for (int i = 1; i < l.length; i++) {
                String sh = s[i + 1], lo = l[i];
                assertEquals(sh.substring(0, ReleaseNotes.headlineEnd(sh)), lo.substring(0, ReleaseNotes.headlineEnd(lo)));
                assertTrue(lo.length() >= sh.length());
            }
        }
        assertEquals("1.0.23", ReleaseNotes.LONG[0][0]);
        assertEquals(7, ReleaseNotes.pageBullets("1.0.23").length);   // 1.0.22 folded in (Michael 12/16); + Settings, version, greeting (12/18)
        assertTrue(ReleaseNotes.pageBullets("1.0.23")[3].contains("−45"));   // the A10 bullet
        String[] v121 = null;
        for (String[] n : ReleaseNotes.NOTES) if (n[0].equals("1.0.21")) v121 = n;
        assertEquals(v121.length - 2, ReleaseNotes.pageBullets("1.0.21").length);   // no LONG: same as the app
    }

    /** The update offer reads the (long) release page: on the player it shows headline + one sentence. */
    @Test public void offerTrimsLongBulletsToHeadlinePlusOneSentence() {
        String md = "**Beta.** Turn on **Beta updates**.\n\n"
            + "- **DMP-A10 level meter, read right!** The A10 reports levels on its own scale, about 8 dB higher than the A6, so its meter read too loud. EverSignal now reads it the A10's way. Thanks to Jos V. for the test run.\n"
            + "- **Why does DSD light HOT so often? Now the Level page tells you!** The player meters DSD about 6 dB hot. More words here.\n"
            + "- Smaller fixes: one; two. Three.\n";
        assertEquals(List.of(
            "• DMP-A10 level meter, read right! The A10 reports levels on its own scale, about 8 dB higher than the A6, so its meter read too loud.",
            "• Why does DSD light HOT so often? Now the Level page tells you! The player meters DSD about 6 dB hot.",
            "• Smaller fixes: one; two. Three."), ReleaseNotes.fromMarkdown(md));
    }

    @Test public void offerKeepsAShortBulletWhole() {
        assertEquals(List.of("• Big lyrics! Couch."), ReleaseNotes.fromMarkdown("- **Big lyrics!** Couch.\n"));
        assertEquals(List.of("• Thanks to Jos V. for this!"), ReleaseNotes.fromMarkdown("- Thanks to Jos V. for this!\n"));
    }
}
