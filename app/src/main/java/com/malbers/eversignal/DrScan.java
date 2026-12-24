package com.malbers.eversignal;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 1.0.12.12: Dynamic Range, on demand (Pierre C.). Michael 2026-11-22: two buttons, "Measure track" and
 * "Measure album", in Detail; the track's DR also in the Simple view once measured. Decoding is the
 * EversoloStats 0.3.1 probe, proven on the A6 Gen 1 the same day: matches foobar's DR Meter 1.0.8 to 0.01 dB,
 * ~25x real time for 24/192 FLAC while music plays, no audible effect on playback.
 *
 * Results are cached per file (path + size + modified time): measured once, shown instantly after that.
 */
final class DrScan {
    private DrScan() {}

    static final String[] AUDIO = {".flac", ".wav", ".m4a", ".alac", ".mp3", ".aif", ".aiff", ".aac", ".ogg", ".opus",
        ".dsf", ".dff"};   // 1.0.19-beta.4: DSD via DsdDecoder (plain Java), SACD ISO still not

    static final class Item {
        final String name; final double dr, peakDb, rmsDb;
        /** 1.0.20-beta.5 (F6): read from a foobar DR Meter log in the album folder, not measured by EverSignal. */
        final boolean foobar;
        Item(String name, double dr, double peakDb, double rmsDb) { this(name, dr, peakDb, rmsDb, false); }
        Item(String name, double dr, double peakDb, double rmsDb, boolean foobar) {
            this.name = name; this.dr = dr; this.peakDb = peakDb; this.rmsDb = rmsDb; this.foobar = foobar;
        }
        int rounded() { return (int) Math.round(dr); }
    }

    /** The album folder as the view shows it. */
    static final class Album {
        final String folder;
        int total, done, failed;
        int fromFoobar;   // 1.0.20-beta.5 (F6): how many of items came from a foobar log
        boolean running;
        // 1.0.19 (Michael's crash, Blood, Sweat & Tears, track 7): the measuring thread adds to these while the screen
        // draws them, so they are copy-on-write (safe to read while one is added) and the screen draws from rows().
        final List<Item> items = new java.util.concurrent.CopyOnWriteArrayList<>();
        final List<String> failedNames = new java.util.concurrent.CopyOnWriteArrayList<>();   // 1.0.14 (Pierre C.): name the files that can't be read
        String failWhy;                                         // fix14: why the first unreadable file failed (plain words)
        // 1.0.20 (Václav H., Era "The Mass", DST64: every row said "can't read" and read like an error): the short
        // reason per unreadable file, keyed by name. Missing = a real read failure, shown as "can't read".
        final java.util.Map<String, String> failedLabel = new java.util.concurrent.ConcurrentHashMap<>();
        Album(String folder) { this.folder = folder; }
        /** 1.0.20-beta.3-3 (Michael): the files' own type(s), "FLAC" / "FLAC + WAV" / "mixed"; null = not known. */
        volatile String formats;
        /** When this album's measuring started (System.currentTimeMillis), for the running clock; 0 = not running. */
        volatile long startedAt;
        /**
         * 1.0.21-beta.3 (F7, Pierre C.): how long measuring the whole album took, set once it finishes with at least
         * one track measured here (0 = nothing measured this time: all cached, all from foobar, or cancelled).
         */
        volatile long tookMs;

        /** 1.0.20: one unreadable file: counted, named, and given its short row label ("DST not supported"). */
        void addFailed(File f) {
            String n = nameOf(f), why = whyUnreadable(f);
            failed++;
            failedNames.add(n);
            if (failWhy == null) failWhy = why;
            failedLabel.put(n, rowLabel(why));
        }
        /** Album DR = the rounded average of the tracks' rounded DRs, as foobar's album "Official DR value". Null until all are in. */
        Integer value() {
            List<Item> it = new ArrayList<>(items);   // one snapshot: the size and the sum come from the same list
            if (it.isEmpty() || it.size() + failed < total) return null;
            double s = 0;
            for (Item i : it) s += i.rounded();
            return (int) Math.round(s / it.size());
        }

        /** One consistent view for one draw: the rows and their short names always match in count. */
        static final class Rows {
            final List<Item> items; final List<String> failedNames; final List<String> shortNames;
            final List<String> failedLabels;   // 1.0.20: same order as failedNames
            Rows(List<Item> items, List<String> failedNames, List<String> shortNames, List<String> failedLabels) {
                this.items = items; this.failedNames = failedNames; this.shortNames = shortNames; this.failedLabels = failedLabels;
            }
        }

        Rows rows() {
            List<Item> it = new ArrayList<>(items);
            List<String> fn = new ArrayList<>(failedNames);
            List<String> names = new ArrayList<>();
            for (Item i : it) names.add(i.name);
            names.addAll(fn);
            List<String> labels = new ArrayList<>();
            for (String n : fn) { String l = failedLabel.get(n); labels.add(l != null ? l : CANT_READ); }
            return new Rows(it, fn, shortNames(names), labels);
        }
    }

