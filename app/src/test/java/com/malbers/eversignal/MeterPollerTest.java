package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** Bodies as measured on the Gen 1, fw 1.6.40, 2026-11-30. */
public class MeterPollerTest {
    private static final String VU = "{\"status\":200,\"data\":{\"available\":true,\"leftVoltage\":90,\"rightVoltage\":80,\"isDsp\":false,\"timestamp\":1796104279015}}";
    private static final String SPEC = "{\"status\":200,\"data\":{\"available\":true,\"bandCount\":20,\"spectrum\":[21,34,37,29,42,40,50,37,25,27,27,13,7,1,0,0,0,0,0,0],\"isDsp\":false,\"timestamp\":1796104279020}}";
    private static final String SPEC_OFF = "{\"status\":200,\"data\":{\"available\":false,\"bandCount\":20,\"spectrum\":[0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0,0],\"isDsp\":false,\"timestamp\":0}}";
    private static final String VU_OFF = "{\"status\":200,\"data\":{\"available\":false,\"leftVoltage\":25,\"rightVoltage\":25,\"isDsp\":false,\"timestamp\":0}}";

    /** 1.0.19 (heat check 2026-12-06: EverSignal open + nothing playing = ~25% of a core): slow down when idle. */
    @Test public void pollsFastOnlyWhilePlaying() {
        assertEquals(MeterPoller.PERIOD_MS, MeterPoller.periodFor(false, true));
        assertEquals(MeterPoller.IDLE_MS, MeterPoller.periodFor(false, false));
        assertTrue(MeterPoller.IDLE_MS >= 1000);
    }

    @Test public void errorsStaySlowEitherWay() {
        assertEquals(MeterPoller.SLOW_MS, MeterPoller.periodFor(true, true));
        assertEquals(MeterPoller.IDLE_MS, MeterPoller.periodFor(true, false));
    }

    @Test public void parsesAvailable() {
        MeterPoller.Reading r = MeterPoller.parse(VU, SPEC);
        assertTrue(r.supported);
        assertEquals(Integer.valueOf(90), r.l);
        assertEquals(Integer.valueOf(80), r.r);
        assertEquals(20, r.spectrum.length);
        assertEquals(50, r.spectrum[6]);
    }

    @Test public void spectrumNotYetAvailableKeepsLevels() {
        MeterPoller.Reading r = MeterPoller.parse(VU, SPEC_OFF);
        assertEquals(Integer.valueOf(90), r.l);
        assertNull(r.spectrum);
    }

    @Test public void notAvailableIsNotUnsupported() {
        MeterPoller.Reading r = MeterPoller.parse(VU_OFF, SPEC_OFF);
        assertTrue(r.supported);
        assertNull(r.l);
        assertNull(r.r);
        assertNull(r.spectrum);
    }

    @Test public void unsupportedAfterNotFound() {
        assertFalse(MeterPoller.parse("{\"status\":404}", "{\"status\":404}").supported);
        assertFalse(MeterPoller.parse("{\"status\":200}", "{\"status\":200}").supported);
    }

    @Test public void errorReadingIsDark() {
        MeterPoller.Reading r = MeterPoller.parse("<html>", "nope");
        assertTrue(r.supported);
        assertNull(r.l);
        assertNull(r.spectrum);
    }
}
