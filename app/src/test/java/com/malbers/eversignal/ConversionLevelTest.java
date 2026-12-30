package com.malbers.eversignal;

import static org.junit.Assert.*;
import org.junit.Test;

/** 1.0.25 (CV1): the 1.7 dB note shows only where it was measured, an A6 on its analog outputs with conversion on. */
public class ConversionLevelTest {
    private static Track track(String model, String iface, String outCodec, double outHz, boolean dsd) {
        Track t = new Track();
        t.model = model; t.ifaceRaw = iface; t.ownPlayer = true; t.dsd = dsd;
        t.rateHz = dsd ? 2822400.0 : 44100.0; t.outCodec = outCodec; t.outRateHz = outHz;
        t.volumeOk = true; t.volume = "0dB";
        t.computeBadge(true);
        return t;
    }
    private static boolean inPanel(Track t) { return BadgeInfo.lines(t).contains(Track.CONVERSION_LEVEL_LINE); }

    @Test public void shownOnAnA6sAnalogOutputs() {
        for (String out : new String[]{"RCA", "XLR", "XLRRCA"})
            for (String m : new String[]{"DMP-A6", "DMP-A6 Gen 2"}) {
                Track t = track(m, out, "DSD128", 5644800, false);
                assertEquals("Converted to DSD", t.badgeText);
                assertTrue(m + " " + out, t.conversionQuieter());
                assertTrue(inPanel(t));
            }
    }
    @Test public void notOverUsbOrOnOtherModels() {
        for (Track t : new Track[]{track("DMP-A6", "USB", "DSD128", 5644800, false), track("DMP-A8", "RCA", "DSD128", 5644800, false),
                track("DMP-T8", "RCA", "DSD64", 2822400, false), track(null, "RCA", "DSD64", 2822400, false)}) {
            assertFalse(t.conversionQuieter());
            assertFalse(inPanel(t));
        }
    }
    @Test public void notForRealDsdOrUpsamplingOrOff() {
        assertFalse(track("DMP-A6", "RCA", "DSD64", 2822400, true).conversionQuieter());
        assertFalse(track("DMP-A6", "RCA", "PCM", 88200, false).conversionQuieter());
        assertFalse(track("DMP-A6", "RCA", "PCM", 44100, false).conversionQuieter());
    }
}
