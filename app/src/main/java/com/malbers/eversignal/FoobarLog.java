package com.malbers.eversignal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1.0.20-beta.5 (F6, Pierre C. 12/12 + Michael: "read the foobar file out of the folder, and use those DR scores"):
 * a foobar2000 DR Meter log kept in the album folder. Any file named foo_dr*.txt counts (Michael: a renamed
 * "foo_dr-brothers-in-arms.txt" too), so the owner instruction is simply "keep foobar's foo_dr*.txt in the album folder".
 *
 * Two formats seen (both read here): foobar 2.24.3 / DR Meter 1.0.8 writes "dBFS", foobar 1.6.10 / DR Meter 1.1.1
 * writes "dB". A row: "DR18      -5.16 dBFS   -24.73 dBFS      5:12 01-So Far Away".
 *
 * Matching is all or nothing: the log must list exactly as many tracks as the album has, every track number must
 * line up, and (except on an SACD ISO, whose names may only be "Track n") the log's title must appear in the file
 * name. Anything less and the log is ignored: a wrong DR is worse than none. Read only; it never writes anything.
 */
final class FoobarLog {
    private FoobarLog() {}

    static final class Row {
        final int number; final String title; final double dr, peakDb, rmsDb;
        Row(int number, String title, double dr, double peakDb, double rmsDb) {
            this.number = number; this.title = title; this.dr = dr; this.peakDb = peakDb; this.rmsDb = rmsDb;
        }
    }

    private static final Pattern ROW = Pattern.compile(
        "^DR(\\d+)\\s+(-?\\d+(?:\\.\\d+)?)\\s*dB(?:FS)?\\s+(-?\\d+(?:\\.\\d+)?)\\s*dB(?:FS)?\\s+\\d+(?::\\d{2}){1,2}\\s+(\\d+)\\s*-\\s*(.*?)\\s*$");
    private static final Pattern NAME = Pattern.compile("(?i)^foo_dr.*\\.txt$");

    static boolean isLogName(String name) { return name != null && NAME.matcher(name).matches(); }

    /** The track rows of a log (every "Analyzed" section). Lines with \r endings are fine. */
    static List<Row> parse(List<String> lines) {
        List<Row> out = new ArrayList<>();
        for (String raw : lines) {
            Matcher m = ROW.matcher(raw.replace("\r", ""));
            if (!m.matches()) continue;
            out.add(new Row(Integer.parseInt(m.group(4)), m.group(5),
                Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3))));
        }
        return out;
    }

    /** Letters and digits only, lower case: "The Man's Too Strong" and "07 - The Man's Too Strong.flac" compare. */
    static String norm(String s) { return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", ""); }

    /** The leading track number of a file or ISO-track name ("09 - Brothers In Arms [1].flac", "02 Piano Man"), or -1. */
    static int leadingNumber(String name) {
        Matcher m = Pattern.compile("^\\s*(\\d{1,3})").matcher(name == null ? "" : name);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /**
     * rows matched to the album's track names, index for index, or null when anything doesn't line up.
     * byNumberOnly = an SACD ISO (the names come from the disc or the queue and may be "Track n").
     */
    static Row[] match(List<Row> rows, List<String> trackNames, boolean byNumberOnly) {
        if (rows == null || trackNames == null || rows.isEmpty() || rows.size() != trackNames.size()) return null;
        Map<Integer, Row> byNumber = new HashMap<>();
        for (Row r : rows) {
            if (byNumber.put(r.number, r) != null) {
                // 1.0.21-beta.4-6 (FL2, Michael's Physical Graffiti): a number twice is usually a 2-disc album in one
                // folder, its tags restarting at 1 on disc 2. Match by title instead, just as strictly. An ISO's
                // names may be only "Track n", so there a repeated number still means the log is ignored.
                return byNumberOnly ? null : matchByTitle(rows, trackNames);
            }
        }
        Row[] out = new Row[trackNames.size()];
        for (int i = 0; i < out.length; i++) {
            String name = trackNames.get(i);
            Row r = byNumber.get(leadingNumber(name));
            if (r == null) return null;
            if (!byNumberOnly) {
                String t = norm(r.title);
                if (t.isEmpty() || !norm(name).contains(t)) return null;
            }
            out[i] = r;
        }
        return out;
    }

    /**
     * FL2: each file takes the log line whose title its name contains, the longest such title when several fit
     * ("Sick" and "Sick Again"). All or nothing: every file finds a line, no line is used twice, and the counts are
     * equal (checked by the caller), so every line is used exactly once.
     */
    static Row[] matchByTitle(List<Row> rows, List<String> trackNames) {
        Row[] out = new Row[trackNames.size()];
        java.util.Set<Row> used = new java.util.HashSet<>();
        for (int i = 0; i < out.length; i++) {
            String name = norm(trackNames.get(i));
            Row best = null;
            for (Row r : rows) {
                String t = norm(r.title);
                if (t.isEmpty() || !name.contains(t)) continue;
                if (best == null || t.length() > norm(best.title).length()) best = r;
            }
            if (best == null || !used.add(best)) return null;
            out[i] = best;
        }
        return out;
    }

    /** The foo_dr*.txt files in a folder, newest first (null-safe). */
    static List<File> logsIn(File folder) {
        File[] fs = folder == null ? null : folder.listFiles(x -> x.isFile() && isLogName(x.getName()) && x.canRead());
        if (fs == null) return new ArrayList<>();
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return Arrays.asList(fs);
    }

    /** The first log in the folder that matches the album, or null. Small text files only (a log is ~1-2 KB). */
    static Row[] find(File folder, List<String> trackNames, boolean byNumberOnly) {
        for (File log : logsIn(folder)) {
            if (log.length() > 256 * 1024) continue;
            try {
                String text = new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8);
                Row[] m = match(parse(Arrays.asList(text.split("\n"))), trackNames, byNumberOnly);
                if (m != null) return m;
            } catch (Exception ignored) { }
        }
        return null;
    }
}
