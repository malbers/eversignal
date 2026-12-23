package com.malbers.eversignal;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1.0.16-beta.7 (Michael, 2026-11-27): "Fetch lyrics" for a track with no .lrc next to it. Asks LRCLIB
 * (lrclib.net, free, no key) ONLY when the viewer taps the button: the request carries the track's artist, title,
 * album and length, nothing else. The answer is kept in the app's private storage (never written to the music
 * folders), so a track is looked up once. Synced lyrics win over plain text.
 *
 * Why LRCLIB and not the player's own source: on 2026-11-27 the stock player (fw 1.6.40) fetched lyrics from
 * Eversolo's private lrc.eversolo.com (measured over adb), which is undocumented; LRCLIB has a public API.
 */
final class LrcLib {
    private LrcLib() { }

    static final String HOST = "https://lrclib.net";

    private static String enc(String s) {
        try { return URLEncoder.encode(s == null ? "" : s, "UTF-8"); } catch (Exception e) { return ""; }
    }

    /** Exact match: LRCLIB's /api/get wants artist, title, album and the length in whole seconds. */
    static String getUrl(String artist, String title, String album, long durationMs) {
        StringBuilder b = new StringBuilder(HOST).append("/api/get?artist_name=").append(enc(artist))
            .append("&track_name=").append(enc(title));
        if (album != null && !album.isEmpty()) b.append("&album_name=").append(enc(album));
        if (durationMs > 0) b.append("&duration=").append(Math.round(durationMs / 1000.0));
        return b.toString();
    }

    /** Looser fallback: search by artist + title. */
    static String searchUrl(String artist, String title) {
        return HOST + "/api/search?track_name=" + enc(title) + "&artist_name=" + enc(artist);
    }

    /** LRC text from one LRCLIB record: synced first, else plain; null for instrumentals or nothing usable. */
    static String fromRecord(JSONObject o) {
        if (o == null || o.optBoolean("instrumental", false)) return null;
        String synced = o.isNull("syncedLyrics") ? null : o.optString("syncedLyrics", null);
        if (synced != null && !synced.trim().isEmpty()) return synced;
        String plain = o.isNull("plainLyrics") ? null : o.optString("plainLyrics", null);
        return plain != null && !plain.trim().isEmpty() ? plain : null;
    }

