package com.malbers.eversignal;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * EL1 (Michael 12/15): the Eversolo CD Ripper's own "&lt;Artist - Album&gt; report.txt" in the album folder. UTF-8, plain
 * "Key: value" lines (schema 2026-05-03.1, Eversolo app 1.18, read from Michael's Miles Davis rip on the Gen 2). Its
 * "Diagnostics snapshot" holds the CUETools database (CTDB) check: the A6 verifies every rip against CTDB, not
 * AccurateRip. The per-track crc32 is CTDB's offset-compensated CRC.
 */
final class EversoloReport {
    private EversoloReport() {}

    static final String FIRST_LINE = "Pro ripping report from Eversolo Audio";
    private static final Pattern TRACK = Pattern.compile("^Track (\\d+): ([A-Z_]+)((?:\\s*\\|\\s*[a-z0-9]+=[^|]*)*)$");
    private static final Pattern CTDB_TRACK = Pattern.compile("^Track (\\d+): .*exact match, comparable confidence (\\d+)");
    private static final Pattern STATS = Pattern.compile("total (\\d+) / success (\\d+) / suspicious (\\d+) / failed (\\d+)");
    private static final Pattern APP = Pattern.compile("^([0-9.]+)");

    static RipLog.Disc parse(String text) { return parse(text, TimeZone.getDefault()); }

    /** Null unless the text is an Eversolo ripper report with at least one track. */
    static RipLog.Disc parse(String text, TimeZone tz) {
        if (text == null) return null;
        String[] lines = text.replace("\r", "").split("\n");
        if (lines.length == 0 || !lines[0].trim().equals(FIRST_LINE)) return null;
        RipLog.Disc d = new RipLog.Disc();
        d.source = RipLog.Source.EVERSOLO;
        RipLog.Track last = null;
        int total = -1, success = -1, suspicious = -1, failed = -1;
        boolean ctdbSection = false;
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            if (l.equals("CTDB exact verification details")) { ctdbSection = true; continue; }
            Matcher m;
            if (ctdbSection && (m = CTDB_TRACK.matcher(l)).find()) {
                RipLog.Track t = byNumber(d, Integer.parseInt(m.group(1)));
                if (t != null) t.ctdbConfidence = Integer.parseInt(m.group(2));
                continue;
            }
            if (!ctdbSection && (m = TRACK.matcher(l)).find()) {
                RipLog.Track t = new RipLog.Track();
                t.number = Integer.parseInt(m.group(1));
                t.status = m.group(2);
                for (String part : m.group(3).split("\\|")) {
                    int eq = part.indexOf('=');
                    if (eq < 0) continue;
                    String k = part.substring(0, eq).trim(), v = part.substring(eq + 1).trim();
                    try {
                        if (k.equals("passes")) t.passes = Integer.parseInt(v);
                        else if (k.equals("corrected")) t.corrected = Integer.parseInt(v);
                        else if (k.equals("suspicious")) t.suspiciousSectors = Integer.parseInt(v);
                        else if (k.equals("crc32")) t.copyCrc = v.toUpperCase(Locale.US);
                        else if ((k.equals("unrecoverable") || k.equals("skipped")) && Integer.parseInt(v) > 0) t.suspicious = true;
                    } catch (NumberFormatException ignored) { }
                }
                t.copyOk = t.status.equals("VERIFIED");
                if (!t.copyOk || t.suspiciousSectors > 0) t.suspicious = true;
                d.tracks.add(t);
                last = t;
                continue;
            }
            int c = l.indexOf(": ");
            if (c < 0) continue;
            String k = l.substring(0, c).trim(), v = l.substring(c + 2).trim();
            if (k.equals("File") && last != null && last.fileBase == null) last.fileBase = RipLog.base(v);
            else if (k.equals("Preset")) d.mode = v;
            else if (k.equals("Drive")) d.drive = v;
            else if (k.equals("Offset") && d.offset == null) {
                Matcher o = Pattern.compile("^(-?\\d+)").matcher(v);
                if (o.find()) d.offset = Integer.parseInt(o.group(1));
            } else if (k.equals("App version")) {
                Matcher a = APP.matcher(v);
                d.app = "Eversolo app " + (a.find() ? a.group(1) : v);
            } else if (k.equals("Finished")) {
                try {
                    SimpleDateFormat f = new SimpleDateFormat("d MMM yyyy", Locale.US);
                    f.setTimeZone(tz);
                    d.when = f.format(new Date(Long.parseLong(v)));
                } catch (NumberFormatException ignored) { }
            } else if (k.equals("Track stats")) {
                Matcher s = STATS.matcher(v);
                if (s.find()) {
                    total = Integer.parseInt(s.group(1)); success = Integer.parseInt(s.group(2));
                    suspicious = Integer.parseInt(s.group(3)); failed = Integer.parseInt(s.group(4));
                }
            }
        }
        if (d.tracks.isEmpty()) return null;
        if (d.app == null) d.app = "Eversolo";
        boolean anySuspicious = false;
        for (RipLog.Track t : d.tracks) anySuspicious |= t.suspicious;
        if (total >= 0) {
            d.summary = success + " of " + total + " tracks OK · " + suspicious + " suspicious · " + failed + " failed";
            d.noErrors = success == total && suspicious == 0 && failed == 0 && !anySuspicious;
        } else {
            d.noErrors = !anySuspicious;
        }
        return d;
    }

    private static RipLog.Track byNumber(RipLog.Disc d, int n) {
        for (RipLog.Track t : d.tracks) if (t.number == n) return t;
        return null;
    }
}
