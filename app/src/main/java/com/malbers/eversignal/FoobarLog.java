package com.malbers.eversignal;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * Matching is all or nothing: the log must list exactly as many tracks as the album has, and every file must find its
 * own line: by number and title, else by title, else by number and length (FL3, see pair()). An SACD ISO, whose names
 * may only be "Track n", goes by number. Anything less and the log is ignored: a wrong DR is worse than none. Read
 * only; it never writes anything.
 */
final class FoobarLog {
    private FoobarLog() {}

    static final class Row {
        final int number, secs; final String title; final double dr, peakDb, rmsDb;   // number -1 = the log has none
        Row(int number, String title, double dr, double peakDb, double rmsDb, int secs) {
            this.number = number; this.title = title; this.dr = dr; this.peakDb = peakDb; this.rmsDb = rmsDb; this.secs = secs;
        }
    }

    // FL3: the track is "01-", "01/10-", or "?-" for a file with no track-number tag
    private static final Pattern ROW = Pattern.compile(
        "^DR(\\d+)\\s+(-?\\d+(?:\\.\\d+)?)\\s*dB(?:FS)?\\s+(-?\\d+(?:\\.\\d+)?)\\s*dB(?:FS)?\\s+(\\d+(?::\\d{2}){1,2})\\s+"
            + "(\\?|\\d+)(?:/\\d+)?\\s*-\\s*(.*?)\\s*$");
    private static final Pattern NAME = Pattern.compile("(?i)^foo_dr.*\\.txt$");

    static boolean isLogName(String name) { return name != null && NAME.matcher(name).matches(); }

