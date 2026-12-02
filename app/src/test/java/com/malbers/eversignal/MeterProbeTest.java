package com.malbers.eversignal;

import static org.junit.Assert.*;

import org.junit.Test;

/** Review I1: firmware without the routes must stop being asked, whatever it answers. */
public class MeterProbeTest {
    @Test public void validFirstStaysSupported() {
        MeterProbe p = new MeterProbe();
        p.cycle(MeterProbe.Outcome.VALID);
        for (int i = 0; i < 10; i++) p.cycle(MeterProbe.Outcome.UNREADABLE);
        assertTrue(p.supported());
    }

    @Test public void unreadableBeforeAnyValidGivesUp() {
        MeterProbe p = new MeterProbe();
        for (int i = 0; i < MeterProbe.TRIES_BEFORE_VALID - 1; i++) p.cycle(MeterProbe.Outcome.UNREADABLE);
        assertTrue(p.supported());
        p.cycle(MeterProbe.Outcome.UNREADABLE);
        assertFalse(p.supported());
    }

    @Test public void errorsBeforeAnyValidGiveUp() {
        MeterProbe p = new MeterProbe();
        for (int i = 0; i < MeterProbe.TRIES_BEFORE_VALID; i++) p.cycle(MeterProbe.Outcome.ERROR);
        assertFalse(p.supported());
    }

    @Test public void notThereTwiceGivesUpEvenAfterValid() {
        MeterProbe p = new MeterProbe();
        p.cycle(MeterProbe.Outcome.VALID);
        p.cycle(MeterProbe.Outcome.NOT_THERE);
        assertTrue(p.supported());
        p.cycle(MeterProbe.Outcome.NOT_THERE);
        assertFalse(p.supported());
    }

    @Test public void errorsAfterValidOnlySlowDown() {
        MeterProbe p = new MeterProbe();
        p.cycle(MeterProbe.Outcome.VALID);
        for (int i = 0; i < 20; i++) p.cycle(MeterProbe.Outcome.ERROR);
        assertTrue(p.supported());
        assertTrue(p.slow());
        p.cycle(MeterProbe.Outcome.VALID);
        assertFalse(p.slow());
    }

    @Test public void unreadableCountsAsErrorForBackoff() {
        MeterProbe p = new MeterProbe();
        p.cycle(MeterProbe.Outcome.VALID);
        for (int i = 0; i < MeterPoller.SLOW_AFTER_ERRORS; i++) p.cycle(MeterProbe.Outcome.UNREADABLE);
        assertTrue(p.slow());
    }

    @Test public void parseMarksValidBodies() {
        assertTrue(MeterPoller.parse(
            "{\"status\":200,\"data\":{\"available\":false,\"leftVoltage\":25,\"rightVoltage\":25}}", "{}").valid);
        assertFalse(MeterPoller.parse("<html>", "x").valid);
    }
}
