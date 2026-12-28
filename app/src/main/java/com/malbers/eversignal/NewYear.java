package com.malbers.eversignal;

import java.util.Calendar;

/** 1.0.25 (Michael 12/28): the Simple screen's credit line wishes a Happy New Year on Dec 31 and Jan 1, device local date. No setting. */
final class NewYear {
    private NewYear() {}

    static final String TEXT = "Happy New Year from @malbers";

    static boolean on(int month, int day) {
        return month == Calendar.DECEMBER && day == 31 || month == Calendar.JANUARY && day == 1;
    }

    static boolean greeting(long nowMs) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(nowMs);
        return on(c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
    }
}
