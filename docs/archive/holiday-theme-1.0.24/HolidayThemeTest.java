package com.malbers.eversignal;

import static org.junit.Assert.*;
import org.junit.Test;

public class HolidayThemeTest {
    private static long at(int y, int m, int d, int hh, int mm) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.clear(); c.set(y, m, d, hh, mm, 0);
        return c.getTimeInMillis();
    }
    private static final int DEC = java.util.Calendar.DECEMBER, NOV = java.util.Calendar.NOVEMBER, JAN = java.util.Calendar.JANUARY;

    @Test public void windowIsDec21To27Inclusive() {
        assertFalse(HolidayTheme.inWindow(DEC, 20));
        assertTrue(HolidayTheme.inWindow(DEC, 21));
        assertTrue(HolidayTheme.inWindow(DEC, 24));
        assertTrue(HolidayTheme.inWindow(DEC, 27));
        assertFalse(HolidayTheme.inWindow(DEC, 28));
        assertFalse(HolidayTheme.inWindow(NOV, 24));
        assertFalse(HolidayTheme.inWindow(JAN, 24));
    }

    @Test public void edgesOfTheDayCountByLocalDate() {
        assertFalse(HolidayTheme.windowOpen(at(2026, DEC, 20, 23, 59), false));
        assertTrue(HolidayTheme.windowOpen(at(2026, DEC, 21, 0, 0), false));
        assertTrue(HolidayTheme.windowOpen(at(2026, DEC, 27, 23, 59), false));
        assertFalse(HolidayTheme.windowOpen(at(2026, DEC, 28, 0, 0), false));
    }

    @Test public void switchOffAlwaysWins() {
        assertFalse(HolidayTheme.isActive(at(2026, DEC, 24, 12, 0), false, false));
        assertFalse(HolidayTheme.isActive(at(2026, DEC, 24, 12, 0), false, true));
    }

    @Test public void outsideWindowIsOffUnlessForced() {
        long summer = at(2026, java.util.Calendar.JULY, 4, 12, 0);
        assertFalse(HolidayTheme.isActive(summer, true, false));
        assertTrue(HolidayTheme.isActive(summer, true, true));
        assertTrue(HolidayTheme.isActive(at(2026, DEC, 24, 12, 0), true, false));
    }
}
