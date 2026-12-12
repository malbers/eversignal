package com.malbers.eversignal;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.CRC32;

/**
 * 1.0.12: the album's art set, read from the playing file's folder on the player (see ArtFiles for why).
 * Read-only: files are opened for reading and nothing is written. Runs off the UI and polling threads.
 * Needs READ_EXTERNAL_STORAGE; without it every list comes back empty and EverSignal behaves as before.
 */
final class ArtLoader {
    private ArtLoader() {}

    /** One picture: a file in the folder, or bytes embedded in the playing file. */
    static final class Item {
        final File file;
        final byte[] data;
        final String label;     // "Cover.jpg", "Scan/03.jpg", "Embedded: front cover"
        Item(File file, String label) { this.file = file; this.data = null; this.label = label; }
        Item(byte[] data, String label) { this.file = null; this.data = data; this.label = label; }
    }

    /** True for a path on the player's own storage (the queue's "path" for library and file-browser play). */
    static boolean isLocal(String path) { return path != null && path.startsWith("/"); }

    /** Every picture for the album the track belongs to, in display order, duplicates removed. */
    static List<Item> collect(String trackPath) {
        List<Item> out = new ArrayList<>();
        if (!isLocal(trackPath)) return out;
        File track = new File(trackPath), dir = track.getParentFile();
        if (dir == null || !dir.canRead()) return out;
        File[] files = dir.listFiles();
        if (files == null) return out;

        // 1.0.15: an SACD ISO sharing its folder (several ISOs, other music, album subfolders) owns only its
        // "<ISO name>.jpg" and Scans/<ISO name>/ (see ArtFiles.isoShared). No disc-set parent, no embedded art.
        if (ArtFiles.isIso(track.getName())) {
            List<ArtFiles.Entry> deep = entries(files, 2);
            if (ArtFiles.isoShared(deep)) {
                for (String rel : ArtFiles.isoOrder(track.getName(), deep)) out.add(new Item(new File(dir, rel), rel));
                return dedupe(out);
            }
        }

        List<String> ordered = ArtFiles.order(dir.getName(), entries(files));
        List<Item> root = new ArrayList<>(), sub = new ArrayList<>();
        for (String rel : ordered) (rel.contains("/") ? sub : root).add(new Item(new File(dir, rel), rel));

        // 1.0.12: a disc folder (CD1, Disc 2) also shows the album's art one level up, minus the other discs
        List<Item> upRoot = new ArrayList<>(), upSub = new ArrayList<>();
        boolean upNamed = false;
        File parent = dir.getParentFile();
        if (ArtFiles.isDiscFolder(dir.getName()) && parent != null && parent.canRead()) {
            File[] pf = parent.listFiles();
            if (pf != null) {
                List<String> up = ArtFiles.order(parent.getName(), entries(pf));
                upNamed = ArtFiles.hasNamedCover(parent.getName(), up);
                String tag = parent.getName() + "/";
                for (String rel : up) (rel.contains("/") ? upSub : upRoot).add(new Item(new File(parent, rel), tag + rel));
            }
        }
        boolean ownNamed = ArtFiles.hasNamedCover(dir.getName(), ordered);

        List<Item> embedded = new ArrayList<>();
        if (track.canRead()) {
            List<EmbeddedArt.Pic> pics = embedded(track);
            // a lone picture is the cover whatever its type byte says (taggers often write 0 = "other")
            for (EmbeddedArt.Pic p : pics) embedded.add(new Item(p.data, pics.size() == 1 ? "Embedded cover" : "Embedded: " + picType(p.type)));
        }
        // A named cover in the folder leads (it is what the player shows). With none, the album's cover one level up
        // leads (disc folders), else the file's own front cover.
        if (ownNamed) { out.addAll(root); out.addAll(upRoot); out.addAll(embedded); }
        else if (upNamed) { out.addAll(upRoot); out.addAll(root); out.addAll(embedded); }
        else { out.addAll(embedded); out.addAll(root); out.addAll(upRoot); }
        out.addAll(sub);
        out.addAll(upSub);
        return dedupe(out);
    }

    private static List<ArtFiles.Entry> entries(File[] files) { return entries(files, 1); }

    /** The listing, with subfolders listed depth levels down (1 = as before 1.0.15: a subfolder's own files). */
    private static List<ArtFiles.Entry> entries(File[] files, int depth) {
        List<ArtFiles.Entry> entries = new ArrayList<>();
        for (File f : files) {
            if (f.isDirectory()) {
                File[] sub = depth > 0 ? f.listFiles() : null;
                entries.add(new ArtFiles.Entry(f.getName(), sub == null ? new ArrayList<>() : entries(sub, depth - 1)));
            } else entries.add(new ArtFiles.Entry(f.getName(), f.length()));
        }
        return entries;
    }

