package com.malbers.eversignal;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Locale;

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
            double score = diff + (synced ? 0 : 5);
            if (score < bestScore) { bestScore = score; best = o; }
        }
        return best == null ? null : fromRecord(best);
    }

    /** Network lookup (run off the UI thread). Null = nothing found. Throws on a network failure. */
    static String fetch(UpdateCheck.Http http, String artist, String title, String album, long durationMs) throws Exception {
        if (title == null || title.trim().isEmpty() || artist == null || artist.trim().isEmpty()) return null;
        Object[] r = http.get(getUrl(artist, title, album, durationMs));
        if ((Integer) r[0] == 200) {
            String t = fromRecord(new JSONObject(new String((byte[]) r[1], StandardCharsets.UTF_8)));
            if (t != null) return t;
        } else if ((Integer) r[0] != 404) throw new java.io.IOException("LRCLIB answered " + r[0]);
        r = http.get(searchUrl(artist, title));
        if ((Integer) r[0] != 200) throw new java.io.IOException("LRCLIB answered " + r[0]);
        return fromSearch(new JSONArray(new String((byte[]) r[1], StandardCharsets.UTF_8)), durationMs);
    }

    // ---------------------------------------------------------------- private cache (app storage only)

    static File cacheFile(File filesDir, String artist, String title) {
        String id = (artist == null ? "" : artist.trim().toLowerCase(Locale.ROOT)) + "|"
            + (title == null ? "" : title.trim().toLowerCase(Locale.ROOT));
        return new File(new File(filesDir, "lyrics"), sha1(id) + ".lrc");
    }

    static Lrc cached(File filesDir, String artist, String title) {
        File f = cacheFile(filesDir, artist, title);
        if (!f.isFile()) return null;
        try { return Lrc.parse(Lrc.decode(Files.readAllBytes(f.toPath()))); } catch (Exception e) { return null; }
    }

    static void store(File filesDir, String artist, String title, String lrc) {
        try {
            File f = cacheFile(filesDir, artist, title);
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
