package com.malbers.eversignal;

/**
 * 1.0.18-beta.2 (Pierre C. asked how to get fetched lyrics into his album folders; Michael 2026-12-02 chose "A",
 * this track only): the Save lyrics tap writes the fetched lyrics to Download/EverSignal/Lyrics/<Artist - Album>/,
 * named after the song file, so the owner can drop the .lrc next to the song with a file manager. EverSignal itself
 * never writes into music folders (the README's read-only promise); only the Download folder, through MediaStore,
 * so no write permission is asked for. Pure naming logic here, tested in LrcExportTest.
 */
final class LrcExport {
    static final int MAX = 120;

    /**
     * 1.0.24-beta.4 (LR1, Pierre C.: two .lrc for one song): a song from the player's own library or files whose path
     * isn't known right now. Saving it as "Artist - Title" made a second, differently named file.
     */
    static boolean nameUnknown(boolean ownPlayer, String service, String path) {
        return ownPlayer && blank(service) && blank(path);
    }

    /** The path to name the file after: the real one, else the queue's own file name. Null with nameUnknown = don't save. */
    static String namePath(boolean ownPlayer, String service, String path, String queueFile, String queueUri) {
        if (!nameUnknown(ownPlayer, service, path)) return path;
        String f = !blank(queueFile) ? queueFile : queueUri;
        if (blank(f)) return null;
        String name = f.substring(f.lastIndexOf('/') + 1);
        return blank(name) ? null : "/" + name;
    }

    private LrcExport() { }

    /** "<song file name>.lrc" for a local file, "<Artist> - <Title>.lrc" for a stream or app. */
    static String fileName(String path, String artist, String title) { return fileName(path, artist, title, false); }

    /**
     * 1.0.18-beta.3 (B7, Pierre C.: Fetch lyrics works on SACD ISOs and single-file FLAC + CUE albums): one file holds
     * every song there, so naming after the file would give every track the same name. Name those after the song.
     */
    static String fileName(String path, String artist, String title, boolean oneFileAlbum) {
        return fileName(path, artist, title, oneFileAlbum, true);
    }

    /** 1.0.18-beta.4 (B10): untimed lyrics are plain text, so they're saved as .txt, not as an .lrc without timings. */
    static String fileName(String path, String artist, String title, boolean oneFileAlbum, boolean timed) {
        String base = null;
        if (!oneFileAlbum && path != null && path.startsWith("/")) {
            String name = path.substring(path.lastIndexOf('/') + 1);
            int dot = name.lastIndexOf('.');
            base = dot > 0 ? name.substring(0, dot) : name;
        }
        if (blank(base)) base = join(artist, title, "Lyrics");
        return cut(safe(base), MAX) + (timed ? ".lrc" : ".txt");
    }

    /**
     * An SACD ISO, or a single-file album with a CUE sheet: one file, many songs.
     * 1.0.18-beta.4 (B8): beta.3 read the queue's "cueindex" as a CUE marker, but the player gives EVERY track one (it is
     * the track number: Arches 13, Dorian 3 on Aventine, 2026-12-03), so every save looked like a one-file album.
     * Now: the path is an .iso or a .cue, or a .cue with the same name sits next to the audio file (cueBeside checks that).
     */
    static boolean oneFileAlbum(String path, boolean cueBeside) {
        if (cueBeside) return true;
        if (path == null) return false;
        String l = path.toLowerCase(java.util.Locale.ROOT);
        return l.endsWith(".iso") || l.endsWith(".cue");
    }

    /** "/x/Album.flac" → "/x/Album.cue"; null for a stream or a name without an extension. */
    static String cuePathFor(String path) {
        if (path == null || !path.startsWith("/")) return null;
        int slash = path.lastIndexOf('/'), dot = path.lastIndexOf('.');
        return dot > slash + 1 ? path.substring(0, dot) + ".cue" : null;
    }

    /**
     * 1.0.18-beta.3 (B1, Michael): the song's own folder, as a file manager shows it, for "copy it next to the song":
     * "/storage/FEFD-FF57/EverSoloMusic/Agnes Obel/Aventine/x.flac" → "EverSoloMusic › Agnes Obel › Aventine". Null for a stream.
     */
    static String albumFolder(String path) {
        if (path == null || !path.startsWith("/storage/")) return null;
        String rest = path.substring("/storage/".length());
        rest = rest.startsWith("emulated/0/") ? rest.substring("emulated/0/".length()) : rest.substring(rest.indexOf('/') + 1);
        int cut = rest.lastIndexOf('/');
        if (cut <= 0) return null;
        return rest.substring(0, cut).replace("/", " › ");
    }

    /** "<Artist> - <Album>", either one alone, or "Unknown album". */
    static String folder(String artist, String album) {
        return cut(safe(join(artist, album, "Unknown album")), MAX);
    }

    private static String join(String a, String b, String none) {
        boolean ha = !blank(a), hb = !blank(b);
        return ha && hb ? a.trim() + " - " + b.trim() : ha ? a.trim() : hb ? b.trim() : none;
    }

    static String safe(String s) {
        return s.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\s+", " ").trim();
    }

    private static String cut(String s, int max) { return s.length() <= max ? s : s.substring(0, max).trim(); }

    private static boolean blank(String s) { return s == null || s.trim().isEmpty(); }
}
