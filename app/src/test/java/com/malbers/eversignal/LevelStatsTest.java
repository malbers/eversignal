package com.malbers.eversignal;

import static org.junit.Assert.*;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

/**
 * 1.0.21 (R1, Rich P.'s "monitor mode"): the Level page's NUMBERS view. MEASURED only (Michael 2026-12-12, E1):
 * the beta.1-2 estimates (RMS / CREST / DR from the readings) read DR2 next to the file's DR13 on the device, because
 * the player's readings are a smoothed peak level, not the music, so they were dropped.
 */
public class LevelStatsTest {
    private static final int[] SPEC = new int[20];
    private static final LevelScale A6 = LevelScale.A6, A8 = LevelScale.A8;

    /** n readings 40 ms apart from t0, alternating a and b, both channels. Returns the next time. */
    private static long feed(LevelStats st, LevelScale s, long t0, int n, int a, int b) {
        for (int i = 0; i < n; i++) st.read(t0 + i * 40L, false, i % 2 == 0 ? a : b, i % 2 == 0 ? a : b, s);
        return t0 + n * 40L;
    }

    // ---------------------------------------------------------------- floor and scale

    @Test public void floorReadingShowsTheScalesFloorTextNeverANumber() {
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, 20));
        assertArrayEquals(new String[]{"below", "−45"}, LevelStats.levelCell(A8, 5));
        assertArrayEquals(new String[]{"", "−6.0"}, LevelStats.levelCell(A6, 79));
        assertArrayEquals(new String[]{"", "—"}, LevelStats.levelCell(A6, LevelStats.NONE));   // nothing read yet
    }

    /** The A6 meter tops out at -1: its HOT reads "-1 or above", the A8 reads on to 0. */
    @Test public void a6VsA8Scale() {
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, 26));
        assertArrayEquals(new String[]{"", "−39.8"}, LevelStats.levelCell(A8, 26));
        assertArrayEquals(new String[]{"", "≥−1"}, LevelStats.levelCell(A6, 127));
        assertArrayEquals(new String[]{"", "0.0"}, LevelStats.levelCell(A8, 127));
    }

    @Test public void dbText() {
        assertEquals("−15.1", LevelStats.dbText(-15.08));
        assertEquals("0.0", LevelStats.dbText(-0.01));
        assertEquals("—", LevelStats.dbText(Double.NaN));
    }

    // ---------------------------------------------------------------- MIN

    @Test public void minIsTheLowestLevelWhilePlaying() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 64);   // -6 and -10
        t = feed(st, A6, t, 10, 45, 79);        // -15
        feed(st, A6, t, 10, 79, 79);
        assertEquals(45, st.minL());
    }

    @Test public void minIgnoresPausedReadings() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 79);
        for (int i = 0; i < 20; i++) st.read(t + i * 40L, true, 30, 30, A6);   // paused: the meter falls
        assertEquals(79, st.minL());
    }

    /** Right after a track starts or play resumes, the player's meter is still rising: not music yet. */
    @Test public void minIgnoresTheFirstMomentAfterStartOrResume() {
        LevelStats st = new LevelStats();
        st.read(0, false, 35, 35, A6);    // rising
        st.read(40, false, 57, 57, A6);
        long t = feed(st, A6, 80, 60, 79, 79);
        assertEquals(79, st.minL());
        for (int i = 0; i < 5; i++) st.read(t + i * 40L, true, 25, 25, A6);   // pause
        t += 400;
        st.read(t, false, 30, 30, A6);    // resume: rising again
        feed(st, A6, t + 40, 60, 79, 79);
        assertEquals(79, st.minL());
    }

    /** Silence inside a track is real; silence the track ENDS in is the gap before the next one. */
    @Test public void floorCountsForMinOnlyWhenMusicFollows() {
        LevelStats st = new LevelStats();
        long t = feed(st, A6, 0, 50, 79, 79);
        t = feed(st, A6, t, 20, 20, 20);   // a silent passage
        assertEquals("not yet: could be the gap", 79, st.minL());
        feed(st, A6, t, 5, 79, 79);        // music again: it was inside the track
        assertTrue(Double.isInfinite(A6.db(st.minL())));
        assertArrayEquals(new String[]{"below", "−20"}, LevelStats.levelCell(A6, st.minL()));

        LevelStats end = new LevelStats();
        t = feed(end, A6, 0, 50, 79, 79);
        feed(end, A6, t, 20, 20, 20);      // the end of the track, then the key changes (reset)
        assertEquals(79, end.minL());
    }

    // ---------------------------------------------------------------- NOW

    @Test public void nowUpdatesAboutFourTimesASecond() {
        LevelStats st = new LevelStats();
        st.read(0, false, 79, 64, A6);
        assertEquals(79, st.nowL()); assertEquals(64, st.nowR());
        st.read(40, false, 45, 45, A6);
        assertEquals("held", 79, st.nowL());
        st.read(240, false, 57, 57, A6);
        assertEquals("held", 79, st.nowL());
        st.read(250, false, 105, 105, A6);
        assertEquals(105, st.nowL());
        st.read(300, true, 25, 25, A6);
        assertEquals("paused: nothing", LevelStats.NONE, st.nowL());
    }

    // ---------------------------------------------------------------- resets, via MeterState

    @Test public void trackChangeResetsMin() {
        MeterState m = new MeterState();
        for (int i = 0; i < 100; i++) m.update(i * 40L, "a", false, 79, 64, SPEC);
        assertEquals(79, m.stats().minL());
        m.update(4_000, "b", false, 79, 64, SPEC);
        assertEquals(LevelStats.NONE, m.stats().minL());
        assertEquals(LevelStats.NONE, m.stats().minR());
    }

    @Test public void tapToClearClearsMaxAndMinNotNow() {
        MeterState m = new MeterState();
        for (int i = 0; i < 100; i++) m.update(i * 40L, "a", false, i == 80 ? 105 : 79, 64, SPEC);
        assertEquals(105, m.peakL());
        m.clearPeak();
        assertEquals("MAX = PEAK, cleared", 0, m.peakL());
        assertEquals(LevelStats.NONE, m.stats().minL());
        assertEquals("NOW carries on", 79, m.stats().nowL());
        m.update(4_000, "a", false, 64, 64, SPEC);
        assertEquals("MIN starts again", 64, m.stats().minL());
    }

    @Test public void statsFollowTheMeterScale() {
        MeterState m = new MeterState();
        m.setScale(A8);
        for (int i = 0; i < 50; i++) m.update(i * 40L, "a", false, 26, 26, SPEC);
        assertArrayEquals(new String[]{"", "−39.8"}, LevelStats.levelCell(m.scale(), m.stats().minL()));
        m.setScale(A6);   // a different scale starts the track over
        assertEquals(LevelStats.NONE, m.stats().minL());
    }

    // ---------------------------------------------------------------- FROM THE FILE on DSD (beta.1-4, Michael: D1)

    /**
     * Device test 12/12, Gen 2: PCM (Arches) MAX -1.1 vs the file's -1.0, a match; DSD native (Walk Of Life, Your
     * Latest Trick) MAX 3-5.4 dB above the file's peak, the DSD-to-PCM -6 dB convention. The note shows only there.
     */
    @Test public void dsdNoteOnlyForDsdNativeWithAResult() {
        assertEquals(LevelStats.DSD_FILE_NOTE, LevelStats.fileNote(true, "DSD64", true));
        assertEquals(LevelStats.DSD_FILE_NOTE, LevelStats.fileNote(true, "DSD 128", true));
        assertNull("PCM", LevelStats.fileNote(false, "FLAC", true));
        assertNull("DSD converted to PCM: the meter's scale there is untested", LevelStats.fileNote(true, "PCM", true));
        assertNull("output unknown", LevelStats.fileNote(true, null, true));
        assertNull("no DR result, no peak to compare", LevelStats.fileNote(true, "DSD64", false));
        assertTrue(LevelStats.DSD_FILE_NOTE.contains("about 6 dB below the meter"));
    }

    // ---------------------------------------------------------------- the BARS | NUMBERS switch

    @Test public void barsByDefaultAndTheChoiceIsRemembered() {
        Map<String, Boolean> saved = new HashMap<>();
        LevelStats.Store store = new LevelStats.Store() {
            @Override public boolean get(String k, boolean d) { return saved.getOrDefault(k, d); }
            @Override public void put(String k, boolean v) { saved.put(k, v); }
        };
        assertFalse("bars by default", LevelStats.numbers(store));
        assertTrue(LevelStats.toggle(store));
        assertTrue("remembered", LevelStats.numbers(store));
        assertEquals(Boolean.TRUE, saved.get(LevelStats.PREF));
        assertFalse(LevelStats.toggle(store));
        assertFalse(LevelStats.numbers(store));
    }
}
