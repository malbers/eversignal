package com.malbers.eversignal;

/**
 * 1.0.19-beta.3 (Michael 2026-12-04, from the couch: "the lyric fonts are too small ... might need to increase 3x"):
 * full-screen lyrics sizes, all from one scale. Sizes are in the viewer's design units (the canvas is 480 tall).
 * Scale 1 = the 1.0.12-1.0.19-beta.2 sizes.
 *
 * 1.0.19 (Pierre C., 2026-12-06: great from across the room, too big on a PC / iPad mirror): Settings › Large lyrics.
 * On (default) = 2x, off = the old sizes. Michael: "Large / Normal (the old font size we had before change)".
 *
 * Long lines shrink to fit instead of losing words: the current line down to its old size (34) and at most 2 rows,
 * the other lines down to theirs (22) on one row.
 */
final class LyricSize {
    private LyricSize() {}

    static final float LARGE = 2f;   // 3x tried 2026-12-04: "maybe too big"

    private static volatile float scale = LARGE;

    static void setLarge(boolean on) { scale = on ? LARGE : 1f; }
    static boolean large() { return scale > 1f; }

    /** Never smaller than the pre-beta.3 sizes. */
    static final float CUR_MIN = 34, CTX_MIN = 22, PLAIN_MIN = 24;

    /** Synced: the current line (big, white), and the lines around it. Untimed: every line. */
    static float cur() { return CUR_MIN * scale; }
    static float ctx() { return CTX_MIN * scale; }
    static float plain() { return PLAIN_MIN * scale; }
    /** Row heights: text plus breathing room. */
    static float ctxRow() { return Math.round(ctx() * 1.3f); }
    static float plainRow() { return Math.round(plain() * 1.3f); }
    /** Room above and below the current line. */
    static float pad() { return 8 * Math.max(1f, scale / 2f); }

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
