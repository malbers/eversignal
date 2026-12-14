package com.malbers.eversignal;

import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

/**
 * 1.0.17-beta.5: a track's own title and artist, read from the file. Played from the file browser, the Eversolo titles
 * a track by its file name ("01.Run-Around-Blues Traveler"); the tags hold the real one. Same containers as
 * {@link EmbeddedArt}. Read-only, steps over pictures without loading them, never throws.
 */
final class SongTags {
    static final SongTags NONE = new SongTags(null, null);
    private static final int MAX_TEXT = 64 * 1024, MAX_COMMENTS = 4 * 1024 * 1024, MAX_UNSYNC = 16 * 1024 * 1024;

    /** Either may be null. */
    final String title, artist;

    SongTags(String title, String artist) { this.title = title; this.artist = artist; }

    static SongTags read(File f) {
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            final long len = r.length();
            return read(new EmbeddedArt.Src() {
                @Override public long length() { return len; }
                @Override public int read(long pos, byte[] b, int off, int n) throws IOException {
                    r.seek(pos);
                    return r.read(b, off, n);
                }
            });
        } catch (IOException | RuntimeException e) {
            return NONE;
        }
    }

    static SongTags read(EmbeddedArt.Src src) {
        Found t = new Found();
        readInto(src, t);
        return new SongTags(t.title, t.artist != null ? t.artist : t.albumArtist);
    }

    private static void readInto(EmbeddedArt.Src src, Found t) {
        try {
            byte[] h = EmbeddedArt.bytes(src, 0, 12);
            if (h == null) return;
            if (EmbeddedArt.is(h, 0, "fLaC")) flac(src, 4, t);
            else if (EmbeddedArt.is(h, 0, "ID3")) {
                long end = id3(src, 0, t);
                byte[] f = EmbeddedArt.bytes(src, end, 4);
                if (f != null && EmbeddedArt.is(f, 0, "fLaC")) flac(src, end + 4, t);
            }
            else if (EmbeddedArt.is(h, 0, "RIFF") && EmbeddedArt.is(h, 8, "WAVE")) riff(src, false, t);
            else if (EmbeddedArt.is(h, 0, "FORM")) riff(src, true, t);
            else if (EmbeddedArt.is(h, 0, "DSD ")) {
                byte[] p = EmbeddedArt.bytes(src, 20, 8);
                if (p != null) id3(src, EmbeddedArt.le(p, 0, 8), t);
            }
            else if (EmbeddedArt.is(h, 4, "ftyp")) mp4(src, 0, src.length(), null, 0, t);
        } catch (IOException | RuntimeException ignored) {
            // malformed or unreadable: keep what was found
        }
    }

    /**
     * 1.0.21-beta.3 (TG1, Michael 12/13: "a new META-DATA section that reads and displays any non-empty meta-data"):
     * every non-empty text tag in the file, in file order, as {name, value}, MINUS what the Credits panel already shows
     * (title, artist, album artist, album, composer, year, genre, track, disc), lyrics and sort-order duplicates of
     * those. Read-only, never throws; empty for a file it can't read.
     */
    static java.util.List<String[]> extras(File f) {
        Found t = new Found();
        t.collect = true;
        try (RandomAccessFile r = new RandomAccessFile(f, "r")) {
            final long len = r.length();
            readInto(new EmbeddedArt.Src() {
                @Override public long length() { return len; }
                @Override public int read(long pos, byte[] b, int off, int n) throws IOException {
                    r.seek(pos);
                    return r.read(b, off, n);
                }
            }, t);
        } catch (IOException | RuntimeException ignored) {
            // unreadable: whatever was found
        }
        return sorted(t);
    }

    /** TG1: an SACD ISO's own text for one track (1-based), through the same names, rules and order as a file's tags. */
    static java.util.List<String[]> isoExtras(File iso, int track) {
        Found t = new Found();
        t.collect = true;
        for (String[] kv : SacdIso.metadata(iso, track)) t.extra(kv[0], kv[1]);
        return sorted(t);
    }

    private static java.util.List<String[]> sorted(Found t) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        for (java.util.Map.Entry<String, String> e : t.all.entrySet()) out.add(new String[]{e.getKey(), e.getValue()});
        // Michael 12/13: "Comment seems to be one I'd bubble up higher". Stable sort: same rank keeps file order.
        java.util.Collections.sort(out, (x, y) -> Integer.compare(rank(x[0]), rank(y[0])));
        return out.size() > MAX_ROWS ? new java.util.ArrayList<>(out.subList(0, MAX_ROWS)) : out;
    }

    static final String[] CREDITS_ORDER = {"Title", "Artist", "Album artist", "Album", "Composer", "Year", "Genre", "Track no.", "Disc"};
    static final String[] RELEASE = {"LABEL", "PUBLISHER", "ORGANIZATION", "CATALOGNUMBER", "CATALOG", "BARCODE", "UPC", "EAN",
        "ISRC", "COPYRIGHT", "MEDIA", "ORIGINAL ARTIST", "ORIGINAL DATE", "ORIGINALDATE", "ORIGINALYEAR", "RELEASECOUNTRY", "RELEASETYPE",
        "DISC TITLE", "DISC ARTIST", "DISC CATALOGNUMBER", "DISC DATE", "DISC PUBLISHER", "DISC COPYRIGHT"};
    static final String[] ABOUT = {"SONGWRITER", "GROUPING", "SUBTITLE", "CONDUCTOR", "LYRICIST", "REMIXED BY", "REMIXER", "BPM", "KEY",
        "INITIALKEY", "LANGUAGE", "COMPILATION", "PERFORMER", "ENSEMBLE", "ARRANGER", "PRODUCER", "ENGINEER", "MOOD"};

    /**
     * TG1 order (Michael 12/13): comment first, then Credits gaps in Credits order, then release info, then about the
     * track, then anything else in file order, and machine / ID data last (encoder, ReplayGain, MusicBrainz, iTunes).
     */
    static int rank(String name) {
        String u = name.toUpperCase(Locale.ROOT);
        if (u.equals("COMMENT") || u.equals("DESCRIPTION")) return 0;
        for (int i = 0; i < CREDITS_ORDER.length; i++) if (CREDITS_ORDER[i].equals(name)) return 10 + i;
        for (int i = 0; i < RELEASE.length; i++) if (RELEASE[i].equals(u)) return 30 + i;
        for (int i = 0; i < ABOUT.length; i++) if (ABOUT[i].equals(u)) return 60 + i;
        if (u.startsWith("ENCOD") || u.equals("ENCODER") || u.startsWith("REPLAYGAIN") || u.startsWith("MUSICBRAINZ")
            || u.startsWith("ACOUSTID") || u.startsWith("ITUN") || u.startsWith("ITUNES") || u.equals("ENCODING PARAMS")) return 200;
        return 100;
    }
    static final int MAX_ROWS = 40, MAX_VALUE = 300;

    /** The ID3v1 genre list (0-79, plus the Winamp additions to 125), as iTunes' numeric "gnre" uses it. */
    static final String[] ID3V1_GENRES = {"Blues", "Classic Rock", "Country", "Dance", "Disco", "Funk", "Grunge",
        "Hip-Hop", "Jazz", "Metal", "New Age", "Oldies", "Other", "Pop", "R&B", "Rap", "Reggae", "Rock", "Techno",
        "Industrial", "Alternative", "Ska", "Death Metal", "Pranks", "Soundtrack", "Euro-Techno", "Ambient", "Trip-Hop",
        "Vocal", "Jazz+Funk", "Fusion", "Trance", "Classical", "Instrumental", "Acid", "House", "Game", "Sound Clip",
        "Gospel", "Noise", "AlternRock", "Bass", "Soul", "Punk", "Space", "Meditative", "Instrumental Pop",
        "Instrumental Rock", "Ethnic", "Gothic", "Darkwave", "Techno-Industrial", "Electronic", "Pop-Folk", "Eurodance",
        "Dream", "Southern Rock", "Comedy", "Cult", "Gangsta", "Top 40", "Christian Rap", "Pop/Funk", "Jungle",
        "Native American", "Cabaret", "New Wave", "Psychadelic", "Rave", "Showtunes", "Trailer", "Lo-Fi", "Tribal",
        "Acid Punk", "Acid Jazz", "Polka", "Retro", "Musical", "Rock & Roll", "Hard Rock", "Folk", "Folk-Rock",
        "National Folk", "Swing", "Fast Fusion", "Bebob", "Latin", "Revival", "Celtic", "Bluegrass", "Avantgarde",
        "Gothic Rock", "Progressive Rock", "Psychedelic Rock", "Symphonic Rock", "Slow Rock", "Big Band", "Chorus",
        "Easy Listening", "Acoustic", "Humour", "Speech", "Chanson", "Opera", "Chamber Music", "Sonata", "Symphony",
        "Booty Bass", "Primus", "Porn Groove", "Satire", "Slow Jam", "Club", "Tango", "Samba", "Folklore", "Ballad",
        "Power Ballad", "Rhythmic Soul", "Freestyle", "Duet", "Punk Rock", "Drum Solo", "A capella", "Euro-House",
        "Dance Hall"};

    /** TG1: not metadata to read here: lyrics (shown on the lyrics screen). Pictures are never text frames. */
    static boolean creditsOrSkip(String key) {
        switch (key) {
            case "LYRICS": case "UNSYNCEDLYRICS": case "USLT": case "ULT": case "©lyr": return true;
            default: return false;
        }
    }

    /**
     * TG1 (Michael 12/13: "if CREDITS has N/A and meta-data does have a value, then show it in META-DATA"): the
     * Credits row a tag belongs to, by the Credits label, or null for a tag Credits doesn't show. The screen leaves a
     * Credits tag out of Metadata only when Credits already shows a value for that row.
     */
    static String creditsRow(String key) {
        switch (key) {
            case "TITLE": case "TIT2": case "TT2": case "©nam": return "Title";
            case "ARTIST": case "TPE1": case "TP1": case "©ART": return "Artist";
            case "ALBUMARTIST": case "ALBUM ARTIST": case "TPE2": case "TP2": case "aART": return "Album artist";
            case "ALBUM": case "TALB": case "TAL": case "©alb": return "Album";
            case "COMPOSER": case "TCOM": case "TCM": case "©wrt": return "Composer";
            case "DATE": case "YEAR": case "TDRC": case "TYER": case "TYE": case "©day": return "Year";
            case "GENRE": case "TCON": case "TCO": case "©gen": return "Genre";
            case "TRACKNUMBER": case "TRCK": case "TRK": return "Track no.";
            case "DISCNUMBER": case "TPOS": case "TPA": return "Disc";
            default: return null;
        }
    }

    /** TG1: readable names for ID3 / MP4 ids; Vorbis comments keep their own names (COMMENT, LABEL, ISRC, ...). */
    static String nameOf(String key) {
        String credit = creditsRow(key);
        if (credit != null) return credit;
        switch (key) {
            case "COMM": case "COM": case "©cmt": return "Comment";
            case "TPUB": case "TPB": return "Label";
            case "TSRC": case "TRC": return "ISRC";
            case "TENC": case "TEN": return "Encoded by";
            case "TSSE": case "TSS": case "©too": return "Encoder";
            case "TCOP": case "TCR": case "cprt": return "Copyright";
            case "TIT1": case "TT1": case "©grp": return "Grouping";
            case "TIT3": case "TT3": return "Subtitle";
            case "TOPE": case "TOA": return "Original artist";
            case "TDOR": case "TORY": case "TOR": return "Original date";
            case "TBPM": case "TBP": return "BPM";
            case "TKEY": case "TKE": return "Key";
            case "TLAN": case "TLA": return "Language";
            case "TMED": case "TMT": return "Media";
            case "TCMP": case "TCP": return "Compilation";
            case "TPE3": case "TP3": return "Conductor";
            case "TPE4": case "TP4": return "Remixed by";
            case "TEXT": case "TXT": return "Lyricist";
            case "desc": return "Description";
            default: return key;
        }
    }

    private static final class Found {
        String title, artist, albumArtist;
        boolean collect;
        final java.util.LinkedHashMap<String, String> all = new java.util.LinkedHashMap<>();

        /** TG1: keep one non-empty extra tag; several values of one name are joined. */
        void extra(String key, String value) {
            if (!collect || key == null || value == null || creditsOrSkip(key)) return;
            if (key.startsWith("TSO") || key.startsWith("TS2") || key.startsWith("TST") || key.startsWith("so") || key.endsWith("SORT")) return;
            String v = value.replace('\0', ' ').replaceAll("\\s+", " ").trim();
            if (v.isEmpty()) return;
            if (v.length() > MAX_VALUE) v = v.substring(0, MAX_VALUE) + "…";
            String name = nameOf(key);
            String had = all.get(name);
            if (had == null) all.put(name, v);
            else if (!had.equals(v) && had.length() < MAX_VALUE) all.put(name, had + " · " + v);
        }

        void put(String key, String value) {
            if (value == null) return;
            extra(key, value);
            int nul = value.indexOf('\0');   // several values: the first one
            String v = (nul >= 0 ? value.substring(0, nul) : value).trim();
            if (v.isEmpty()) return;
            switch (key) {
                case "TITLE": case "TIT2": case "TT2": case "©nam": if (title == null) title = v; break;
                case "ARTIST": case "TPE1": case "TP1": case "©ART": if (artist == null) artist = v; break;
                case "ALBUMARTIST": case "ALBUM ARTIST": case "TPE2": case "TP2": case "aART": if (albumArtist == null) albumArtist = v; break;
                default: break;
            }
        }
    }

    private static void flac(EmbeddedArt.Src src, long pos, Found t) throws IOException {
        for (int guard = 0; guard < 128; guard++) {
            byte[] h = EmbeddedArt.bytes(src, pos, 4);
            if (h == null) return;
            long len = EmbeddedArt.be(h, 1, 3);
            if ((h[0] & 0x7F) == 4 && len <= MAX_COMMENTS) {
                byte[] d = EmbeddedArt.bytes(src, pos + 4, (int) len);
                if (d != null) comments(d, t);
            }
            if ((h[0] & 0x80) != 0 || (h[0] & 0x7F) == 127) return;
            pos += 4 + len;
        }
    }

    private static void comments(byte[] d, Found t) {
        long p = 4 + EmbeddedArt.le(d, 0, 4);
        long count = EmbeddedArt.le(d, (int) p, 4);
        p += 4;
        for (long i = 0; i < count && p + 4 <= d.length; i++) {
            long n = EmbeddedArt.le(d, (int) p, 4);
            p += 4;
            if (p + n > d.length) return;
            if (n <= MAX_TEXT) {
                String c = new String(d, (int) p, (int) n, StandardCharsets.UTF_8);
                int eq = c.indexOf('=');
                if (eq > 0) t.put(c.substring(0, eq).toUpperCase(Locale.ROOT), c.substring(eq + 1));
            }
            p += n;
        }
    }

    /** Frame by frame, so a large picture is never loaded; returns the position just after the tag. */
    private static long id3(EmbeddedArt.Src src, long pos, Found t) throws IOException {
        byte[] h = EmbeddedArt.bytes(src, pos, 10);
        if (pos < 0 || h == null || !EmbeddedArt.is(h, 0, "ID3")) return pos;
        int ver = h[3] & 0xFF, flags = h[5] & 0xFF;
        long size = EmbeddedArt.syncsafe(h, 6), end = pos + 10 + size + ((flags & 0x10) != 0 ? 10 : 0);
        if (ver < 2 || ver > 4) return end;
        EmbeddedArt.Src s = src;
        long p = pos + 10, stop = pos + 10 + size;
        if (ver < 4 && (flags & 0x80) != 0) {   // whole-tag unsynchronisation: undo it first
            byte[] all = size <= MAX_UNSYNC ? EmbeddedArt.bytes(src, p, (int) size) : null;
            if (all == null) return end;
            all = EmbeddedArt.unsync(all, 0, all.length);
            s = EmbeddedArt.of(all);
            p = 0;
            stop = all.length;
        }
        if (ver > 2 && (flags & 0x40) != 0) {
            byte[] e = EmbeddedArt.bytes(s, p, 4);
            if (e == null) return end;
            p += ver == 3 ? 4 + EmbeddedArt.be(e, 0, 4) : EmbeddedArt.syncsafe(e, 0);
        }
        int idLen = ver == 2 ? 3 : 4, hdr = ver == 2 ? 6 : 10;
        for (int guard = 0; guard < 4096 && p + hdr <= stop; guard++) {
            byte[] f = EmbeddedArt.bytes(s, p, hdr);
            if (f == null || f[0] == 0) break;
            long n = ver == 2 ? EmbeddedArt.be(f, 3, 3) : ver == 4 ? EmbeddedArt.syncsafe(f, 4) : EmbeddedArt.be(f, 4, 4);
            p += hdr;
            if (n <= 0 || p + n > stop) break;
            String id = new String(f, 0, idLen, StandardCharsets.US_ASCII);
            if (id.charAt(0) == 'T' && n <= MAX_TEXT) {
                byte[] d = EmbeddedArt.bytes(s, p, (int) n);
                if (d == null) break;
                if (ver == 4 && (f[9] & 0x01) != 0 && d.length > 4) d = Arrays.copyOfRange(d, 4, d.length);
                if (ver == 4 && (f[9] & 0x02) != 0) d = EmbeddedArt.unsync(d, 0, d.length);
                if (id.equals("TXXX") || id.equals("TXX")) {   // TG1: user text = description \0 value
                    String all = text(d);
                    int z = all == null ? -1 : all.indexOf('\0');
                    if (z > 0) t.extra(all.substring(0, z).trim().toUpperCase(Locale.ROOT), all.substring(z + 1));
                } else t.put(id, text(d));
            } else if (t.collect && (id.equals("COMM") || id.equals("COM")) && n > 4 && n <= MAX_TEXT) {
                // TG1: comment = encoding, 3-byte language, short description \0 text
                byte[] d = EmbeddedArt.bytes(s, p, (int) n);
                if (d == null) break;
                byte[] rest = new byte[d.length - 3];
                rest[0] = d[0];
                System.arraycopy(d, 4, rest, 1, d.length - 4);
                String all = text(rest);
                int z = all == null ? -1 : all.indexOf('\0');
                String desc = z >= 0 ? all.substring(0, z).trim() : "";
                String val = z >= 0 ? all.substring(z + 1) : all;
                // iTunes keeps machine data in comments (iTunNORM, iTunSMPB): shown under its own name, like .m4a
                t.extra(desc.startsWith("iTun") ? desc : id, val);
            }
            p += n;
        }
        return end;
    }

    private static String text(byte[] d) {
        if (d.length < 2) return null;
        Charset cs = d[0] == 1 ? StandardCharsets.UTF_16 : d[0] == 2 ? StandardCharsets.UTF_16BE
            : d[0] == 3 ? StandardCharsets.UTF_8 : StandardCharsets.ISO_8859_1;
        return new String(d, 1, d.length - 1, cs);
    }

    private static void riff(EmbeddedArt.Src src, boolean bigEndian, Found t) throws IOException {
        long pos = 12;
        for (int guard = 0; guard < 512; guard++) {
            byte[] c = EmbeddedArt.bytes(src, pos, 8);
            if (c == null) return;
            long n = bigEndian ? EmbeddedArt.be(c, 4, 4) : EmbeddedArt.le(c, 4, 4);
            if (new String(c, 0, 4, StandardCharsets.US_ASCII).equalsIgnoreCase("id3 ")) id3(src, pos + 8, t);
            pos += 8 + n + (n & 1);
        }
    }

    private static void mp4(EmbeddedArt.Src src, long pos, long end, String item, int depth, Found t) throws IOException {
        if (depth > 8) return;
        for (int guard = 0; guard < 4096 && pos + 8 <= end; guard++) {
            byte[] a = EmbeddedArt.bytes(src, pos, 8);
            if (a == null) return;
            long size = EmbeddedArt.be(a, 0, 4);
            String type = new String(a, 4, 4, StandardCharsets.ISO_8859_1);
            int hdr = 8;
            if (size == 1) {
                byte[] big = EmbeddedArt.bytes(src, pos + 8, 8);
                if (big == null) return;
                size = EmbeddedArt.be(big, 0, 8);
                hdr = 16;
            } else if (size == 0) size = end - pos;
            if (size < hdr || pos + size > end) return;
            switch (type) {
                case "moov": case "udta": case "ilst": mp4(src, pos + hdr, pos + size, null, depth + 1, t); break;
                case "meta": mp4(src, pos + hdr + 4, pos + size, null, depth + 1, t); break;   // version + flags
                case "©nam": case "©ART": case "aART": mp4(src, pos + hdr, pos + size, type, depth + 1, t); break;
                // TG1: the other text items worth reading (comment, encoder, copyright, grouping, description) and
                // the Credits ones, shown only when Credits has nothing for them
                case "©cmt": case "©too": case "cprt": case "©grp": case "desc": case "©alb": case "©wrt": case "©day": case "©gen":
                    if (t.collect) mp4(src, pos + hdr, pos + size, type, depth + 1, t);
                    break;
                // TG1 (Michael's 10,000 Maniacs .m4a, 12/13): iTunes "freeform" tags: mean + name + data children,
                // the name is the tag's name (iTunes_CDDB_1, Encoding Params). Only UTF-8 text values are shown.
                case "----":
                    if (t.collect) freeform(src, pos + hdr, pos + size, t);
                    break;
                case "trkn": case "disk": case "gnre":   // TG1: track / disc / iTunes genre are numbers, not text
                    if (t.collect) mp4(src, pos + hdr, pos + size, type, depth + 1, t);
                    break;
                case "data": {
                    long n = size - hdr - 8;   // type + locale
                    if (item == null || n <= 0 || n > MAX_TEXT) break;
                    byte[] d = EmbeddedArt.bytes(src, pos + hdr + 8, (int) n);
                    if (d == null) break;
                    if (item.equals("trkn") || item.equals("disk")) {
                        // 2 bytes padding, 2 bytes number, 2 bytes total: "1/11"
                        if (d.length >= 6) {
                            long no = EmbeddedArt.be(d, 2, 2), of = EmbeddedArt.be(d, 4, 2);
                            if (no > 0) t.extra(item.equals("trkn") ? "TRACKNUMBER" : "DISCNUMBER", no + (of > 0 ? " / " + of : ""));
                        }
                    } else if (item.equals("gnre")) {
                        // the ID3v1 genre number plus one (Michael's 10,000 Maniacs .m4a: Pop = 14)
                        if (d.length >= 2) {
                            int g = (int) EmbeddedArt.be(d, 0, 2) - 1;
                            if (g >= 0 && g < ID3V1_GENRES.length) t.extra("GENRE", ID3V1_GENRES[g]);
                        }
                    } else t.put(item, new String(d, StandardCharsets.UTF_8));
                    break;
                }
                default: break;
            }
            pos += size;
        }
    }

    /** TG1: one iTunes freeform tag: its "name" child is the tag name, its "data" child (UTF-8 type 1) the value. */
    private static void freeform(EmbeddedArt.Src src, long pos, long end, Found t) throws IOException {
        String name = null, value = null;
        for (int guard = 0; guard < 16 && pos + 8 <= end; guard++) {
            byte[] a = EmbeddedArt.bytes(src, pos, 8);
            if (a == null) return;
            long size = EmbeddedArt.be(a, 0, 4);
            if (size < 8 || pos + size > end) return;
            String type = new String(a, 4, 4, StandardCharsets.ISO_8859_1);
            long n = size - 8;
            if (type.equals("name") && n > 4 && n <= 256) {   // version + flags, then the name
                byte[] d = EmbeddedArt.bytes(src, pos + 12, (int) (n - 4));
                if (d != null) name = new String(d, StandardCharsets.UTF_8).trim();
            } else if (type.equals("data") && n > 8 && n <= MAX_TEXT) {   // type (1 = UTF-8 text) + locale, then the value
                byte[] h = EmbeddedArt.bytes(src, pos + 8, 4);
                if (h != null && EmbeddedArt.be(h, 1, 3) == 1) {
                    byte[] d = EmbeddedArt.bytes(src, pos + 16, (int) (n - 8));
                    if (d != null) value = new String(d, StandardCharsets.UTF_8);
                }
            }
            pos += size;
        }
        if (name != null && !name.isEmpty() && value != null) t.extra(name, value);
    }
}
