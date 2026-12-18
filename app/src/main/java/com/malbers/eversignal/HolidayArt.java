package com.malbers.eversignal;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/**
 * 1.0.23 (Michael 12/18): the holiday decoration for the Simple screen, from design_handoff_simple_holiday.
 * Every method draws in the design's dp units: the caller has already done translate(ox, oy) and scale(s, s).
 * Nothing here moves or covers content; it is background, edge and accent only. One seeded snow field, one clock
 * (the caller passes uptime), so the pattern is the same on every launch and costs one pass per frame.
 */
final class HolidayArt {
    static final int SNOW_LIGHT = 35, SNOW_COZY = 65, SNOW_FLURRY = 110;
    static final int[] BULBS = {0xFFE0533F, 0xFFF2C14E, 0xFF4CC27A, 0xFFF4E3C1, 0xFF6FA8DC};

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final Matrix m = new Matrix();

    // fixed-seed flake table: x as a 0..1 fraction of the width, size dp, alpha, fall seconds, start offset 0..1
    private final float[] fx = new float[SNOW_FLURRY], fs = new float[SNOW_FLURRY], fa = new float[SNOW_FLURRY];
    private final float[] fdur = new float[SNOW_FLURRY], fph = new float[SNOW_FLURRY];

    HolidayArt() {
        java.util.Random r = new java.util.Random(1221);
        for (int i = 0; i < SNOW_FLURRY; i++) {
            fx[i] = r.nextFloat();
            fs[i] = 2 + r.nextFloat() * 4;
            fa[i] = 0.35f + r.nextFloat() * 0.45f;
            fdur[i] = 9 + r.nextFloat() * 9;
            fph[i] = r.nextFloat();
        }
    }

    // ---- 1. background (behind everything)
    void backdrop(Canvas c, float vw) {
        p.reset(); p.setAntiAlias(true);
        p.setShader(new LinearGradient(0, 0, 0, 480, 0xFF0D0B0B, 0xFF0B0A0A, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, vw, 480, p);
        // radial 520 x 420 behind the cover, #3B2018 -> transparent
        float cx = vw - 144, cy = 192;
        RadialGradient g1 = new RadialGradient(cx, cy, 260, 0xFF3B2018, 0x003B2018, Shader.TileMode.CLAMP);
        m.setScale(1f, 420f / 520f, cx, cy); g1.setLocalMatrix(m);
        p.setShader(g1); c.drawRect(0, 0, vw, 480, p);
        // radial 640 x 380 from the bottom-left corner, pine #10291D -> transparent
        RadialGradient g2 = new RadialGradient(0, 480, 320, 0xFF10291D, 0x0010291D, Shader.TileMode.CLAMP);
        m.setScale(1f, 380f / 640f, 0, 480); g2.setLocalMatrix(m);
        p.setShader(g2); c.drawRect(0, 0, vw, 480, p);
        p.setShader(null);
    }

    // ---- 2. snowfall (behind all text)
    /** nowMs = uptime; animate=false (reduced motion) freezes every flake where it would be at t=0. */
    void snow(Canvas c, float vw, long nowMs, int count, boolean animate) {
        double t = animate ? nowMs / 1000.0 : 0;
        p.reset(); p.setAntiAlias(true);
        for (int i = 0; i < Math.min(count, SNOW_FLURRY); i++) {
            double f = (t / fdur[i] + fph[i]) % 1.0;
            float y = (float) (-24 + f * 524);
            float x = fx[i] * vw + (float) (14 * Math.sin(Math.PI * f));
            float r = fs[i] / 2f;
            int a = Math.round(255 * fa[i]);
            if (fs[i] > 4.5f) {   // depth: a soft halo instead of a blur, which a hardware canvas does not draw cheaply
                p.setColor((Math.round(a * 0.35f) << 24) | 0xFFFFFF);
                c.drawCircle(x, y, r + 1f, p);
            }
            p.setColor((a << 24) | 0xFFFFFF);
            c.drawCircle(x, y, r, p);
        }
    }

    // ---- 3. string lights (top edge, above y = 12 for the wire)
    void lights(Canvas c, float vw, long nowMs, boolean animate) {
        float sw = vw / 5f;
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.2f); p.setColor(0xFF3B4A3A);
        path.reset(); path.moveTo(0, 2);
        for (int k = 0; k < 5; k++) path.quadTo(k * sw + sw / 2, 14, (k + 1) * sw, 2);   // dips 2 -> 8 at the middle
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        for (int k = 0; k < 5; k++) {
            float x0 = k * sw, x2 = x0 + sw;
            for (int j = 0; j < 4; j++) {
                int i = k * 4 + j;
                float t = (j + 0.5f) / 4f, u = 1 - t;
                float bx = u * u * x0 + 2 * u * t * (x0 + sw / 2) + t * t * x2;
                float by = u * u * 2 + 2 * u * t * 14 + t * t * 2;
                double tw = animate ? (nowMs / 1000.0 - i * 0.37) / 2.6 : 0;
                float alpha = animate ? (float) (0.75 + 0.25 * Math.cos(2 * Math.PI * tw)) : 1f;   // 1 -> 0.5 -> 1
                int col = BULBS[i % BULBS.length];
                int rgb = col & 0xFFFFFF;
                p.setColor((Math.round(255 * 0.6f * alpha * 0.45f) << 24) | rgb);   // 6 dp halo of its own colour
                c.drawCircle(bx, by + 4.5f, 6f, p);
                p.setColor((Math.round(255 * alpha) << 24) | rgb);
                rf.set(bx - 2.5f, by - 0.5f, bx + 2.5f, by + 6.5f);
                c.drawRoundRect(rf, 2.5f, 3.5f, p);
            }
        }
    }

