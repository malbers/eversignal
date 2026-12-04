package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

import java.util.List;

/**
 * 1.0.18 final (2026-12-04): A8/A10 analog volume (Rich P., Nuno B.; eversolo.com A8 Gen 2 + A10 pages), the OUTPUT
 * node's "2 ch · downmix", and HOT count re-arming (M1 measured on the Gen 1, fw 1.6.40).
 */
public class Fixes118Test {

    private static final int[] SPEC = new int[20];

    /** Shaped like the Gen 1's getState of 12/04: FLAC 44.1/24 playing, PCM 44.1 out. */
    private static Track play(String model, String port, String volume, int cur, int channels) throws Exception {
        String json = "{\"state\":3,\"playType\":5,"
            + "\"playingMusic\":{\"title\":\"Dorian\",\"extension\":\"flac\",\"sampleRateNumber\":\"44100\",\"bits\":\"24\",\"channels\":" + channels + "},"
            + "\"everSoloPlayInfo\":{\"everSoloPlayOutputInfo\":{\"outPutDecodec\":\"PCM\",\"outPutSampleRate\":44100}},"
            + "\"volumeData\":{\"volumeTag\":\"" + port + "\",\"display\":\"" + volume + "\",\"currenttVolume\":" + cur
            + ",\"maxVolume\":200,\"isLock\":false,\"volumeType\":1},"
            + "\"deviceInfo\":{\"model\":\"" + model + "\"}}";
        return Track.from(Flat.of(new JSONObject(json)), true);
    }

    private static String all(List<String> l) { return String.join("\n", l); }

    // ---- analog volume

    @Test public void modelsWithAnalogVolume() {
        assertTrue(Track.analogVolumeModel("DMP-A8"));
        assertTrue(Track.analogVolumeModel("DMP-A8 Gen 2"));
        assertTrue(Track.analogVolumeModel("DMP-A8 Master Gen 2"));
        assertTrue(Track.analogVolumeModel("DMP-A10"));
        assertFalse(Track.analogVolumeModel("DMP-A6"));
        assertFalse(Track.analogVolumeModel("DMP-A6 Master Gen 2"));
        assertFalse(Track.analogVolumeModel("DMP-T8"));
        assertFalse(Track.analogVolumeModel("DMP-T10"));
        assertFalse(Track.analogVolumeModel("Play"));
        assertFalse(Track.analogVolumeModel("DAC-Z10"));
        assertFalse(Track.analogVolumeModel(null));
    }

    @Test public void a6AnalogBelowZeroIsStillVolume() throws Exception {
        Track t = play("DMP-A6", "XLRRCA", "-20.0 dB", 160, 2);
        assertFalse(t.analogVolume);
        assertEquals(Track.Badge.VOLUME, t.badge);
        assertTrue(all(BadgeInfo.lines(t)).contains("turn on volume passthrough"));
    }

    @Test public void a8AnalogBelowZeroIsBitPerfectWithNote() throws Exception {
        for (String port : new String[]{"XLRRCA", "XLR", "RCA"}) {
            Track t = play("DMP-A8 Gen 2", port, "-20.0 dB", 160, 2);
            assertTrue(port, t.analogVolume);
            assertEquals(port, Track.Badge.BIT_PERFECT, t.badge);
            assertTrue(port, t.badgeNote.contains("analog volume (not checked)"));
            String panel = all(BadgeInfo.lines(t));
            assertTrue(port, panel.contains("XLR/RCA volume is analog"));
        }
    }

    @Test public void a10AnalogBelowZeroIsBitPerfect() throws Exception {
        Track t = play("DMP-A10", "XLRRCA", "-30.0 dB", 140, 2);
        assertEquals(Track.Badge.BIT_PERFECT, t.badge);
    }

    @Test public void a8DigitalOutputsKeepTheVolumeVerdict() throws Exception {
        for (String port : new String[]{"USB", "SPDIF", "OPT", "COAX", "HDMI", "IIS"}) {
            Track t = play("DMP-A8", port, "-20.0 dB", 160, 2);
            assertFalse(port, t.analogVolume);
            assertEquals(port, Track.Badge.VOLUME, t.badge);
        }
    }

    @Test public void a8AtZeroHasNoAnalogNote() throws Exception {
        Track t = play("DMP-A8", "XLRRCA", "0 dB", 200, 2);
        assertEquals(Track.Badge.BIT_PERFECT, t.badge);
        assertFalse(t.badgeNote.contains("analog volume"));
    }

    @Test public void a8AnalogPanelNeverAdvisesPassthroughOnOtherBadges() throws Exception {
        Track t = play("DMP-A8", "XLRRCA", "-20.0 dB", 160, 2);
        t.eq = true;   // EQ on: the "To get Bit-perfect" checklist runs volumeLine
        t.computeBadge(true);
        String panel = all(BadgeInfo.lines(t));
        assertFalse(panel, panel.contains("turn on volume passthrough"));
    }

    // ---- 2 ch downmix on the OUTPUT node

    @Test public void downmixShortOnStereoOnlyPorts() throws Exception {
        assertEquals("2 ch · downmix", play("DMP-A6", "RCA", "0 dB", 200, 6).downmixShort());
        assertEquals("2 ch · downmix", play("DMP-A6", "OPT", "0 dB", 200, 6).downmixShort());
        assertEquals("", play("DMP-A6", "HDMI", "0 dB", 200, 6).downmixShort());
        assertEquals("", play("DMP-A6", "USB", "0 dB", 200, 6).downmixShort());
        assertEquals("", play("DMP-A6", "RCA", "0 dB", 200, 2).downmixShort());
    }

    // ---- HOT count re-arms one meter step down

    @Test public void hotJitterCountsOnce() {
        MeterState m = new MeterState();
        int[] jitter = {127, 126, 127, 125, 127, 123, 127, 126, 127};   // a steady -1 dBFS tone (M1, 12/04)
        long t = 0;
        for (int v : jitter) m.update(t += 100, "a", false, v, v, SPEC);
        assertEquals(1, m.hotCountL());
        assertEquals(1, m.hotCountR());
    }

    @Test public void hotCountsAgainAfterDroppingAStep() {
        MeterState m = new MeterState();
        long t = 0;
        m.update(t += 100, "a", false, 127, 127, SPEC);
        m.update(t += 100, "a", false, 116, 116, SPEC);   // -2 dBFS step: re-armed
        m.update(t += 100, "a", false, 127, 127, SPEC);
        assertEquals(2, m.hotCountL());
        m.update(t += 100, "a", false, 120, 120, SPEC);   // between steps: not re-armed
        m.update(t += 100, "a", false, 127, 127, SPEC);
        assertEquals(2, m.hotCountL());
    }

    @Test public void newTrackRearms() {
        MeterState m = new MeterState();
        m.update(100, "a", false, 127, 127, SPEC);
        m.update(200, "b", false, 127, 127, SPEC);
        assertEquals(1, m.hotCountL());
    }
}