    /** The track rows of a log (every "Analyzed" section). Lines with \r endings are fine. */
    static List<Row> parse(List<String> lines) {
        List<Row> out = new ArrayList<>();
        for (String raw : lines) {
            Matcher m = ROW.matcher(raw.replace("\r", ""));
            if (!m.matches()) continue;
            // FL3: with no tag foobar writes the file name after "?-", which often starts with the number
            String title = m.group(6);
            int number = m.group(5).equals("?") ? leadingNumber(title) : Integer.parseInt(m.group(5));
            int secs = 0;
            for (String part : m.group(4).split(":")) secs = secs * 60 + Integer.parseInt(part);
            out.add(new Row(number, title,
                Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3)), secs));
        }
        return out;
    }

    /**
     * Letters and digits only, lower case: "The Man's Too Strong" and "07 - The Man's Too Strong.flac" compare.
     * FL3: accents don't count either ("coracao" = "coração"); NFD splits them off the letter.
     */
    static String norm(String s) {
        return s == null ? "" : Normalizer.normalize(s, Normalizer.Form.NFD).toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    /** The leading track number of a file or ISO-track name ("09 - Brothers In Arms [1].flac", "02 Piano Man"), or -1. */
    static int leadingNumber(String name) {
        Matcher m = Pattern.compile("^\\s*(\\d{1,3})").matcher(name == null ? "" : name);
        return m.find() ? Integer.parseInt(m.group(1)) : -1;
    }

    /** How long a track is, in whole seconds, or -1 when unknown. Only asked for tracks whose title doesn't settle it. */
    interface Lengths { int secs(int track); }

    /** The log rounds to a second, and the file header may round the other way. */
    static final int LENGTH_SLACK = 2;

    static Row[] match(List<Row> rows, List<String> trackNames, boolean byNumberOnly) {
        return match(rows, trackNames, byNumberOnly, null);
    }

    /**
     * rows matched to the album's track names, index for index, or null when anything doesn't line up.
     * byNumberOnly = an SACD ISO (the names come from the disc or the queue and may be "Track n").
     */
    static Row[] match(List<Row> rows, List<String> trackNames, boolean byNumberOnly, Lengths lengths) {
        if (rows == null || trackNames == null || rows.isEmpty() || rows.size() != trackNames.size()) return null;
        Row[] strict = strict(rows, trackNames, byNumberOnly);
        return strict != null || byNumberOnly ? strict : pair(rows, trackNames, lengths);
    }

    /** Every track number lines up, and (except on an ISO) every title is in its file name. */
    private static Row[] strict(List<Row> rows, List<String> trackNames, boolean byNumberOnly) {
        Map<Integer, Row> byNumber = new HashMap<>();
        // a number twice is usually a 2-disc album in one folder, its tags restarting at 1 on disc 2 (FL2, Michael's
        // Physical Graffiti): pair() goes by title. An ISO's names may be only "Track n", so there the log is ignored.
        for (Row r : rows) if (byNumber.put(r.number, r) != null) return null;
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
     * FL2 + FL3 (Michael 2026-12-23: 47 of 258 albums on his Gen 2 had a log that was ignored): files and lines paired
     * in three steps. No line is used twice, and one file left without a line drops the whole log.
     *  1. the line whose title the file name contains, the longest such title ("Sick" and "Sick Again"); the same title
     *     twice ("In the Flesh?" and "In the Flesh" on The Wall) goes by the track number
     *  2. a title cut short or worded differently ("(Album Ver)"): same track number AND same length
     *  3. one file and one line left over: same length
     */
    private static Row[] pair(List<Row> rows, List<String> names, Lengths lengths) {
        Row[] out = new Row[names.size()];
        Set<Row> used = new HashSet<>();
        for (int i = 0; i < out.length; i++) {
            Row r = byTitle(rows, names.get(i));
            if (r != null && used.add(r)) out[i] = r;
        }
        for (int i = 0; i < out.length; i++) {
            int num = leadingNumber(names.get(i));
            if (out[i] != null || num < 0) continue;
            Row only = null;
            int fits = 0;
            for (Row r : rows) if (r.number == num && !used.contains(r)) { only = r; fits++; }
            if (fits == 1 && sameLength(only, lengths, i)) { out[i] = only; used.add(only); }
        }
        int left = -1;
        for (int i = 0; i < out.length; i++) {
            if (out[i] != null) continue;
            if (left >= 0) return null;   // two or more left: pairing them would be a guess
            left = i;
        }
        if (left < 0) return out;
        for (Row r : rows) if (!used.contains(r) && sameLength(r, lengths, left)) out[left] = r;
        return out[left] == null ? null : out;
    }

    private static Row byTitle(List<Row> rows, String fileName) {
        String name = norm(fileName);
        int best = 0;
        List<Row> fits = new ArrayList<>();
        for (Row r : rows) {
            String t = norm(r.title);
            if (t.isEmpty() || t.length() < best || !name.contains(t)) continue;
            if (t.length() > best) { best = t.length(); fits.clear(); }
            fits.add(r);
        }
        if (fits.size() == 1) return fits.get(0);
        int num = leadingNumber(fileName);
        Row byNumber = null;
        for (Row r : fits) if (r.number == num) { if (byNumber != null) return null; byNumber = r; }
        return byNumber;
    }

    private static boolean sameLength(Row r, Lengths lengths, int track) {
        int s = lengths == null ? -1 : lengths.secs(track);
        return s >= 0 && Math.abs(s - r.secs) <= LENGTH_SLACK;
    }

    /** The foo_dr*.txt files in a folder, newest first (null-safe). */
    static List<File> logsIn(File folder) {
        File[] fs = folder == null ? null : folder.listFiles(x -> x.isFile() && isLogName(x.getName()) && x.canRead());
        if (fs == null) return new ArrayList<>();
        Arrays.sort(fs, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return Arrays.asList(fs);
    }

    /** The first log in the folder that matches the album, or null. Small text files only (a log is ~1-2 KB). */
    static Row[] find(File folder, List<String> trackNames, boolean byNumberOnly, Lengths lengths) {
        for (File log : logsIn(folder)) {
            if (log.length() > 256 * 1024) continue;
            try {
                String text = new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8);
                Row[] m = match(parse(Arrays.asList(text.split("\n"))), trackNames, byNumberOnly, lengths);
                if (m != null) return m;
            } catch (Exception ignored) { }
        }
        return null;
    }
}
