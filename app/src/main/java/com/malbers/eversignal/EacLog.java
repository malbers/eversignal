package com.malbers.eversignal;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * EL1: an Exact Audio Copy log. Read from Michael's EAC 1.8 expert-mode log (12/15, Miles Davis, Secure, Test &amp; Copy,
 * AccurateRip, CUETools DB plugin).
 *
 * <p>EL2 (Václav H. 12/16: his Czech logs showed nothing; Michael: "I want to make sure that EAC logs are not just
 * English", and "rather than translating it, we just read and display the field"): EAC writes the log in its own UI
 * language, so a log that isn't English is read from its STRUCTURE, never its words: the version line, the date's
 * shape, "Adapter:" on the drive line, the read mode value, the pipe table of contents, the file-path line that opens
 * each block, "%" for the peak, 8-hex-digit lines for the CRCs, a closing "OK", an h:mm:ss suspicious position, and the
 * CUETools DB plugin (English in every log). Its own closing words are kept as written. AccurateRip results are only
 * understood in English, so another language never claims them. English logs keep the proven English reader; a
 * whole-disc ("range") rip, in any language, goes through the structure reader too.
 */
final class EacLog {
    private EacLog() {}

    private static final Pattern VERSION = Pattern.compile("^Exact Audio Copy V(\\S+)");
    private static final Pattern TRACK = Pattern.compile("^Track\\s+(\\d+)$");
    private static final Pattern DATE = Pattern.compile("from (\\d{1,2})\\. ([A-Za-z]+) (\\d{4})");
    private static final Pattern PEAK = Pattern.compile("^Peak level (\\d+(?:\\.\\d+)?) %");
    private static final Pattern QUALITY = Pattern.compile("^(?:Track|Range) quality (\\d+(?:\\.\\d+)?) %");
    private static final Pattern TEST_CRC = Pattern.compile("^Test CRC ([0-9A-Fa-f]{8})");
    private static final Pattern COPY_CRC = Pattern.compile("^Copy CRC ([0-9A-Fa-f]{8})");
    private static final Pattern AR_OK = Pattern.compile("^Accurately ripped \\(confidence (\\d+)\\)");
    private static final Pattern CTDB_ROW = Pattern.compile("^(\\d+)\\s*\\|\\s*\\((\\d+)/(\\d+)\\) Accurately ripped");

    // EL2: language-free shapes
    /** "19. Duben 2025, 15:51" / "15. December 2026, 17:19": day, month word, year, time. */
    private static final Pattern DATE_ANY = Pattern.compile("(\\d{1,2})\\.\\s+(\\p{L}+)\\s+(\\d{4}),\\s+\\d{1,2}:\\d{2}");
    /** A table-of-contents row: track | start | length | start sector | end sector. */
    private static final Pattern TOC_ROW = Pattern.compile(
        "^\\s*(\\d+)\\s*\\|\\s*\\d+:\\d{2}\\.\\d{2}\\s*\\|\\s*\\d+:\\d{2}\\.\\d{2}\\s*\\|\\s*\\d+\\s*\\|\\s*\\d+\\s*$");
    /** The indented line that names the ripped file: a label in any language, then a Windows path with an extension. */
    private static final Pattern FILE_LINE = Pattern.compile(
        "^\\s+\\S.*?\\s((?:[A-Za-z]:|\\\\\\\\[^\\\\]+)\\\\.*\\.[A-Za-z0-9]{2,5})\\s*$");
    /** A block heading with a track number ("Track  1", "Stopa  1"); a range block's heading has none. */
    private static final Pattern HEADING_NUM = Pattern.compile("^\\S(?:.*\\S)?\\s+(\\d{1,3})$");
    private static final Pattern PERCENT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s?%");
    private static final Pattern HEX_END = Pattern.compile("^\\S.*?\\s([0-9A-Fa-f]{8})$");
    private static final Pattern OK_END = Pattern.compile("(?i)(^|\\s)OK$");
    /** A suspicious position "0:02:20"; a pre-gap "0:00:02.32" (with a fraction) is not one. */
    private static final Pattern SUSPICIOUS_TIME = Pattern.compile("(?<![\\d:])\\d+:\\d{2}:\\d{2}(?![.,]?\\d)");
    private static final Pattern PLUGIN = Pattern.compile("^-{4} \\S.*");
    private static final Pattern RANGE_AR_EN = Pattern.compile("^Track\\s+(\\d+)\\s+accurately ripped \\(confidence (\\d+)\\)");
    /** EL3: a numbered result line, "word N text": "Track  3  not present...", "Stopa  1  extrahováno správně (...)". */
    private static final Pattern AR_RESULT = Pattern.compile("^\\S+\\s+\\d+\\s+\\S");
    private static final Pattern AR_TAG = Pattern.compile("\\s*\\(AR v\\d\\)\\s*$");
    private static final Pattern MODE = Pattern.compile("(?i)^(Secure|Paranoid|Burst|Fast)$");
    private static final String[] MONTHS = {"january", "february", "march", "april", "may", "june", "july", "august",
        "september", "october", "november", "december"};

    /** Null unless the text is an EAC extraction log with at least one ripped track or range. */
    static RipLog.Disc parse(String text) {
        RipLog.Disc d = english(text);
        return d != null ? d : structural(text);
    }

    /** EL1's English reader, unchanged: null unless an English EAC per-track log. */
    static RipLog.Disc english(String text) {
        if (text == null) return null;
        String[] lines = text.replace("\r", "").split("\n");
        if (lines.length == 0) return null;
        Matcher v = VERSION.matcher(lines[0].trim());
        if (!v.find()) return null;
        String dateLine = null;
        for (String l : lines) if (l.trim().startsWith("EAC extraction logfile from")) { dateLine = l.trim(); break; }
        if (dateLine == null) return null;

        RipLog.Disc d = new RipLog.Disc();
        d.english = true;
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
            if (t == null) {
                if (TOC_ROW.matcher(raw).matches()) d.tocTracks++;
                else header(d, l);
                continue;
            }
            if (l.startsWith("Filename ")) t.fileBase = RipLog.base(l.substring("Filename ".length()));
            else if ((m = PEAK.matcher(l)).find()) t.peakPercent = Double.parseDouble(m.group(1));
            else if ((m = QUALITY.matcher(l)).find()) t.qualityPercent = Double.parseDouble(m.group(1));
            else if ((m = TEST_CRC.matcher(l)).find()) t.testCrc = m.group(1).toUpperCase(java.util.Locale.US);
            else if ((m = COPY_CRC.matcher(l)).find()) t.copyCrc = m.group(1).toUpperCase(java.util.Locale.US);
            else if ((m = AR_OK.matcher(l)).find()) { t.arAccurate = true; t.arConfidence = Integer.parseInt(m.group(1)); }
            else if (l.startsWith("Track not present") || l.startsWith("Cannot be verified") || l.contains("differs")) t.arLine = l;
            else if (l.equals("Copy OK")) t.copyOk = true;
            else if (l.startsWith("Suspicious position")) t.suspicious = true;
        }
        if (d.tracks.isEmpty()) return null;
        boolean anySuspicious = finish(d);
        d.noErrors = noErrorsLine && !anySuspicious;
        d.summary = englishSummary(d.allAccurate, noErrorsLine);
        return d;
    }

    /** EL2: any language, per-track or whole-disc, read from the log's structure. Null when it has no ripped file. */
    static RipLog.Disc structural(String text) {
        if (text == null) return null;
        String[] lines = text.replace("\r", "").split("\n");
        if (lines.length == 0) return null;
        Matcher v = VERSION.matcher(lines[0].trim());
        if (!v.find()) return null;

        RipLog.Disc d = new RipLog.Disc();
        d.source = RipLog.Source.EAC;
        d.app = "EAC " + v.group(1);
        for (int i = 1; i < Math.min(lines.length, 8); i++) {
            Matcher m = DATE_ANY.matcher(lines[i]);
            if (m.find()) {
                d.when = shortDate(m.group(1), m.group(2), m.group(3));
                d.english = lines[i].trim().startsWith("EAC extraction logfile from");
                break;
            }
        }

        RipLog.Track t = null;
        boolean closed = false, ctdb = false, plugin = false, inAr = false;
        List<String> after = new ArrayList<>();   // the log's own lines after the last block: its closing verdict
        String prev = null;                         // the previous non-empty line, untrimmed
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty()) continue;
            if (PLUGIN.matcher(l).matches()) { ctdb = l.startsWith("---- CUETools DB Plugin"); plugin = true; t = null; prev = raw; continue; }
            if (plugin) {
                if (ctdb) {
                    if (l.contains("database access error")) d.ctdbError = true;
                    Matcher m = CTDB_ROW.matcher(l);
                    if (m.find()) {
                        int n = Integer.parseInt(m.group(1)), ok = Integer.parseInt(m.group(2)), all = Integer.parseInt(m.group(3));
                        if (d.range) d.rangeCtdb.put(n, new int[]{ok, all});
                        else {
                            RipLog.Track ct = byNumber(d, n);
                            if (ct != null) { ct.ctdbMatched = ok; ct.ctdbTotal = all; }
                        }
                    }
                }
                continue;
            }
            Matcher f = FILE_LINE.matcher(raw);
            if (f.matches()) {
                t = new RipLog.Track();
                t.fileBase = RipLog.base(f.group(1));
                Matcher h = prev == null || Character.isWhitespace(prev.charAt(0)) ? null : HEADING_NUM.matcher(prev.trim());
                if (h != null && h.matches()) t.number = Integer.parseInt(h.group(1));
                else { t.number = 0; d.range = true; }
                if (prev != null && !after.isEmpty() && after.get(after.size() - 1).equals(prev.trim())) after.remove(after.size() - 1);
                d.tracks.add(t);
                closed = false;
                prev = raw;
                continue;
            }
            if (t != null && !closed) {
                Matcher m;
                if (SUSPICIOUS_TIME.matcher(l).find()) { t.suspicious = true; t.notes.add(l); continue; }
                if (l.contains("(AR v") || l.contains("AccurateRip")) {   // the brand name stays untranslated
                    if (d.english && (m = AR_OK.matcher(l)).find()) { t.arAccurate = true; t.arConfidence = Integer.parseInt(m.group(1)); }
                    else t.arLine = l;
                } else if (t.peakPercent == null && (m = PERCENT.matcher(l)).find()) {
                    t.peakPercent = Double.parseDouble(m.group(1).replace(',', '.'));
                } else if (t.qualityPercent == null && (m = PERCENT.matcher(l)).find()) {
                    // EAC writes the peak first, then the track (or range) quality: the second "%" in the block
                    t.qualityPercent = Double.parseDouble(m.group(1).replace(',', '.'));
                } else if ((m = HEX_END.matcher(l)).matches()) {
                    String crc = m.group(1).toUpperCase(java.util.Locale.US);
                    if (t.copyCrc == null) t.copyCrc = crc; else { t.testCrc = t.copyCrc; t.copyCrc = crc; }   // EAC: Test, then Copy
                } else if (OK_END.matcher(l).find()) {
                    t.copyOk = true;
                    closed = true;
                } else if (t.copyCrc != null) {
                    // the block's closing line, not "OK" ("Copy finished", "kopie dokončena"): kept as written
                    t.notes.add(l);
                    closed = true;
                }
            } else if (!d.tracks.isEmpty()) {
                Matcher m = RANGE_AR_EN.matcher(l);
                boolean marker = l.contains("(AR v") || l.contains("AccurateRip");   // the brand name stays untranslated
                if (d.range && m.find()) {
                    d.rangeAr.put(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
                    d.arSeen = inAr = true;
                } else if (d.range && marker) {
                    // EL3 (Václav 12/16): AccurateRip ran, in any language. Its result lines are kept as written (the
                    // heading is dropped), so the verdict can point at them instead of claiming "not checked".
                    d.arSeen = inAr = true;
                    if (AR_RESULT.matcher(l).find()) d.rangeArLines.add(arText(l));
                } else if (d.range && inAr && AR_RESULT.matcher(l).find()) {
                    d.rangeArLines.add(arText(l));   // a numbered line inside the AccurateRip section with no tag of its own
                } else if (!l.contains("(AR v")) after.add(l);
            } else if (TOC_ROW.matcher(raw).matches()) {
                d.tocTracks++;
            } else {
                header(d, l);
            }
            prev = raw;
        }
        if (d.tracks.isEmpty()) return null;
        boolean anySuspicious = finish(d);
        if (d.english) {
            boolean noErrorsLine = after.contains("No errors occurred");
            d.allAccurate = after.contains("All tracks accurately ripped");
            d.noErrors = noErrorsLine && !anySuspicious;
            d.summary = englishSummary(d.allAccurate, noErrorsLine);
        } else {
            d.noErrors = !anySuspicious;
            // the log's own closing words, as written; the last one is its "end of report" line
            if (after.size() > 1) d.summary = String.join(" · ", after.subList(0, after.size() - 1));
        }
        return d;
    }

    /** An AccurateRip result line as written: one space between words, without its [checksums] and "(AR v2)" tag. */
    private static String arText(String l) {
        int b = l.indexOf(" [");
        String s = b > 0 ? l.substring(0, b) : AR_TAG.matcher(l).replaceFirst("");
        return s.trim().replaceAll("\\s+", " ");
    }

    /** Marks tracks with a missing Copy OK or Test/Copy CRCs that differ; true when any track is suspicious. */
    private static boolean finish(RipLog.Disc d) {
        boolean anySuspicious = false;
        for (RipLog.Track x : d.tracks) {
            if (!x.copyOk) x.suspicious = true;
            if (x.testCrc != null && x.copyCrc != null && !x.testCrc.equals(x.copyCrc)) x.suspicious = true;
            anySuspicious |= x.suspicious;
        }
        return anySuspicious;
    }

    private static String englishSummary(boolean allAccurate, boolean noErrorsLine) {
        StringBuilder s = new StringBuilder();
        if (allAccurate) s.append("All tracks accurately ripped");
        if (noErrorsLine) s.append(s.length() > 0 ? " · " : "").append("No errors occurred");
        return s.length() > 0 ? s.toString() : null;
    }

    /** "15 Dec 2026" for an English month, else the log's own words ("19. Duben 2025"). */
    private static String shortDate(String day, String month, String year) {
        for (String m : MONTHS) if (m.equalsIgnoreCase(month)) return day + " " + month.substring(0, 3) + " " + year;
        return day + ". " + month + " " + year;
    }

    /** Header lines: "Key : value", colon padded with spaces. Drive and mode found by shape, so any language works. */
    private static void header(RipLog.Disc d, String l) {
        int c = l.indexOf(" : ");
        if (c < 0) return;
        String k = l.substring(0, c).trim(), val = l.substring(c + 3).trim();
        int a = val.indexOf("Adapter:");
        if (k.equals("Used drive") || (a >= 0 && d.drive == null)) {
            if (a >= 0) val = val.substring(0, a);
            d.drive = val.trim().replaceAll("\\s+", " ");
        } else if (k.equals("Read mode") || (d.mode == null && MODE.matcher(val).matches())) {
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
