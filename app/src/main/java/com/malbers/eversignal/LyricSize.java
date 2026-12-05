package com.malbers.eversignal;

/**
 * 1.0.19-beta.3 (Michael 2026-12-04, from the couch: "the lyric fonts are too small ... might need to increase 3x"):
 * full-screen lyrics sizes, all from one SCALE so trying 2x or 2.5x is a one-line change. Sizes are in the viewer's
 * design units (the canvas is 480 tall). SCALE 1 = the 1.0.12-1.0.19-beta.2 sizes.
 *
 * At 3x a long line no longer fits, so lines shrink to fit instead of losing words: the current line down to its old
 * size (34) and at most 2 rows, the other lines down to theirs (22) on one row.
 */
final class LyricSize {
    private LyricSize() {}

    static final float SCALE = 2f;   // 3x tried 2026-12-04: "maybe too big"

    /** Synced: the current line (big, white), and the lines around it. Untimed: every line. */
    static final float CUR = 34 * SCALE, CTX = 22 * SCALE, PLAIN = 24 * SCALE;
    /** Never smaller than the pre-beta.3 sizes. */
    static final float CUR_MIN = 34, CTX_MIN = 22, PLAIN_MIN = 24;
    /** Row heights: text plus breathing room. */
    static final float CTX_ROW = Math.round(CTX * 1.3f), PLAIN_ROW = Math.round(PLAIN * 1.3f);
    /** Room above and below the current line. */
    static final float PAD = 8 * Math.max(1f, SCALE / 2f);

    static float curRow(float size) { return Math.round(size * 1.24f); }

    /**
     * The size that fits one row of text into maxW: base when it fits, else smaller in proportion (text width scales
     * with size), never below floor. widthAtBase = the text measured at base.
     */
    static float fit(float base, float floor, float widthAtBase, float maxW) {
        if (widthAtBase <= maxW || widthAtBase <= 0) return base;
        return Math.max(floor, (float) Math.floor(base * maxW / widthAtBase));
    }
}