    /** From a search result list: the closest length (within 10 s when we know it), synced lyrics preferred. */
    static String fromSearch(JSONArray a, long durationMs) {
        if (a == null) return null;
        JSONObject best = null;
        double bestScore = Double.MAX_VALUE;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null || fromRecord(o) == null) continue;
            double diff = durationMs > 0 ? Math.abs(o.optDouble("duration", 0) - durationMs / 1000.0) : 0;
            if (durationMs > 0 && diff > 10) continue;
            boolean synced = !o.isNull("syncedLyrics") && !o.optString("syncedLyrics", "").trim().isEmpty();
            double score = diff + (synced ? 0 : 1000);   // timed always wins; then the closest length
            if (score < bestScore) { bestScore = score; best = o; }
        }
        return best == null ? null : fromRecord(best);
    }

    private static final Pattern CHANNELS = Pattern.compile("_(?:5\\.1|7\\.1|4\\.0|2\\.0)$");
    /** "01 ", "01.", "01-", "01 - ", "1-03 ": the Eversolo's CD ripper puts the track number in every file name. */
    private static final Pattern NUMBER = Pattern.compile("^(?:\\d{1,2}[-.](?=\\d{2}\\b))?\\d{1,3}(?:\\s*[.\\-_]\\s*|\\s+)(?=\\S)");
    /** One first word with a digit in it, then " - ". */
    private static final Pattern CODE = Pattern.compile("^(?=\\S*\\d)\\S+\\s+-\\s+(?=\\S)");
    /** "V23_14 - Artist - Title": the code has a letter AND a digit, so "03 - Overture - Part 2" is not read this way. */
    private static final Pattern CODED_NAME =
        Pattern.compile("^(?=\\S*\\p{L})(?=\\S*\\d)\\S+\\s+-\\s+(\\S.*?)\\s+-\\s+\\S.*$");
    private static final Pattern LEAD_SEP = Pattern.compile("^\\s*-\\s*(?=\\S)");
    private static final Pattern TRAIL_SEP = Pattern.compile("(?<=\\S)\\s*-\\s*$");
    /** Folder names that are storage or sorting, never an artist. */
    private static final Pattern NOT_ARTIST = Pattern.compile("(?i)storage|emulated|0|sdcard|[0-9a-f]{4}-[0-9a-f]{4}|eversolomusic|music|"
        + "downloads?|iso|sacd|dsd|dsf|flac|hi-?res|compilations?|various( artists)?|unknown( artist)?|soundtracks?|share|usb|ssd|mnt|media");

    /**
     * 1.0.17-beta.4/5 (Pierre C., Michael): the player often titles a file by its file name, and LRCLIB knows only
     * the song. Drops a channel tag at the very end, the track number, and the artist at either end when it is the
     * artist itself. Null = nothing to drop.
     */
    static String cleanTitle(String artist, String title) {
        if (title == null || artist == null) return null;
        String raw = title.trim(), a = artist.trim();
        String t = CHANNELS.matcher(raw).replaceFirst("").trim();
        t = NUMBER.matcher(t).replaceFirst("").trim();
        // 1.0.24-beta.4 (LR1, Pierre C.): "V23_14 - Belouis Some - Imagination": a code, then the artist itself
        Matcher code = CODE.matcher(t);
        if (!a.isEmpty() && code.find()) {
            String rest = t.substring(code.end());
            if (rest.regionMatches(true, 0, a, 0, a.length()) && LEAD_SEP.matcher(rest.substring(a.length())).find()) t = rest;
        }
        if (!a.isEmpty() && t.regionMatches(true, 0, a, 0, a.length())) {
            Matcher m = LEAD_SEP.matcher(t.substring(a.length()));
            if (m.find()) t = t.substring(a.length() + m.end());
        }
        int cut = t.length() - a.length();
        if (!a.isEmpty() && cut > 0 && t.regionMatches(true, cut, a, 0, a.length())) {
            Matcher m = TRAIL_SEP.matcher(t.substring(0, cut));
            if (m.find()) t = t.substring(0, m.start());
        }
        return t.isEmpty() || t.equals(raw) ? null : t;
    }

    private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }

    /** The player's artist, else (a local file without one) the artist folder: Artist/Album[/Disc 1]/track. Null = unknown. */
    static String artistFor(String artist, String path) {
        if (known(artist)) return artist.trim();
        String named = fileNameArtist(path);
        return named != null ? named : folderArtist(path);
    }

    private static boolean known(String artist) {
        return !blank(artist) && !artist.trim().toLowerCase(Locale.ROOT).matches("<?unknown( artist)?>?");
    }

    /** 1.0.24-beta.4 (LR1): the artist in an untagged "V23_14 - Artist - Title.flac", or null. */
    static String fileNameArtist(String path) {
        if (path == null || !path.startsWith("/")) return null;
        String name = path.substring(path.lastIndexOf('/') + 1);
        int dot = name.lastIndexOf('.');
        Matcher m = CODED_NAME.matcher(dot > 0 ? name.substring(0, dot) : name);
        if (!m.matches()) return null;
        String folder = folderArtist(path);   // "UB40 - Album - Title" in UB40's own folder: the first word is the artist
        return folder != null && name.regionMatches(true, 0, folder + " ", 0, folder.length() + 1) ? null : m.group(1).trim();
    }

    private static String folderArtist(String path) {
        if (path == null || !path.startsWith("/")) return null;
        String[] p = path.split("/");
        int album = p.length - 2;
        if (album > 0 && ArtFiles.isDiscFolder(p[album])) album--;
        if (album < 2 || NOT_ARTIST.matcher(p[album].trim()).matches()) return null;
        String name = p[album - 1].trim();
        return name.isEmpty() || NOT_ARTIST.matcher(name).matches() ? null : name;
    }

    /**
     * What to ask LRCLIB, in order, as {artist, title}. A local file: its own tags, then the player's title without
     * number and artist, then that title as it is. A stream: its title as it is, then cleaned.
     */
    static List<String[]> candidates(String artist, String title, SongTags tags, String path) {
        List<String[]> out = new ArrayList<>();
        String a = artistFor(artist, path);
        boolean local = path != null && path.startsWith("/");
        if (local && !blank(tags.title)) {
            String ta = blank(tags.artist) ? a : tags.artist.trim();
            add(out, ta, tags.title);
            add(out, ta, cleanTitle(ta, tags.title));
        }
        String clean = cleanTitle(a, title);
        add(out, a, local ? clean : title);
        add(out, a, local ? title : clean);
        if (local && !known(artist) && fileNameArtist(path) != null) {   // the file name may have fooled us: the folder too
            String f = folderArtist(path);
            add(out, f, cleanTitle(f, title));
            add(out, f, title);
        }
        return out;
    }

    private static void add(List<String[]> out, String artist, String title) {
        if (blank(artist) || blank(title)) return;
        for (String[] c : out) if (c[0].equalsIgnoreCase(artist.trim()) && c[1].equalsIgnoreCase(title.trim())) return;
        out.add(new String[]{artist.trim(), title.trim()});
    }

    /** Network lookup (run off the UI thread), first answer wins. Null = nothing found. Throws on a network failure. */
    static String fetch(UpdateCheck.Http http, List<String[]> candidates, String album, long durationMs) throws Exception {
        for (String[] c : candidates) {
            String text = lookUp(http, c[0], c[1], album, durationMs);
            if (text != null) return text;
        }
        // 1.0.18-beta.3 (Pierre C., Leo Sayer on lrclib.net, 2026-12-03): searching by the title alone finds songs a
        // title + artist search misses. Last try only, and only a result by the same artist within the length window.
        List<String> titles = new ArrayList<>();
        for (String[] c : candidates) if (!titles.contains(c[1].toLowerCase(Locale.ROOT))) titles.add(c[1].toLowerCase(Locale.ROOT));
        for (String title : titles) {
            Object[] r = http.get(titleSearchUrl(title));
            if ((Integer) r[0] != 200) continue;
            JSONArray all = new JSONArray(new String((byte[]) r[1], StandardCharsets.UTF_8));
            JSONArray mine = new JSONArray();
            for (int i = 0; i < all.length(); i++) {
                JSONObject o = all.optJSONObject(i);
                if (o == null) continue;
                for (String[] c : candidates) if (sameArtist(c[0], o.optString("artistName", null))) { mine.put(o); break; }
            }
            String found = fromSearch(mine, durationMs);
            if (found != null) return found;
        }
        return null;
    }

    static String titleSearchUrl(String title) {
        return HOST + "/api/search?track_name=" + enc(title);
    }

    /** Same artist, loosely: case, a leading "The", "&" vs "and" and punctuation don't count. */
    static boolean sameArtist(String a, String b) {
        String x = artistKey(a), y = artistKey(b);
        return !x.isEmpty() && x.equals(y);
    }

    private static String artistKey(String s) {
        if (s == null) return "";
        String k = s.toLowerCase(Locale.ROOT).replace("&", " and ").replaceAll("[^\\p{L}\\p{N} ]", " ")
            .replaceAll("\\s+", " ").trim();
        return k.startsWith("the ") ? k.substring(4) : k;
    }

    static String fetch(UpdateCheck.Http http, String artist, String title, String album, long durationMs) throws Exception {
        return fetch(http, candidates(artist, title, SongTags.NONE, null), album, durationMs);
    }

    private static String lookUp(UpdateCheck.Http http, String artist, String title, String album, long durationMs) throws Exception {
        Object[] r = http.get(getUrl(artist, title, album, durationMs));
        String exact = null;
        if ((Integer) r[0] == 200) {
            exact = fromRecord(new JSONObject(new String((byte[]) r[1], StandardCharsets.UTF_8)));
            // 1.0.17-beta.6 (B3): an untimed exact match is only the backup; the search often has a timed one
            if (timed(exact)) return exact;
        } else if ((Integer) r[0] != 404) throw new java.io.IOException("LRCLIB answered " + r[0]);
        r = http.get(searchUrl(artist, title));
        if ((Integer) r[0] != 200) throw new java.io.IOException("LRCLIB answered " + r[0]);
        String found = fromSearch(new JSONArray(new String((byte[]) r[1], StandardCharsets.UTF_8)), durationMs);
        return exact == null || timed(found) ? found : exact;
    }

    private static boolean timed(String lrc) {
        Lrc l = Lrc.parse(lrc);
        return l != null && l.synced;
    }

    // ---------------------------------------------------------------- private cache (app storage only)

    static File cacheFile(File filesDir, String artist, String title) {
        String id = (artist == null ? "" : artist.trim().toLowerCase(Locale.ROOT)) + "|"
            + (title == null ? "" : title.trim().toLowerCase(Locale.ROOT));
        return new File(new File(filesDir, "lyrics"), sha1(id) + ".lrc");
    }

    static Lrc cached(File filesDir, String artist, String title) {
        // 1.0.17-beta.6 (B3): untimed lyrics are saved as .txt. One in a .lrc was saved before the fix and may have a
        // timed version, so it counts as not fetched and the Fetch button comes back once.
        File f = cacheFile(filesDir, artist, title);
        Lrc l = load(f);
        return l != null && l.synced ? l : load(plainFile(f));
    }

    /** 1.0.18-beta.2 (Save lyrics): the fetched text as stored, timed copy first, else the plain one; null if none. */
    static String cachedText(File filesDir, String artist, String title) {
        File f = cacheFile(filesDir, artist, title);
        Lrc l = load(f);
        File use = l != null && l.synced ? f : plainFile(f);
        if (!use.isFile()) return null;
        try { return Lrc.decode(Files.readAllBytes(use.toPath())); } catch (Exception e) { return null; }
    }

    private static File plainFile(File lrc) { return new File(lrc.getPath().replaceFirst("\\.lrc$", ".txt")); }

    private static Lrc load(File f) {
        if (!f.isFile()) return null;
        try { return Lrc.parse(Lrc.decode(Files.readAllBytes(f.toPath()))); } catch (Exception e) { return null; }
    }

    static void store(File filesDir, String artist, String title, String lrc) {
        try {
            File f = cacheFile(filesDir, artist, title);
            if (!timed(lrc)) f = plainFile(f);
            File dir = f.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) return;
            File tmp = new File(f.getPath() + ".tmp");
            Files.write(tmp.toPath(), lrc.getBytes(StandardCharsets.UTF_8));
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f); }
        } catch (Exception ignored) { }
    }

    private static String sha1(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (byte x : d) b.append(String.format(Locale.US, "%02x", x));
            return b.toString();
        } catch (Exception e) { return Integer.toHexString(s.hashCode()); }
    }
}