    // ---- 4. cover decoration
    /** The warm glow behind the cover, on top of the cover's own shadow. Draw BEFORE the cover. */
    void coverGlow(Canvas c, float cx, float cy, float size) {
        p.reset(); p.setAntiAlias(true);
        float mx = cx + size / 2, my = cy + size / 2, rad = size / 2 + 60;
        p.setShader(new RadialGradient(mx, my, rad, new int[]{0x2EF0B27A, 0x2EF0B27A, 0x00F0B27A},
            new float[]{0f, (size / 2) / rad, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(mx, my, rad, p);
        p.setShader(null);
    }

    /** Snow cap (cover width + 16 wide, 8 left of and 12 above the cover) and holly at the top-left corner. Draw AFTER the cover. */
    void coverCap(Canvas c, float cx, float cy, float size) {
        float x = cx - 8, y = cy - 12, cw = size + 16;
        for (int pass = 0; pass < 2; pass++) {   // pass 0 = the 0 2 3 black 35% shadow, pass 1 = the cap
            float dy = pass == 0 ? 2f : 0f;
            p.reset(); p.setAntiAlias(true);
            p.setColor(pass == 0 ? 0x59000000 : 0xFFFAFAF7);
            path.reset();
            path.moveTo(x, y + 18 + dy);
            float[] peaks = {6, 3, 8, 2, 7, 4, 9, 3, 6, 5};   // lumpy top edge
            float step = cw / peaks.length;
            path.quadTo(x, y + dy, x + step * 0.5f, y + peaks[0] + dy);
            for (int i = 0; i < peaks.length; i++) {
                float nx = x + step * (i + 1);
                float ny = i + 1 < peaks.length ? y + peaks[i + 1] + dy : y + 18 + dy;
                path.quadTo(x + step * (i + 0.5f), y + dy - 2f, nx, ny);
            }
            path.lineTo(x + cw, y + 20 + dy);
            path.quadTo(x + cw, y + 24 + dy, x + cw - 10, y + 24 + dy);
            path.lineTo(x + 10, y + 24 + dy);
            path.quadTo(x, y + 24 + dy, x, y + 18 + dy);
            path.close();
            c.drawPath(path, p);
            // three short drips under the lower edge
            float[] dx = {cw * 0.19f, cw * 0.54f, cw * 0.79f}, dh = {9, 13, 8};
            for (int d = 0; d < 3; d++) { rf.set(x + dx[d], y + 20 + dy, x + dx[d] + 7, y + 20 + dh[d] + 5 + dy); c.drawRoundRect(rf, 3.5f, 3.5f, p); }
        }
        holly(c, cx - 18, cy - 30);
    }

    /** Holly, 58 x 44: two leaves and three berries, each berry with a small highlight. */
    private void holly(Canvas c, float x, float y) {
        int[] leaf = {0xFF2F7A4A, 0xFF3A8C57};
        float[][] ang = {{6, 22, 30, 4, 54, 20}, {10, 28, 34, 40, 48, 24}};
        for (int i = 0; i < 2; i++) {
            float[] a = ang[i];
            path.reset();
            path.moveTo(x + 22, y + 26);
            path.cubicTo(x + a[0], y + a[1] - 12 + i * 20, x + a[2] - 6, y + a[3] + i * 2, x + (i == 0 ? 2 : 56), y + (i == 0 ? 20 : 28));
            path.cubicTo(x + a[4] - 30, y + a[1] + 12 + i * 4, x + 30, y + 34, x + 22, y + 26);
            p.reset(); p.setAntiAlias(true); p.setColor(leaf[i]); p.setStyle(Paint.Style.FILL); c.drawPath(path, p);
            p.setColor(0xFF1E5634); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1f); c.drawPath(path, p);
        }
        int[] berry = {0xFFC8302F, 0xFFD63B35, 0xFFB8292A};
        float[][] bp = {{25, 30}, {32, 27}, {29, 36}};
        for (int i = 0; i < 3; i++) {
            p.reset(); p.setAntiAlias(true);
            p.setColor(berry[i]); c.drawCircle(x + bp[i][0], y + bp[i][1], 5f, p);
            p.setColor(0xFFF4A9A0); c.drawCircle(x + bp[i][0] - 1.6f, y + bp[i][1] - 1.8f, 1.1f, p);
        }
    }

    // ---- 5. small touches
    /** Snowflake icon, 13 dp, centred at (cx, cy). */
    void snowflake(Canvas c, float cx, float cy, float size, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.3f); p.setStrokeCap(Paint.Cap.ROUND);
        float r = size / 2f;
        for (int i = 0; i < 3; i++) {
            double a = Math.PI / 3 * i + Math.PI / 6;
            float dx = (float) Math.cos(a) * r, dy = (float) Math.sin(a) * r;
            c.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, p);
            // a small V near each tip
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                for (int end = -1; end <= 1; end += 2) {
                    float tx = cx + end * dx * 0.62f, ty = cy + end * dy * 0.62f;
                    double b = a + (end > 0 ? Math.PI : 0) + sgn * Math.PI / 4;
                    c.drawLine(tx, ty, tx + (float) Math.cos(b) * r * 0.28f, ty + (float) Math.sin(b) * r * 0.28f, p);
                }
            }
        }
    }

    /** Candy-cane fill for the progress bar: #F4F1EC with #D2453B stripes, 6 dp each at 135 degrees. */
    void candyFill(Canvas c, float x, float y, float w, float h) {
        c.save();
        path.reset(); rf.set(x, y, x + w, y + h); path.addRoundRect(rf, h / 2, h / 2, Path.Direction.CW);
        c.clipPath(path);
        p.reset(); p.setAntiAlias(true); p.setColor(0xFFF4F1EC); c.drawRect(rf, p);
        p.setColor(0xFFD2453B);
        for (float sx = x - h; sx < x + w; sx += 12) {
            path.reset();
            path.moveTo(sx, y + h); path.lineTo(sx + 6, y + h); path.lineTo(sx + 6 + h, y); path.lineTo(sx + h, y); path.close();
            c.drawPath(path, p);
        }
        c.restore();
    }

    /** Warm glow around the play button (diameter d at x, y): a 4 dp ring at 18% plus a 24 dp halo at 28%. Draw BEFORE the button. */
    void playGlow(Canvas c, float x, float y, float d) {
        float cx = x + d / 2, cy = y + d / 2, r = d / 2;
        p.reset(); p.setAntiAlias(true);
        p.setShader(new RadialGradient(cx, cy, r + 24, new int[]{0x47F0B27A, 0x47F0B27A, 0x00F0B27A},
            new float[]{0f, r / (r + 24), 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, r + 24, p);
        p.setShader(null);
        p.setColor(0x2EF0B27A); c.drawCircle(cx, cy, r + 4, p);
    }

    /** 16 dp wavy bank along the bottom edge, #F4F1EC at 88%. */
    void snowbank(Canvas c, float vw) {
        p.reset(); p.setAntiAlias(true); p.setColor(0xE0F4F1EC);
        path.reset(); path.moveTo(0, 480);
        float base = 466;
        path.lineTo(0, base);
        for (float x = 0; x < vw; x += 60) {
            path.quadTo(x + 15, base - 6, x + 30, base - 1);
            path.quadTo(x + 45, base + 4, x + 60, base);
        }
        path.lineTo(vw, 480); path.close();
        c.drawPath(path, p);
    }
}