    static List<EmbeddedArt.Pic> embedded(File f) {
        try (RandomAccessFile raf = new RandomAccessFile(f, "r")) {
            return EmbeddedArt.read(new EmbeddedArt.Src() {
                @Override public long length() throws IOException { return raf.length(); }
                @Override public int read(long pos, byte[] b, int off, int len) throws IOException { raf.seek(pos); return raf.read(b, off, len); }
            });
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    static String picType(int t) {
        switch (t) {
            case 3: return "front cover";
            case 4: return "back cover";
            case 5: return "leaflet";
            case 6: return "media";
            case 8: return "artist";
            default: return "picture";
        }
    }

    /** The same picture often sits in the folder AND inside the files: keep the first. Key = size + CRC of 64 KB. */
    private static List<Item> dedupe(List<Item> in) {
        Set<String> seen = new HashSet<>();
        List<Item> out = new ArrayList<>();
        for (Item it : in) {
            String k = key(it);
            if (k == null || seen.add(k)) out.add(it);
        }
        return out;
    }

    private static String key(Item it) {
        CRC32 crc = new CRC32();
        try {
            if (it.data != null) {
                crc.update(it.data, 0, Math.min(it.data.length, 65536));
                return it.data.length + ":" + crc.getValue();
            }
            byte[] b = new byte[65536];
            int n;
            try (FileInputStream in = new FileInputStream(it.file)) { n = in.read(b); }
            if (n > 0) crc.update(b, 0, n);
            return it.file.length() + ":" + crc.getValue();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 1.0.20-beta.4: a decoded picture may use at most this much memory. Bytes, not just pixels, are the limit: a
     * 16-bit PNG decodes at 8 bytes a pixel, so Michael's 4000x4000 In Rainbows cover came out at 128 MB and Android
     * refused to draw it (over ~100 MB) and the app crashed on the swipe.
     */
    static final long MAX_DECODED_BYTES = 32L * 1024 * 1024;

    /** Android's own limit for drawing one bitmap (RecordingCanvas): anything bigger throws instead of drawing. */
    static final long MAX_DRAW_BYTES = 100L * 1024 * 1024;

    /**
     * The power-of-two sample for a w x h picture: halve while the longest side stays at least maxDim (the old rule),
     * then keep halving until the worst case (8 bytes a pixel, a 16-bit PNG) fits maxBytes.
     */
    static int sampleFor(int w, int h, int maxDim, long maxBytes) {
        int sample = 1;
        while (Math.max(w, h) / (sample * 2) >= maxDim) sample *= 2;
        while ((long) (w / sample) * (h / sample) * 8 > maxBytes && sample < (1 << 12)) sample *= 2;
        return sample;
    }

    /** True when a decoded picture of this many bytes can be drawn; a bigger one is skipped, never drawn. */
    static boolean drawable(long bytes) { return bytes > 0 && bytes <= MAX_DRAW_BYTES; }

    /** Decodes a picture no larger than maxDim on its longest side (booklet scans can be 5000+ px). */
    static Bitmap decode(Item it, int maxDim) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            if (it.data != null) BitmapFactory.decodeByteArray(it.data, 0, it.data.length, o);
            else BitmapFactory.decodeFile(it.file.getPath(), o);
            if (o.outWidth <= 0) return null;
            int sample = sampleFor(o.outWidth, o.outHeight, maxDim, MAX_DECODED_BYTES);
            o = new BitmapFactory.Options();
            o.inSampleSize = sample;
            o.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return it.data != null ? BitmapFactory.decodeByteArray(it.data, 0, it.data.length, o)
                : BitmapFactory.decodeFile(it.file.getPath(), o);
        } catch (Throwable t) {   // OutOfMemoryError included: skip the picture, never the app
            return null;
        }
    }

    /**
     * 1.0.12: lyrics in "<track name>.lrc" next to the track (name match ignores case), or null.
     * 1.0.20-beta.4 (L1, Pierre C. 12/11: many of his songs have "<track name>.txt" beside them): with no .lrc, a .txt
     * of the same name is read too. It has no timings, so it shows as untimed text; the .lrc always wins.
     */
    static Lrc lyrics(String trackPath) {
        if (!isLocal(trackPath)) return null;
        File track = new File(trackPath), dir = track.getParentFile();
        return dir == null ? null : lyricsIn(dir, track.getName());
    }

    /** The .lrc, else the .txt, named after audioName in dir (pure file logic, testable off the device). */
    static Lrc lyricsIn(File dir, String audioName) {
        for (String want : new String[] { Lrc.lrcNameFor(audioName), Lrc.txtNameFor(audioName) }) {
            Lrc l = readLyrics(beside(dir, want));
            if (l != null) return l;
        }
        return null;
    }

    /** The file called name in dir, matched ignoring case, or null. */
    private static File beside(File dir, String name) {
        File f = new File(dir, name);
        if (f.isFile()) return f;
        File[] all = dir.listFiles();
        if (all != null) for (File x : all) if (x.isFile() && x.getName().equalsIgnoreCase(name)) return x;
        return null;
    }

    private static Lrc readLyrics(File f) {
        if (f == null || f.length() > 512 * 1024) return null;
        try {
            return Lrc.parse(Lrc.decode(java.nio.file.Files.readAllBytes(f.toPath())));
        } catch (Exception e) {
            return null;
        }
    }

    /** The album's best front cover, for when the player's getImage has none. */
    static Bitmap mainCover(String trackPath, int maxDim) {
        for (Item it : collect(trackPath)) {
            // folder-level, parent-folder (disc sets) or embedded art may stand in for the cover; scan pages may not
            if (it.file != null && !it.file.getParentFile().equals(new File(trackPath).getParentFile())
                    && !it.file.getParentFile().equals(new File(trackPath).getParentFile().getParentFile())) break;
            Bitmap b = decode(it, maxDim);
            if (b != null) return b;
        }
        return null;
    }
}
