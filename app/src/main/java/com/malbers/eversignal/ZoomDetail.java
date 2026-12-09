package com.malbers.eversignal;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapRegionDecoder;
import android.graphics.Rect;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 1.0.19-beta.3: keeps a zoomed picture sharp. The viewer holds each picture at about screen size, so zooming in on
 * it alone would blur. When a zoom gesture ends, this decodes just the visible part of the ORIGINAL file at screen
 * resolution (a booklet scan can be 5000 px; the region bitmap stays about screen-sized), and the viewer draws it
 * over the blurry one. One picture's decoder at a time, on its own thread; the newest request wins.
 */
final class ZoomDetail {
    /** A decoded region: picture index, the source rect it covers, the source's full size. */
    static final class Tile {
        final int idx; final int[] src; final int srcW, srcH; final Bitmap bmp;
        Tile(int idx, int[] src, int srcW, int srcH, Bitmap bmp) { this.idx = idx; this.src = src; this.srcW = srcW; this.srcH = srcH; this.bmp = bmp; }
    }

    private final ExecutorService ex = Executors.newSingleThreadExecutor();
    private final Runnable onReady;
    private volatile int gen;
    private volatile Tile tile;
    private volatile int sizeIdx = -1, srcW, srcH;   // the current picture's source size, once known
    private BitmapRegionDecoder dec;                // worker thread only
    private ArtLoader.Item decItem;

    ZoomDetail(Runnable onReady) { this.onReady = onReady; }

    Tile tile() { return tile; }
    /** The source size of picture idx, or null until the first request for it has opened the file. */
    int[] size(int idx) { return sizeIdx == idx ? new int[]{srcW, srcH} : null; }

    /** The picture changed or zoom ended: drop the sharp tile. */
    void clear() { gen++; tile = null; }

    /**
     * Decode the part of item that is visible: shown = the picture's rect on screen, area = the visible area (both
     * in design units), pxPerUnit = screen pixels per design unit, have = the width of the bitmap already shown.
     */
    void request(int idx, ArtLoader.Item item, float[] shown, float[] area, float pxPerUnit, int have) {
        if (item == null) return;
        final int g = ++gen;
        ex.execute(() -> {
            if (g != gen) return;
            try {
                if (dec == null || decItem != item) {
                    if (dec != null) dec.recycle();
                    dec = item.data != null ? BitmapRegionDecoder.newInstance(item.data, 0, item.data.length, false)
                        : BitmapRegionDecoder.newInstance(item.file.getPath(), false);
                    decItem = item;
                    srcW = dec.getWidth(); srcH = dec.getHeight(); sizeIdx = idx;
                }
                int w = dec.getWidth(), h = dec.getHeight();
                float shownW = (shown[2] - shown[0]) * pxPerUnit;
                if (shownW <= have * 1.15f) return;   // the bitmap on screen is already as sharp as this zoom needs
                int[] src = Zoom.visibleSource(shown, area, w, h);
                if (src == null || g != gen) return;
                float visW = (Math.min(shown[2], area[2]) - Math.max(shown[0], area[0])) * pxPerUnit;
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = Zoom.sampleFor(src[2] - src[0], visW);
                Bitmap b = dec.decodeRegion(new Rect(src[0], src[1], src[2], src[3]), o);
                if (b == null || g != gen) return;
                tile = new Tile(idx, src, w, h, b);
                onReady.run();
            } catch (Throwable t) {   // OutOfMemoryError, a PNG the region decoder can't read: stay blurry, never crash
                // nothing: the scaled picture is still shown
            }
        });
    }

    void close() {
        gen++; tile = null;
        ex.execute(() -> { if (dec != null) { dec.recycle(); dec = null; } decItem = null; });
        ex.shutdown();
    }
}
