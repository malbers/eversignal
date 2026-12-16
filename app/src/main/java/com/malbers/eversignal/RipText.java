package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** EL1: the Rip section's verdict line and rows. Wording approved by Michael 12/15 ("wording ok"). Pure Java. */
final class RipText {
    private RipText() {}

    static final int NEUTRAL = 0, GOOD = 1, WARN = 2;

    static String verdict(RipLog.Match m) {
        RipLog.Track t = m.track;
        if (m.disc.source == RipLog.Source.EVERSOLO) {
            if (!"VERIFIED".equals(t.status)) return "The Eversolo marked this track " + t.status;
            return t.ctdbConfidence != null ? "Ripped on the Eversolo and verified: matches the CUETools database"
                : "Ripped on the Eversolo and verified";
        }
        if (t.suspicious) return "EAC had trouble reading this track. Listen for clicks.";
        if (t.arAccurate && t.arConfidence != null) {
            String s = "Accurately ripped: matches " + t.arConfidence + " other rips in AccurateRip";
            return t.ctdbMatched != null ? s + " and " + t.ctdbMatched + " in the CUETools database" : s;
        }
        return "Not checked against AccurateRip. EAC found no read errors.";
    }

    static int tone(RipLog.Match m) {
        RipLog.Track t = m.track;
        if (m.disc.source == RipLog.Source.EVERSOLO) {
            if (!"VERIFIED".equals(t.status)) return WARN;
            return t.suspicious ? NEUTRAL : GOOD;   // verified, but the report counted unreadable or skipped sectors
        }
        if (t.suspicious) return WARN;
        return t.arAccurate ? GOOD : NEUTRAL;
    }

    static List<String[]> rows(RipLog.Match m) {
        RipLog.Disc d = m.disc;
        RipLog.Track t = m.track;
        List<String[]> r = new ArrayList<>();
        if (d.source == RipLog.Source.EVERSOLO) {
            // P1 (Michael 12/15): app · mode · drive · date, the same order as EAC's row, so two copies compare line by line
            r.add(new String[]{"Ripped on", join(d.app, d.mode, d.drive, d.when)});
            String st = t.status == null ? null : t.status.charAt(0) + t.status.substring(1).toLowerCase(Locale.US);
            r.add(new String[]{"This track", join(st, t.passes + (t.passes == 1 ? " pass" : " passes"),
                t.corrected + " corrected", t.suspiciousSectors + " suspicious")});
            if (t.ctdbConfidence != null) r.add(new String[]{"CUETools DB", "exact match, confidence " + t.ctdbConfidence});
        } else {
            r.add(new String[]{"Ripped with", join(d.app, d.mode, d.drive, d.when)});
            if (t.testCrc != null && t.copyCrc != null) r.add(new String[]{"Test & Copy", t.testCrc.equals(t.copyCrc) ? "CRCs match" : "CRCs differ"});
            if (t.peakPercent != null && t.peakPercent > 0) {
                double db = 20 * Math.log10(t.peakPercent / 100.0);
                r.add(new String[]{"Peak", String.format(Locale.US, "%.1f dB", db).replace('-', '−')});
            }
        }
        if (d.summary != null) r.add(new String[]{"Album", d.summary});
        if (d.logName != null) r.add(new String[]{"Log", d.logName});
        return r;
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) if (p != null && !p.trim().isEmpty()) b.append(b.length() > 0 ? " · " : "").append(p.trim());
        return b.toString();
    }
}
