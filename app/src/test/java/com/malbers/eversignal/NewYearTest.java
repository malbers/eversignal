package com.malbers.eversignal;

import static org.junit.Assert.*;
import java.util.Calendar;
import org.junit.Test;

public class NewYearTest {
    private static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(); c.clear(); c.set(y, mo, d, h, mi); return c.getTimeInMillis();
    }
    @Test public void onlyDec31AndJan1() {
        assertFalse(NewYear.greeting(at(2026, Calendar.DECEMBER, 30, 23, 59)));
        assertTrue(NewYear.greeting(at(2026, Calendar.DECEMBER, 31, 0, 0)));
        assertTrue(NewYear.greeting(at(2027, Calendar.JANUARY, 1, 23, 59)));
        assertFalse(NewYear.greeting(at(2027, Calendar.JANUARY, 2, 0, 0)));
        assertFalse(NewYear.greeting(at(2027, Calendar.JULY, 1, 12, 0)));
        assertFalse(NewYear.greeting(at(2027, Calendar.JULY, 31, 12, 0)));
    }
    @Test public void theNotesOpenWithIt() {
        assertEquals("Happy New Year! Thank you all for your support. What should EverSignal do in 2027? Send me your suggestions, wishes or dreams: Settings › Help & feedback.", ReleaseNotes.NOTES[0][2]);
    }
}
