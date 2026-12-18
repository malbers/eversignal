package com.malbers.eversignal;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * EL1 (Michael 12/15: "I'd love to bake in EAC logs"; Václav H. and Pierre C. asked): how a CD rip went, read from the
 * log its ripper left in the album folder. Two rippers so far: EAC ({@link EacLog}) and the Eversolo's own CD Ripper
 * ({@link EversoloReport}). Read only. A log is shown only when it provably belongs to the playing file ({@link #find}):
 * a wrong verdict is worse than none, the same rule as foobar's DR log (F6).
 */
final class RipLog {
    private RipLog() {}

    enum Source { EAC, EVERSOLO }

    static final class Track {
        int number;
        /** The file's name without folder or extension, as the log has it ("01 - Move"). */
        String fileBase;
        /** AccurateRip: the confidence when accurately ripped, null when there is no such line. */
        Integer arConfidence;
        boolean arAccurate;
        /** An AccurateRip line other than "Accurately ripped", as written ("Track not present in AccurateRip database"). */
        String arLine;
        String testCrc, copyCrc;
        Double peakPercent;
        /** EAC's "Track quality" / "Range quality" percent (Secure mode; Burst writes none). Václav 12/15: "along with the percentage". */
        Double qualityPercent;
        boolean copyOk;
        /** Anything that says this track may not be a clean copy. */
        boolean suspicious;
        /** CUETools database, EAC plugin: (matched/total). */
        Integer ctdbMatched, ctdbTotal;
        /** Eversolo: the track's status as written ("VERIFIED"), its corrected sectors and CTDB confidence. */
        String status;
        int corrected, suspiciousSectors, passes;
        Integer ctdbConfidence;
        /**
         * EL2: what EAC flagged for this copy, as written in the log's own language ("problém s časováním 0:00:26",
         * "kopie dokončena" = Timing problem, Copy finished instead of Copy OK). Structure reader only.
         */
        final List<String> notes = new ArrayList<>();
    }

    static final class Disc {
        Source source;
        /** "EAC 1.8" or "Eversolo app 1.18". */
        String app;
        String drive;
        /** "Secure" (EAC read mode) or "Standard ripping" (Eversolo preset). */
        String mode;
        Integer offset;
        /** When the rip finished, as a short date ("13 Dec 2026"); may be null. */
        String when;
        boolean allAccurate, noErrors;
        /** The log's own one-line verdict for the album. */
        String summary;
        final List<Track> tracks = new ArrayList<>();
        /** The log's file name, set by find(). */
        String logName;
        /**
         * EL2 (12/16): an English log, whose wording EverSignal understands (AccurateRip lines, the closing verdict).
         * Any other language is read from its structure only, and its own words are shown as written.
         */
        boolean english;
        /** A whole-disc ("range") rip: one file for the CD, one track entry (number 0) named after that file. */
        boolean range;
        /** Tracks in the log's table of contents. */
        int tocTracks;
        /** The CUETools DB plugin couldn't reach its database during the rip. */
        boolean ctdbError;
        /** Range rips, English: AccurateRip confidence per accurately ripped track. */
        final java.util.Map<Integer, Integer> rangeAr = new java.util.TreeMap<>();
        /**
         * EL3: the log has an AccurateRip section (its brand name or an "(AR v" tag), so AccurateRip DID run, whatever
         * language the log is in. Only set for whole-disc rips.
         */
        boolean arSeen;
        /** EL3: a whole-disc rip's per-track AccurateRip result lines, as written, without checksums. */
        final List<String> rangeArLines = new ArrayList<>();
        /** Range rips: CUETools DB {matched, total} per track. */
        final java.util.Map<Integer, int[]> rangeCtdb = new java.util.TreeMap<>();
    }

    /** Log bytes → text: UTF-16 LE/BE when it starts with a byte-order mark (EAC), else UTF-8; no BOM, no '\r'. */
    static String decode(byte[] b) {
        if (b == null) return "";
        String s;
        if (b.length >= 2 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xFE) s = new String(b, 2, b.length - 2, StandardCharsets.UTF_16LE);
        else if (b.length >= 2 && (b[0] & 0xFF) == 0xFE && (b[1] & 0xFF) == 0xFF) s = new String(b, 2, b.length - 2, StandardCharsets.UTF_16BE);
        else if (b.length >= 3 && (b[0] & 0xFF) == 0xEF && (b[1] & 0xFF) == 0xBB && (b[2] & 0xFF) == 0xBF) s = new String(b, 3, b.length - 3, StandardCharsets.UTF_8);
        else s = new String(b, StandardCharsets.UTF_8);
        return s.replace("\r", "");
    }

    /** The log's track for the playing file. */
    static final class Match {
        final Disc disc;
        final Track track;
        Match(Disc disc, Track track) { this.disc = disc; this.track = track; }
    }

    static final long MAX_LOG_BYTES = 1024 * 1024;
    private static final java.util.Set<String> AUDIO = new java.util.HashSet<>(java.util.Arrays.asList(
        "flac", "wav", "m4a", "mp3", "aif", "aiff", "ape", "wv", "ogg", "opus", "alac"));

    /**
     * The rip log in {@code dir} that covers {@code playingFileName}, or null. A log covers it when every track it lists
     * is an audio file in the folder (same name, any extension) and the playing file is one of them. Two rips of one
     * album in the same folder each keep their own log (Michael 12/15). More than one log for the same file: null.
     */
    static Match find(java.io.File dir, String playingFileName) {
        Folder f = scan(dir);
        return f == null ? null : f.match(playingFileName);
    }

    /**
     * One album folder, read once (Michael 12/15: "do the per-folder cache"): its audio file names and every rip log in
     * it, already parsed. Matching another track of the same album is then pure memory, no disk.
     */
    static final class Folder {
        final java.io.File dir;
        final java.util.Set<String> audio = new java.util.HashSet<>();
        final List<Disc> logs = new ArrayList<>();
        Folder(java.io.File dir) { this.dir = dir; }

        /** The log covering this file, or null. Every track a log lists must be in the folder. */
        Match match(String playingFileName) {
            if (playingFileName == null) return null;
            String playing = key(base(playingFileName));
            if (!audio.contains(playing)) return null;
            Match found = null;
            for (Disc d : logs) {
                Track hit = null;
                boolean all = true;
                for (Track t : d.tracks) {
                    String k = key(t.fileBase);
                    if (k == null || !audio.contains(k)) { all = false; break; }
                    if (k.equals(playing)) hit = t;
                }
                if (!all || hit == null) continue;
                if (found != null) return null;   // two logs claim the same file: say nothing
                found = new Match(d, hit);
            }
            return found;
        }
    }

    /** Reads a folder once; null when it can't be listed. */
    static Folder scan(java.io.File dir) {
        if (dir == null) return null;
        java.io.File[] files = dir.listFiles();
        if (files == null) return null;
        Folder out = new Folder(dir);
        for (java.io.File f : files) {
            String n = f.getName();
            int dot = n.lastIndexOf('.');
            if (f.isFile() && dot > 0 && AUDIO.contains(n.substring(dot + 1).toLowerCase(java.util.Locale.US))) out.audio.add(key(base(n)));
        }
        for (java.io.File f : files) {
            String n = f.getName().toLowerCase(java.util.Locale.US);
            if (!f.isFile() || !(n.endsWith(".log") || n.endsWith("report.txt"))) continue;
            if (f.length() > MAX_LOG_BYTES || f.length() == 0) continue;
            Disc d = read(f);
            if (d == null) continue;
            d.logName = f.getName();
            out.logs.add(d);
        }
        return out;
    }

    /** Parses one candidate file, or null when it isn't a log we read. */
    static Disc read(java.io.File f) {
        try {
            String text = decode(java.nio.file.Files.readAllBytes(f.toPath()));
            if (text.startsWith("Exact Audio Copy V")) return EacLog.parse(text);
            if (text.startsWith(EversoloReport.FIRST_LINE)) return EversoloReport.parse(text);
        } catch (java.io.IOException | RuntimeException ignored) { }
        return null;
    }

    /** Names compare without case and with curly apostrophes made straight (the A6 writes "Needn’t"). */
    static String key(String base) {
        return base == null ? null : base.replace('’', '\'').replace('‘', '\'').trim().toLowerCase(java.util.Locale.ROOT);
    }

    /** The file name without folder ('\' or '/') and without its extension. */
    static String base(String path) {
        if (path == null) return null;
        String n = path.trim();
        int cut = Math.max(n.lastIndexOf('\\'), n.lastIndexOf('/'));
        if (cut >= 0) n = n.substring(cut + 1);
        int dot = n.lastIndexOf('.');
        return dot > 0 ? n.substring(0, dot) : n;
    }
}
