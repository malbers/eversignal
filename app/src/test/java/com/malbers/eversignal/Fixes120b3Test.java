package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20-beta.3: E1 a missed meter reading is not silence (Rich P.'s A8 dips). */
public class Fixes120b3Test {

    private static final String K = "track";

    private static int[] spec(int v) {
        int[] s = new int[20];
        java.util.Arrays.fill(s, v);
        return s;
    }

    // E1: one poll that comes back empty (error, timeout, available:false) used to drop the bars to the floor until the
    // next reading, which drew a 2-4 dB dip on a steady tone. It is "no new reading" now: the bars stay where they were.
    @Test public void oneMissedReadingKeepsTheBars() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        m.frame(0);
        m.update(40, K, false, null, null, null);   // the miss
        m.frame(60);
        assertEquals(80, m.barL());
        assertEquals(80, m.shownBarL());
        assertEquals(80, m.shownBarR());
        assertEquals(40, m.shownSpec(5));
        m.update(80, K, false, 80, 80, spec(40));
        m.frame(100);
        assertEquals(80, m.shownBarL());
    }

    @Test public void threeMissesInARowStillKeepTheBars() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        for (int i = 1; i <= MeterState.MISS_GRACE; i++) m.update(i * 40, K, false, null, null, null);
        assertEquals(80, m.barL());
        assertEquals(40, m.spec()[5]);
    }

    // a player that really stops sending goes dark after the grace, about 150 ms
    @Test public void moreMissesThanTheGraceGoDark() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        for (int i = 1; i <= MeterState.MISS_GRACE + 1; i++) m.update(i * 40, K, false, null, null, null);
        assertEquals(MeterState.OFF, m.barL());
        assertEquals(MeterState.OFF, m.barR());
        assertEquals(0, m.spec()[5]);
    }

    // a good reading starts the count over
    @Test public void aGoodReadingResetsTheMissCount() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        for (int round = 0; round < 3; round++) {
            for (int i = 0; i < MeterState.MISS_GRACE; i++) m.update(1, K, false, null, null, null);
            m.update(2, K, false, 80, 80, spec(40));
        }
        m.update(3, K, false, null, null, null);
        assertEquals(80, m.barL());
    }

    // pause still empties the meter at once (1.0.19-beta.10 rule), no grace
    @Test public void pauseStillGoesDarkAtOnce() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        m.update(40, K, true, null, null, null);
        assertEquals(MeterState.OFF, m.barL());
        assertEquals(0, m.spec()[5]);
    }

    // the spectrum has its own count: a level reading with no spectrum keeps the last spectrum, and vice versa
    @Test public void spectrumMissIsCountedOnItsOwn() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        m.update(40, K, false, 90, 90, null);
        assertEquals(90, m.barL());
        assertEquals(40, m.spec()[5]);
        m.update(80, K, false, null, null, spec(30));
        assertEquals(90, m.barL());
        assertEquals(30, m.spec()[5]);
    }

    // ---------------------------------------------------------------- D1 why DSD leaves as PCM over HDMI (Pierre C.)
    // Measured on the Gen 1, 2026-12-10, DSD64 playing, HDMI DSD audio = Auto: cable out or monitor in standby =
    // isConnect false, format ""; monitor on = isConnect true, format "2ch,PCM 24bit". PCM 44.1k out every time.

    private static java.util.List<String[]> hdmiSettings(String dsdAudio) {
        java.util.List<String[]> l = new java.util.ArrayList<>();
        l.add(new String[]{"PCM audio", "Auto"});
        l.add(new String[]{"DSD audio", dsdAudio});
        l.add(new String[]{"SACD preferred area", "Multichannel"});
        return l;
    }

    @Test public void nothingAnsweringOnHdmi() {
        assertEquals(Track.PcmWhy.NOT_CONNECTED, Track.pcmWhy(true, "PCM", "HDMI", false, null, hdmiSettings("Auto")));
        assertEquals("HDMI: no DSD", Track.pcmTag(Track.PcmWhy.NOT_CONNECTED));
    }

    @Test public void hdmiDeviceWithoutDsd() {
        assertEquals(Track.PcmWhy.NO_DSD, Track.pcmWhy(true, "PCM", "HDMI", true, "2ch · PCM 24bit", hdmiSettings("Auto")));
        assertEquals("HDMI: no DSD", Track.pcmTag(Track.PcmWhy.NO_DSD));
    }

    // the user's own setting is the reason, whatever is connected (wording = the player's setting name)
    @Test public void dsdAudioSetToPcm() {
        assertEquals(Track.PcmWhy.SETTING_PCM, Track.pcmWhy(true, "PCM", "HDMI", true, "2ch · PCM 24bit · DSD", hdmiSettings("PCM")));
        assertEquals("DSD audio: PCM", Track.pcmTag(Track.PcmWhy.SETTING_PCM));
    }

    // no reason the player reports = no tag, never a guess (e.g. a DSD-capable device that still gets PCM)
    @Test public void noReportedReasonNoTag() {
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, "PCM", "HDMI", true, "2ch · PCM 24bit · DSD", hdmiSettings("Auto")));
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, "PCM", "HDMI", null, null, null));
        assertEquals("", Track.pcmTag(Track.PcmWhy.NONE));
    }

    // only DSD leaving as PCM, only over HDMI
    @Test public void onlyDsdToPcmOverHdmi() {
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(false, "PCM", "HDMI", false, null, hdmiSettings("Auto")));   // PCM file
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, "DSD 64", "HDMI", false, null, hdmiSettings("Auto")));   // native
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, "PCM", "USB", false, null, hdmiSettings("PCM")));   // USB DAC
        assertEquals(Track.PcmWhy.NONE, Track.pcmWhy(true, null, "HDMI", false, null, null));   // output not known yet
    }

    // the tag explains, never changes the verdict, and only shows under DSD → PCM
    @Test public void tagOnlyUnderDsdToPcmAndVerdictUnchanged() {
        Track t = new Track();
        t.ownPlayer = true; t.dsd = true; t.rateHz = 2822400.0; t.outCodec = "PCM"; t.outRateHz = 44100.0;
        t.ifaceRaw = "HDMI"; t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        assertEquals(Track.Badge.DSD_TO_PCM, t.badge);
        t.pcmWhy = Track.PcmWhy.NOT_CONNECTED;
        t.computeBadge(true);
        assertEquals(Track.Badge.DSD_TO_PCM, t.badge);
        assertEquals("HDMI: no DSD", t.outputNote());
        t.badge = Track.Badge.CHECKING;
        assertEquals("", t.outputNote());
    }

    @Test public void panelSaysWhy() {
        Track t = new Track();
        t.ownPlayer = true; t.dsd = true; t.rateHz = 2822400.0; t.outCodec = "PCM"; t.outRateHz = 44100.0;
        t.ifaceRaw = "HDMI"; t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        t.pcmWhy = Track.PcmWhy.NOT_CONNECTED;
        String all = String.join("\n", BadgeInfo.lines(t));
        assertTrue(all, all.contains("nothing is answering on HDMI"));
        assertTrue(all, all.contains("Turn the HDMI device on before you play"));
        t.pcmWhy = Track.PcmWhy.NO_DSD;
        t.pcmFormats = "2ch · PCM 24bit";
        all = String.join("\n", BadgeInfo.lines(t));
        assertTrue(all, all.contains("reports it takes 2ch · PCM 24bit, no DSD"));
        t.pcmWhy = Track.PcmWhy.SETTING_PCM;
        all = String.join("\n", BadgeInfo.lines(t));
        assertTrue(all, all.contains("DSD audio setting is PCM"));
        t.pcmWhy = Track.PcmWhy.NONE;
        all = String.join("\n", BadgeInfo.lines(t));
        org.junit.Assert.assertFalse(all, all.contains("Why:"));
    }

    // ---------------------------------------------------------------- beta.3-2 device-test queue (Michael, 12/10)

    private static Track dsdToPcmOverHdmi(Track.PcmWhy why) {
        Track t = new Track();
        t.ownPlayer = true; t.dsd = true; t.rateHz = 2822400.0; t.outCodec = "PCM"; t.outRateHz = 44100.0;
        t.ifaceRaw = "HDMI"; t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        t.pcmWhy = why;
        return t;
    }

    // B1 (Michael: "IT really isn't clear there"): the Why line sits right under the title, marked so it draws in amber
    @Test public void whyLineIsSecondAndMarked() {
        for (Track.PcmWhy w : new Track.PcmWhy[]{Track.PcmWhy.NOT_CONNECTED, Track.PcmWhy.NO_DSD, Track.PcmWhy.SETTING_PCM}) {
            java.util.List<String> l = BadgeInfo.lines(dsdToPcmOverHdmi(w));
            assertTrue(w + ": " + l.get(1), l.get(1).startsWith(BadgeInfo.WHY));
            assertTrue(BadgeInfo.isWhy(l.get(1)));
        }
        org.junit.Assert.assertFalse(BadgeInfo.isWhy("DSD64 in → PCM 44.1k out"));
    }

    // B2 (Michael: two "Tap anywhere to close"): the view adds the line, so BadgeInfo never does
    @Test public void badgePanelHasNoCloseLineOfItsOwn() {
        for (Track.PcmWhy w : Track.PcmWhy.values()) {
            for (String s : BadgeInfo.lines(dsdToPcmOverHdmi(w))) org.junit.Assert.assertNotEquals(ScreenView.TAP_TO_CLOSE, s);
        }
        Track t = new Track();   // any other badge: no verdict yet
        for (String s : BadgeInfo.lines(t)) org.junit.Assert.assertNotEquals(ScreenView.TAP_TO_CLOSE, s);
    }

    // B3 (Michael: "add scrolling in case it grows, but so you can see things"): a panel taller than the screen scrolls
    @Test public void tallPanelScrollsShortOneDoesNot() {
        assertEquals(0f, ScreenView.infoScrollMax(300, 464), 0.001);
        assertEquals(136f, ScreenView.infoScrollMax(600, 464), 0.001);
        assertEquals(0f, ScreenView.clampScroll(-20, 136), 0.001);
        assertEquals(136f, ScreenView.clampScroll(500, 136), 0.001);
        assertEquals(50f, ScreenView.clampScroll(50, 136), 0.001);
    }

    // B4 (Jos V., A10: a swipe went the opposite way): a swipe whose touch-down never arrived is ignored, and a
    // cancelled touch starts over
    @Test public void swipeWithoutItsDownIsIgnored() {
        SwipeGate g = new SwipeGate();
        org.junit.Assert.assertFalse(g.up());   // up with no down: ignore
        g.down();
        assertTrue(g.moving());
        assertTrue(g.up());
        org.junit.Assert.assertFalse(g.up());   // the same down never counts twice
        org.junit.Assert.assertFalse(g.moving());
        g.down();
        g.cancel();
        org.junit.Assert.assertFalse(g.moving());
        org.junit.Assert.assertFalse(g.up());
    }

    // ---------------------------------------------------------------- beta.3-3: format on the DR page (Michael, 12/10)

    @Test public void formatLabelFromTheFile() {
        assertEquals("FLAC", DrScan.formatLabel("01 Chord Left.flac", null));
        assertEquals("WAV", DrScan.formatLabel("a.WAV", null));
        assertEquals("AIFF", DrScan.formatLabel("a.aif", null));
        assertEquals("ALAC", DrScan.formatLabel("a.m4a", "alac"));
        assertEquals("AAC", DrScan.formatLabel("a.m4a", "mp4a"));
        assertEquals("M4A", DrScan.formatLabel("a.m4a", null));   // couldn't tell: say the container, never guess
        assertEquals("MP3", DrScan.formatLabel("a.mp3", null));
        assertEquals("DSF", DrScan.formatLabel("a.dsf", null));
        assertEquals("SACD ISO", DrScan.formatLabel("/x/Dire Straits.iso#2", null));
        assertEquals(null, DrScan.formatLabel(null, null));
    }

    @Test public void albumFormatsOneTwoOrMixed() {
        assertEquals("FLAC", DrScan.formatsLabel(java.util.Arrays.asList("FLAC", "FLAC", "FLAC")));
        assertEquals("FLAC + WAV", DrScan.formatsLabel(java.util.Arrays.asList("FLAC", "WAV", "FLAC")));
        assertEquals("mixed", DrScan.formatsLabel(java.util.Arrays.asList("FLAC", "WAV", "MP3")));
        assertEquals(null, DrScan.formatsLabel(java.util.Collections.emptyList()));
    }

    @Test public void clockReadsMinutesAndSeconds() {
        assertEquals("0:04", ScreenView.clock(4_200));
        assertEquals("1:05", ScreenView.clock(65_000));
        assertEquals("0:00", ScreenView.clock(-5));
    }

    @Test public void trackRowShowsFormatAndMeasuringDetail() {
        DrScan.Item it = new DrScan.Item("x", 10.2, -1.0, -14.6);
        assertEquals("FLAC · DR10   peak -1.0 dB · rms -14.6 dB", ScreenView.trackDrLabel(false, it, null, null, "FLAC", null, 0, 0));
        assertEquals("DR10   peak -1.0 dB · rms -14.6 dB", ScreenView.trackDrLabel(false, it, null, null, null, null, 0, 0));
        assertEquals("measuring FLAC · 0:04…", ScreenView.trackDrLabel(true, null, null, null, "FLAC", null, 1000, 5000));
        assertEquals("measuring DSF (DSD64), converting DSD · 0:18…", ScreenView.trackDrLabel(true, null, null, null, "DSF", "DSD64", 0, 18_000));
        assertEquals("measuring 0:02…", ScreenView.trackDrLabel(true, null, null, null, null, null, 0, 2_000));
    }

    @Test public void albumRowShowsFormatAndMeasuringDetail() {
        DrScan.Album a = new DrScan.Album("/x");
        a.total = 22; a.done = 2; a.running = true; a.formats = "FLAC"; a.startedAt = 1_000;
        assertEquals("measuring 3 of 22 · FLAC · 0:41…", ScreenView.albumDrLabel(a, 42_000));
        a.running = false; a.done = 22;
        for (int i = 0; i < 22; i++) a.items.add(new DrScan.Item("t" + i, 8.0, -1.0, -10.0));
        assertEquals("FLAC · DR8   (22 tracks)", ScreenView.albumDrLabel(a, 0));
        a.formats = null;
        assertEquals("DR8   (22 tracks)", ScreenView.albumDrLabel(a, 0));
        assertEquals("not measured", ScreenView.albumDrLabel(null, 0));
    }

    // M6 (Michael 12/10: "ONLY on swipe add an open AddMyCoverArt as last screen", "not show that on auto-rotate"):
    // an album with 2+ pictures gets a quiet Open card past its last picture, only when AddMyCoverArt is installed
    @Test public void openCardOnlyOnAManualSwipePastTheEnds() {
        assertTrue(ScreenView.openCardStep(5, 4, 1, true, true, false, false));    // forward past the last
        assertTrue(ScreenView.openCardStep(5, 0, -1, true, true, false, false));   // back past the first
        org.junit.Assert.assertFalse(ScreenView.openCardStep(5, 2, 1, true, true, false, false));   // mid-album
        org.junit.Assert.assertFalse(ScreenView.openCardStep(5, 4, 1, true, false, false, false));  // not installed
        org.junit.Assert.assertFalse(ScreenView.openCardStep(1, 0, 1, true, true, false, false));   // one picture: the 1.0.20 promo
        org.junit.Assert.assertFalse(ScreenView.openCardStep(5, 4, 1, false, true, false, false));  // not a local folder
        org.junit.Assert.assertFalse(ScreenView.openCardStep(5, 4, 1, true, true, true, false));    // lyrics up
        org.junit.Assert.assertFalse(ScreenView.openCardStep(5, 4, 1, true, true, false, true));    // zoomed
    }

    // ISO titles from the disc itself (Michael 12/10: Dire Straits ISO listed "Track 1, Track 2…" because the queue held
    // only the playing track). Layout: "SACDTTxt", then one big-endian offset per track; at each offset a count, 3 pad
    // bytes, then items {type, 1 byte, text, 0x00 …}; type 1 = title.
    private static byte[] ttxt(String[][] perTrack) {
        byte[] b = new byte[2048];
        System.arraycopy("SACDTTxt".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1), 0, b, 0, 8);
        int pos = 8 + 2 * perTrack.length + 6;
        for (int i = 0; i < perTrack.length; i++) {
            b[8 + 2 * i] = (byte) (pos >> 8); b[9 + 2 * i] = (byte) pos;
            String[] items = perTrack[i];   // pairs: type, text
            b[pos] = (byte) (items.length / 2);
            int p = pos + 4;
            for (int k = 0; k < items.length; k += 2) {
                b[p++] = (byte) Integer.parseInt(items[k]); b[p++] = 0x20;
                byte[] t = items[k + 1].getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
                System.arraycopy(t, 0, b, p, t.length); p += t.length;
                p += 2;   // terminator + padding
            }
            pos = p + 2;
        }
        return b;
    }

    @Test public void isoTitlesFromTheDiscText() {
        byte[] b = ttxt(new String[][]{
            {"1", "Down to the Waterline", "2", "Dire Straits"},
            {"2", "Dire Straits", "1", "Water of Love"},   // title not first
            {"2", "Dire Straits"}});                         // no title
        java.util.List<String> t = SacdIso.trackTitles(b, 3);
        assertEquals("Down to the Waterline", t.get(0));
        assertEquals("Water of Love", t.get(1));
        assertEquals(null, t.get(2));
        assertTrue(SacdIso.trackTitles(new byte[100], 3).isEmpty());   // not a text sector: no titles, no crash
    }

    // the player's queue wins (what its own screen shows); the disc text fills the rest; else "Track n"
    @Test public void isoTrackNameUsesQueueThenDiscThenNumber() {
        java.io.File iso = new java.io.File("/x/Dire Straits.iso");
        DrScan.discTitles(iso.getPath(), java.util.Arrays.asList("Down to the Waterline", "Water of Love", null, "Six Blade Knife"));
        DrScan.isoTitle(iso.getPath(), 4, "Six Blade Knife (queue)");
        assertEquals("01 Down to the Waterline", DrScan.nameOf(DrScan.isoTrackFile(iso, 1)));
        assertEquals("03 Track 3", DrScan.nameOf(DrScan.isoTrackFile(iso, 3)));
        assertEquals("04 Six Blade Knife (queue)", DrScan.nameOf(DrScan.isoTrackFile(iso, 4)));
        assertEquals("09 Track 9", DrScan.nameOf(DrScan.isoTrackFile(iso, 9)));
    }

    // ---------------------------------------------------------------- Q5 hang watchdog (Jos V.'s A10 Detail hang)

    // the main thread answers in time: never stuck, one ping out at a time
    @Test public void answeredPingsAreNeverStuck() {
        HangWatch w = new HangWatch();
        assertTrue(w.shouldPing(0));
        org.junit.Assert.assertFalse(w.shouldPing(500));   // still out: no second ping
        org.junit.Assert.assertFalse(w.stuck(500));
        w.answered();
        assertTrue(w.shouldPing(1000));
        org.junit.Assert.assertFalse(w.stuck(3500));       // 2.5 s since this ping
    }

    @Test public void unansweredForThreeSecondsIsStuckOnce() {
        HangWatch w = new HangWatch();
        w.shouldPing(0);
        org.junit.Assert.assertFalse(w.stuck(HangWatch.STUCK_MS - 1));
        assertTrue(w.stuck(HangWatch.STUCK_MS));
        org.junit.Assert.assertFalse(w.stuck(HangWatch.STUCK_MS + 5000));   // one report per hang
        assertEquals(HangWatch.STUCK_MS + 5000, w.stuckFor(HangWatch.STUCK_MS + 5000));
    }

    @Test public void aNewHangAfterRecoveryReportsAgain() {
        HangWatch w = new HangWatch();
        w.shouldPing(0);
        assertTrue(w.stuck(3000));
        w.answered();
        w.shouldPing(10_000);
        assertTrue(w.stuck(13_000));
    }

    // a stall that keeps coming back writes at most MAX_REPORTS files a session
    @Test public void reportsAreCappedPerSession() {
        HangWatch w = new HangWatch();
        int n = 0;
        for (int i = 0; i < 10; i++) {
            long t = i * 10_000L;
            w.shouldPing(t);
            if (w.stuck(t + 3000)) n++;
            w.answered();
        }
        assertEquals(HangWatch.MAX_REPORTS, n);
    }

    // the summary names the stuck line in EverSignal's own code, like a crash report
    @Test public void hangSummaryNamesWhereItIsStuck() {
        Throwable h = HangWatch.asThrowable(4200, new StackTraceElement[]{
            new StackTraceElement("android.graphics.Canvas", "drawText", "Canvas.java", 10),
            new StackTraceElement("com.malbers.eversignal.ScreenView", "trackPage", "ScreenView.java", 2168),
            new StackTraceElement("com.malbers.eversignal.ScreenView", "onDraw", "ScreenView.java", 500)});
        String s = CrashLog.summary(h, "detail p1 cols3");
        assertTrue(s, s.startsWith("Hang: the screen was stuck 4 s"));
        assertTrue(s, s.contains("at Canvas.drawText:10"));
        assertTrue(s, s.contains("ScreenView.trackPage:2168"));
        assertTrue(s, s.endsWith("detail p1 cols3"));
    }

    // Android's own "not responding" record: the main thread's first lines from the trace text
    @Test public void anrTraceGivesTheMainThreadsTopLines() {
        String trace = "----- pid 123 -----\n"
            + "\"Signal Catcher\" daemon prio=10 tid=7 Runnable\n  at x.y.Other.run(Other.java:1)\n\n"
            + "\"main\" prio=5 tid=1 Native\n"
            + "  | group=\"main\"\n"
            + "  at android.os.MessageQueue.nativePollOnce(Native method)\n"
            + "  at com.malbers.eversignal.ScreenView.onDraw(ScreenView.java:500)\n"
            + "  at android.view.View.draw(View.java:22)\n"
            + "  at android.view.View.draw2(View.java:23)\n\n"
            + "\"Poller\" prio=5 tid=9 Waiting\n  at java.lang.Thread.sleep(Native method)\n";
        assertEquals("MessageQueue.nativePollOnce | ScreenView.onDraw:500 | View.draw:22", HangWatch.anrMain(trace, 3));
        assertEquals(null, HangWatch.anrMain("no main thread here", 3));
    }

    // a real drop is a reading, so it still shows: nothing is held back that the player reported
    @Test public void aRealDropStillShows() {
        MeterState m = new MeterState();
        m.update(0, K, false, 80, 80, spec(40));
        m.update(40, K, false, 60, 60, spec(20));
        assertEquals(60, m.barL());
        assertEquals(20, m.spec()[5]);
        assertTrue(m.peakL() >= 80);
    }
}
