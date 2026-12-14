package com.malbers.eversignal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

/** VL1 (1.0.21-beta.4): the panel behind the volume and its lock. */
public class VolumeInfoTest {

    private static Track vol(boolean locked, boolean ok, boolean analog, String v) {
        Track t = new Track();
        t.volumeLocked = locked; t.volumeOk = ok; t.analogVolume = analog; t.volume = v;
        return t;
    }

    /** Every line that mentions passthrough has the full-volume warning somewhere after it. */
    private static void warnsAfterPassthrough(List<String> l) {
        int last = -1;
        for (int i = 0; i < l.size(); i++) if (l.get(i).toLowerCase().contains("passthrough") && !BadgeInfo.WARN.equals(l.get(i))) last = i;
        if (last < 0) return;
        assertTrue("warning after the last passthrough mention", l.subList(last + 1, l.size()).contains(BadgeInfo.WARN));
    }

    @Test public void lockClosedSaysPassthroughOnWithWhyAndWarning() {
        List<String> l = BadgeInfo.volumeInfo(vol(true, true, false, "0 dB"));
        assertTrue(l.get(0).startsWith("Lock closed: volume passthrough is on"));
        assertTrue(BadgeInfo.isWhy(l.get(1)));
        assertTrue(l.contains(BadgeInfo.WARN));
        warnsAfterPassthrough(l);
    }

    @Test public void lockOpenAtZeroSaysOffAndWarns() {
        List<String> l = BadgeInfo.volumeInfo(vol(false, true, false, "0 dB"));
        assertTrue(l.get(0).startsWith("Lock open: volume passthrough is off"));
        assertTrue(BadgeInfo.isWhy(l.get(1)));
        warnsAfterPassthrough(l);
        assertTrue(l.contains(BadgeInfo.WARN));
    }

    @Test public void loweredSaysNotBitPerfectAndWarns() {
        List<String> l = BadgeInfo.volumeInfo(vol(false, false, false, "-12 dB"));
        assertEquals("Volume \u221212 dB: the Eversolo's digital volume is turned down.", l.get(0));
        assertTrue(l.get(1).contains("isn't Bit-perfect"));
        warnsAfterPassthrough(l);
        assertTrue(l.contains(BadgeInfo.WARN));
    }

    @Test public void analogLoweredExplainsAnalogAndNeverSuggestsPassthrough() {
        List<String> l = BadgeInfo.volumeInfo(vol(false, false, true, "-20 dB"));
        assertTrue(l.get(0).contains("analog volume"));
        for (String s : l) assertFalse(s.toLowerCase().contains("passthrough"));
        assertFalse(l.contains(BadgeInfo.WARN));
    }

    @Test public void noVolumeTextStillReads() {
        List<String> l = BadgeInfo.volumeInfo(vol(false, false, false, null));
        assertTrue(l.get(0).startsWith("Volume lowered:"));
    }
}
