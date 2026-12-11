package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** 1.0.20-beta.4: V1, the viewer crashed on a picture too big to draw (Michael's 16-bit In Rainbows cover, Gen 2). */
public class Fixes120b4Test {

    private static final long BUDGET = ArtLoader.MAX_DECODED_BYTES;

    private static long worstCase(int w, int h, int sample) { return (long) (w / sample) * (h / sample) * 8; }

    // The crash: 4000x4000 16-bit PNG, Gen 2 window 2160 wide. The old rule kept sample 1 (4000/2 = 2000 < 2160),
    // so it decoded at 128,000,000 bytes, over Android's ~100 MB draw limit.
    @Test public void inRainbowsCoverIsHalvedOnTheGen2() {
        int s = ArtLoader.sampleFor(4000, 4000, 2160, BUDGET);
        assertEquals(2, s);
        assertTrue(worstCase(4000, 4000, s) <= BUDGET);
        assertTrue(ArtLoader.drawable(worstCase(4000, 4000, s)));
    }

    @Test public void theCrashSizeIsNotDrawable() {
        assertFalse(ArtLoader.drawable(128_000_000L));
        assertTrue(ArtLoader.drawable(32_000_000L));
        assertFalse(ArtLoader.drawable(0));
    }

    // The dimension rule still holds for normal pictures: a 2850x1425 booklet scan at maxDim 2000 stays full size.
    @Test public void normalScansAreUnchanged() {
        assertEquals(1, ArtLoader.sampleFor(2850, 1425, 2000, BUDGET));
        assertEquals(1, ArtLoader.sampleFor(1425, 1425, 2160, BUDGET));
        assertEquals(1, ArtLoader.sampleFor(600, 600, 720, BUDGET));
    }

    // Booklet scans "can be 5000+ px": the old rule already halved these, the budget halves further when needed.
    @Test public void hugeScansFitTheBudget() {
        int[][] sizes = {{5000, 5000}, {8000, 6000}, {12000, 9000}, {20000, 20000}};
        for (int[] d : sizes) {
            int s = ArtLoader.sampleFor(d[0], d[1], 2160, BUDGET);
            assertTrue(d[0] + "x" + d[1], worstCase(d[0], d[1], s) <= BUDGET);
        }
    }

    // ---- Q5-B: the "not responding" summary carries Android's reason and the drawing thread (Jos V.'s A10)

    private static final String TRACE = "----- pid 123 -----\n"
        + "\"main\" prio=5 tid=1 Native\n"
        + "  | group=\"main\"\n"
        + "  native: #00 pc 000000000009c5a8  /apex/com.android.runtime/lib64/bionic/libc.so (__epoll_pwait+8) (BuildId: abc)\n"
        + "  at android.os.MessageQueue.nativePollOnce(Native method)\n"
        + "  at android.os.MessageQueue.next(MessageQueue.java:335)\n"
        + "  at android.os.Looper.loop(Looper.java:183)\n\n"
        + "\"RenderThread\" daemon prio=7 tid=14 Native\n"
        + "  | group=\"main\"\n"
        + "  native: #00 pc 000000000004f9fc  /apex/com.android.runtime/lib64/bionic/libc.so (syscall+28) (BuildId: def)\n"
        + "  native: #01 pc 00000000002a1b2c  /system/lib64/libhwui.so (android::uirenderer::renderthread::RenderThread::threadLoop()+520) (BuildId: x)\n"
        + "  native: #02 pc 0000000000012345  /vendor/lib64/egl/libGLESv2_mali.so\n\n";

    @Test public void renderThreadFramesAreReadIncludingNative() {
        assertEquals("syscall | RenderThread::threadLoop | libGLESv2_mali.so", HangWatch.anrThread(TRACE, "RenderThread", 4));
        assertEquals("syscall | RenderThread::threadLoop", HangWatch.anrThread(TRACE, "RenderThread", 2));
        assertEquals(null, HangWatch.anrThread(TRACE, "NoSuchThread", 3));
    }

    @Test public void mainThreadStillReadsAsBefore() {
        // the old helper keeps its job; a native frame on top now shows too
        assertEquals("__epoll_pwait | MessageQueue.nativePollOnce | MessageQueue.next:335", HangWatch.anrMain(TRACE, 3));
    }

    @Test public void summaryLeadsWithTheReasonAndFits() {
        String why = "Input dispatching timed out (8a4f com.malbers.eversignal/.MainActivity (server) is not responding. "
            + "Waited 5001ms for MotionEvent(deviceId=4, action=MOVE, x=900, y=500))";
        String s = HangWatch.anrSummary(why, TRACE, CrashLog.SUMMARY_MAX);
        assertTrue(s, s.startsWith("ANR: not responding | why: Input dispatching timed out"));
        assertTrue(s, s.contains(" | main: "));
        assertTrue(s, s.contains(" | RenderThread: syscall | RenderThread::threadLoop"));
        assertTrue(s.length() <= CrashLog.SUMMARY_MAX);
        assertEquals("ANR: not responding", HangWatch.anrSummary(null, null, CrashLog.SUMMARY_MAX));
    }

    @Test public void reasonIsOneLineAndCut() {
        assertEquals("a b", HangWatch.anrReason("  a\t b \nsecond line", 50));
        assertEquals("abcd…", HangWatch.anrReason("abcdefgh", 5));
        assertEquals(null, HangWatch.anrReason("   ", 5));
    }

    // ---- L1: plain lyrics beside the song

    @Test public void txtNameMatchesTheSong() {
        assertEquals("01 Song.txt", Lrc.txtNameFor("01 Song.flac"));
        assertEquals("a.b.txt", Lrc.txtNameFor("a.b.dsf"));
    }

    @Test public void txtBesideTheSongIsReadAndLrcWins() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("es-lyr").toFile();
        java.io.File song = new java.io.File(dir, "01 Song.flac");
        java.nio.file.Files.write(song.toPath(), new byte[] {1});
        assertEquals(null, ArtLoader.lyricsIn(dir, song.getName()));
        java.nio.file.Files.write(new java.io.File(dir, "01 SONG.txt").toPath(), "Line one\nLine two\n".getBytes("UTF-8"));
        Lrc l = ArtLoader.lyricsIn(dir, song.getName());
        assertTrue(l != null && !l.synced && l.lines.size() == 2);
        java.nio.file.Files.write(new java.io.File(dir, "01 Song.lrc").toPath(), "[00:01.00]Timed\n".getBytes("UTF-8"));
        l = ArtLoader.lyricsIn(dir, song.getName());
        assertTrue(l != null && l.synced && l.lines.get(0).text.equals("Timed"));
    }

    @Test public void timedFetchIsOfferedOnlyForTheOwnersUntimedFile() {
        assertTrue(ScreenView.offerTimedFetch(false, false, ScreenView.FETCH_READY));
        assertTrue(ScreenView.offerTimedFetch(false, false, ScreenView.FETCH_NO_TIMED));
        assertFalse(ScreenView.offerTimedFetch(true, false, ScreenView.FETCH_READY));    // timed: nothing to improve
        assertFalse(ScreenView.offerTimedFetch(false, true, ScreenView.FETCH_READY));    // already from LRCLIB
        assertFalse(ScreenView.offerTimedFetch(false, false, ScreenView.FETCH_NONE));    // no artist/title to ask with
    }

    // ---- A1-a: old installers in Download

    @Test public void onlyExactInstallerNamesCount() {
        assertEquals("1.0.20-beta.4-2", ApkCleanup.versionOf("EverSignal-1.0.20-beta.4-2.apk"));
        assertEquals("1.0.19", ApkCleanup.versionOf("eversignal-1.0.19.APK"));
        assertEquals(null, ApkCleanup.versionOf("EverSignal-1.0.21-beta.5 - Traductions LRC please.apk"));   // Pierre's own name: left alone
        assertEquals(null, ApkCleanup.versionOf("AddMyCoverArt-1.1.6.apk"));
        assertEquals(null, ApkCleanup.versionOf("EverSignal-meter-check-1kHz-minus10dB.wav"));
        assertEquals(null, ApkCleanup.versionOf("EverSignal"));
    }

    @Test public void aNewerInstallerIsNeverOffered() {
        assertTrue(ApkCleanup.isOld("EverSignal-1.0.19.apk", "1.0.20-beta.4"));
        assertTrue(ApkCleanup.isOld("EverSignal-1.0.20-beta.3.apk", "1.0.20-beta.4"));
        assertTrue(ApkCleanup.isOld("EverSignal-1.0.20-beta.4.apk", "1.0.20-beta.4"));   // this one is installed already
        assertFalse(ApkCleanup.isOld("EverSignal-1.0.20.apk", "1.0.20-beta.4"));        // an update not yet installed
        assertFalse(ApkCleanup.isOld("EverSignal-1.0.21-beta.1.apk", "1.0.20"));
    }

    @Test public void foldersAndOtherFilesAreSkipped() throws Exception {
        java.io.File dir = java.nio.file.Files.createTempDirectory("es-apk").toFile();
        for (String n : new String[] {"EverSignal-1.0.19.apk", "EverSignal-1.0.20-beta.1.apk", "EverSignal-1.0.21.apk", "song.flac"})
            java.nio.file.Files.write(new java.io.File(dir, n).toPath(), new byte[] {1, 2, 3});
        new java.io.File(dir, "EverSignal-1.0.18.apk").mkdir();   // a folder with an installer's name: never
        java.util.List<java.io.File> old = ApkCleanup.oldInstallers(dir.listFiles(), "1.0.20");
        assertEquals(2, old.size());
        assertEquals("EverSignal-1.0.19.apk", old.get(0).getName());
        assertEquals("EverSignal-1.0.20-beta.1.apk", old.get(1).getName());
    }

    @Test public void theConfirmNamesEveryFileAndTheTotal() {
        java.util.List<String> names = java.util.Arrays.asList("EverSignal-1.0.18.apk", "EverSignal-1.0.19.apk", "EverSignal-1.0.20-beta.1.apk");
        java.util.List<Long> sizes = java.util.Arrays.asList(600_000L, 630_000L, 640_000L);
        String m = ApkCleanup.message(names, sizes, 2);
        assertTrue(m, m.contains("EverSignal-1.0.18.apk  ·  0.6 MB"));
        assertTrue(m, m.contains("and 1 more"));
        assertTrue(m, m.contains("Total 1.9 MB in 3 files."));
        assertTrue(m, m.contains("Your music and other files are never touched."));
    }

    @Test public void copiedInstallersGetAnHonestNote() {
        assertEquals("1 old EverSignal installer was copied into Download another way, so EverSignal can't remove it. "
            + "Delete it in Files › Download if you like.", ApkCleanup.copiedNote(1, false));
        String m = ApkCleanup.copiedNote(5, true);
        assertTrue(m, m.startsWith("5 more old EverSignal installers were copied"));
        assertTrue(m, m.contains("can't remove them. Delete them in Files › Download"));
    }

    // ---- W1: "Read on phone" points at the public release page, also from a private test build

    @Test public void testBuildsPointAtTheirPublicRelease() {
        assertEquals("1.0.20-beta.4", ScreenView.releaseTag("1.0.20-beta.4-3"));
        assertEquals("1.0.20-beta.4", ScreenView.releaseTag("1.0.20-beta.4"));
        assertEquals("1.0.20", ScreenView.releaseTag("1.0.20"));
        assertEquals("https://github.com/malbers/eversignal/releases/tag/v1.0.20-beta.4", ScreenView.releaseUrl("1.0.20-beta.4-4"));
    }

    // ---- L2: minute ticks the song has passed are drawn dark

    @Test public void ticksBehindThePlayheadArePlayed() {
        long dur = 5 * 60_000L;
        assertTrue(ScreenView.tickPlayed(1, dur, 0.5f));    // 1:00 of 5:00, playhead at 2:30
        assertTrue(ScreenView.tickPlayed(2, dur, 0.5f));
        assertFalse(ScreenView.tickPlayed(3, dur, 0.5f));
        assertFalse(ScreenView.tickPlayed(1, dur, 0f));
        assertFalse(ScreenView.tickPlayed(1, 0, 1f));
    }
}