    /**
     * 1.0.12.13: names for the per-track list without what they all share (Michael: "Mostly Piano - 10 - Ashokan
     * Farewell - " on every line cut off the part that differs) and without the extension. The shared part is cut
     * back to a separator, so "01 - A" / "02 - B" keep their numbers.
     */
    static List<String> shortNames(List<String> names) {
        List<String> base = new ArrayList<>();
        for (String n : names) { int dot = n.lastIndexOf('.'); base.add(dot > 0 ? n.substring(0, dot) : n); }
        if (base.size() < 2) return base;
        String p = base.get(0);
        for (String n : base) { int k = 0; while (k < p.length() && k < n.length() && p.charAt(k) == n.charAt(k)) k++; p = p.substring(0, k); }
        int cut = p.length();
        while (cut > 0 && " -_.".indexOf(p.charAt(cut - 1)) < 0) cut--;   // back to a separator
        List<String> out = new ArrayList<>();
        for (String n : base) { String r = n.substring(cut).trim(); out.add(r.isEmpty() ? n : r); }
        return out;
    }

    /** 1.0.14 (Pierre C.): the album as a text log, laid out like foobar's DR Meter log. Tracks in file order. */
    static String log(Album a, String app) {
        StringBuilder b = new StringBuilder();
        String line = "--------------------------------------------------------------------------------\n";
        b.append(app).append(" DR log (same method as foobar's DR Meter)\n");
        b.append("Folder: ").append(a.folder).append('\n');
        b.append("Saved: ").append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new java.util.Date())).append('\n');
        b.append(line).append(String.format(Locale.US, "%-8s %10s %11s    %s%n", "DR", "Peak", "RMS", "Track")).append(line);
        List<String[]> rows = new ArrayList<>();
        for (Item i : a.items) rows.add(new String[]{i.name, String.format(Locale.US, "DR%-6d %7.2f dB %8.2f dB    ", i.rounded(), i.peakDb, i.rmsDb)});
        for (String n : a.failedNames) {
            String l = a.failedLabel.get(n);
            rows.add(new String[]{n, String.format(Locale.US, "%-31s", l != null ? l : CANT_READ)});
        }
        rows.sort((x, y) -> x[0].compareToIgnoreCase(y[0]));
        for (String[] r : rows) b.append(r[1]).append(r[0]).append('\n');
        b.append(line);
        b.append("Number of tracks:  ").append(a.items.size() + a.failedNames.size()).append('\n');
        Integer v = a.value();
        b.append("Official DR value: ").append(v == null ? "incomplete (measure the whole album)" : "DR" + v).append('\n');
        if (a.tookMs > 0) b.append("Measuring time:    ").append(ScreenView.clock(a.tookMs)).append('\n');   // 1.0.24 (OW18)
        return b.toString();
    }

    /** 1.0.14 (Pierre C.): DSD is local music too, but Android has no decoder for it, so DR says so instead of nothing. */
    static boolean isDsd(String n) {
        if (n == null) return false;
        String l = n.toLowerCase(Locale.US);
        return l.endsWith(".dsf") || l.endsWith(".dff") || l.endsWith(".iso");   // 1.0.15: SACD ISO (Michael, Ultra)
    }

    static final String CANT_READ = "can't read";

    /**
     * 1.0.20 (Václav H. + Michael: plain "DST" is fuzzy): the short label on a file's row in the DR list. A DST-compressed
     * file is a known limit, not a broken file, so its row says so; anything else keeps "can't read".
     */
    static String rowLabel(String why) {
        return why != null && why.startsWith("DST-compressed") ? "DST not supported" : CANT_READ;
    }

    /** 1.0.14: why a file couldn't be measured, in plain words. Reads only the file header. */
    static String whyUnreadable(File f) {
        if (isIsoTrack(f)) {
            SacdIso.Area a = isoArea(isoOf(f));
            return a != null && a.dst ? "DST-compressed SACD can't be measured yet" : "Couldn't read this SACD track";
        }
        if (f != null && isDsdFile(f.getName())) {
            try { DsdDecoder.readHeader(f); } catch (Exception e) {
                return e.getMessage() != null && e.getMessage().contains("DST") ? "DST-compressed DSD can't be measured yet" : "Couldn't read this DSD file";
            }
            return "Couldn't read this DSD file";
        }
        return whyForCodec(f != null && M4aCodec.isM4a(f.getName()) ? M4aCodec.sniff(f) : null);
    }

    /** 1.0.18-beta.3 (B6, measured 2026-12-03: a synthetic and a real ALAC 24/96 both fail on the A6): plain words per codec. */
    static String whyForCodec(String c) {
        if ("ec-3".equals(c)) return "Dolby (E-AC-3) can't be decoded on this player";
        if ("ac-3".equals(c)) return "Dolby (AC-3) can't be decoded on this player";
        if ("ac-4".equals(c)) return "Dolby (AC-4) can't be decoded on this player";
        if ("alac".equals(c)) return "Apple Lossless (ALAC) can't be decoded on this player";
        return "Android couldn't decode this file";
    }

    static boolean isAudio(String n) {
        if (n == null) return false;
        String l = n.toLowerCase(Locale.US);
        for (String a : AUDIO) if (l.endsWith(a)) return true;
        return false;
    }

    // ---- 1.0.19-beta.8: SACD ISO tracks as virtual files "<iso path>#<n>" (n = 1-based track of the measured area)

    static boolean isIso(String n) { return n != null && n.toLowerCase(Locale.US).endsWith(".iso"); }

    static File isoTrackFile(File iso, int n) { return new File(iso.getPath() + "#" + n); }

    static boolean isIsoTrack(File f) { return f != null && f.getPath().matches("(?i).*\\.iso#\\d+$"); }

    static File isoOf(File f) { String p = f.getPath(); return new File(p.substring(0, p.lastIndexOf('#'))); }

    static int isoNumber(File f) { String p = f.getPath(); return Integer.parseInt(p.substring(p.lastIndexOf('#') + 1)); }

    /** Track titles from the player's queue, by "<iso path>#<n>". */
    private static final Map<String, String> ISO_TITLES = new java.util.concurrent.ConcurrentHashMap<>();
    static void isoTitle(String isoPath, int n, String title) { if (title != null && !title.isEmpty()) ISO_TITLES.put(isoPath + "#" + n, title); }

    /** 1.0.20-beta.3-3: titles from each ISO's own track text, by ISO path, filled when the ISO is first read (isoArea). */
    private static final Map<String, List<String>> DISC_TITLES = new java.util.concurrent.ConcurrentHashMap<>();
    static void discTitles(String isoPath, List<String> titles) { if (titles != null && !titles.isEmpty()) DISC_TITLES.put(isoPath, titles); }

    /** What a file is called in the DR list: its file name, or for an ISO track "02 Piano Man". */
    static String nameOf(File f) {
        if (!isIsoTrack(f)) return f.getName();
        int n = isoNumber(f);
        String title = ISO_TITLES.get(f.getPath());   // the player's queue first: what its own screen shows
        if (title == null) {   // 1.0.20-beta.3-3: else the disc's own text (cache only, never file IO here)
            List<String> d = DISC_TITLES.get(isoOf(f).getPath());
            if (d != null && n >= 1 && n <= d.size()) title = d.get(n - 1);
        }
        return String.format(Locale.US, "%02d %s", n, title != null ? title : "Track " + n);
    }

    /** The album a DR file belongs to: its folder, or for an ISO track the ISO itself. */
    /**
     * 1.0.20-beta.3-3 (Michael: "in the DR screen I'd like to see the format"): the measured file's own type, from its
     * name, and for .m4a from the codec inside (m4aCodec, from M4aCodec.sniff). Unknown inside an .m4a = "M4A", never a guess.
     */
    static String formatLabel(String name, String m4aCodec) {
        if (name == null) return null;
        String l = name.toLowerCase(Locale.US);
        if (l.matches("(?s).*\\.iso#\\d+$")) return "SACD ISO";
        if (M4aCodec.isM4a(l)) return "alac".equals(m4aCodec) ? "ALAC" : "mp4a".equals(m4aCodec) ? "AAC" : "M4A";
        if (l.endsWith(".aif") || l.endsWith(".aiff")) return "AIFF";
        int dot = l.lastIndexOf('.'), slash = l.lastIndexOf('/');
        return dot > slash && dot < l.length() - 1 ? l.substring(dot + 1).toUpperCase(Locale.US) : null;
    }

    /** Reads an .m4a's codec (file IO: never on the screen thread). */
    static String formatLabel(File f) {
        if (f == null) return null;
        return formatLabel(f.getPath(), M4aCodec.isM4a(f.getName()) ? M4aCodec.sniff(f) : null);
    }

    /** The album's types: one ("FLAC"), two ("FLAC + WAV", first seen first), more = "mixed"; none = null. */
    static String formatsLabel(java.util.Collection<String> labels) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>();
        for (String x : labels) if (x != null) set.add(x);
        if (set.isEmpty()) return null;
        if (set.size() > 2) return "mixed";
        return String.join(" + ", set);
    }

    static String formatsOf(File[] fs) {
        List<String> l = new ArrayList<>();
        if (fs != null) for (File f : fs) l.add(formatLabel(f));
        return formatsLabel(l);
    }

    /** 1.0.19-beta.9 (Václav H.'s "(1 tracks)"): "1 track", "2 tracks". */
    static String trackCount(int n) { return n + (n == 1 ? " track" : " tracks"); }

    static File albumOf(File f) { return isIsoTrack(f) ? isoOf(f) : f.getParentFile(); }

    private static final Map<String, SacdIso.Area> AREAS = new java.util.concurrent.ConcurrentHashMap<>();
    static SacdIso.Area isoArea(File iso) {
        String k = iso.getPath() + "|" + iso.length() + "|" + iso.lastModified();
        SacdIso.Area a = AREAS.get(k);
        if (a == null) {
            try { a = SacdIso.pick(SacdIso.areas(iso)); AREAS.put(k, a); discTitles(iso.getPath(), a.titles); } catch (Exception e) { return null; }
        }
        return a;
    }

    static File[] tracks(File dir) {
        if (dir != null && dir.isFile() && isIso(dir.getName())) {   // an ISO is its own album
            SacdIso.Area a = isoArea(dir);
            if (a == null) return new File[0];
            File[] out = new File[a.tracks.size()];
            for (int i = 0; i < out.length; i++) out[i] = isoTrackFile(dir, i + 1);
            return out;
        }
        File[] f = dir == null ? null : dir.listFiles(x -> x.isFile() && isAudio(x.getName()) && !x.getName().startsWith("."));
        if (f == null) return new File[0];
        Arrays.sort(f, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return f;
    }

    // ---------------------------------------------------------------- cache (one writer: the DR executor)

    private static Map<String, double[]> cache;
    private static File cacheFile;

    static synchronized void init(File filesDir) {
        if (cache != null) return;
        cacheFile = new File(filesDir, "dr-cache.json");
        initTook(filesDir);
        cache = new HashMap<>();
        try {
            if (cacheFile.isFile()) cache.putAll(parse(new String(Files.readAllBytes(cacheFile.toPath()), StandardCharsets.UTF_8)));
        } catch (Exception ignored) { cache.clear(); }
    }

    /** Tests only: forget the in-memory cache so init() reads again. */
    static synchronized void resetForTest() { cache = null; cacheFile = null; dirty = false; took = null; tookFile = null; }

    // 1.0.24 (OW18, Pierre C. 12/15): the album's total measuring time is kept with the album, so "took 10:13" shows on
    // every later visit, not only until the next track plays. Folder -> milliseconds, one small app-private file.
    private static Map<String, Long> took;
    private static File tookFile;

    private static synchronized void initTook(File filesDir) {
        if (took != null || filesDir == null) return;
        tookFile = new File(filesDir, "dr-took.json");
        took = new HashMap<>();
        try {
            if (tookFile.isFile()) {
                JSONObject j = new JSONObject(new String(Files.readAllBytes(tookFile.toPath()), StandardCharsets.UTF_8));
                for (Iterator<String> it = j.keys(); it.hasNext(); ) { String k = it.next(); took.put(k, j.getLong(k)); }
            }
        } catch (Exception ignored) { took.clear(); }
    }

    /** The stored total measuring time for a folder, 0 = none recorded. */
    static synchronized long tookFor(String folder) {
        return took == null || folder == null ? 0 : took.getOrDefault(folder, 0L);
    }

    /** Records one finished pass: a fresh re-measure replaces the stored time, a top-up adds to it. Returns the new total. */
    static synchronized long addTook(String folder, long runMs, boolean fresh) {
        if (took == null || folder == null || runMs <= 0) return runMs;
        long total = (fresh ? 0 : tookFor(folder)) + runMs;
        took.put(folder, total);
        try {
            JSONObject j = new JSONObject();
            for (Map.Entry<String, Long> e : took.entrySet()) j.put(e.getKey(), e.getValue());
            Files.write(tookFile.toPath(), j.toString().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { }
        return total;
    }

    static Map<String, double[]> parse(String json) throws Exception {
        Map<String, double[]> out = new HashMap<>();
        JSONObject j = new JSONObject(json);
        for (Iterator<String> it = j.keys(); it.hasNext(); ) {
            String k = it.next();
            JSONArray a = j.getJSONArray(k);
            out.put(k, new double[]{a.getDouble(0), a.getDouble(1), a.getDouble(2)});
        }
        return out;
    }

    static synchronized String toJson() throws Exception {
        JSONObject j = new JSONObject();
        if (cache != null) for (Map.Entry<String, double[]> e : cache.entrySet()) {
            JSONArray a = new JSONArray();
            for (double d : e.getValue()) a.put(d);
            j.put(e.getKey(), a);
        }
        return j.toString();
    }

    // ---------------------------------------------------------------- 1.0.15-beta.3: backup in Download (Michael)
    // The cache lives in app-private storage, which Android deletes on uninstall: Michael lost DR results that way
    // (2026-11-26). So a copy goes to Download/EverSignal (written by MainActivity through MediaStore, no write
    // permission) and comes back when the private cache is missing. Updates over the top keep the private cache anyway.

    static final String BACKUP_PREFIX = "dr-cache-backup";
    private static boolean dirty;            // results added since the last backup

    static synchronized boolean backupDue() { return dirty && cache != null && !cache.isEmpty(); }
    static synchronized void backedUp() { dirty = false; }

    /** The newest readable backup in dir: "dr-cache-backup.json", or the "(1)" etc. copies Android makes after a reinstall. */
    static File newestBackup(File dir) {
        File[] fs = dir == null ? null : dir.listFiles(x -> x.isFile() && x.getName().startsWith(BACKUP_PREFIX) && x.getName().endsWith(".json") && x.canRead());
        if (fs == null || fs.length == 0) return null;
        File best = fs[0];
        for (File f : fs) if (f.lastModified() > best.lastModified()) best = f;
        return best;
    }

    /**
     * On a fresh install (no private cache file yet), fill the cache from the newest backup in dir. Results already
     * in memory win. Returns how many results came back (0 = nothing to restore or not readable).
     */
    static synchronized int restoreIfFresh(File dir) {
        if (cache == null || cacheFile == null || cacheFile.isFile()) return 0;
        File b = newestBackup(dir);
        if (b == null) return 0;
        try {
            Map<String, double[]> m = parse(new String(Files.readAllBytes(b.toPath()), StandardCharsets.UTF_8));
            int n = 0;
            for (Map.Entry<String, double[]> e : m.entrySet()) if (!cache.containsKey(e.getKey())) { cache.put(e.getKey(), e.getValue()); n++; }
            writeCache();
            return n;
        } catch (Exception e) { return 0; }
    }

    /**
     * 1.0.16-beta.7 (Michael, I1): results measured before 1.0.15 never got a backup, because a backup was only
     * written after the NEXT measure. If the cache has results and Download/EverSignal has no backup, ask for one now.
     */
    static synchronized boolean needBackupNow(File dir) {
        if (cache == null || cache.isEmpty() || newestBackup(dir) != null) return false;
        dirty = true;
        return true;
    }

    private static final java.util.regex.Pattern LOG_ROW =
        java.util.regex.Pattern.compile("^DR(\\d+)\\s+(-?\\d+(?:\\.\\d+)?) dB\\s+(-?\\d+(?:\\.\\d+)?) dB\\s{4}(.+)$");

    /**
     * 1.0.16-beta.7 (Michael, I2): take results back from saved "DR … .txt" logs in dir (the Save to Download files),
     * for tracks the cache doesn't know. A track counts when its file is still there: the result is keyed on the file
     * as it is now. A log saved on another Eversolo names that unit's drive (/storage/FEFD-FF57/…); when that folder
     * doesn't exist here, the same path is tried on each drive under storageRoots, so results carry over between units
     * that hold the same library. The log keeps the rounded DR only, which is what album values use anyway.
     * Returns how many results came in.
     */
    static synchronized int importLogs(File dir, File[] storageRoots) {
        if (cache == null || dir == null) return 0;
        File[] logs = dir.listFiles(x -> x.isFile() && x.getName().startsWith("DR ") && x.getName().endsWith(".txt") && x.canRead());
        if (logs == null) return 0;
        int n = 0;
        for (File log : logs) {
            List<String> lines;
            try { lines = Files.readAllLines(log.toPath(), StandardCharsets.UTF_8); } catch (Exception e) { continue; }
            File folder = null;
            for (String l : lines) {
                if (l.startsWith("Folder: ")) { folder = resolveFolder(l.substring(8).trim(), storageRoots); continue; }
                if (folder == null) continue;
                java.util.regex.Matcher m = LOG_ROW.matcher(l);
                if (!m.matches()) continue;
                File f = new File(folder, m.group(4));
                if (!f.isFile() || cache.containsKey(key(f))) continue;
                cache.put(key(f), new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2)), Double.parseDouble(m.group(3))});
                n++;
            }
        }
        if (n > 0) { dirty = true; writeCache(); }
        return n;
    }

    /** The log's folder as it is, or the same path on another drive ("/storage/<drive>/rest"). Null if neither exists. */
    static File resolveFolder(String path, File[] storageRoots) {
        File f = new File(path);
        if (f.isDirectory()) return f;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^/storage/[^/]+/(.+)$").matcher(path);
        if (!m.matches() || storageRoots == null) return null;
        for (File root : storageRoots) {
            File g = new File(root, m.group(1));
            if (g.isDirectory()) return g;
        }
        return null;
    }

    private static String key(File f) {
        if (isIsoTrack(f)) { File i = isoOf(f); return i.getAbsolutePath() + "|" + i.length() + "|" + i.lastModified() + "#" + isoNumber(f); }
        return f.getAbsolutePath() + "|" + f.length() + "|" + f.lastModified();
    }

    /** 1.0.12.14: an unreadable file is remembered too (DR = -999), so a complete album stays complete after a restart. */
    private static final double UNREADABLE = -999;

    static synchronized Item cached(File f) {
        double[] v = cache == null || f == null ? null : cache.get(key(f));
        return v == null || v[0] == UNREADABLE ? null : new Item(nameOf(f), v[0], v[1], v[2]);
    }

    static synchronized boolean knownUnreadable(File f) {
        double[] v = cache == null || f == null ? null : cache.get(key(f));
        return v != null && v[0] == UNREADABLE;
    }

    static synchronized void put(File f, Item i) {
        if (cache == null) return;
        cache.put(key(f), new double[]{i.dr, i.peakDb, i.rmsDb});
        dirty = true;
        writeCache();
    }

    private static synchronized void writeCache() {
        try {
            File tmp = new File(cacheFile.getPath() + ".tmp");
            try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8)) { w.write(toJson()); }
            if (!tmp.renameTo(cacheFile)) { cacheFile.delete(); tmp.renameTo(cacheFile); }   // write-then-rename: never a half file
        } catch (Exception ignored) { }
    }

    /** The album as far as the cache knows (no decoding): cheap, run on every album change. */
    static Album fromCache(File dir) {
        Album a = new Album(dir.getPath());
        File[] fs = tracks(dir);
        a.total = fs.length;
        a.formats = formatsOf(fs);   // 1.0.20-beta.3-3
        // 1.0.20-beta.5 (F6): a foobar DR Meter log in the album folder fills the tracks EverSignal hasn't measured
        // (our own result always wins; "Re-measure" still measures). An SACD ISO's log sits beside the ISO.
        FoobarLog.Row[] foo = null;
        boolean anyMissing = false;
        for (File f : fs) if (cached(f) == null) { anyMissing = true; break; }
        if (anyMissing && fs.length > 0) {
            boolean iso = dir.isFile();
            List<String> names = new ArrayList<>();
            for (File f : fs) names.add(nameOf(f));
            foo = FoobarLog.find(iso ? dir.getParentFile() : dir, names, iso, k -> lengthSecs(fs[k]));
        }
        for (int k = 0; k < fs.length; k++) {
            File f = fs[k];
            Item i = cached(f);
            if (i != null) { a.items.add(i); a.done++; }
            else if (foo != null) {
                FoobarLog.Row r = foo[k];
                a.items.add(new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb, true));
                a.fromFoobar++; a.done++;
            }
            else if (knownUnreadable(f)) { a.addFailed(f); a.done++; }
        }
        a.tookMs = tookFor(a.folder);   // 1.0.24 (OW18): the album's measuring time, kept with the album, shows on every visit
        return a;
    }

    /** FL3: a file's length in seconds from its header, or -1. Read only when a foobar log's titles don't settle it. */
    static int lengthSecs(File f) {
        if (f == null || isIsoTrack(f)) return -1;
        if (isDsdFile(f.getName())) {
            try {
                DsdDecoder.Info i = DsdDecoder.readHeader(f);
                return (int) Math.round(i.bytesPerChannel * 8.0 / i.dsdRate);
            } catch (Exception e) { return -1; }
        }
        android.media.MediaMetadataRetriever r = new android.media.MediaMetadataRetriever();
        try {
            r.setDataSource(f.getPath());
            String ms = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            return ms == null ? -1 : (int) Math.round(Long.parseLong(ms) / 1000.0);
        } catch (Exception e) {
            return -1;
        } finally {
            try { r.release(); } catch (Exception ignored) { }
        }
    }

    /** 1.0.20-beta.5 (F6, Michael: "This track" said "not measured"): the track's row from the album's foobar log, or null. */
    static Item fromLog(Album a, File f) {
        if (a == null || f == null) return null;
        String n = nameOf(f);
        for (Item i : a.items) if (i.foobar && i.name.equals(n)) return i;
        return null;
    }

    interface Progress { void update(Album a); }
    interface Cancelled { boolean get(); }

    /** One track: cached, or decoded and cached. Null if the file can't be read, or on cancel. */
    static Item measureTrack(File f, Cancelled cancel) { return measureTrack(f, cancel, false); }

    /** fresh = ignore the saved result and decode again (1.0.12.13, "Measure again"). */
    static Item measureTrack(File f, Cancelled cancel, boolean fresh) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        Item i = fresh ? null : cached(f);
        if (i != null) return i;
        if (!fresh && knownUnreadable(f)) return null;
        i = decode(f, cancel);
        if (!cancel.get()) put(f, i != null ? i : new Item(nameOf(f), UNREADABLE, 0, 0));
        return cancel.get() ? null : i;
    }

    /** Every track in the folder not already cached. Reports after each track. */
    static Album measureAlbum(File dir, Progress p, Cancelled cancel) { return measureAlbum(dir, p, cancel, false); }

    /** Where a track goes so the list stays in file (name) order. */
    static int slot(List<Item> items, String name) {
        int k = 0;
        while (k < items.size() && items.get(k).name.compareToIgnoreCase(name) < 0) k++;
        return k;
    }

    static Album measureAlbum(File dir, Progress p, Cancelled cancel, boolean fresh) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
        Album a = new Album(dir.getPath());
        File[] fs = tracks(dir);
        a.total = fs.length;
        a.formats = formatsOf(fs);   // 1.0.20-beta.3-3
        a.startedAt = System.currentTimeMillis();
        a.running = true;
        // 1.0.15-beta.3 (Michael + Pierre C., 2026-11-26): tracks already measured show at once, instead of only
        // when the pass reaches them in file order (a track measured alone "went missing" from the album list).
        List<File> todo = new ArrayList<>();
        for (File f : fs) {
            Item c = fresh ? null : cached(f);
            if (c != null) { a.items.add(c); a.done++; }
            else if (!fresh && knownUnreadable(f)) { a.addFailed(f); a.done++; }
            else todo.add(f);
        }
        p.update(a);
        for (File f : todo) {
            if (cancel.get()) break;
            Item i = measureTrack(f, cancel, fresh);
            if (cancel.get()) break;
            if (i != null) a.items.add(slot(a.items, i.name), i); else { a.addFailed(f); }
            a.done++;
            p.update(a);
        }
        if (!cancel.get()) {   // F7 + 1.0.24 (OW18): this pass's time, added to what the album already has; all cached = the stored total
            if (!todo.isEmpty()) a.tookMs = addTook(a.folder, System.currentTimeMillis() - a.startedAt, fresh);
            else a.tookMs = tookFor(a.folder);
        }
        a.running = false;
        p.update(a);
        return a;
    }

    /** 1.0.19-beta.4: .dsf / .dff, decoded by DsdDecoder (SACD ISO is not). */
    static boolean isDsdFile(String n) {
        if (n == null) return false;
        String l = n.toLowerCase(Locale.US);
        return l.endsWith(".dsf") || l.endsWith(".dff");
    }

    static Item decodeDsd(File f, Cancelled cancel) {
        try {
            DsdDecoder.Info info = DsdDecoder.readHeader(f);
            DrMeter dr = new DrMeter(info.channels, info.outRate);
            if (!DsdDecoder.decode(f, info, dr::feed, cancel::get)) return null;
            DrMeter.Result r = dr.finish();
            return r == null ? null : new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb);
        } catch (Exception e) {
            return null;
        }
    }

    /** 1.0.19-beta.6: AIFF is read by AiffReader (the A6 has no AIFF extractor). */
    static boolean isAiffFile(String n) {
        if (n == null) return false;
        String l = n.toLowerCase(Locale.US);
        return l.endsWith(".aif") || l.endsWith(".aiff");
    }

    static Item decodeAiff(File f, Cancelled cancel) {
        try {
            AiffReader.Info info = AiffReader.readHeader(f);
            DrMeter dr = new DrMeter(info.channels, info.rate);
            if (!AiffReader.decode(f, info, dr::feed, cancel::get)) return null;
            DrMeter.Result r = dr.finish();
            return r == null ? null : new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb);
        } catch (Exception e) {
            return null;
        }
    }

    /** 1.0.19-beta.6: ALAC (.m4a holding "alac", or .alac), decoded by AlacDecoder (the A6 has no ALAC decoder). */
    static boolean isAlacFile(File f) {
        String l = f.getName().toLowerCase(Locale.US);
        return l.endsWith(".alac") || (M4aCodec.isM4a(f.getName()) && "alac".equals(M4aCodec.sniff(f)));
    }

    static Item decodeAlac(File f, Cancelled cancel) {
        try {
            AlacDecoder.Info info = AlacDecoder.readHeader(f);
            DrMeter dr = new DrMeter(info.channels, info.rate);
            if (!AlacDecoder.decode(f, info, dr::feed, cancel::get)) return null;
            DrMeter.Result r = dr.finish();
            return r == null ? null : new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb);
        } catch (Exception e) {
            return null;
        }
    }

    static Item decodeIsoTrack(File f, Cancelled cancel) {
        File iso = isoOf(f);
        SacdIso.Area a = isoArea(iso);
        int n = isoNumber(f);
        if (a == null || a.dst || n < 1 || n > a.tracks.size()) return null;
        DrMeter[] dr = new DrMeter[1];
        try (DsdDecoder.Engine eng = new DsdDecoder.Engine(a.channels, a.dsdRate, (x, k) -> dr[0].feed(x, k))) {
            dr[0] = new DrMeter(a.channels, eng.outRate);
            if (!SacdIso.decodeTrack(iso, a, n - 1, eng, cancel::get)) return null;
            DrMeter.Result r = dr[0].finish();
            return r == null ? null : new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb);
        } catch (Exception e) {
            return null;
        }
    }

    static Item decode(File f, Cancelled cancel) {
        if (isIsoTrack(f)) return decodeIsoTrack(f, cancel);
        if (isDsdFile(f.getName())) return decodeDsd(f, cancel);
        if (isAlacFile(f)) return decodeAlac(f, cancel);
        if (isAiffFile(f.getName())) return decodeAiff(f, cancel);
        MediaExtractor ex = new MediaExtractor();
        MediaCodec codec = null;
        try {
            ex.setDataSource(f.getPath());
            int ti = -1; MediaFormat fmt = null;
            for (int i = 0; i < ex.getTrackCount(); i++) {
                MediaFormat m = ex.getTrackFormat(i);
                String mime = m.getString(MediaFormat.KEY_MIME);
                if (mime != null && mime.startsWith("audio/")) { ti = i; fmt = m; break; }
            }
            if (ti < 0) return null;
            ex.selectTrack(ti);
            String mime = fmt.getString(MediaFormat.KEY_MIME);
            int sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE), ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
            DrMeter dr = new DrMeter(ch, sr);
            int enc = fmt.containsKey("pcm-encoding") ? fmt.getInteger("pcm-encoding") : 2;
            float[] buf = new float[0];
            if ("audio/raw".equals(mime)) {
                // the A6's extractor already hands out PCM for WAV and FLAC: read it straight
                ByteBuffer raw = ByteBuffer.allocateDirect(1 << 20);
                while (!cancel.get()) {
                    raw.clear();
                    int n = ex.readSampleData(raw, 0);
                    if (n < 0) break;
                    raw.position(0); raw.limit(n);
                    buf = toFloat(raw.slice().order(ByteOrder.nativeOrder()), enc, buf);
                    dr.feed(buf, samples(n, enc));
                    ex.advance();
                }
            } else {
                fmt.setInteger("pcm-encoding", 4);   // ask for float, full precision
                codec = MediaCodec.createDecoderByType(mime);
                codec.configure(fmt, null, null, 0);
                codec.start();
                MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
                boolean inEos = false, outEos = false;
                enc = 2;
                while (!outEos && !cancel.get()) {
                    if (!inEos) {
                        int ib = codec.dequeueInputBuffer(10_000);
                        if (ib >= 0) {
                            ByteBuffer in = codec.getInputBuffer(ib);
                            int n = ex.readSampleData(in, 0);
                            if (n < 0) { codec.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inEos = true; }
                            else { codec.queueInputBuffer(ib, 0, n, ex.getSampleTime(), 0); ex.advance(); }
                        }
                    }
                    int ob = codec.dequeueOutputBuffer(info, 10_000);
                    if (ob == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        MediaFormat of = codec.getOutputFormat();
                        if (of.containsKey("pcm-encoding")) enc = of.getInteger("pcm-encoding");
                    } else if (ob >= 0) {
                        ByteBuffer o = codec.getOutputBuffer(ob);
                        if (o != null && info.size > 0) {
                            o.position(info.offset); o.limit(info.offset + info.size);
                            buf = toFloat(o.slice().order(ByteOrder.nativeOrder()), enc, buf);
                            dr.feed(buf, samples(info.size, enc));
                        }
                        codec.releaseOutputBuffer(ob, false);
                        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEos = true;
                    }
                }
            }
            if (cancel.get()) return null;
            DrMeter.Result r = dr.finish();
            return r == null ? null : new Item(nameOf(f), r.dr, r.peakDb, r.rmsDb);
        } catch (Exception e) {
            return null;
        } finally {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Exception ignored) { }
            ex.release();
        }
    }

    private static int samples(int bytes, int enc) {
        switch (enc) {
            case 4: case 22: return bytes / 4;
            case 21: return bytes / 3;
            case 3: return bytes;
            default: return bytes / 2;
        }
    }

    // one decode at a time (the DR executor is single-threaded), so shared scratch arrays are safe
    private static short[] sh = new short[0];
    private static int[] in32 = new int[0];

    private static float[] toFloat(ByteBuffer b, int enc, float[] reuse) {
        int n = samples(b.remaining(), enc);
        float[] f = reuse.length >= n ? reuse : new float[n];
        switch (enc) {
            case 4: b.asFloatBuffer().get(f, 0, n); break;
            case 22: {
                if (in32.length < n) in32 = new int[n];
                b.asIntBuffer().get(in32, 0, n);
                for (int i = 0; i < n; i++) f[i] = in32[i] / 2147483648f;
                break;
            }
            case 21: for (int i = 0; i < n; i++) {
                int lo = b.get() & 0xff, mid = b.get() & 0xff, hi = b.get();
                f[i] = ((hi << 16) | (mid << 8) | lo) / 8388608f;
            } break;
            case 3: for (int i = 0; i < n; i++) f[i] = ((b.get() & 0xff) - 128) / 128f; break;
            default: {
                if (sh.length < n) sh = new short[n];
                b.asShortBuffer().get(sh, 0, n);
                for (int i = 0; i < n; i++) f[i] = sh[i] / 32768f;
            }
        }
        return f;
    }
}
