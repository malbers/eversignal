package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * EL1: the Rip section's verdict line and rows. Wording approved by Michael 12/15 ("wording ok"). Pure Java.
 * EL2 (12/16): whole-disc rips and logs in any language; their verdicts are EverSignal's own English, the log's
 * values are shown as written. ⚠ EL2 wording not yet OK'd by Michael.
 */
final class RipText {
    private RipText() {}

    static final int NEUTRAL = 0, GOOD = 1, WARN = 2;

    static String verdict(RipLog.Match m) {
        RipLog.Track t = m.track;
        RipLog.Disc d = m.disc;
        if (d.source == RipLog.Source.EVERSOLO) {
            if (!"VERIFIED".equals(t.status)) return "The Eversolo marked this track " + t.status;
            return t.ctdbConfidence != null ? "Ripped on the Eversolo and verified: matches the CUETools database"
                : "Ripped on the Eversolo and verified";
        }
        if (t.suspicious && !t.notes.isEmpty()) return "EAC flagged this copy. Its note is below, as written.";
        if (d.range) {
            if (t.suspicious) return "EAC had trouble reading this disc. Listen for clicks.";
            int n = d.tocTracks;
            if (allAr(d)) return "Accurately ripped: all " + n + " tracks match AccurateRip" + (allCtdb(d) ? " and the CUETools database" : "");
            if (allCtdb(d)) return "Matches the CUETools database: all " + n + " tracks";
            if (!d.rangeAr.isEmpty()) return "AccurateRip matched " + d.rangeAr.size() + " of " + n + " tracks. EAC found no read errors.";
            // EL3 (Václav 12/16): the log has an AccurateRip section, so never say "not checked". English "not present"
            // is read; any other result is left in the log's own words (a translated line can't be told apart from a
            // "cannot be verified" one by its shape, so no verdict is guessed).
            if (notInDatabase(d)) return "Not in the AccurateRip database. EAC found no read errors.";
            if (d.arSeen) return "EAC found no read errors. AccurateRip's result is in the log's own words below.";
            if (burst(d)) return "Whole CD copied in one fast read (Burst mode). Not checked against AccurateRip.";
            return "Whole CD copied as one file. EAC found no read errors. Not checked against AccurateRip.";
        }
        if (t.suspicious) return "EAC had trouble reading this track. Listen for clicks.";
        if (t.arAccurate && t.arConfidence != null) {
            String s = "Accurately ripped: matches " + t.arConfidence + " other rips in AccurateRip";
            return t.ctdbMatched != null ? s + " and " + t.ctdbMatched + " in the CUETools database" : s;
        }
        if (d.english && t.arLine != null && t.arLine.startsWith("Track not present"))
            return "Not in the AccurateRip database. EAC found no read errors.";   // EL3: it was checked, nothing matched
        if (!d.english) {
            // AccurateRip wording isn't understood outside English; the CUETools DB plugin always writes English
            if (t.ctdbMatched != null && t.ctdbMatched > 0) return "Matches " + t.ctdbMatched + " rips in the CUETools database";
            return "EAC found no read errors on this track.";
        }
        return "Not checked against AccurateRip. EAC found no read errors.";
    }

    static int tone(RipLog.Match m) {
        RipLog.Track t = m.track;
        RipLog.Disc d = m.disc;
        if (d.source == RipLog.Source.EVERSOLO) {
            if (!"VERIFIED".equals(t.status)) return WARN;
            return t.suspicious ? NEUTRAL : GOOD;   // verified, but the report counted unreadable or skipped sectors
        }
        if (t.suspicious) return WARN;
        if (d.range) return allAr(d) || allCtdb(d) ? GOOD : NEUTRAL;
        if (t.arAccurate) return GOOD;
        return !d.english && t.ctdbMatched != null && t.ctdbMatched > 0 ? GOOD : NEUTRAL;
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
            if (d.range && d.tocTracks > 0) r.add(new String[]{"Disc", "Whole CD in one file · " + d.tocTracks + " tracks"});
            if (t.testCrc != null && t.copyCrc != null) r.add(new String[]{"Test & Copy", t.testCrc.equals(t.copyCrc) ? "CRCs match" : "CRCs differ"});
            else if (t.copyCrc != null) r.add(new String[]{"Copy CRC", t.copyCrc});
            if (t.qualityPercent != null)   // EAC's own quality line (Václav 12/15: "along with the percentage")
                r.add(new String[]{d.range ? "Disc quality" : "Track quality", String.format(Locale.US, "%.1f %%", t.qualityPercent)});
            if (t.peakPercent != null && t.peakPercent > 0) {
                double db = 20 * Math.log10(t.peakPercent / 100.0);
                String pk = String.format(Locale.US, "%.1f dB", db);
                if (pk.equals("-0.0 dB")) pk = "0.0 dB";   // 99.9 % rounds to zero: no minus sign on nothing (Michael 12/16)
                r.add(new String[]{"Peak", pk.replace('-', '−')});
            }
            // the log's own AccurateRip line, as written, without its checksums (not understood outside English)
            if (d.range && !d.rangeArLines.isEmpty() && d.rangeAr.isEmpty() && !notInDatabase(d)) {
                // EL3: a whole-disc rip's AccurateRip lines as written; the first, and how many more the log has
                int more = d.rangeArLines.size() - 1;
                r.add(new String[]{"AccurateRip", d.rangeArLines.get(0) + (more > 0 ? " · +" + more + " more in the log" : "")});
            }
            if (!d.english && t.arLine != null) {
                int b = t.arLine.indexOf(" [");
                r.add(new String[]{"AccurateRip", (b > 0 ? t.arLine.substring(0, b) : t.arLine).trim()});
            }
            if (!t.notes.isEmpty()) r.add(new String[]{"EAC noted", String.join(" · ", t.notes)});   // as written
            if (d.ctdbError) r.add(new String[]{"CUETools DB", "couldn't be reached during the rip"});
        }
        if (d.summary != null) r.add(new String[]{"Album", d.summary});
        if (d.logName != null) r.add(new String[]{"Log", d.logName});
        return r;
    }

    /** EL3: an English whole-disc log whose every AccurateRip line says the track isn't in the database. */
    private static boolean notInDatabase(RipLog.Disc d) {
        if (!d.english || !d.range || d.rangeArLines.isEmpty() || !d.rangeAr.isEmpty()) return false;
        for (String s : d.rangeArLines) if (!s.toLowerCase(Locale.US).contains("not present in accuraterip database")) return false;
        return true;
    }

    private static boolean allAr(RipLog.Disc d) { return d.tocTracks > 0 && d.rangeAr.size() == d.tocTracks; }

    private static boolean allCtdb(RipLog.Disc d) {
        if (d.tocTracks == 0 || d.rangeCtdb.size() != d.tocTracks) return false;
        for (int[] v : d.rangeCtdb.values()) if (v[0] <= 0) return false;
        return true;
    }

    private static boolean burst(RipLog.Disc d) {
        return d.mode != null && (d.mode.equalsIgnoreCase("Burst") || d.mode.equalsIgnoreCase("Fast"));
    }

    private static String join(String... parts) {
        StringBuilder b = new StringBuilder();
        for (String p : parts) if (p != null && !p.trim().isEmpty()) b.append(b.length() > 0 ? " · " : "").append(p.trim());
        return b.toString();
    }
}
