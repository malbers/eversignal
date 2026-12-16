package com.malbers.eversignal;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * EL1: an Exact Audio Copy log. Read from Michael's EAC 1.8 expert-mode log (12/15, Miles Davis, Secure, Test &amp; Copy,
 * AccurateRip, CUETools DB plugin). English only for now: EAC writes the log in its own UI language unless "Create log
 * files always in english language" is on, and a half-read foreign log must never give a verdict.
 */
final class EacLog {
    private EacLog() {}

    private static final Pattern VERSION = Pattern.compile("^Exact Audio Copy V(\\S+)");
    private static final Pattern TRACK = Pattern.compile("^Track\\s+(\\d+)$");
    private static final Pattern DATE = Pattern.compile("from (\\d{1,2})\\. ([A-Za-z]+) (\\d{4})");
    private static final Pattern PEAK = Pattern.compile("^Peak level (\\d+(?:\\.\\d+)?) %");
    private static final Pattern TEST_CRC = Pattern.compile("^Test CRC ([0-9A-Fa-f]{8})");
    private static final Pattern COPY_CRC = Pattern.compile("^Copy CRC ([0-9A-Fa-f]{8})");
    private static final Pattern AR_OK = Pattern.compile("^Accurately ripped \\(confidence (\\d+)\\)");
    private static final Pattern CTDB_ROW = Pattern.compile("^(\\d+)\\s*\\|\\s*\\((\\d+)/(\\d+)\\) Accurately ripped");

    /** Null unless the text is an English EAC extraction log with at least one track. */
    static RipLog.Disc parse(String text) {
        if (text == null) return null;
        String[] lines = text.replace("\r", "").split("\n");
        if (lines.length == 0) return null;
        Matcher v = VERSION.matcher(lines[0].trim());
        if (!v.find()) return null;
        String dateLine = null;
        for (String l : lines) if (l.trim().startsWith("EAC extraction logfile from")) { dateLine = l.trim(); break; }
        if (dateLine == null) return null;

        RipLog.Disc d = new RipLog.Disc();
        // "EAC extraction logfile from 15. December 2026, 17:19" (when the log was written, i.e. the end of the rip)
        Matcher dm = DATE.matcher(dateLine);
        if (dm.find() && dm.group(2).length() >= 3) d.when = dm.group(1) + " " + dm.group(2).substring(0, 3) + " " + dm.group(3);
        d.source = RipLog.Source.EAC;
        d.app = "EAC " + v.group(1);
        RipLog.Track t = null;
        boolean ctdb = false, noErrorsLine = false;
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            if (l.startsWith("---- CUETools DB Plugin")) { ctdb = true; t = null; continue; }
            if (l.startsWith("----")) { ctdb = false; t = null; continue; }
            if (ctdb) {
                Matcher m = CTDB_ROW.matcher(l);
                if (m.find()) {
                    RipLog.Track ct = byNumber(d, Integer.parseInt(m.group(1)));
                    if (ct != null) { ct.ctdbMatched = Integer.parseInt(m.group(2)); ct.ctdbTotal = Integer.parseInt(m.group(3)); }
                }
                continue;
            }
            Matcher m = TRACK.matcher(l);
            if (m.find()) {
                t = new RipLog.Track();
                t.number = Integer.parseInt(m.group(1));
                d.tracks.add(t);
                continue;
            }
            if (l.equals("All tracks accurately ripped")) { d.allAccurate = true; t = null; continue; }
            if (l.equals("No errors occurred")) { noErrorsLine = true; t = null; continue; }
            if (l.equals("End of status report")) { t = null; continue; }
            if (t == null) { header(d, l); continue; }
            if (l.startsWith("Filename ")) t.fileBase = RipLog.base(l.substring("Filename ".length()));
            else if ((m = PEAK.matcher(l)).find()) t.peakPercent = Double.parseDouble(m.group(1));
            else if ((m = TEST_CRC.matcher(l)).find()) t.testCrc = m.group(1).toUpperCase(java.util.Locale.US);
            else if ((m = COPY_CRC.matcher(l)).find()) t.copyCrc = m.group(1).toUpperCase(java.util.Locale.US);
            else if ((m = AR_OK.matcher(l)).find()) { t.arAccurate = true; t.arConfidence = Integer.parseInt(m.group(1)); }
            else if (l.startsWith("Track not present") || l.startsWith("Cannot be verified") || l.contains("differs")) t.arLine = l;
            else if (l.equals("Copy OK")) t.copyOk = true;
            else if (l.startsWith("Suspicious position")) t.suspicious = true;
        }
        if (d.tracks.isEmpty()) return null;
        boolean anySuspicious = false;
        for (RipLog.Track x : d.tracks) {
            if (!x.copyOk) x.suspicious = true;
            if (x.testCrc != null && x.copyCrc != null && !x.testCrc.equals(x.copyCrc)) x.suspicious = true;
            anySuspicious |= x.suspicious;
        }
        d.noErrors = noErrorsLine && !anySuspicious;
        StringBuilder s = new StringBuilder();
        if (d.allAccurate) s.append("All tracks accurately ripped");
        if (noErrorsLine) s.append(s.length() > 0 ? " · " : "").append("No errors occurred");
        d.summary = s.length() > 0 ? s.toString() : null;
        return d;
    }

    /** Header lines: "Key : value", colon padded with spaces. */
    private static void header(RipLog.Disc d, String l) {
        int c = l.indexOf(" : ");
        if (c < 0) return;
        String k = l.substring(0, c).trim(), val = l.substring(c + 3).trim();
        if (k.equals("Used drive")) {
            int a = val.indexOf("Adapter:");
            if (a >= 0) val = val.substring(0, a);
            d.drive = val.trim().replaceAll("\\s+", " ");
        } else if (k.equals("Read mode")) {
            d.mode = val;
        } else if (k.equals("Read offset correction")) {
            try { d.offset = Integer.parseInt(val); } catch (NumberFormatException ignored) { }
        }
    }

    private static RipLog.Track byNumber(RipLog.Disc d, int n) {
        for (RipLog.Track t : d.tracks) if (t.number == n) return t;
        return null;
    }
}
