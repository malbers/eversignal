package com.malbers.eversignal;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Draws both modes (Simple and Detail) from the original design and the review rounds that followed.
 * Laid out on the design's 960 x 480 dp canvas and scaled; the rightmost 60 dp is the player's own sidebar.
 */
public final class ScreenView extends View {

    public interface Actions {
        void toggleMode();
        void playPause();
        void next();
        void previous();
        void seekTo(long ms);   // 1.0.16: Simple bar tap + lyrics
        void vu();
        void eq();
        void toggleStay();
        void toggleReopen();   // 1.0.24-beta.4 (LS1)
        void openChannel();
        void update();
        /** 1.0.10: the gear button, Settings & about (Detail's last page) from either mode. */
        void openSettings();
        /** 1.0.10: GitHub release check right now (same request as the daily one). */
        void checkUpdates();
        /** 1.0.10: clear today's listening stats. */
        void resetStats();
        /** 1.0.12: tap the cover, full-screen album art (every picture in the album folder and the file). */
        void openViewer();
        /** 1.0.12: Settings & about, the cover frame switch. */
        void toggleFrame();
        /** 1.0.19 (Pierre C.): Settings › Large lyrics, on = 2x for the couch, off = the old size for a PC / iPad mirror. */
        void toggleLyricsSize();
        void toggleBeta();
        /** 1.0.12-3: Settings, slideshow speed for Full-Screen Album Mode (5/10/20/30/60 s). */
        void setSlideSecs(int secs);
        /** 1.0.12-3: Settings, File access "Allow": the Android permission prompt. */
        void allowFiles();
        /** 1.0.12-5: Settings, File access switch (Pierre C.): Off = EverSignal reads no files, permission or not. */
        void toggleFiles();
        /** 1.0.21 (QU1, Michael): tap Up Next on Simple, the play queue as a list. */
        void openQueue();
        /** 1.0.21 (QU1): a row of the queue list, play that track (the web control's queue/play call). */
        void playQueueItem(String musicId, String musicType);
        /** 1.0.17: tap the Simple level meter, Detail's Level page. */
        void openLevel();
        /** 1.0.12.12: Dynamic Range (Pierre C.), Detail › Dynamic range (1.0.20; was Track & file): measure the playing track / its whole album folder. */
        void measureDrTrack();
        void measureDrAlbum();
        void remeasureDrTrack();   // 1.0.19-beta.9: decode the playing track again, ignoring the saved result
        void cancelDr();
        void exportDr();
        void fetchLyrics();   // 1.0.16-beta.7: ask LRCLIB for the playing track's lyrics (only on tap)
        void toggleAutoFetch();   // 1.0.21-beta.3 (LY1): "Auto-fetch this album" on the lyrics screen
        /** TG1: the file's own tags (SongTags.extras); null = no readable local file, TAGS_READING while read. */
        java.util.List<String[]> fileTags(String path, int isoTrack);
        /** EL1: the rip log (EAC or the Eversolo ripper) for the playing local file; null = none, RIP_READING while read. */
        RipLog.Match ripLog(String path);
        void saveLyrics();    // 1.0.18-beta.2 (Pierre C.): fetched lyrics → Download/EverSignal/Lyrics (only on tap)
        boolean coverAppInstalled();   // 1.0.20 (More art card): is AddMyCoverArt on this player?
        void openCoverApp();           // 1.0.20: open AddMyCoverArt on the playing album
        void toggleLevelView();        // 1.0.21 (R1): the Level page's BARS | NUMBERS switch, remembered
    }

    // 1.0.12: full-screen album art viewer. Flips on its own every SLIDE_MS; a swipe steps; a tap or Back closes.
    // 1.0.20: a tap shows the controls; ✕ (top left) or Back closes.
    /** Michael 2026-11-20: "if you do nothing, then it should just flip through it automatically". Fixed for now. */
    static final long SLIDE_MS = 10_000;
    private ArtShow viewer;
    private int vIdx;
    private long vNextAt, vChangedAt;
    /** 1.0.12: a thin border in a colour taken from the picture (Václav H.'s framing idea, 2026-11-20). */
    private boolean frame = true;
    private final java.util.WeakHashMap<Bitmap, Integer> frameColours = new java.util.WeakHashMap<>();

    private int lyricHue;   // 1.0.14: the lyrics background colour, taken once per album from its art (0 = not yet)
    // 1.0.20-beta.2 (Pierre C. "2b/c", design 2c): a blurred, dimmed copy of the cover behind the lyrics, made once per album
    private Bitmap lyrBlur, lyrBlurSrc;

    public void openViewer(ArtShow a) {
        if (viewer != null) viewer.close();
        viewer = a; vIdx = 0;
        lyricHue = 0; btnWakeAt = 0; lyrBlur = null; lyrBlurSrc = null;
        vPromo = false; amcaInstalled = actions.coverAppInstalled();   // 1.0.20 (More art card)
        zoom.reset(); zDetail.clear();
        long now = System.currentTimeMillis();
        vNextAt = now + slideMs(); vChangedAt = now;
        vChrome.reset(snap != null && snap.track != null ? snap.track.key : null);   // 1.0.15
        invalidate();
    }
    /** 1.0.15: the stats line, dots and LYRICS button: shown on open, hidden by the slideshow (ViewerChrome). */
    private final ViewerChrome vChrome = new ViewerChrome();
    public boolean viewerOpen() { return viewer != null; }
    /** TG1: what fileTags() returns while the file is being read (compared by identity). */
    static final java.util.List<String[]> TAGS_READING = java.util.Collections.unmodifiableList(new ArrayList<>());
    /** EL1: what ripLog() returns while the folder is being read (compared by identity). */
    static final RipLog.Match RIP_READING = new RipLog.Match(null, null);
    /** LY1: the lyrics view is up (full screen open with lyrics switched on), so auto-fetch may ask LRCLIB. */
    public boolean lyricsScreenUp() { return viewer != null && lyricsOn; }

    /**
     * 1.0.21-beta.3 (LY1, Michael 12/13: a toggle on the lyrics screen, "auto-fetch lyrics for album", not forever;
     * Jos V. asked the same): armed, the next tracks of this album with no lyrics ask LRCLIB on their own.
     */
    private boolean autoFetch;
    public void setAutoFetch(boolean on) { autoFetch = on; invalidate(); }
    static final String AUTO_OFF = "Auto-fetch this album", AUTO_ON = "Auto-fetch on · this album";
    public String viewerFolder() { return viewer == null ? null : viewer.folder; }
    public void closeViewer() { if (viewer != null) { viewer.close(); viewer = null; vPromo = false; zoom.reset(); zDetail.clear(); invalidate(); } }

    // ---- 1.0.20 (Michael 12/09, the More Art Promo design page, M1 + M3 + M4 + M5): an album with only a cover, or no
    // art, points to AddMyCoverArt, which finds the back cover, booklet and disc. Never in the way: a hint that fades
    // on open (M1), a card only on a swipe (M3/M4: QR to its page, or Open when it is installed), and the card in place
    // of the empty "No album art" screen (M5). Only for albums in a local folder, the only ones AddMyCoverArt can fill.
    static final String AMCA_URL = "https://github.com/malbers/addmycoverart";
    static final String PROMO_HINT = "Just the cover \u00b7 swipe for more art \u203a";
    static final long PROMO_MS = 60_000;   // the card stays this long, time to scan the QR, then back to the cover
    private boolean vPromo;                // the card is up instead of the one picture
    private boolean amcaInstalled;         // checked when full screen opens

    /** A swipe on this album shows the card: one picture, from a local folder, no lyrics up, not zoomed. */
    static boolean promoSwipe(int pictures, boolean localFolder, boolean lyricsOn, boolean zoomed) {
        return pictures == 1 && localFolder && !lyricsOn && !zoomed;
    }

    /**
     * 1.0.20-beta.3-3 (M6, Michael 12/10: "often it's on the full screen view that I'm like - wonder if there is more
     * art", "ONLY on swipe add an open AddMyCoverArt as last screen re-using what we have", "not show that on
     * auto-rotate"): an album with 2+ pictures gets a quiet Open card between its last and first picture, reached only
     * by a manual step (swipe, remote, wheel), and only when AddMyCoverArt is installed. No promotion: first use of the
     * 1-picture card is how owners discover the app.
     */
    static boolean openCardStep(int pictures, int idx, int dir, boolean localFolder, boolean installed, boolean lyricsOn, boolean zoomed) {
        if (pictures < 2 || !localFolder || !installed || lyricsOn || zoomed) return false;
        return (dir > 0 && idx == pictures - 1) || (dir < 0 && idx == 0);
    }
    private boolean vOpenFromEnd;   // M6: the card was reached forward from the last picture (else back from the first)

    /**
     * 1.0.20 (Q1, Michael's device test: "in zoomed in view only, back should return to zoomed out view (last step)"):
     * Back while zoomed goes back to the whole picture; the next Back closes. ✕ still closes at once. False = not zoomed.
     */
    public boolean viewerZoomOut() {
        if (viewer == null || !zoom.zoomed()) return false;
        zoom.reset(); zDetail.clear();
        long now = System.currentTimeMillis();
        vNextAt = now + slideMs();   // Q4: the slideshow starts again, a full interval from now
        btnWakeAt = now;
        invalidate();
        return true;
    }

    // 1.0.19-beta.3 (Michael: pinch to zoom on the cover art): see Zoom. vF / vA = the last drawn fitted picture and the
    // area a zoomed picture may use, in design units, for the touch handler.
    private final Zoom zoom = new Zoom();
    private final ZoomDetail zDetail = new ZoomDetail(this::postInvalidate);
    private float[] vF, vA;
    private android.view.ScaleGestureDetector scaleDet;
    private boolean zGesture, zPanning;
    private float zLastX, zLastY;
    private long lastTapAt;
    private float lastTapX, lastTapY;
    // 1.0.20 (A2, Michael 12/08: Pierre C.'s "un coup sur 2, retour sur simple"): a tap no longer closes full screen.
    // It brings the controls back (stats line, dots, seek bar, buttons); ✕ or the Eversolo's Back arrow closes.
    private final Runnable wakeLater = () -> { if (viewer != null) wakeControls(); };
    /** When a tap last woke the buttons (0 = never): they show for ViewerChrome.BAR_SHOW_MS, then dim. */
    private long btnWakeAt;

    /** A tap on the picture: buttons up; when not zoomed the stats line too, for a full slideshow interval. */
    private void wakeControls() {
        long now = System.currentTimeMillis();
        btnWakeAt = now;
        if (!zoom.zoomed()) { vChrome.show(now); vNextAt = now + slideMs(); }
        invalidate();
    }
    static final long DOUBLE_TAP_MS = 280;

    private android.view.ScaleGestureDetector scaleDet() {
        if (scaleDet == null) scaleDet = new android.view.ScaleGestureDetector(getContext(),
            new android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override public boolean onScaleBegin(android.view.ScaleGestureDetector d) {
                    if (!canZoom()) return false;
                    zGesture = true; zDetail.clear();
                    return true;
                }
                @Override public boolean onScale(android.view.ScaleGestureDetector d) {
                    zoom.pinch(d.getScaleFactor(), (d.getFocusX() - ox) / s, (d.getFocusY() - oy) / s, vF, vA);
                    vNextAt = System.currentTimeMillis() + slideMs();   // no flip mid-pinch
                    invalidate();
                    return true;
                }
                @Override public void onScaleEnd(android.view.ScaleGestureDetector d) {
                    zoom.settle(vF, vA);
                    zoomSettled();
                }
            });
        return scaleDet;
    }

    /** Zoom only works on a drawn picture with lyrics off and no dialog up. */
    private boolean canZoom() { return viewer != null && !vPromo && vF != null && vA != null && !lyricsOn && info == null; }

    /** A zoom gesture ended: hide the chrome, hold the slideshow, and fetch the sharp version of what is visible. */
    private void zoomSettled() {
        long now = System.currentTimeMillis();
        vNextAt = now + slideMs();   // a full interval from the last zoom touch before the slideshow moves on
        if (zoom.zoomed()) {
            vChrome.hide(now);
            if (viewer != null) {
                Bitmap b = viewer.get(vIdx);
                zDetail.request(vIdx, viewer.item(vIdx), zoom.shown(vF), vA, s, b == null ? 0 : b.getWidth());
            }
        } else {
            zDetail.clear();
            vNextAt = now + slideMs();
        }
        invalidate();
    }
    public void setFrame(boolean on) { frame = on; invalidate(); }
    private boolean betaOn;
    public void setBeta(boolean on) { betaOn = on; invalidate(); }
    public void setLyricsLarge(boolean on) { LyricSize.setLarge(on); invalidate(); }

    /** 1.0.12: lyrics for the playing track (null = none). The LYRICS button only appears when there are some. */
    private Lrc lyrics;
    /** Lyrics shown over the art; stays on from track to track until switched off (session only). */
    private boolean lyricsOn;
    public void setLyrics(Lrc l) { lyrics = l; invalidate(); }
    /** 1.0.16-beta.7 (Michael, I4): "Fetch lyrics" under "No lyrics". 0 = can't (no title/artist), else the state. */
    static final int FETCH_NONE = 0, FETCH_READY = 1, FETCH_BUSY = 2, FETCH_NOT_FOUND = 3, FETCH_FAILED = 4;
    /** beta.4 (L1): LRCLIB had only untimed lyrics, so the owner's own untimed file stays on screen. */
    static final int FETCH_NO_TIMED = 5;
    private int lyricsFetch;
    public void setLyricsFetch(int state) {
        lyricsFetch = state;
        // 1.0.20-beta.5 (C1-A + E2, Pierre C. 12/12 "Beta 4"; Michael: a result is a notification, not a box): a lookup
        // that ends in "not found" / "no timed" says so IN the row for FETCH_RESULT_MS, then the row is just the note
        if (isFetchResult(state)) { fetchResultAt = System.currentTimeMillis(); postInvalidateDelayed(FETCH_RESULT_MS + 50); }
        invalidate();
    }
    static final long FETCH_RESULT_MS = 5000;
    private long fetchResultAt;
    static boolean isFetchResult(int state) { return state == FETCH_NOT_FOUND || state == FETCH_NO_TIMED; }
    /** C1-A + E2: the one-line result shown in the row, or null when it isn't a result state. */
    static String fetchResultText(int state) {
        return state == FETCH_NOT_FOUND ? "Lyrics not found on LRCLIB" : state == FETCH_NO_TIMED ? "No timed lyrics on LRCLIB" : null;
    }
    /** C1-A + E2: is the result line still up (else the row shows only its note)? */
    static boolean fetchResultShowing(int state, long resultAt, long now) {
        return isFetchResult(state) && now - resultAt < FETCH_RESULT_MS;
    }
    /** 1.0.18-beta.2: the shown lyrics were fetched (not an .lrc next to the song), so SAVE LYRICS is offered. */
    private boolean lyricsSavable;
    public void setLyricsSavable(boolean on) { lyricsSavable = on; if (!on) lyricsSaved = false; invalidate(); }
    /** 1.0.20-beta.5 (C2-A, Pierre C. 12/12): these lyrics are already in Download/EverSignal/Lyrics, so the button says so. */
    private boolean lyricsSaved;
    public void setLyricsSaved(boolean on) { lyricsSaved = on; invalidate(); }
    static String saveLyricsLabel(boolean saved) { return saved ? "LYRICS SAVED" : "SAVE LYRICS"; }

    /** 1.0.12: pictures the playing album has (0 = unknown); more than one puts a "+N" hint on the Simple cover. */
    private int artCount;
    public void setArtCount(int n) { artCount = n; invalidate(); }

    /** The QUALITY tile's word, shared with the full-screen stats line. */
    static String quality(Track t) {
        // 1.0.14: the app's own tier. 1.0.16-beta.8 (F1): else what the player gets from it, "PCM 44.1 kHz", never "Format not reported"
        if (t.externalApp) return t.appTier != null ? t.appTier : t.appFormat() != null ? t.appFormat() : t.appName;
        // 1.0.13.1: never the service's streamQuality here. TIDAL reports its quality SETTING ("highres") for
        // every track, so a 44.1/16 track read "highres" (Michael 2026-11-22). The word follows the track's format;
        // the raw value stays on Detail page 1's Quality row.
        return t.dsd ? "DSD" : t.lossy ? "Lossy" : "hires".equals(t.formatClass()) ? "Hi-res" : t.rateHz == null ? null : "CD quality";
    }

    /**
     * A MANUAL step (swipe, remote, wheel) by d pictures: 1.0.15, the stats line comes back until the next auto flip.
     */
    public void viewerStep(int d) {
        if (viewer == null) return;
        if (vPromo && viewer.size() > 1) {   // M6: leaving the Open card, on to the pictures in the swipe's direction
            long now = System.currentTimeMillis();
            vPromo = false;
            if ((d > 0) == vOpenFromEnd) step(d);   // through the gap; else back to the picture it came from
            else { vNextAt = now + slideMs(); vChangedAt = now; }
            vChrome.show(now);
            invalidate();
            return;
        }
        if (openCardStep(viewer.size(), vIdx, d, viewer.folder != null, amcaInstalled, lyricsOn, zoom.zoomed())) {
            long now = System.currentTimeMillis();
            vPromo = true;
            vOpenFromEnd = d > 0;
            vNextAt = now + PROMO_MS;
            vChangedAt = now;
            vChrome.show(now);
            invalidate();
            return;
        }
        if (promoSwipe(viewer.size(), viewer.folder != null, lyricsOn, zoom.zoomed())) {   // 1.0.20: cover <-> card
            long now = System.currentTimeMillis();
            vPromo = !vPromo;
            vNextAt = now + (vPromo ? PROMO_MS : slideMs());
            vChangedAt = now;
            vChrome.show(now);
            invalidate();
            return;
        }
        step(d);
        vChrome.show(System.currentTimeMillis());
    }

    /** Step the viewer by d pictures, skipping any that can't be decoded; restarts the auto-flip timer. */
    private void step(int d) {
        if (viewer == null) return;
        int n = viewer.size();
        if (n <= 1) return;
        for (int k = 0; k < n; k++) {
            vIdx = ((vIdx + d) % n + n) % n;
            if (!viewer.failed(vIdx)) break;
        }
        zoom.reset(); zDetail.clear();   // 1.0.19-beta.3: every picture starts fitted
        viewer.trim(vIdx);
        long now = System.currentTimeMillis();
        vNextAt = now + slideMs(); vChangedAt = now;
        invalidate();
    }

    // design tokens
    private static final int BG = 0xFF0B0A0A, LIGHT = 0xFFF4F1EC, DARK_TEXT = 0xFF111111, ACCENT = 0xFFD9B48A, TAG_TEXT = 0xFFE8CBA8;
    private static final int GREEN = 0xFF5FD08B, CHIP_GREEN = 0xFF4CC27A, AMBER = 0xFFE7C15A, VIOLET = 0xFFB9A2F0,
        ORANGE = 0xFFEBB085, BLUE = 0xFFA8BEDC;
    /** Second lines on Simple (strip + tiles): a soft blue so they read apart from the white values. */
    private static final int SUB = GREEN;

    /** Nav (volume · VU · Simple/Detail) sits in the same place on both modes. */
    private static final float NAV_Y = 12;
    /** Right edge of the nav, 12 in from the right of the (possibly wider) canvas. */
    private float navRight() { return vw - 12; }
    /** Top-right controls, enlarged in 1.0.2 so they are easy to hit: height, toggle width, VU width. */
    private static final float NAV_H = 44, TOG_W = 160, VU_W = 72, EQ_W = 72, GEAR_W = 52;

    private final Typeface hanken400, hanken500, hanken600, hanken700, mono400, mono500;
    private final TextPaint tp = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Object[]> hits = new ArrayList<>();
    private final Actions actions;

    private Poller.Snapshot snap;
    private boolean detail;
    private boolean stayOn;
    private String toast;
    private long toastUntil;
    private String[] info;           // the badge definition panel, while shown
    // 1.0.10: release notes dialog ("# " = version header, "• " = bullet), its scroll, and the optional action button
    private String notesTitle;
    private java.util.List<String> notes;
    private String notesButton;
    private Runnable notesAction;
    private String notesCancel;
    private float notesScroll, notesMax;
    private long infoUntil;
    private float s = 1, ox, oy;
    /**
     * Virtual canvas width (1.0.4). Height is always 480; width is 900 on the A6 and grows on wider screens
     * (the T10's 1600 x 600 panel gives 1280), so layouts stretch instead of leaving bands at the sides.
     */
    private float vw = 900;

    // 1.0.20 (Michael 12/09: "subtle and not clear to find", "given how compelling it is"): Dynamic range moves off the
    // Track & file page onto its own page 2, still one tap and one swipe away; every page after it moves back one.
    static final String[] PAGES = {"Overview", "Dynamic range", "Track & file", "Queue & playback", "Device", "Inputs, outputs & volume", "Levels & meters", "Settings & about"};
    /** 1.0.3: the last Detail page is a QR code to the feedback form (the A6 has no browser; a phone does). */
    static final int FEEDBACK_PAGE = 7;
    /** 1.0.10: the swipe carousel is pages 0-4; Settings & about (page 5) is reached only with the gear. */
    /** 1.0.17: the Detail "Level" page (level meter, fw 1.6.40+); in the swipe carousel only when the player has it. */
    static final int LEVEL_PAGE = 6;
    static int carousel(boolean meter) { return meter ? 7 : 6; }
    /** review I1: the Level page joins the carousel only once the player has reported a real level. */
    private int carousel() { return carousel(showMeter()); }
    /** The swipe target from page, dir +1 = next, -1 = back; from Settings, next goes to the first page, back to the last. */
    static int nextPage(int page, boolean meter, int dir) {
        int n = carousel(meter);
        if (page == FEEDBACK_PAGE || page >= n) return dir > 0 ? 0 : n - 1;
        return (page + (dir > 0 ? 1 : n - 1)) % n;
    }
    /** Where the gear came from, so a second tap goes back there. */
    private int pageBeforeSettings = 0;
    private String qrFor;
    private Bitmap qr;
    private int page = 0;
    private final float[] scroll = new float[PAGES.length];
    private float maxScroll = 0;
    private float downX, downY, downScroll;
    /** 1.0.20-beta.3-2 (B4, Jos V.): a move or lift counts only after its own touch-down. */
    private final SwipeGate gate = new SwipeGate();
    private boolean dragging;

    public ScreenView(Context ctx, Actions actions) {
        super(ctx);
        this.actions = actions;
        // 1.0.19-beta.10: drawn on the GPU (was LAYER_TYPE_SOFTWARE "for the cover shadow blur": the whole screen
        // painted by the CPU, ~70 ms a frame, EverSignal the busiest app on an idle A6). The shadow is now a cached bitmap.
        hanken400 = hanken(ctx, 400);
        hanken500 = hanken(ctx, 500);
        hanken600 = hanken(ctx, 600);
        hanken700 = hanken(ctx, 700);   // 1.0.13: the Simple v4 badge
        mono400 = font(ctx, "fonts/IBMPlexMono-Regular.ttf", Typeface.MONOSPACE);
        mono500 = font(ctx, "fonts/IBMPlexMono-Medium.ttf", Typeface.MONOSPACE);
    }

    private static Typeface hanken(Context ctx, int weight) {
        try {
            return new Typeface.Builder(ctx.getAssets(), "fonts/HankenGrotesk.ttf").setFontVariationSettings("'wght' " + weight).build();
        } catch (Exception e) {
            return Typeface.create(Typeface.SANS_SERIF, weight >= 600 ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private static Typeface font(Context ctx, String path, Typeface fallback) {
        try { return Typeface.createFromAsset(ctx.getAssets(), path); } catch (Exception e) { return fallback; }
    }

    public void setSnapshot(Poller.Snapshot s) { snap = s; invalidate(); }

    // ---- 1.0.17: level meter (getVuData / getSpectrumData, fw 1.6.40+)
    private MeterState meter;            // null until the player has reported a real level
    private boolean meterSupported = true;
    /** m: the meter to draw, or null while no level has been seen; supported false hides it for good. */
    public void setMeter(MeterState m, boolean supported) {
        meter = m; meterSupported = supported;
        if (!supported && page == LEVEL_PAGE) page = 0;   // older firmware: the page goes away
        meterFrame();   // 1.0.19-beta.10: capped (was invalidate() on every reading)
    }
    private boolean showMeter() { return meterSupported && meter != null; }
    /** 1.0.21 (R1, Rich P.): the Level page's left panel shows NUMBERS instead of the spectrum. BARS by default. */
    private boolean levelNumbers;
    public void setLevelNumbers(boolean on) { levelNumbers = on; invalidate(); }

    // 1.0.24 (RZ1, Michael 12/20 "meter trim"), reworked 1.0.25 (MZ1, Michael 12/28 "feels like a natural slider"): drag
    // the L/R bars right to left and their end follows the finger while the scale grows from -1 to +6 dB (TrimScale);
    // numbers and colors glide along and AVG est. fades in. DISPLAY ONLY: PEAK, HOT and the audio never change. A tap
    // on the bars or the badge puts today's scale back.
    private double trimExtra;                    // dB the scale runs past -1; 0 = off
    private java.util.function.IntConsumer trimSaver;
    private RectF trimRegion;                    // this frame's L/R bar area (set while drawing, cleared with the hits)
    private boolean trimDown, trimDrag;
    private double trimStart;
    private float trimW = 1;                     // the scale's drawn width, for the drag
    private String avgShown;                     // AVG text, refreshed once a second so it can be read
    private long avgShownAt;
    // 1.0.25 (AV1, Volodymyr 12/29, Michael 12/30): PEAK | AVG on the Level page. AVG = ONE bar (the player's spectrum is
    // the left channel only, so two would invent the right one) that follows AVG est., with a thin line per channel for
    // the peaks. PEAK is the default and unchanged. Display only.
    private boolean meterAvg;
    private java.util.function.Consumer<Boolean> avgSaver;
    public void setMeterAvg(boolean on, java.util.function.Consumer<Boolean> saver) { meterAvg = on; avgSaver = saver; invalidate(); }
    private void pickAvg(boolean on) {
        if (meterAvg == on) return;
        meterAvg = on; avgShown = null;
        if (avgSaver != null) avgSaver.accept(on);
        invalidate();
    }
    private static final float ASW_X = 84, ASW_Y = 74, ASW_W = 144, ASW_H = 26;
    private void drawAvgSwitch(Canvas c) {
        float x = ASW_X, y = ASW_Y, half = ASW_W / 2;
        roundRect(c, x, y, ASW_W, ASW_H, ASW_H / 2, 0xFF1D1C1B);
        roundRect(c, meterAvg ? x + half : x + 2, y + 2, half - 2, ASW_H - 4, (ASW_H - 4) / 2, LIGHT);
        spacedCentered(c, "PEAK", x + half / 2 + 1, y + 18, 12, hanken600, meterAvg ? 0x99F4F1EC : DARK_TEXT, 0.08f);
        spacedCentered(c, "AVG", x + half + half / 2 - 1, y + 18, 12, hanken600, meterAvg ? DARK_TEXT : 0x99F4F1EC, 0.08f);
        // Michael 12/30: easy to hit, and nothing else near: LEVEL and the pill flip it, 46 tall, 12 clear above and below
        hit(0, y - 10, x + ASW_W + 16, 46, () -> pickAvg(!meterAvg));
    }
    /** AVG: the one bar, and each channel's peak as a thin line, L across the upper half and R across the lower. */
    private void drawAvgBar(Canvas c, MeterState m, float x0, float bw, float scaleW, int n) {
        drawTrimmedLed(c, x0, 123, bw, 32, n, 3, TrimScale.litAvg(m.avgDb(), n, trimExtra), -1);
        drawPeakLine(c, "L", TrimScale.peakPos(m.scale(), m.holdL(), trimExtra), x0, scaleW, 118);
        drawPeakLine(c, "R", TrimScale.peakPos(m.scale(), m.holdR(), trimExtra), x0, scaleW, 140);
    }
    private void drawPeakLine(Canvas c, String ch, double pos, float x0, float scaleW, float y) {
        if (pos < 0) return;
        float x = x0 + (float) pos * scaleW;
        roundRect(c, x - 3, y, 6, 20, 0, 0xFF0B0A0A);
        roundRect(c, x - 1.5f, y, 3, 20, 0, 0xFFFFFFFF);
        if (x - x0 < 22) return;   // no room for the letter
        roundRect(c, x - 19, y + 2, 14, 16, 3, 0xD90B0A0A);
        text(c, ch, x - 16, y + 15, 13, mono500, 0xFFFFFFFF, 12);
    }
    /** Saved in tenths of a dB. */
    public void setMeterTrim(int tenths, java.util.function.IntConsumer saver) { trimExtra = TrimScale.clamp(tenths / 10.0); trimSaver = saver; invalidate(); }
    private void saveTrim() { if (trimSaver != null) trimSaver.accept((int) Math.round(trimExtra * 10)); }
    private void resetTrim() {
        trimExtra = 0;
        saveTrim(); invalidate();
    }
    /**
     * RESET, under the HOT lamps while the scale is stretched. No number: the axis already ends in it, and a wider
     * badge ran into it (Michael 12/28). The lamps' width, so it always clears the axis.
     */
    private void drawTrimBadge(Canvas c, float xr, float y) {
        if (trimExtra <= 0) return;
        float w = 64, x = xr - w;
        roundRect(c, x, y, w, 22, 11, 0x33FFFFFF);
        strokeRect(c, x, y, w, 22, 11, 0x80FFFFFF, 1);
        drawCentered(c, "RESET", x, y, w, 22, 12, hanken600, LIGHT);
        hit(x - 6, y - 6, w + 12, 34, this::resetTrim);
    }
    /** One trimmed bar: TrimScale's segments, colored by dB; the room above 0 dB stays a neutral dark. */
    private void drawTrimmedLed(Canvas c, float x, float y, float w, float h, int n, float gap, int lit, int holdSeg) {
        float sw = (w - gap * (n - 1)) / n;
        for (int k = 0; k < n; k++) {
            int z = TrimScale.zone(k, n, trimExtra);
            if (z == 3) roundRect(c, x + k * (sw + gap), y, sw, h, 1, 0xFF161819);
            else ledSegment(c, x + k * (sw + gap), y, sw, h, z, k < lit || k == holdSeg);
        }
    }
    /** The trimmed numbers: each at its own dB; one that would touch its left neighbour waits until there is room. */
    private void drawTrimmedMarks(Canvas c, float x0, float scaleW) {
        double[] marks = {-20, -15, -10, -6, -3, -1, 0};
        String[] txt = {"−20", "−15", "−10", "−6", "−3", "−1", "0"};
        float right = x0 + scaleW, last = 0;
        for (int i = 0; i < marks.length; i++) {
            if (marks[i] > TrimScale.TOP_DB + trimExtra) break;
            boolean zero = marks[i] == 0;   // where digital audio ends
            float x = x0 + (float) TrimScale.pos(marks[i], trimExtra) * scaleW, tw = measure(txt[i], 13, mono400);
            roundRect(c, x, 170, 1, 6, 0, zero ? LIGHT : 0x66F4F1EC);
            float tx = i == 0 ? x : Math.min(x - tw / 2, right - tw);
            if (i > 0 && tx < last + 5) continue;
            text(c, txt[i], tx, 190, 13, mono400, zero ? LIGHT : 0x99F4F1EC, tw + 2);
            last = tx + tw;
        }
        String top = TrimScale.topText(trimExtra);
        float tw = measure(top, 13, mono400);
        if (trimExtra >= 1.5 && right - tw > last + 8) {
            roundRect(c, right, 170, 1, 6, 0, 0x66F4F1EC);
            text(c, top, right - tw, 190, 13, mono400, 0x99F4F1EC, tw + 2);
        }
    }
    /** AVG est.: a white line across both bars at its dB, fading in over the first dB of the slide; its text stays put beside LEVEL. */
    private void drawAvg(Canvas c, MeterState m, float x0, float scaleW, boolean line) {
        double d = m.avgDb();
        String t = TrimScale.avgText(d);
        if (t == null) { avgShown = null; return; }
        long now = System.currentTimeMillis();
        if (avgShown == null || now - avgShownAt >= 1000) { avgShown = t; avgShownAt = now; }
        int a = line ? (int) Math.round(255 * Math.min(1, trimExtra)) : 255;   // AV1: in AVG the bar itself is the average
        if (line) {
            float x = x0 + (float) TrimScale.pos(Math.min(0, d), trimExtra) * scaleW;
            roundRect(c, x - 3, 109, 6, 60, 0, (a << 24) | 0x0B0A0A);
            roundRect(c, x - 1.5f, 109, 3, 60, 0, (a << 24) | 0xFFFFFF);
        }
        text(c, avgShown, AVG_X, 92, AVG_SIZE, hanken600, (a << 24) | (LIGHT & 0xFFFFFF), measure(avgShown, AVG_SIZE, hanken600) + 2);
    }
    private static final float AVG_X = 244, AVG_SIZE = 16;
    /** Whether the meter would be on screen now, so MeterPoller asks the player only then. */
    public boolean meterVisible(boolean foreground) {
        return meterVisible(meterSupported, detail, page, viewerOpen(), onSettings(), foreground);
    }
    static boolean meterVisible(boolean supported, boolean detail, int page, boolean viewerOpen, boolean onSettings, boolean foreground) {
        return supported && foreground && !viewerOpen && !onSettings && (!detail || page == LEVEL_PAGE);
    }
    public void setDetail(boolean d) { if (d && !detail) dotsAt = System.currentTimeMillis(); detail = d; invalidate(); }

    /**
     * 1.0.21-beta.3 (PD1, Miki222 + Michael 12/13: "the dissappearing of the dots after 5 seconds, I agree"): the Detail
     * dots, the "N / 7 Page" label and the page-1 swipe hint show for 5 s after you arrive, swipe or touch, then fade out.
     */
    static final long DOTS_SHOW_MS = 5000, DOTS_FADE_MS = 600;
    private long dotsAt = 0;
    private int dotsPage = -1;

    /** PD1: 1 while shown, falling to 0 over the fade. */
    static float dotsAlpha(long sinceMs) {
        if (sinceMs < DOTS_SHOW_MS) return 1f;
        if (sinceMs >= DOTS_SHOW_MS + DOTS_FADE_MS) return 0f;
        return 1f - (sinceMs - DOTS_SHOW_MS) / (float) DOTS_FADE_MS;
    }
    /** 1.0.10: jump to a Detail page (the gear opens Settings & about). */
    public void showPage(int p) {
        if (p == FEEDBACK_PAGE && page != FEEDBACK_PAGE) pageBeforeSettings = detail ? page : 0;
        if (p == FEEDBACK_PAGE && page != FEEDBACK_PAGE) dropFeedback();
        page = p; scroll[p] = 0; invalidate();
    }
    public boolean onSettings() { return detail && page == FEEDBACK_PAGE; }
    /** Back from Settings to the Detail page it was opened from. */
    public void leaveSettings() { dropFeedback(); page = pageBeforeSettings; invalidate(); }
    public void setStayOn(boolean on) { stayOn = on; invalidate(); }

    // 1.0.24-beta.4 (LS1): the screen to reopen on, stored whenever it changes (a power-off gives no warning)
    private boolean reopen;
    private int screenSaved = StartScreen.SIMPLE;
    private java.util.function.IntConsumer screenSaver;
    public void setReopen(boolean on) { reopen = on; invalidate(); }
    public void setScreenSaver(int saved, java.util.function.IntConsumer saver) { screenSaved = saved; screenSaver = saver; }
    /** F1 (Michael 12/23): Album art or Lyrics is about to reopen, so don't store the screen underneath meanwhile. */
    private boolean restoring;
    public void setRestoring(boolean on) { restoring = on; invalidate(); }
    public boolean hasLyrics() { return lyrics != null; }
    public void setLyricsOn(boolean on) { lyricsOn = on; invalidate(); }
    private void rememberScreen() {
        if (restoring) return;   // F1: the saved full-screen view is still to come
        int now = StartScreen.remember(detail, page,
            viewer == null ? StartScreen.NO_VIEWER : lyricsOn ? StartScreen.LYRICS : StartScreen.ART, screenSaved);
        if (now == screenSaved || screenSaver == null) return;
        screenSaved = now;
        screenSaver.accept(now);
    }
    /** Opens the release-notes dialog. button/action: an extra button next to Close (the Download offer), or null. */
    public void showNotes(String title, java.util.List<String> lines, String button, Runnable action) {
        showNotes(title, lines, button, action, button != null ? "Not now" : "Close");
    }

    /** Same dialog with a chosen cancel label (the reset confirmation says No / Yes, reset). */
    public void showNotes(String title, java.util.List<String> lines, String button, Runnable action, String cancel) {
        notesTitle = title; notes = lines; notesButton = button; notesAction = action; notesCancel = cancel; notesScroll = 0;
        notesPhoneUrl = null; phoneQr = null;
        info = null;
        invalidate();
    }

    /**
     * beta.4-4 (W1, Michael 12/11: "the new release notes needs a QR to the release notes + release"; Pierre C. wants
     * to translate them): release notes get a "Read on phone" pill left of Close; it shows a QR to the release page.
     */
    public void showReleaseNotes(String title, java.util.List<String> lines, String button, Runnable action, String version) {
        showNotes(title, lines, button, action);
        notesPhoneUrl = releaseUrl(version);
        notesPhoneVersion = releaseTag(version);
    }

    /** "1.0.20-beta.4-3" (a private test build) → "1.0.20-beta.4", the public release it belongs to; others unchanged. */
    static String releaseTag(String version) {
        return version == null ? "" : version.replaceFirst("^(\\d+\\.\\d+\\.\\d+-beta\\.\\d+)-\\d+$", "$1");
    }

    static String releaseUrl(String version) {
        return "https://github.com/malbers/eversignal/releases/tag/v" + releaseTag(version);
    }

    private String notesPhoneUrl, notesPhoneVersion;
    /** W1: the release-page QR, shown over the notes while non-null. */
    private String phoneQr;

    private void closeNotes() { notes = null; notesAction = null; notesPhoneUrl = null; phoneQr = null; invalidate(); }

    /** 1.0.15: Back closes an open dialog (release notes, a confirmation) or an info popup before anything else. */
    public boolean dialogOpen() { return ((donateOpen || helpOpen || qrBigUrl != null) && onSettings()) || notes != null || queueRows != null || (info != null && System.currentTimeMillis() < infoUntil); }
    public void closeDialog() {
        if (qrBigUrl != null) { qrBigUrl = null; invalidate(); }   // an expanded QR closes first
        else if (donateOpen) { donateOpen = false; invalidate(); }   // DN1: Back closes Donate first
        else if (helpOpen) { helpOpen = false; invalidate(); }   // HP1: Back closes Help first
        else if (phoneQr != null) { phoneQr = null; invalidate(); }   // W1: Back leaves the QR first, the notes stay
        else if (queueRows != null) closeQueue();
        else if (notes != null) closeNotes();
        else { info = null; invalidate(); }
    }

    public void toast(String text) { toast(text, 1600); }
    /** 1.0.19 (Michael, owner feedback): every pop-up stays at least 5 s, so there's time to read it. */
    static final long MIN_TOAST_MS = 5000;
    public void toast(String text, long ms) { toast = text; toastUntil = System.currentTimeMillis() + Math.max(ms, MIN_TOAST_MS); invalidate(); }

    /** The update pill: null hides it; colour says the state (offer / downloading / saved / failed). */
    private String update;
    private int updateColor = GREEN;
    public void setUpdate(String text, int color) { update = text; updateColor = color; invalidate(); }
    /** 1.0.11: last update download outcome ("1.0.11 failed 1006"), carried in the feedback QR. */
    private String downloadDiag;
    public void setDownloadDiag(String d) { downloadDiag = d; }
    /** 1.0.19-beta.11: the last crash in this version (CrashLog.summary), added to the Feedback link. */
    private String crashSummary;
    public void setCrashSummary(String c) { crashSummary = c; }
    /** Where the screen was when it crashed, for the crash report: e.g. "detail p1 cols3". */
    public String crashWhere() {
        if (!detail) return "simple";
        return "detail p" + page + " cols" + columns() + (viewer != null ? " viewer" : "");
    }
    static final int UPDATE_OFFER = 0xFF5FD08B, UPDATE_BUSY = 0xFFD9B48A, UPDATE_FAILED = 0xFFE8806A;

    /** Pill with the label inside; tap runs actions.update(). Width is capped so it can't reach the credit. */
    private void drawUpdate(Canvas c, float x, float y, float maxW, boolean centred) {
        if (update == null) return;
        float size = 15, padX = 14;
        tp.setTypeface(hanken600);
        tp.setTextSize(size * s);
        while (tp.measureText(update) / s + 2 * padX > maxW && size > 10) { size -= 0.5f; tp.setTextSize(size * s); }
        float w = Math.min(maxW, tp.measureText(update) / s + 2 * padX);
        if (centred) x -= w / 2;
        roundRect(c, x, y, w, 30, 15, (updateColor & 0x00FFFFFF) | 0x26000000);
        tp.setColor(updateColor);
        c.drawText(TextUtils.ellipsize(update, tp, (w - 2 * padX) * s, TextUtils.TruncateAt.END).toString(), X(x + padX), Y(y + 20.5f), tp);
        hit(x, y, w, 30, actions::update);
    }

    // ================================================================ frame

    @Override protected void onDraw(Canvas c) {
        lastFrameAt = android.os.SystemClock.uptimeMillis();   // 1.0.19-beta.10: for the meters' 30 fps cap
        float w = getWidth(), h = getHeight();
        // The A6 already excludes its sidebar from our window (measured on 0.2.0 screenshots, 2026-11-15), so the
        // design's 900 dp content area maps onto the WHOLE view; reserving another 60 dp left a blank strip.
        s = Math.min(w / 900f, h / 480f);
        vw = Math.max(900f, w / s);
        ox = (w - vw * s) / 2f;
        oy = (h - 480 * s) / 2f;
        hits.clear(); trimRegion = null;
        c.drawColor(BG);
        Poller.Snapshot sn = snap;
        int tint = sn == null || sn.cover == null ? 0xFF262220 : sn.tint;
        p.reset();
        // 1.0.13 (Simple v4): glow = an ellipse 560 x 440 centred on the cover (W - 144, 192), tint -> transparent
        RadialGradient glow = new RadialGradient(X(vw - 144), Y(192), 280 * s, tint, Color.TRANSPARENT, Shader.TileMode.CLAMP);
        Matrix gm = new Matrix();
        gm.setScale(1f, 440f / 560f, X(vw - 144), Y(192));
        glow.setLocalMatrix(gm);
        p.setShader(glow);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        if (viewer != null) {
            rememberScreen();   // F1: Album art and Lyrics are screens to come back to
            drawViewer(c, sn);
            long now = System.currentTimeMillis();
            // 1.0.18-beta.3 (B1): the Save lyrics dialog (any message) draws over the viewer; it returned before this
            if (info != null && now < infoUntil) drawInfo(c);
            if (toast != null && now < toastUntil) drawToast(c);
            // 1.0.13.1: vsync frames only while the label fades or the title scrolls (a 33 ms timer stuttered)
            if (vAnim) postInvalidateOnAnimation(); else redrawIn(250);
            return;
        }

        c.save();
        c.clipRect(X(0), Y(0), X(vw), Y(480));
        rememberScreen();
        if (sn == null || sn.track == null) drawWaiting(c, sn);
        else if (detail) drawDetail(c, sn);
        else drawSimple(c, sn);
        c.restore();

        long now = System.currentTimeMillis();
        if (info != null && now < infoUntil) drawInfo(c);
        if (notes != null) drawNotes(c);
        if (queueRows != null) drawQueue(c);
        if (toast != null && now < toastUntil) drawToast(c);
        boolean animate = (sn != null && sn.track != null && sn.track.state == 3) || (toast != null && now < toastUntil)
            || (info != null && now < infoUntil);
        boolean simpleTitle = !detail && sn != null && sn.track != null;
        boolean queueUp = queueRows != null;
        long wakeAt = sooner(simpleTitle ? sooner(sWakeAt, pWakeAt) : 0, queueUp ? qWakeAt : 0);
        // fix4: the Simple title is scrolling; QU4: so can the UP NEXT pill and the queue's rows
        if ((simpleTitle && (sAnim || pAnim)) || (queueUp && qAnim)) postInvalidateOnAnimation();
        else if (animate) redrawIn(200);
        else if (wakeAt > now) redrawIn(Math.min(wakeAt - now + 16, 10000));   // paused: wake for the next scroll
    }

    // 1.0.19-beta.10: every delayed redraw goes through ONE booked Runnable (see RedrawClock): they used to pile up
    private final RedrawClock redrawClock = new RedrawClock();
    private final Runnable redrawTick = () -> { redrawClock.fired(); invalidate(); };
    // 1.0.19-beta.10 (F1, Michael): the meters animate at most RedrawClock.METER_FRAME_MS apart (~30 a second). On the
    // GPU they ran ~41 a second on Simple: 68% of a core and 68.8 °C with DSD playing, about the 75 °C throttle point in
    // a summer room. The player only sends ~25 readings a second anyway.
    private long lastFrameAt;
    private void meterFrame() { redrawIn(RedrawClock.meterWait(lastFrameAt, android.os.SystemClock.uptimeMillis())); }

    private void redrawIn(long ms) {
        if (redrawClock.book(android.os.SystemClock.uptimeMillis(), ms)) { removeCallbacks(redrawTick); postDelayed(redrawTick, ms); }
    }

    private float X(float d) { return ox + d * s; }
    private float Y(float d) { return oy + d * s; }

    /** Loading screen: the app's signal-path logo centred, the status line under it. */
    private void drawWaiting(Canvas c, Poller.Snapshot sn) {
        float cx = vw / 2, cy = 205, k = 1.8f;     // logo = ic_launcher_foreground: 4 nodes on a line, last one green
        p.reset(); p.setAntiAlias(true); p.setColor(LIGHT); p.setStrokeWidth(3 * k * s);
        c.drawLine(X(cx - 24 * k), Y(cy), X(cx + 24 * k), Y(cy), p);
        float[] dx = {-24, -8, 8};
        for (float d : dx) c.drawCircle(X(cx + d * k), Y(cy), 5 * k * s, p);
        p.setColor(GREEN);
        c.drawCircle(X(cx + 24 * k), Y(cy), 6 * k * s, p);
        String msg = sn != null && !sn.online ? "Can't reach the player on port 9529. Retrying…" : "Loading EverSignal Player…";
        drawCentered(c, msg, 0, cy + 40, vw, 30, 18, hanken500, 0xD9FFFFFF);
        drawUpdate(c, vw / 2, cy + 90, 420, true);
        drawToggle(c, navRight() - TOG_W, NAV_Y);
    }

    /** Volume · VU · Simple/Detail, right-aligned at the same spot in both modes. Returns the left edge used. */
    private float drawNav(Canvas c, Track t) {
        float x = navRight() - TOG_W;
        drawToggle(c, x, NAV_Y);
        x -= 10 + GEAR_W;
        drawGear(c, x, NAV_Y, GEAR_W, detail && page == FEEDBACK_PAGE);
        x -= 10 + VU_W;
        drawVu(c, x, NAV_Y, VU_W);
        x -= 10 + EQ_W;
        boolean dspBtn = t.dspButton();   // 1.0.20-beta.2: A8 family + A10 on XLR/RCA -> DSP, lit by dspActive
        drawEq(c, x, NAV_Y, EQ_W, dspBtn ? t.dsp : t.eq, dspBtn ? "DSP" : "EQ");
        if (t.volume != null) {
            float volW = measure(t.volume, 20, mono500);
            // 1.0.18-beta.3 (B5, Michael): the lock always shows; amber + closed = Passthrough on, grey + open = off
            float lockW = 18;
            x -= 12 + volW + lockW;
            text(c, t.volume, x, NAV_Y + 29, 20, mono500, 0xD9FFFFFF, volW + 2);
            if (t.volumeLocked) drawLock(c, x + volW + 6, NAV_Y + 15, AMBER);
            else drawLockOpen(c, x + volW + 6, NAV_Y + 15, 0x73FFFFFF);
            // 1.0.21-beta.4 (VL1): the volume and the lock open a panel on what they mean; a little extra around them
            hit(x - 6, NAV_Y, volW + 6 + lockW + 6, NAV_H, () -> showVolumeInfo(t));
        }
        return x;
    }

    // ================================================================ Simple

    // ---------------------------------------------------------------- Simple v4 (1.0.13 design handoff, 2026-11-20)
    // Approved by Michael ("easier to read", "the most important thing pops"). Spec: design_handoff_simple_v4/README.md,
    // kept in hifi/files/eversolo-now-playing/design/. Grid units on 900 x 480; at 1280 only the left column stretches.
    // Priority order: badge, what's playing, quality, signal path, stats, transport. All positions absolute: no state
    // moves anything.

    private static final int NEUTRAL_SUB = 0x9EF4F1EC;   // LIGHT at 62%
    /** 1.0.21 (QU1): Up Next pill above the cover, cover shrunk to fit above the meter (which starts at y 330). */
    static final float SIMPLE_METER_DY = 12;
    static final float UP_PILL_Y = 64.5f, UP_PILL_H = 42, UP_COVER_Y = 118, UP_COVER = 210;

    /** 1.0.21 (QU1): "UP NEXT  <title>  ☰", one pill the width of the column; tap = the queue list. */
    /**
     * 1.0.24-beta.4 (QU3, Michael 12/23): {label, text} of the queue button, null = none. It is the only way into the queue
     * list, so it stays on the last song too. pos/total: -1 = not known right now.
     */
    static String[] queuePill(boolean hasQueue, String next, int pos, int total) {
        if (!hasQueue) return null;
        if (next != null) return new String[]{"UP NEXT", next};
        if (total == 0) return null;
        return new String[]{"QUEUE", total > 0 && pos >= total ? "Last song" : "Show all songs"};
    }

    /**
     * 1.0.24-beta.5 (QU4, Michael 12/24: in a mix "I have no idea which artist is playing next"): one line,
     * "Song  ·  Artist  ·  Album", as parts for marquee(). Missing parts leave no separator behind.
     */
    static String[] queueParts(String title, String artist, String album) {
        return new String[]{title == null ? "" : title, dotted(artist), dotted(album)};
    }
    private static String dotted(String v) { return v == null || v.trim().isEmpty() ? "" : "  ·  " + v.trim(); }

    /** The sooner of two wake times; 0 = none. */
    static long sooner(long a, long b) { return a == 0 ? b : b == 0 ? a : Math.min(a, b); }

    private final Marquee pMarquee = new Marquee();
    private boolean pAnim;      // the UP NEXT pill's text is moving
    private long pWakeAt;

    private void drawUpNextPill(Canvas c, String label, String next, String artist, float x, float y, float w) {
        roundRect(c, x, y, w, UP_PILL_H, UP_PILL_H / 2, 0x1FF4F1EC);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, UP_PILL_H - 1, UP_PILL_H / 2, 0x33F4F1EC, 1);
        float lx = x + 16;
        // Q-A1 (Michael 12/12): pill centred on the big song title; label + title share one baseline
        labelV4(c, label, lx, y + 27.5f, 0.12f);
        // Q-A2: the label is letter-spaced, so measure() undercounts it; a real gap before the title
        float lw = measure(label, 13, hanken600) * 1.12f + 14;
        float iconX = x + w - 34;
        lastWake = 0;
        pAnim = marquee(c, pMarquee, queueParts(next, artist, null), new int[]{LIGHT, 0xB3F4F1EC, 0}, hanken500, 17, 0,
            lx + lw, iconX - 8, y + 27.5f);
        pWakeAt = lastWake;
        // list icon: three short lines = "there's a list behind this"
        p.reset(); p.setAntiAlias(true); p.setColor(ORANGE); p.setStrokeWidth(2.4f * s); p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 3; i++) c.drawLine(X(iconX), Y(y + 14 + i * 7), X(iconX + 18), Y(y + 14 + i * 7), p);
        hit(x, y, w, UP_PILL_H, actions::openQueue);
    }

    // ---------------------------------------------------------------- 1.0.21 (QU1): the queue list
    /** {musicId, title, format, musicType, artist, album}; null = closed. */
    private java.util.List<String[]> queueRows;
    private int queueActive = -1;
    private boolean queueScrolledToActive;
    /** QU4: one scrolling slot per visible row whose line doesn't fit. */
    private final java.util.Map<Integer, Marquee> qMarquees = new java.util.HashMap<>();
    private boolean qAnim;
    private long qWakeAt;

    public void showQueue(java.util.List<String[]> rows, int active) {
        queueRows = rows; queueActive = active; notesScroll = 0; queueScrolledToActive = false; qMarquees.clear(); invalidate();
    }
    public boolean queueOpen() { return queueRows != null; }
    private void closeQueue() { queueRows = null; qMarquees.clear(); invalidate(); }

    static final float Q_ROW = 46;

    private void drawQueue(Canvas c) {
        float w = Math.min(820, vw - 40), x = (vw - w) / 2f, h = 440, y = 20;
        float padX = 24, bodyTop = y + 58, bodyBottom = y + h - 62;
        p.reset(); p.setColor(0xB3000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), (Runnable) this::closeQueue});
        hits.add(new Object[]{new RectF(X(x), Y(y), X(x + w), Y(y + h)), (Runnable) () -> { }});
        roundRect(c, x, y, w, h, 14, 0xFF1B1A19);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 14, 0x24FFFFFF, 1);
        int n = queueRows.size();
        qAnim = false; qWakeAt = 0;
        fitText(c, "Queue", x + padX, y + 38, 22, hanken600, Color.WHITE, 200);
        String sub = n + (n == 1 ? " track" : " tracks") + " · tap one to play it";
        fitText(c, sub, x + padX + 90, y + 37, 15, hanken400, 0x99FFFFFF, w - 2 * padX - 90);

        float total = n * Q_ROW, view = bodyBottom - bodyTop;
        notesMax = Math.max(0, total - view);
        if (!queueScrolledToActive && queueActive >= 0) {   // open with the playing track in view, a row from the top
            notesScroll = Math.max(0, Math.min(notesMax, (queueActive - 1) * Q_ROW));
            queueScrolledToActive = true;
        }
        notesScroll = Math.max(0, Math.min(notesMax, notesScroll));
        c.save();
        c.clipRect(X(x), Y(bodyTop), X(x + w), Y(bodyBottom));
        RectF oldClip = hitClip;
        hitClip = new RectF(X(x), Y(bodyTop), X(x + w), Y(bodyBottom));
        float numW = measure(String.valueOf(n), 15, mono500) + 18;
        for (int i = 0; i < n; i++) {
            float ry = bodyTop + i * Q_ROW - notesScroll;
            if (ry + Q_ROW < bodyTop || ry > bodyBottom) { qMarquees.remove(i); continue; }
            String[] r = queueRows.get(i);
            boolean on = i == queueActive;
            if (on) roundRect(c, x + 10, ry + 3, w - 20, Q_ROW - 6, 10, 0x2EF29A4A);
            else if (i > 0) { p.reset(); p.setColor(0x14FFFFFF); c.drawRect(X(x + padX), Y(ry), X(x + w - padX), Y(ry + 1), p); }
            text(c, String.valueOf(i + 1), x + padX, ry + 29, 15, mono500, on ? ORANGE : 0x80FFFFFF, numW);
            float fw = r[2] == null || r[2].isEmpty() ? 0 : Math.min(230, measure(r[2], 14, mono400) + 4);
            float tx = x + padX + numW, tw = w - 2 * padX - numW - fw - (on ? 92 : 16);
            Marquee qm = qMarquees.computeIfAbsent(i, k -> new Marquee());
            lastWake = 0;
            if (marquee(c, qm, queueParts(r[1], r.length > 4 ? r[4] : null, r.length > 5 ? r[5] : null),
                new int[]{on ? Color.WHITE : 0xE6FFFFFF, on ? 0xCCFFFFFF : 0xA6FFFFFF, 0x80FFFFFF},
                on ? hanken600 : hanken500, 18, 0, tx, tx + tw, ry + 29)) qAnim = true;
            qWakeAt = sooner(qWakeAt, lastWake);
            if (on) text(c, "PLAYING", tx + tw + 10, ry + 28, 12, hanken600, ORANGE, 80);
            if (fw > 0) text(c, r[2], x + w - padX - fw, ry + 28, 14, mono400, 0x99FFFFFF, fw);
            final String id = r[0], type = r.length > 3 ? r[3] : "";
            if (!on && id != null && !id.isEmpty()) hit(x + 10, ry, w - 20, Q_ROW, () -> { closeQueue(); actions.playQueueItem(id, type); });
        }
        hitClip = oldClip;
        c.restore();
        if (notesMax > 0) {
            float barH = Math.max(24, view * view / total);
            roundRect(c, x + w - 12, bodyTop + (view - barH) * (notesScroll / notesMax), 3, barH, 1.5f, 0x40FFFFFF);
            text(c, "Drag to scroll", x + padX, y + h - 26, 14, hanken400, 0x80FFFFFF, 200);
        }
        float bh = 40, by = y + h - bh - 12, cw = measure("Close", 17, hanken600) + 36, bx = x + w - padX - cw;
        roundRect(c, bx, by, cw, bh, bh / 2, 0x1AFFFFFF);
        drawCentered(c, "Close", bx, by, cw, bh, 17, hanken600, Color.WHITE);
        hit(bx, by, cw, bh, this::closeQueue);
    }

    private void drawSimple(Canvas c, Poller.Snapshot sn) {
        Track t = sn.track;
        final float L0 = 16, LW = vw - 312;            // left column x 16 -> W - 296
        final float RX = vw - 272, RW = 256;           // right column
        boolean paused = t.badge == Track.Badge.PAUSED;
        boolean checking = t.badge == Track.Badge.CHECKING;

        // ---- right column: up next, cover, picture count, meter, update pill, credit
        // 1.0.21 (QU1/QU2, Michael 12/12: "The next is so tiny and a click clears peak accidentally"): Up Next is a
        // tappable pill ABOVE the cover (opens the queue list), away from the meter's HOT clear. The cover gives up
        // 48 so the meter stays where it was. Absolute positions: no queue = no pill, nothing moves.
        final float CS = UP_COVER, CX = RX + (RW - CS) / 2, CY = UP_COVER_Y;
        if (sn.cover != null) {
            drawCover(c, sn.cover, CX, CY, CS, 12, true);
            if (artCount > 1) drawCountChip(c, CX + CS - 10, CY + CS - 10, "1/" + artCount);
        } else drawNoCover(c, CX, CY, CS);
        hit(CX, CY, CS, CS, actions::openViewer);
        boolean meterOn = showMeter();
        if (meterOn) drawMeterSimple(c, RX, RW);
        String[] pill = queuePill(t.hasQueue, sn.nextTitle, sn.queuePos, sn.queueTotal);
        pAnim = false; pWakeAt = 0;
        if (pill != null) drawUpNextPill(c, pill[0], pill[1], sn.nextTitle == null || sn.upNext.isEmpty() ? null : sn.upNext.get(0)[1],
            RX, UP_PILL_Y, RW);
        // 1.0.13.1: the update pill gets the whole cover width and the credit steps aside while it shows; with the
        // credit's room reserved the label cut to "Updat..." (Michael 2026-11-22). The credit returns after updating.
        if (update != null) drawUpdateV4(c, RX, 416, RW);
        else {
            // 1.0.25 (Michael 12/28): the credit says Happy New Year on Dec 31 and Jan 1, in warm gold; nothing else changes
            boolean ny = NewYear.greeting(System.currentTimeMillis());
            String credit = ny ? NewYear.TEXT : "made by @malbers";
            float cw = measure(credit, 13, hanken400);
            text(c, credit, vw - 16 - cw, 443, 13, hanken400, ny ? 0xFFE8C9A0 : 0x80F4F1EC, cw + 2);
            hit(vw - 16 - cw - 8, 416, cw + 16, 44, actions::openChannel);
        }

        // 1.0.23 (Michael 12/18): the version on Simple too, mirroring Detail's VN1 line (12 dp, Hanken 400, 35% white,
        // bottom right) so a tester's photo of either screen shows what they run.
        String simVer = "EverSignal " + BuildConfig.VERSION_NAME;
        text(c, simVer, vw - 16 - measure(simVer, 12, hanken400), 477, 12, hanken400, 0x59FFFFFF, 260);

        // ---- top bar
        drawNav(c, t);
        drawPill(c, sourceChip(t).toUpperCase(Locale.US), L0, 17, 13, hanken600, 0x1AF4F1EC, LIGHT, 12, 0.12f);   // top at 20

        // ---- title / artist / album
        fitTitleV4(c, t.title == null ? "" : t.title, L0, 98, LW);
        if (t.artist != null) fitText(c, t.artist, L0, 128, 20, hanken500, 0xD9F4F1EC, LW);
        if (t.album != null) fitText(c, t.album, L0, 151, 16, hanken400, 0x94F4F1EC, LW);

        // ---- status row: badge, then the quality block
        float qx = L0 + drawBadgeV4(c, t, L0, 168, paused) + 18;
        String q = t.lossy && !t.ownPlayer && t.badgeText != null && !t.badgeText.isEmpty() ? t.badgeText + " · " + t.playerLabel : quality(t);
        String q2 = qualityLine(t);
        if (drTrack != null && !t.externalApp) q2 = q2.isEmpty() ? "DR" + drTrack.rounded() : q2 + " · DR" + drTrack.rounded();
        float qw = L0 + LW - qx;
        // 1.0.12-2: the quality word in ORANGE, every value (Michael 2026-11-20, picked over WARN_RED and UPDATE_FAILED)
        if (q != null) fitText(c, q, qx, q2.isEmpty() ? 199 : 189, 22, hanken600, ORANGE, qw);
        if (!q2.isEmpty()) fitText(c, q2, qx, 210, 15, mono400, 0xB8F4F1EC, qw);

        // ---- signal path, stats row, progress, transport
        drawPathV4(c, t, L0, 226, LW, 106, paused, checking);
        drawStatsV4(c, sn, L0 + 16, 344, LW - 32);
        drawProgressV4(c, sn, L0, 394, LW, paused);
        float midX = L0 + LW / 2, rowY = 410;
        drawRoundButton(c, midX - 28 - 20 - 48, rowY + 4, 48, false, "prev"); hit(midX - 28 - 20 - 48, rowY + 4, 48, 48, actions::previous);
        drawRoundButton(c, midX - 28, rowY, 56, true, t.state == 3 ? "pause" : "play"); hit(midX - 28, rowY, 56, 56, actions::playPause);
        drawRoundButton(c, midX + 28 + 20, rowY + 4, 48, false, "next"); hit(midX + 28 + 20, rowY + 4, 48, 48, actions::next);
        int tcol = 0xB8F4F1EC;
        text(c, mss(position(sn)), L0, 444, 16, mono400, paused ? 0x73F4F1EC : tcol, 80);
        String total = t.durationMs > 0 ? mss(t.durationMs) : "";
        float tw = measure(total, 16, mono400);
        text(c, total, L0 + LW - tw, 444, 16, mono400, tcol, tw + 2);
    }

    /** "44.1 kHz · 16-bit · 2 ch" / "2.82 MHz · 1-bit · 5 ch"; empty when the player reports no rate. */
    static String qualityLine(Track t) {
        if (t.externalApp) {
            if (t.eosOffMaybe()) return Track.EOS_192_HINT;   // 1.0.16-beta.8 (Q7)
            if (t.appTier != null) {
                // 1.0.14: "96 kHz · per Apple Music" (rate only when EOS is on, so it is the track's and not Android's)
                String r = t.eosOn() && t.appRateHz != null ? Track.rateText(t.appRateHz, false) + " · " : "";
                return r + "per " + (t.service == null ? "the app" : t.service);
            }
            // 1.0.16-beta.8 (Q6): "decoded by TIDAL app · 44.1 kHz out" ("MQA 44.1 kHz out" only while flagged)
            String out = t.appOutText();
            return "decoded by " + t.appName + (out == null ? "" : " · " + out);
        }
        if (t.rateHz == null) return "";
        String dc = t.depthChannels();
        return Track.rateText(t.rateHz, t.dsd) + (dc.isEmpty() ? "" : " · " + dc);
    }

    /** Title: Hanken 600, 36 shrinking to 28 to stay on one line, then an ellipsis. */
    private void fitTitleV4(Canvas c, String title, float x, float baseline, float w) {
        tp.setTypeface(hanken600); tp.setColor(LIGHT); tp.setLetterSpacing(-0.01f);
        float sz = 36;
        tp.setTextSize(sz * s);
        while (tp.measureText(title) > w * s && sz > 28) { sz -= 1; tp.setTextSize(sz * s); }
        tp.setLetterSpacing(0);
        // fix4 (Michael 2026-11-23): still too long at 28 = the same gentle scroll as the full-screen view, not an ellipsis
        lastWake = 0;
        sAnim = marquee(c, sMarquee, new String[]{title}, new int[]{LIGHT}, hanken600, sz, -0.01f, x, x + w, baseline);
        sWakeAt = lastWake;
    }
    private long sWakeAt;

    /** 1.0.17: Simple's meter under the cover (handoff Meter v1 §1): L/R bars, PEAK, one HOT lamp. Tap = Level page. */
    private void drawMeterSimple(Canvas c, float RX, float RW) {
        MeterState m = meter;
        final float MY = SIMPLE_METER_DY;   // Q-B1 (Michael 12/12: "give it more breathing room"): meter 12 lower
        final int n = 30;
        text(c, "L", RX, 344 + MY, 13, mono500, 0x99F4F1EC, 16);
        text(c, "R", RX, 360 + MY, 13, mono500, 0x99F4F1EC, 16);
        if (m.frame(System.currentTimeMillis())) meterFrame();   // 1.0.19-beta.2 (S1): smooth fall; beta.10: at most 30 a second
        // 1.0.24-beta.3 (Michael): Meter trim lives on the Level page only. Simple draws the real bars, with no notch,
        // no badge and no swipe, and a tap on them always opens Level, as before.
        drawLed(c, RX + 18, 334 + MY, RW - 18, 12, n, 2, m.scale().barLit(m.shownBarL(), n), holdSeg(m.scale(), m.holdL(), m.shownBarL(), n));
        drawLed(c, RX + 18, 350 + MY, RW - 18, 12, n, 2, m.scale().barLit(m.shownBarR(), n), holdSeg(m.scale(), m.holdR(), m.shownBarR(), n));
        labelV4(c, "PEAK", RX, 382 + MY, 0.1f);
        float lw = measure("PEAK", 13, hanken600) + 14;
        text(c, m.peak() == 0 ? "—" : m.scale().peakText(m.peak()), RX + lw, 382 + MY, 15, mono500, LIGHT, RW - lw - 52);
        boolean hasHot = m.scale().hasHot();   // 1.0.22-beta.1: no HOT on the A10 (it tops out at about -8 dBFS)
        if (hasHot) drawHotLamp(c, RX + RW - 44, 368 + MY, 44, 18, 13, m.hot());
        hit(RX, 330 + MY, RW, 58, actions::openLevel);
        // 1.0.19-beta.2 (Michael): tapping the HOT pill clears PEAK + HOT COUNT; the rest of the meter still opens Level
        if (hasHot) hit(RX + RW - 44, 368 + MY, 44, 18, () -> { m.clearPeak(); invalidate(); });
    }

    private static final double[] SCALE_MARKS = {-20, -15, -10, -6, -3, -1};
    private static final String[] SCALE_TEXT = {"−20", "−15", "−10", "−6", "−3", "−1 dB"};

    /** 1.0.17: Detail's Level page (handoff Meter v1 §2, without CONTENT UP TO). */
    private void drawLevelPage(Canvas c, Poller.Snapshot sn) {
        Track t = sn.track;
        MeterState m = meter;
        boolean paused = t.badge == Track.Badge.PAUSED;
        labelV4(c, "LEVEL", 16, 92, 0.1f);
        String right = paused ? "Paused · meters resume on play"
                : t.input ? t.inputName   // IN2: no track on an input
                : (t.title == null ? "" : t.title) + (t.artist == null ? "" : " · " + t.artist);
        boolean avgOk = m != null && m.hasAvg() && !t.input, avg = avgOk && meterAvg;   // AV1: an input has no spectrum, so no average
        // AV1 (Michael 12/30, "crammed"): with the switch here the title goes (the header has it); paused still says so
        if (!avgOk || paused) {
            float rw = Math.min(vw - 16 - (avgOk ? AVG_X : 124), measure(right, 14, hanken400));
            text(c, right, vw - 16 - rw, 92, 14, hanken400, 0x99F4F1EC, rw + 2);
        }
        if (m == null) {
            text(c, "Waiting for the player's level…", 48, 120, 15, hanken400, 0x99F4F1EC, vw - 96);
            return;
        }

        // L / R bars, HOT lamps, scale
        final int n = 48;
        float bw = vw - 140;
        if (avg) text(c, "AVG", 16, 144, 13, mono500, 0xBFF4F1EC, 28);
        else {
            text(c, "L", 16, 130, 18, mono500, 0xBFF4F1EC, 24);
            text(c, "R", 16, 160, 18, mono500, 0xBFF4F1EC, 24);
        }
        if (avgOk) drawAvgSwitch(c);
        if (m.frame(System.currentTimeMillis())) meterFrame();   // 1.0.19-beta.2 (S1): smooth fall; beta.10: at most 30 a second
        if (avg) drawAvgBar(c, m, 48, bw, bw * (n - 1) / n, n);
        else if (trimExtra > 0) {   // 1.0.25 (MZ1)
            drawTrimmedLed(c, 48, 112, bw, 24, n, 3, TrimScale.lit(m.scale(), m.shownBarL(), n, trimExtra), TrimScale.hold(m.scale(), m.holdL(), m.shownBarL(), n, trimExtra));
            drawTrimmedLed(c, 48, 142, bw, 24, n, 3, TrimScale.lit(m.scale(), m.shownBarR(), n, trimExtra), TrimScale.hold(m.scale(), m.holdR(), m.shownBarR(), n, trimExtra));
        } else {
            drawLed(c, 48, 112, bw, 24, n, 3, m.scale().barLit(m.shownBarL(), n), holdSeg(m.scale(), m.holdL(), m.shownBarL(), n));
            drawLed(c, 48, 142, bw, 24, n, 3, m.scale().barLit(m.shownBarR(), n), holdSeg(m.scale(), m.holdR(), m.shownBarR(), n));
        }
        trimRegion = new RectF(X(48), Y(110), X(48 + bw), Y(168));
        if (trimExtra > 0) hit(48, 110, bw, 58, this::resetTrim);
        boolean hasHot = m.scale().hasHot();   // 1.0.22-beta.1: no HOT on the A10 (it tops out at about -8 dBFS)
        if (hasHot) {
            drawHotLamp(c, vw - 16 - 64, 112, 64, 24, 14, m.hotL());
            drawHotLamp(c, vw - 16 - 64, 142, 64, 24, 14, m.hotR());
            // 1.0.19-beta.2 (Michael): either HOT pill clears PEAK + HOT COUNT, like tapping PEAK
            hit(vw - 16 - 64, 112, 64, 54, () -> { m.clearPeak(); invalidate(); });
        }
        drawTrimBadge(c, vw - 16, 171);
        float scaleW = bw * (n - 1) / n;   // the HOT segment sits past the last mark
        trimW = scaleW;
        if (trimExtra > 0) {
            drawTrimmedMarks(c, 48, scaleW);
            if (!avg && avgOk) drawAvg(c, m, 48, scaleW, true);
        } else for (int i = 0; i < SCALE_MARKS.length; i++) {
            float x = 48 + (float) ((SCALE_MARKS[i] - MeterScale.MIN_DB) / (MeterScale.TOP_DB - MeterScale.MIN_DB)) * scaleW;
            roundRect(c, x, 170, 1, 6, 0, 0x66F4F1EC);
            float tw = measure(SCALE_TEXT[i], 13, mono400);
            float tx = i == 0 ? x : i == SCALE_MARKS.length - 1 ? x - tw : x - tw / 2;
            text(c, SCALE_TEXT[i], tx, 190, 13, mono400, 0x99F4F1EC, tw + 2);
        }

        if (avg) drawAvg(c, m, 48, scaleW, false);

        // 1.0.21 (R1, Rich P.): the left panel is the spectrum (BARS) or the NUMBERS, switched top right
        float px = 16, pw = vw - 348;
        // IN2: an input has no spectrum (getSpectrumData available false; the stock player shows VU only), so the
        // panel is always NUMBERS there and the BARS / NUMBERS switch is hidden (Michael 12/13: "hide the spectrum")
        if (levelNumbers || t.input) drawLevelNumbers(c, t, m, px, pw);
        else drawLevelSpectrum(c, m);
        if (!t.input) drawLevelSwitch(c, px + pw - LSW_W, 202);   // after the panel: hits are searched last-first, so the switch wins

        // readouts
        float rx = vw - 16 - 288, c1 = (288 - 20) * 1.4f / 2.4f, c2x = rx + c1 + 20;
        labelV4(c, "PEAK", rx, 219, 0.1f);
        if (hasHot) labelV4(c, "HOT COUNT", c2x, 219, 0.1f);
        // 1.0.19-beta.2 (Rich P.): tap PEAK or HOT COUNT to start both over
        text(c, "tap to clear", rx + measure("PEAK", 13, hanken600) + 14, 219, 12, hanken400, 0x80F4F1EC, c1 - 54);
        hit(rx, 200, 288, 80, () -> { m.clearPeak(); invalidate(); });
        int pk = m.peak();
        if (pk == 0) text(c, "—", rx, 251, 28, mono500, 0x80F4F1EC, c1);
        else if (m.scale().pinned(pk)) {   // "−1 dB or above" (A6), "−8 dB or above" (A10)
            String top = m.scale().topText() + " dB";
            text(c, top, rx, 251, 28, mono500, LIGHT, c1);
            text(c, "or above", rx + measure(top, 28, mono500) + 6, 251, 16, hanken500, 0xBFF4F1EC, 80);
        } else if (Double.isInfinite(m.scale().db(pk))) {
            text(c, "below", rx, 251, 16, hanken500, 0xBFF4F1EC, 50);
            text(c, m.scale().floorText(), rx + measure("below", 16, hanken500) + 6, 251, 28, mono500, LIGHT, c1 - 56);
        } else text(c, m.scale().peakText(pk), rx, 251, 28, mono500, LIGHT, c1);
        text(c, "L " + m.scale().shortText(m.peakL()) + " · R " + m.scale().shortText(m.peakR()), rx, 271, 13, mono400, 0x99F4F1EC, c1);
        if (hasHot) {
            int hc = m.hotCountL() + m.hotCountR();
            text(c, String.valueOf(hc), c2x, 251, 28, mono500, hc > 0 ? 0xFFE5604E : LIGHT, 112);
            text(c, "L " + m.hotCountL() + " · R " + m.hotCountR(), c2x, 271, 13, mono400, 0x99F4F1EC, 112);
        }

        labelV4(c, "BALANCE · THIS TRACK", rx, 305, 0.1f);
        boolean warn = m.balanceWarn();
        text(c, "L", rx, 327, 13, mono500, 0x99F4F1EC, 12);
        float segW = (288 - 40 - 12 * 3) / 13f, bx0 = rx + 18;
        int bs = m.balanceSegments();
        for (int i = 0; i < 13; i++) {
            int off = i - 6;
            boolean on = off == 0 ? bs == 0 : (bs > 0 ? off > 0 && off <= bs : bs < 0 && off < 0 && off >= bs);
            roundRect(c, bx0 + i * (segW + 3), 315, segW, 14, 2, on ? (warn ? AMBER : LIGHT) : 0xFF232120);
        }
        // beta.2 (B2, Michael): a notch above and below the centre segment, so the middle is easy to find
        float mid = bx0 + 6 * (segW + 3) + segW / 2;
        roundRect(c, mid - 1, 309, 2, 4, 1, 0xB3F4F1EC);
        roundRect(c, mid - 1, 331, 2, 4, 1, 0xB3F4F1EC);
        text(c, "R", rx + 288 - 12, 327, 13, mono500, 0x99F4F1EC, 12);
        String bt = m.balanceText();
        text(c, bt, rx, 353, 15, mono500, warn ? AMBER : LIGHT, 288);
        String note = m.balanceNote();
        float y = 375;
        if (note != null) {
            for (String line : wrap(note, 14, hanken400, 288)) {
                text(c, line, rx, y, 14, hanken400, AMBER, 288);
                y += 18;
            }
            y += 8;
        }
        // 1.0.18-beta.1: HOT with the EQ really applied → point at EQ GAIN (the meter reads after the EQ)
        // 1.0.22-beta.1: HOT on a DSD-native track → why DSD reads hot here (no clipping), in a quieter colour
        String hotEq = m.levelNote(t.eqApplied(), t.dsdOutNative(), avg);
        if (hotEq != null) {
            int col = MeterState.isDsdNote(hotEq) ? 0xBFF4F1EC : AMBER;
            for (String line : wrap(hotEq, 14, hanken400, 288)) {
                text(c, line, rx, y, 14, hanken400, col, 288);
                y += 18;
            }
            y += 8;
        }
        // 1.0.25 (CV1): the meter doesn't show the conversion's drop; left out if the notes above fill the column
        if (t.conversionQuieter()) {
            List<String> cv = wrap(Track.CONVERSION_METER_NOTE, 14, hanken400, 288);
            if (y + (cv.size() - 1) * 18 <= 440) for (String line : cv) {
                text(c, line, rx, y, 14, hanken400, 0xBFF4F1EC, 288);
                y += 18;
            }
        }
    }

    /** The Level page's spectrum (left channel), unchanged from 1.0.20; the BARS side of the 1.0.21 switch. */
    private void drawLevelSpectrum(Canvas c, MeterState m) {
        // spectrum (left channel)
        labelV4(c, "SPECTRUM", 16, 219, 0.1f);
        text(c, "left channel", 16 + measure("SPECTRUM", 13, hanken600) + 18, 219, 13, hanken400, 0x99F4F1EC, 120);
        float sx = 16, sy = 230, sw = vw - 348, sh = 192, colGap = 6, segGap = 3;
        float cw = (sw - colGap * 19) / 20, segH = (sh - segGap * 15) / 16;
        int[] sp = m.spec(), hold = m.specHold();
        for (int b = 0; b < 20; b++) {
            float x = sx + b * (cw + colGap);
            int lit = MeterScale.specLit(m.shownSpec(b)), h = MeterScale.specLit(hold[b]) - 1;
            for (int k = 0; k < 16; k++) {
                float y = sy + sh - (k + 1) * segH - k * segGap;
                int zone = k >= 14 ? 2 : k >= 11 ? 1 : 0;
                ledSegment(c, x, y, cw, segH, zone, k < lit || (k == h && h >= lit));
            }
            String lab = m.scale().bands()[b];   // 1.0.19-beta.2: the A8 has its own bands
            float tw = measure(lab, 13, mono400);
            text(c, lab, x + cw / 2 - tw / 2, (b % 2 == 0 ? 428 : 444) + 12, 13, mono400, 0x99F4F1EC, tw + 2);
        }
    }

    private static final float LSW_W = 172, LSW_H = 26;

    /** 1.0.21 (R1): BARS | NUMBERS, in the style of the Simple | Detail switch. Tap area well past the pill. */
    private void drawLevelSwitch(Canvas c, float x, float y) {
        float half = LSW_W / 2;
        roundRect(c, x, y, LSW_W, LSW_H, LSW_H / 2, 0xFF1D1C1B);
        roundRect(c, levelNumbers ? x + half : x + 2, y + 2, half - 2, LSW_H - 4, (LSW_H - 4) / 2, LIGHT);
        spacedCentered(c, "BARS", x + half / 2 + 1, y + 18, 12, hanken600, levelNumbers ? 0x99F4F1EC : DARK_TEXT, 0.08f);
        spacedCentered(c, "NUMBERS", x + half + half / 2 - 1, y + 18, 12, hanken600, levelNumbers ? DARK_TEXT : 0x99F4F1EC, 0.08f);
        Runnable flip = () -> actions.toggleLevelView();
        hit(x - 20, y - 14, half + 20, LSW_H + 26, () -> { if (levelNumbers) flip.run(); });
        hit(x + half, y - 14, half + 14, LSW_H + 26, () -> { if (!levelNumbers) flip.run(); });
    }

    /**
     * 1.0.21 (R1, Rich P.'s "monitor mode", mock 2026-12-12): per channel NOW, MAX (= PEAK) and MIN in dBFS, then
     * the file's own DR scan. A tap clears like PEAK. beta.1-3 (Michael, E1): MEASURED only, across the panel; the
     * beta.1-2 estimates (RMS / CREST / DR from the readings) read DR2 next to the file's DR13, so they are gone.
     */
    private void drawLevelNumbers(Canvas c, Track t, MeterState m, float px, float pw) {
        LevelScale sc = m.scale();
        LevelStats st = m.stats();
        hit(px, 236, pw, 136, () -> { m.clearPeak(); invalidate(); });   // tap to clear, like PEAK
        labelV4(c, "NUMBERS", px, 219, 0.1f);
        text(c, "this track · per channel", px + measure("NUMBERS", 13, hanken600) + 26, 219, 13, hanken400, 0x99F4F1EC, 220);

        final float L1 = px + 230, R1 = px + 360, NX = px + 392;
        labelV4(c, "MEASURED", px, 254, 0.1f);
        text(c, "dBFS", px + measureSpaced("MEASURED", 13, hanken600, 0.1f) + 10, 254, 12, hanken400, 0x99F4F1EC, 40);
        textRight(c, "L", L1, 254, 13, mono500, 0x99F4F1EC);
        textRight(c, "R", R1, 254, 13, mono500, 0x99F4F1EC);
        String[] keys = {"NOW", "MAX", "MIN"};
        String[] notes = {"4 times a second", "same as PEAK · tap to clear", "while music plays"};
        int[][] raws = {{st.nowL(), st.nowR()},
                {m.peakL() > 0 ? m.peakL() : LevelStats.NONE, m.peakR() > 0 ? m.peakR() : LevelStats.NONE},
                {st.minL(), st.minR()}};
        for (int i = 0; i < 3; i++) {
            float y = 291 + i * 37;
            spaced(c, keys[i], px, y, 14, hanken600, 0xBFF4F1EC, 0.08f);
            levelValue(c, LevelStats.levelCell(sc, raws[i][0]), L1, y);
            levelValue(c, LevelStats.levelCell(sc, raws[i][1]), R1, y);
            text(c, notes[i], NX, y - 2, 12, hanken400, 0x80F4F1EC, px + pw - NX);
        }

        // the file's own DR scan
        roundRect(c, px, 377, pw, 3, 1, 0x33F4F1EC);   // 3 tall: thin lines vanish on the player's screen
        if (t.input) {   // IN2: no file on an input, so no DR line ("FROM THE FILE not measured" read like a missed scan)
            text(c, "No file on an input, so no dynamic range. The meter above reads what " + t.inputName + " sends.",
                px, 408, 14, hanken400, 0x99F4F1EC, pw);
            return;
        }
        labelV4(c, "FROM THE FILE", px, 408, 0.1f);
        float fx = px + measureSpaced("FROM THE FILE", 13, hanken600, 0.1f) + 22;
        DrScan.Item it = t.externalApp ? null : drTrack;
        if (it != null) {
            String dr = "DR" + it.rounded();
            text(c, dr, fx, 409, 22, mono500, LIGHT, 80);
            String detail = "peak " + LevelStats.dbText(it.peakDb) + " dB · rms " + LevelStats.dbText(it.rmsDb) + " dB";
            text(c, detail, fx + measure(dr, 22, mono500) + 12, 408, 14, mono400, 0x99F4F1EC, 300);
            textRight(c, it.foobar ? "foobar log" : "measured", px + pw, 408, 12, hanken400, 0x99F4F1EC);
        } else text(c, drTrackRunning ? "measuring…" : "not measured", fx, 408, 14, hanken400, 0x99F4F1EC, 300);
        // beta.1-4 (Michael, D1): on DSD native the meter reads ~6 dB above the scan's PCM-scale peak; say why
        String note = LevelStats.fileNote(t.dsd, t.outCodec, it != null);
        if (note != null) text(c, note, px, 436, 12.5f, hanken400, 0x80F4F1EC, pw);
    }

    /** One measured value, right-aligned at xr: the number in mono 28 (as PEAK), a small "below" before it at the floor. */
    private void levelValue(Canvas c, String[] cell, float xr, float y) {
        float nw = measure(cell[1], 28, mono500);
        text(c, cell[1], xr - nw, y, 28, mono500, LIGHT, nw + 2);
        if (!cell[0].isEmpty()) textRight(c, cell[0], xr - nw - 5, y, 12, hanken500, 0xBFF4F1EC);
    }

    private void textRight(Canvas c, String s0, float xr, float y, float size, Typeface tf, int col) {
        float w = measure(s0, size, tf);
        text(c, s0, xr - w, y, size, tf, col, w + 2);
    }

    private void spaced(Canvas c, String s0, float x, float y, float size, Typeface tf, int col, float spacing) {
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setColor(col); tp.setLetterSpacing(spacing);
        c.drawText(s0, X(x), Y(y), tp);
        tp.setLetterSpacing(0);
    }

    private void spacedCentered(Canvas c, String s0, float cx, float y, float size, Typeface tf, int col, float spacing) {
        spaced(c, s0, cx - measureSpaced(s0, size, tf, spacing) / 2, y, size, tf, col, spacing);
    }

    private float measureSpaced(String s0, float size, Typeface tf, float spacing) {
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setLetterSpacing(spacing);
        float w = tp.measureText(s0) / s;
        tp.setLetterSpacing(0);
        return w;
    }

    private void drawHotLamp(Canvas c, float x, float y, float w, float h, float size, boolean on) {
        roundRect(c, x, y, w, h, 4, on ? 0xFFE5604E : 0xFF271513);
        drawCentered(c, "HOT", x, y, w, h, size, mono500, on ? 0xFF0B0A0A : 0xFF6D3129);
    }

    /** The peak-hold segment, or -1 when it would sit inside the lit bar. */
    private static int holdSeg(LevelScale s, int hold, int bar, int n) {
        int h = s.barLit(hold, n) - 1;
        return h >= s.barLit(bar, n) ? h : -1;
    }

    // LED lens (handoff Meter v1): per zone lit edge/core/base, then off edge/core/base
    private static final int[][] LED = {
            {0xFF2C7F4E, 0xFFA9F0C2, 0xFF5FD08B, 0xFF0E1711, 0xFF1F3326, 0xFF16241B},
            {0xFF8F7022, 0xFFFFEBA8, 0xFFE7C15A, 0xFF1A150C, 0xFF383020, 0xFF282214},
            {0xFF93321F, 0xFFFFB4A4, 0xFFE5604E, 0xFF190D0B, 0xFF371F1C, 0xFF271513}};
    private final Map<Long, LinearGradient> ledGrad = new java.util.HashMap<>();

    /** A row of n LED segments, `lit` from the left, plus one held segment (or -1). Zones from MeterScale. */
    private void drawLed(Canvas c, float x, float y, float w, float h, int n, float gap, int lit, int holdSeg) {
        float sw = (w - gap * (n - 1)) / n;
        for (int k = 0; k < n; k++) ledSegment(c, x + k * (sw + gap), y, sw, h, MeterScale.zone(k, n), k < lit || k == holdSeg);
    }

    private void ledSegment(Canvas c, float x, float y, float w, float h, int zone, boolean lit) {
        float px = X(x), py = Y(y), pw = w * s, ph = h * s, e = Math.max(1, s);
        int o = lit ? 0 : 3, edge = LED[zone][o], core = LED[zone][o + 1], base = LED[zone][o + 2];
        long key = ((long) Math.round(ph) << 8) | ((long) zone << 1) | (lit ? 1 : 0);
        LinearGradient g = ledGrad.get(key);
        if (g == null) {
            g = new LinearGradient(0, 0, 0, Math.round(ph), new int[]{edge, core, base, edge}, new float[]{0f, 0.35f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            ledGrad.put(key, g);
        }
        c.save();
        c.translate(px, py);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);   // beta.2 (B1): a shader is drawn at the paint's alpha; the last highlight left it faint
        p.setShader(g);
        c.drawRect(0, 0, pw, ph, p);
        p.setShader(null);
        p.setColor(edge);
        c.drawRect(0, 0, e, ph, p);
        c.drawRect(pw - e, 0, pw, ph, p);
        p.setColor(lit ? 0x59FFFFFF : 0x0DFFFFFF);
        c.drawRect(e, e, pw - e, e + Math.max(1, ph * 0.18f), p);
        c.restore();
    }

    private void labelV4(Canvas c, String text, float x, float baseline, float spacing) {
        tp.setTypeface(hanken600); tp.setTextSize(13 * s); tp.setColor(ACCENT); tp.setLetterSpacing(spacing);
        c.drawText(text, X(x), Y(baseline), tp);
        tp.setLetterSpacing(0);
    }

    /** v4 badge colours: green clean (incl. DSD native), amber changed, violet MQA, blue Checking, neutral Paused. */
    private int badgeColorV4(Track.Badge b) {
        switch (b) {
            case BIT_PERFECT: case DSD_NATIVE: case DSD_DOP: return GREEN;
            case EQ_ACTIVE: case RESAMPLED: case DSD_TO_PCM: case VOLUME: return AMBER;
            case MQA: return VIOLET;
            case CHECKING: case HIRES_STREAM: case EXTERNAL_APP: case INPUT: case UNVERIFIED: return BLUE;
            case PAUSED: return LIGHT;
            default: return ORANGE;   // Lossy
        }
    }

    /** The status-row badge (48 tall, tappable). Returns its width. Paused adds the hint in smaller type. */
    private float drawBadgeV4(Canvas c, Track t, float x, float y, boolean paused) {
        if (t.badge == Track.Badge.NONE && !paused) return -18;
        String txt = paused ? "Paused" : t.badgeText;
        int col = paused ? LIGHT : badgeColorV4(t.badge);
        String hint = paused ? "· press play for the signal path" : null;
        float tw = measure(txt, 22, hanken700), hw = hint == null ? 0 : 10 + measure(hint, 14, hanken500);
        boolean dot = !paused;
        float bw = 14 + (dot ? 10 + 10 : 0) + tw + hw + 18;
        roundRect(c, x, y, bw, 48, 24, (col & 0x00FFFFFF) | (paused ? 0x1A000000 : col == BLUE ? 0x24000000 : 0x26000000));
        float tx = x + 14;
        if (dot) {
            p.reset(); p.setAntiAlias(true);
            p.setColor(t.badge == Track.Badge.CHECKING ? pulse(col) : col);
            c.drawCircle(X(tx + 5), Y(y + 24), 5 * s, p);
            tx += 20;
        }
        text(c, txt, tx, y + 32, 22, hanken700, col, tw + 4);
        if (hint != null) text(c, hint, tx + tw + 10, y + 30, 14, hanken500, 0xB3F4F1EC, hw);
        if (!paused && t.badge != Track.Badge.CHECKING) hit(x, y, bw, 48, () -> showInfo(t));
        return bw;
    }

    /**
     * Signal path: four equal nodes. Sub-lines green while the path is clean; the node that changes the signal turns
     * amber (value and sub-lines), every node after it goes neutral. Checking: Output and Port at 40%. Paused: Output
     * and Port show "…" at 45% with no sub-lines (Source and Processing describe the file and stay).
     */
    private void drawPathV4(Canvas c, Track t, float x, float y, float w, float h, boolean paused, boolean checking) {
        roundRect(c, x, y, w, h, 12, 0x4D000000);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 12, 0x14F4F1EC, 1);
        String[][] n = nodesV4(t);
        int changed = t.badge == Track.Badge.EQ_ACTIVE || t.eosOffMaybe() ? 1   // 1.0.12.9: "EOS off?" in amber
            : t.badge == Track.Badge.RESAMPLED || t.badge == Track.Badge.DSD_TO_PCM ? 2 : -1;
        float gut = 24, nodeW = (w - 32 - 3 * gut) / 4f, nx = x + 16;
        // 1.0.14: a 4th PROCESSING line (EVS) moves every column up a little so it fits in the same box
        boolean four = n[1].length > 4;
        float yl = four ? 20 : 25, yv = four ? 44 : 51, y1 = four ? 62 : 72, y2 = four ? 79 : 92, y3 = 96;
        for (int i = 0; i < 4; i++) {
            boolean pending = (paused || checking) && i >= 2;
            int valCol = i == changed ? AMBER : LIGHT;
            int subCol = i == changed ? AMBER : (changed >= 0 && i > changed) || checking || (t.externalApp && (i == 0 || !t.eosOn())) ? NEUTRAL_SUB : GREEN;   // 1.0.12.11: app source sub-line is grey
            int alpha = paused && i >= 2 ? 0x73 : checking && i >= 2 ? 0x66 : 0xFF;
            labelV4(c, n[i][0], nx, y + yl, 0.1f);
            String val = paused && i >= 2 ? "…" : n[i][1];
            fitText(c, val, nx, y + yv, 20, mono500, withAlpha(valCol, alpha), nodeW);
            if (!(paused && i >= 2)) {
                if (!n[i][2].isEmpty()) fitText(c, n[i][2], nx, y + y1, 14, mono400, withAlpha(subCol, alpha), nodeW);
                if (!n[i][3].isEmpty()) fitText(c, n[i][3], nx, y + y2, 14, mono400, withAlpha(subCol, alpha), nodeW);
                if (n[i].length > 4 && !n[i][4].isEmpty()) fitText(c, n[i][4], nx, y + y3, 14, mono400, withAlpha(subCol, alpha), nodeW);
            }
            nx += nodeW;
            if (i < 3) { drawArrow(c, nx + 5, y + (four ? 31 : 36), 0x52F4F1EC); nx += gut; }
        }
    }

    private static int withAlpha(int col, int alpha) {
        int a = ((col >>> 24) * alpha) / 255;
        return (col & 0x00FFFFFF) | (a << 24);
    }

    /**
     * 1.0.14 (Michael 2026-11-25): PROCESSING leads with whatever is ON, so the thing changing the music is the
     * headline ("EVS on"), not "EQ off". Priority EQ, EVS, DSP, Sub; the rest follow in their usual order. Nothing on:
     * unchanged ("EQ off" first). "EQ skipped" (DSD, over 192 kHz) counts as off. EVS only on firmware that reports it.
     */
    static String[] processing(Track t) {
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add(t.eq ? (t.eqApplied() ? "EQ on" : "EQ skipped") : "EQ off");
        lines.add(t.dsp ? "DSP on" : "DSP off");
        lines.add(t.sub ? "Sub on" : "Sub off");
        if (t.styleKnown) lines.add(t.style ? "EVS on" : "EVS off");
        String lead = t.eqApplied() ? "EQ on" : t.style ? "EVS on" : t.dsp ? "DSP on" : t.sub ? "Sub on" : null;
        if (lead != null && lines.remove(lead)) lines.add(0, lead);
        // 1.0.18-beta.3 (B4): ReplayGain only appears when it really applies; it leads unless the EQ does
        if (t.replayGainApplied()) lines.add(lead != null && lead.startsWith("EQ on") ? 1 : 0, t.replayGainText());
        while (lines.size() > 4) lines.remove(lines.size() - 1);   // the box holds four lines
        lines.add(0, "PROCESSING");
        return lines.toArray(new String[0]);
    }

    private String[][] nodesV4(Track t) {
        String src, s1, s2;
        if (t.dsd) {
            src = t.container == null ? "DSD" : t.container;
            s1 = t.dstName() != null ? t.dstName() : Track.dsdName(t.rateHz);   // 1.0.14: DST64 like the stock screen
            String chs = t.chText();
            s2 = chs == null ? "1-bit" : "1-bit · " + chs;
        } else {
            src = t.container != null ? t.container : t.codec != null ? t.codec : t.appCodec != null ? t.appCodec : sourceChip(t);
            s1 = t.externalApp ? appSourceLine1(t) : t.rateHz == null ? "" : Track.rateText(t.rateHz, false);
            s2 = t.bits == null ? (t.lossy && t.bitrate != null ? t.bitrate : "") : Math.round(t.bits) + "-bit";
            if (t.externalApp) s2 = appSourceLine2(t);
        }
        String out, o1;
        if (t.outCodec == null) { out = "…"; o1 = ""; }
        else if (Track.carriesDsd(t.outCodec)) { out = Track.dsdOutName(t.outCodec); o1 = Track.rateText(t.outRateHz, true); }
        else { out = t.outCodec; o1 = t.outRateHz == null ? "" : Track.rateText(t.outRateHz, false); }
        return new String[][]{
            {"SOURCE", src, s1, s2},
            t.externalApp ? new String[]{"PROCESSING", "Android", t.eosOn() ? "EOS on" : t.eosOffMaybe() ? Track.EOS_192_SHORT : "", ""}
                : processing(t),
            {"OUTPUT", out, o1, t.outputNote()},   // 1.0.18: "2 ch · downmix"; 1.0.20-beta.3 (D1): why DSD left as PCM
            {"PORT", t.iface == null ? "…" : t.iface, t.iface != null && t.analogPort() ? "analog out" : "", ""},
        };
    }

    /** 1.0.16-beta.8 (F1): SOURCE node for an app: PCM / 44.1 kHz / TIDAL app. Apple Music keeps tier / rate (1.0.14). */
    static String appSourceLine1(Track t) {
        String r = t.eosOn() && t.appRateHz != null ? Track.rateText(t.appRateHz, false) : "";
        return t.appTier != null ? t.appTier : r;
    }

    static String appSourceLine2(Track t) {
        String r = t.eosOn() && t.appRateHz != null ? Track.rateText(t.appRateHz, false) : "";
        return t.appTier != null ? r : t.appName == null ? "" : t.appName;
    }

    /** BITRATE (file average) · FILE SIZE · INPUT, left-aligned; any the player doesn't report is left out. */
    private void drawStatsV4(Canvas c, Poller.Snapshot sn, float x, float y, float w) {
        Track t = sn.track;
        Double bps = sn.exactBps != null ? sn.exactBps : t.bitrateBps;
        String size = sn.sizeBytes != null ? sn.sizeBytes : t.fileSize;
        Poller.Device d = sn.device;
        String in = d.inputIndex >= 0 && d.inputIndex < d.inputs.size() ? d.inputs.get(d.inputIndex) : null;
        float ix = x, end = x + w;
        if (bps != null) {
            String v = Track.bpsText(bps);
            float vw1 = measure(v, 15, mono500), aw = measure("file average", 13, hanken400);
            labelV4(c, "BITRATE", ix, y + 13, 0.1f);
            text(c, v, ix, y + 32, 15, mono500, LIGHT, vw1 + 2);
            text(c, "file average", ix + vw1 + 6, y + 32, 13, hanken400, 0x80F4F1EC, aw + 2);
            ix += Math.max(vw1 + 6 + aw, measure("BITRATE", 13, hanken600)) + 28;
        }
        if (size != null && ix < end) {
            labelV4(c, "FILE SIZE", ix, y + 13, 0.1f);
            text(c, size, ix, y + 32, 15, mono500, LIGHT, end - ix);
            ix += Math.max(measure(size, 15, mono500), measure("FILE SIZE", 13, hanken600) * 1.12f) + 28;
        }
        if (in != null && ix < end) {
            labelV4(c, "INPUT", ix, y + 13, 0.1f);
            fitText(c, in, ix, y + 32, 15, mono500, LIGHT, end - ix);
        }
    }

    private void drawProgressV4(Canvas c, Poller.Snapshot sn, float x, float y, float w, boolean paused) {
        Track t = sn.track;
        float frac = t.durationMs > 0 ? Math.min(1f, position(sn) / (float) t.durationMs) : 0;
        roundRect(c, x, y, w, 4, 2, 0x24F4F1EC);
        float bf = bufferFrac(t.bufferMs, position(sn), t.durationMs);
        if (bf > 0) roundRect(c, x, y, w * bf, 4, 2, BUFFER_COLOUR);
        if (frac > 0) {
            roundRect(c, x, y, w * frac, 4, 2, paused ? 0x73F4F1EC : LIGHT);
            if (!paused) drawPlayheadGlow(c, x + w * frac, y + 2);   // 1.0.24-beta.3-4 (Michael: "let's see it"): a trial
        }
        seekHit(sn, x, y, w);
    }

    /** A soft halo at the tip of the played bar, lit only while playing. Static for now; a slow pulse would be a second step. */
    private void drawPlayheadGlow(Canvas c, float gx, float gy) {
        final float r = 13;
        p.reset(); p.setAntiAlias(true);
        p.setShader(new RadialGradient(X(gx), Y(gy), r * s, 0x66F4F1EC, 0x00F4F1EC, Shader.TileMode.CLAMP));
        c.drawCircle(X(gx), Y(gy), r * s, p);
        p.setShader(null);
    }

    /** "1/7" chip, bottom-right of the cover: stacked-pictures icon + count. (rx, by) = the chip's right and bottom. */
    private void drawCountChip(Canvas c, float rx, float by, String txt) {
        float tw = measure(txt, 13, mono500), w = 8 + 13 + 6 + tw + 10, x = rx - w, y = by - 26;
        roundRect(c, x, y, w, 26, 13, 0xC70B0A0A);
        float ix = x + 8, iy = y + 6.5f;
        strokeRect(c, ix + 3, iy, 10, 10, 2, 0xB3F4F1EC, 1.3f);
        strokeRect(c, ix, iy + 3, 10, 10, 2, LIGHT, 1.3f);
        text(c, txt, ix + 13 + 6, y + 18, 13, mono500, LIGHT, tw + 2);
    }

    /** No cover art: dark tile, record icon, "No cover art". */
    private void drawNoCover(Canvas c, float x, float y, float sz) {
        roundRect(c, x, y, sz, sz, 12, 0xFF1C1916);
        strokeRect(c, x + 0.5f, y + 0.5f, sz - 1, sz - 1, 12, 0x14F4F1EC, 1);
        float cx = x + sz / 2, cy = y + sz / 2 - 12;
        p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2 * s); p.setColor(0x47F4F1EC);
        c.drawCircle(X(cx), Y(cy), 33 * s, p);
        c.drawCircle(X(cx), Y(cy), 9 * s, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(X(cx), Y(cy), 2 * s, p);
        drawCentered(c, "No cover art", x, cy + 46, sz, 20, 14, hanken500, 0x73F4F1EC);
    }

    /** Update pill (only when an update exists): 44 tall, tan outline + tint, up arrow, the offer text. */
    private void drawUpdateV4(Canvas c, float x, float y, float maxW) {
        if (update == null) return;
        int col = updateColor == GREEN ? ACCENT : updateColor;
        float tw = Math.min(measure(update, 14, hanken600), maxW - 52), w = 16 + 16 + 8 + tw + 18;
        roundRect(c, x, y, w, 44, 22, (col & 0x00FFFFFF) | 0x1F000000);
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, 44 - 1.5f, 22, col, 1.5f);
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStrokeWidth(1.8f * s); p.setStrokeCap(Paint.Cap.ROUND);
        float ax = x + 16 + 8, ay = y + 22;
        c.drawLine(X(ax), Y(ay + 6), X(ax), Y(ay - 6), p);
        c.drawLine(X(ax), Y(ay - 6), X(ax - 5), Y(ay - 1), p);
        c.drawLine(X(ax), Y(ay - 6), X(ax + 5), Y(ay - 1), p);
        tp.setTypeface(hanken600); tp.setTextSize(14 * s); tp.setColor(col);
        c.drawText(TextUtils.ellipsize(update, tp, tw * s, TextUtils.TruncateAt.END).toString(), X(x + 40), Y(y + 27), tp);
        hit(x, y, w, 44, actions::update);
    }

    /** Pre-1.0.13 Simple screen, kept for reference while v4 is device-tested; not drawn. */
    @SuppressWarnings("unused")
    private void drawSimpleV3(Canvas c, Poller.Snapshot sn) {
        Track t = sn.track;
        // 1.0.2: the stats are the point, so the cover shrinks (340 -> 260) and the left side grows; no text below ~16
        final float left = 32, right = vw - 302, w = right - left;
        final float coverX = vw - 272, coverY = 92, coverS = 260;

        drawCover(c, sn.cover, coverX, coverY, coverS, 10, true);
        hit(coverX, coverY, coverS, coverS, actions::openViewer);   // 1.0.12: full-screen album art
        // "1/3": more pictures behind a tap (Michael's pick over "+2"), whenever there is more than one (Michael 2026-11-20)
        if (artCount > 1 && sn.cover != null) {
            String more = "1/" + artCount;
            float mw = measure(more, 15, mono500) + 18;
            roundRect(c, coverX + coverS - mw - 10, coverY + coverS - 36, mw, 26, 13, 0xB3000000);
            text(c, more, coverX + coverS - mw - 1, coverY + coverS - 18, 15, mono500, LIGHT, mw);
        }
        // 1.0.9: Up next moved under the cover (it sat left of the play controls and made the centred row look
        // lopsided, 2026-11-17). Cover column top to bottom: cover (to 352), Up next, update pill, credit.
        if (t.hasQueue && sn.nextTitle != null) {
            label(c, "UP NEXT", coverX, 378, 13);
            fitText(c, sn.nextTitle, coverX, 401, 19, hanken500, 0xE0FFFFFF, coverS);
        }
        // update pill above the credit, as wide as the cover
        drawUpdate(c, coverX, 412, coverS, false);
        // credit under the cover, right-aligned with it; tap opens the YouTube channel
        String credit = "made by @malbers";
        float cw = measure(credit, 15, hanken500);
        text(c, credit, vw - 12 - cw, 467, 15, hanken500, 0x8CFFFFFF, cw + 2);
        hit(vw - 12 - cw - 8, 448, cw + 16, 28, actions::openChannel);
        drawNav(c, t);
        String chip = sourceChip(t);
        drawPill(c, chip.toUpperCase(Locale.US), left, NAV_Y, 14, hanken600, 0x1AFFFFFF, Color.WHITE, 12, 0.12f);

        // transport (bottom)
        float rowY = 416;   // 1.0.9: rows spaced out (strip 150, tiles 262, badge 334, progress 378, buttons 416)
        float progY = 378;
        drawProgress(c, sn, left, progY, w, 17);
        // 1.0.9: the three buttons are centred on the WHOLE screen (an owner saw them off-centre, 2026-11-17). 1.0.8
        // centred them under the progress bar, which only spans the left column, so they still read left of centre.
        // The row holds only the buttons now (Up next moved under the cover), so nothing else competes for it.
        final float groupW = 48 + 8 + 58 + 8 + 48;
        float bx = Math.min(vw / 2 - groupW / 2, right - groupW);   // never under the cover column
        drawRoundButton(c, bx, rowY + 6, 48, false, "prev"); hit(bx, rowY + 6, 48, 48, actions::previous);
        bx += 48 + 8;
        drawRoundButton(c, bx, rowY + 1, 58, true, t.state == 3 ? "pause" : "play"); hit(bx, rowY + 1, 58, 58, actions::playPause);
        bx += 58 + 8;
        drawRoundButton(c, bx, rowY + 6, 48, false, "next"); hit(bx, rowY + 6, 48, 48, actions::next);

        // badge (+ MQA if not already the badge) + note + format
        float badgeY = 334;
        if (t.badge != Track.Badge.NONE) {
            boolean checking = t.badge == Track.Badge.CHECKING;
            float bw = drawBadge(c, t.badgeText, badgeColor(t.badge), left, badgeY, 18, checking);
            float nx = left + bw + 10;
            if (!checking) hit(left, badgeY, bw, 31, () -> showInfo(t));
            if (t.mqaOut && t.badge != Track.Badge.MQA) nx += drawBadge(c, "MQA", VIOLET, nx, badgeY, 18) + 10;
            String note = t.badgeNote == null ? "" : t.badgeNote;
            if (t.formatShort != null) note = note.isEmpty() ? t.formatShort : note + " · " + t.formatShort;
            // shrink before cutting: the format at the end must stay readable
            fitText(c, note, nx + 2, badgeY + 22, 17, mono400, 0xBFFFFFFF, right - nx - 2);
        }

        // stat tiles
        drawTiles(c, sn, left, 262, w, 60);
        // signal strip
        drawStrip(c, t, left, 150, w, 100);

        // titles: one line, shrinking to fit before any ellipsis, so nothing can run into the strip
        fitTitle(c, t.title == null ? "" : t.title, left, 84, w);
        if (t.artist != null) fitText(c, t.artist, left, 113, 22, hanken400, 0xD9FFFFFF, w);
        if (t.album != null) fitText(c, t.album, left, 139, 20, hanken400, 0xA6FFFFFF, w);
    }

    /** The top-left chip always names the source: TIDAL, Apple Music, ... or Library for local files. */
    private String sourceChip(Track t) {
        if (!t.ownPlayer) return t.playerLabel != null ? t.playerLabel : "External source";
        if (t.service != null) return Track.pretty(t.service);
        return "Library";
    }

    private void fitTitle(Canvas c, String title, float x, float baseline, float w) {
        tp.setTypeface(hanken600);
        tp.setColor(Color.WHITE);
        tp.setLetterSpacing(-0.015f);
        float sz = 38;
        tp.setTextSize(sz * s);
        while (tp.measureText(title) > w * s && sz > 30) { sz -= 1; tp.setTextSize(sz * s); }
        c.drawText(TextUtils.ellipsize(title, tp, w * s, TextUtils.TruncateAt.END).toString(), X(x), Y(baseline), tp);
        tp.setLetterSpacing(0);
    }

    private void drawStrip(Canvas c, Track t, float x, float y, float w, float h) {
        roundRect(c, x, y, w, h, 12, 0x52000000);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 12, 0x14FFFFFF, 1);
        float pad = 14, arrowW = 26;
        float nodeW = (w - 2 * pad - 3 * arrowW) / 4f;
        String[][] nodes = nodes(t);
        float nx = x + pad;
        for (int i = 0; i < 4; i++) {
            label(c, nodes[i][0], nx, y + 21, 13);
            fitText(c, nodes[i][1], nx, y + 48, 24, mono500, Color.WHITE, nodeW);
            fitText(c, nodes[i][2], nx, y + 70, 17, mono400, SUB, nodeW);
            fitText(c, nodes[i][3], nx, y + 90, 17, mono400, SUB, nodeW);
            nx += nodeW;
            if (i < 3) { drawArrow(c, nx + 6, y + 35, 0x52FFFFFF); nx += arrowW; }
        }
    }

    private String[][] nodes(Track t) {
        String src, s1, s2;
        if (t.dsd) { src = t.container == null ? "DSD" : t.container; s1 = Track.dsdName(t.rateHz); s2 = "1-bit"; }
        else {
            // never N/A on Simple: no format reported -> the source's own name, e.g. "Apple Music"
            src = t.container != null ? t.container : t.codec != null ? t.codec : t.appCodec != null ? t.appCodec : sourceChip(t);
            s1 = t.externalApp ? appSourceLine1(t) : t.rateHz == null ? "" : Track.rateText(t.rateHz, false);
            s2 = t.bits == null ? (t.lossy && t.bitrate != null ? t.bitrate : "") : Math.round(t.bits) + "-bit";
            if (t.externalApp) s2 = appSourceLine2(t);
        }
        String out, o1;
        if (t.outCodec == null) { out = "…"; o1 = ""; }
        else if (Track.carriesDsd(t.outCodec)) { out = Track.dsdOutName(t.outCodec); o1 = Track.rateText(t.outRateHz, true); }
        else { out = t.outCodec; o1 = t.outRateHz == null ? "" : Track.rateText(t.outRateHz, false); }
        return new String[][]{
            {"SOURCE", src, s1, s2},
            t.externalApp ? new String[]{"PROCESSING", "Android", t.eosOn() ? "EOS on" : t.eosOffMaybe() ? Track.EOS_192_SHORT : "", ""}
                : new String[]{"PROCESSING", t.eq ? (t.eqApplied() ? "EQ on" : "EQ skipped") : "EQ off", t.dsp ? "DSP on" : "DSP off", t.sub ? "Sub on" : "Sub off"},
            {"OUTPUT", out, o1, t.outputNote()},   // 1.0.18: "2 ch · downmix"; 1.0.20-beta.3 (D1): why DSD left as PCM
            {"PORT", t.iface == null ? "…" : t.iface, t.iface == null ? "" : (t.analogPort() ? "analog out" : "digital out"), ""},
        };
    }

    /** Quality · Rate/depth · Bitrate (exact) · File size · In → Out. A tile the source doesn't report is left out. */
    private void drawTiles(Canvas c, Poller.Snapshot sn, float x, float y, float w, float h) {
        Track t = sn.track;
        List<String[]> tiles = new ArrayList<>();
        String quality = quality(t);
        // no source line: the top-left chip already names it
        if (quality != null) tiles.add(new String[]{"QUALITY", quality, ""});
        // 1.0.12: channels on the second line, always (2 ch too, as the stock player shows it). Pierre C. 2026-11-20:
        // a 5-channel DSF and a 5.1 ALAC showed no channel count on Simple.
        if (t.rateHz != null) tiles.add(new String[]{"RATE / DEPTH", Track.rateText(t.rateHz, t.dsd), t.depthChannels()});
        // 1.0.8: same units as the file-average line ("1.75 Mbps", not "1,748,591 bps"), seen side by side 2026-11-17
        if (sn.exactBps != null) tiles.add(new String[]{"BITRATE", Track.bpsText(sn.exactBps), "file average"});
        else if (t.bitrateBps != null) tiles.add(new String[]{"BITRATE", Track.bpsText(t.bitrateBps), "file average"});
        String size = sn.sizeBytes != null ? sn.sizeBytes : t.fileSize;
        if (size != null) tiles.add(new String[]{"FILE SIZE", size, ""});
        Poller.Device d = sn.device;
        String outName = d.outputIndex >= 0 && d.outputIndex < d.outputs.size() ? d.outputs.get(d.outputIndex) : t.iface;
        String inName = d.inputIndex >= 0 && d.inputIndex < d.inputs.size() ? d.inputs.get(d.inputIndex) : null;
        if (outName != null) tiles.add(new String[]{"IN → OUT", outName, inName == null ? "" : inName});
        if (tiles.isEmpty()) return;
        float gap = 6, tw = (w - gap * (tiles.size() - 1)) / tiles.size();
        float tx = x;
        for (String[] tile : tiles) {
            roundRect(c, tx, y, tw, h, 9, 0x12FFFFFF);
            fitLabel(c, tile[0], tx + 9, y + 17, 13, tw - 18);
            fitText(c, tile[1], tx + 9, y + 39, 20, mono500, Color.WHITE, tw - 18);
            fitText(c, tile[2], tx + 9, y + 54, 15, mono400, SUB, tw - 18);
            tx += tw + gap;
        }
    }

    private int badgeColor(Track.Badge b) {
        switch (b) {
            case DSD_NATIVE: case DSD_DOP: case DSD_TO_PCM: return AMBER;
            case MQA: return VIOLET;
            case BIT_PERFECT: return GREEN;
            case HIRES_STREAM: case EXTERNAL_APP: case INPUT: case UNVERIFIED: return BLUE;
            case PAUSED: case CHECKING: return 0xFFA9A39B;
            default: return ORANGE;
        }
    }

    /** Draws one badge pill; returns its width. */
    private float drawBadge(Canvas c, String text, int col, float x, float y, float size) {
        return drawBadge(c, text, col, x, y, size, false);
    }

    /** 1.0.8: alpha of the "Checking…" dot, breathing once a second; keeps the view redrawing while it shows. */
    private int pulse(int col) {
        double ph = (System.currentTimeMillis() % 1200) / 1200.0;
        int a = (int) (90 + 165 * (0.5 + 0.5 * Math.cos(ph * 2 * Math.PI)));
        redrawIn(50);
        return (col & 0x00FFFFFF) | (a << 24);
    }

    private float drawBadge(Canvas c, String text, int col, float x, float y, float size, boolean pulseDot) {
        tp.setTypeface(hanken600);
        tp.setTextSize(size * s);
        float tw = tp.measureText(text) / s;
        float bw = 10 + 7 + 7 + tw + 12, bh = size + 13;
        roundRect(c, x, y, bw, bh, bh / 2, (col & 0x00FFFFFF) | 0x26000000);
        p.reset(); p.setAntiAlias(true); p.setColor(pulseDot ? pulse(col) : col);
        c.drawCircle(X(x + 10 + 3.5f), Y(y + bh / 2), 3.5f * s, p);
        tp.setColor(col);
        c.drawText(text, X(x + 10 + 7 + 7), Y(y + bh / 2 + size * 0.35f), tp);
        return bw;
    }

    private void showInfo(Track t) {
        // 1.0.5: explains the badge that was tapped, with a live "to get Bit-perfect" checklist (BadgeInfo)
        // 1.0.13: Simple v4 dropped the on-screen "44.1kHz in = 44.1kHz out" line; it now leads the explanation
        java.util.List<String> lines = new java.util.ArrayList<>(BadgeInfo.lines(t));
        if (t.badgeNote != null && !t.badgeNote.isEmpty() && !lines.isEmpty() && !lines.contains(t.badgeNote)) lines.add(1, t.badgeNote);
        showPanel(lines);
    }

    /** 1.0.21-beta.4 (VL1): tap the volume or its lock for what it means, in the badge's panel. */
    private void showVolumeInfo(Track t) { showPanel(new java.util.ArrayList<>(BadgeInfo.volumeInfo(t))); }

    private void showPanel(java.util.List<String> lines) {
        lines.add(TAP_TO_CLOSE);
        info = lines.toArray(new String[0]);
        infoScroll = 0;
        infoOk = false;
        infoUntil = Long.MAX_VALUE;     // 1.0.16-beta.6 (Pierre C.): stays until tapped, no timer
        invalidate();
    }

    /** Passthrough warning lines in the badge panel. */
    private static final int WARN_RED = 0xFFFF6B5B;

    /** 1.0.20-beta.3-2 (B3): how far the badge panel's text scrolls; 0 when it fits. */
    private float infoScroll, infoMax, downInfoScroll;
    private boolean infoDragged;

    static float infoScrollMax(float full, float shown) { return Math.max(0, full - shown); }

    static float clampScroll(float v, float max) { return Math.max(0, Math.min(max, v)); }

    /** Remote Up/Down on an open panel that scrolls: true when it moved (or is at its end), so the key is used here. */
    public boolean infoScrollStep(int dir) {
        if (info == null || infoMax <= 0) return false;
        infoScroll = clampScroll(infoScroll + dir * 3 * 28, infoMax);
        invalidate();
        return true;
    }

    private void drawInfo(Canvas c) {
        float w = 820, lh = 28, maxW = w - 48;
        // 1.0.6: long lines word-wrap (continuations keep the line's indent) instead of shrinking to fit
        java.util.List<Object[]> rows = new java.util.ArrayList<>();   // {text, size, typeface, colour}
        // 1.0.18-beta.3 (B1, Michael): a message gets an OK button instead of the "Tap anywhere to close." line
        int shown = infoOk && info.length > 1 && TAP_TO_CLOSE.equals(info[info.length - 1]) ? info.length - 1 : info.length;
        for (int i = 0; i < shown; i++) {
            boolean head = i == 0, last = !infoOk && i == info.length - 1, warn = BadgeInfo.WARN.equals(info[i]);
            boolean why = BadgeInfo.isWhy(info[i]);   // 1.0.20-beta.3-2 (B1): the reason line, amber like the badge
            float size = head ? 19 : 17;
            Typeface tf = head || warn || why ? hanken600 : hanken400;
            int col = warn ? WARN_RED : why ? AMBER : last ? 0x99FFFFFF : head ? Color.WHITE : 0xD9FFFFFF;
            for (String r : wrap(info[i], size, tf, maxW)) rows.add(new Object[]{r, size, tf, col});
        }
        float okH = infoOk ? 58 : 0;
        // 1.0.20-beta.3-2 (B3, Michael: "add scrolling in case it grows, but so you can see things"): a panel taller than
        // the screen keeps to the screen and its text scrolls (drag, wheel, remote Up/Down); a fade and a thin bar show
        // there is more. A panel that fits looks and behaves exactly as before.
        float full = 30 + rows.size() * lh + okH, h = Math.min(full, 480 - 16);
        infoMax = infoScrollMax(full, h);
        infoScroll = clampScroll(infoScroll, infoMax);
        float x = (vw - w) / 2f, y = Math.max(8, (480 - h) / 2f);
        p.reset(); p.setColor(0xB3000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        roundRect(c, x, y, w, h, 14, 0xFF1B1A19);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 14, 0x24FFFFFF, 1);
        float textTop = y + 6, textBottom = y + h - okH - (infoMax > 0 ? 6 : 0);
        c.save();
        if (infoMax > 0) c.clipRect(X(x), Y(textTop), X(x + w), Y(textBottom));
        for (int i = 0; i < rows.size(); i++) {
            Object[] r = rows.get(i);
            float base = y + 32 + i * lh - infoScroll;
            if (infoMax > 0 && (base < textTop || base - lh > textBottom)) continue;
            fitText(c, (String) r[0], x + 24, base, (Float) r[1], (Typeface) r[2], (Integer) r[3], maxW);
        }
        c.restore();
        if (infoMax > 0) {
            p.reset();
            if (infoScroll < infoMax) {   // more below: the text fades into the panel
                p.setShader(new android.graphics.LinearGradient(0, Y(textBottom - 40), 0, Y(textBottom), 0x001B1A19, 0xFF1B1A19, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(X(x + 1), Y(textBottom - 40), X(x + w - 1), Y(textBottom), p);
            }
            if (infoScroll > 0) {   // more above
                p.setShader(new android.graphics.LinearGradient(0, Y(textTop), 0, Y(textTop + 30), 0xFF1B1A19, 0x001B1A19, android.graphics.Shader.TileMode.CLAMP));
                c.drawRect(X(x + 1), Y(textTop), X(x + w - 1), Y(textTop + 30), p);
            }
            p.setShader(null);
            float trackTop = textTop + 8, trackH = textBottom - textTop - 16, thumbH = Math.max(30, trackH * h / full);
            float thumbY = trackTop + (trackH - thumbH) * (infoScroll / infoMax);
            roundRect(c, x + w - 12, trackTop, 4, trackH, 2, 0x1FFFFFFF);
            roundRect(c, x + w - 12, thumbY, 4, thumbH, 2, 0x8CFFFFFF);
        }
        if (infoOk) {   // tapping anywhere still closes it; the button says so
            float bw = 120, bh = 40, bx = x + w - 24 - bw, by = y + h - 18 - bh;
            roundRect(c, bx, by, bw, bh, bh / 2, ACCENT);
            drawCentered(c, "OK", bx, by, bw, bh, 18, hanken600, 0xFF0B0A0A);
        }
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), (Runnable) () -> { info = null; invalidate(); }});
    }

    /** A tappable text link (accent colour, underlined). Returns its width. */
    private float link(Canvas c, String t, float x, float baseline, float size, Runnable r) {
        float w = measure(t, size, hanken600);
        text(c, t, x, baseline, size, hanken600, ACCENT, w + 4);
        roundRect(c, x, baseline + 4, w, 1.5f, 0.75f, ACCENT);
        hit(x - 6, baseline - size - 8, w + 12, size + 20, r);
        return w;
    }

    /** Reset (design 1.0.10): first tap arms "Tap to confirm" for 3 s, second tap clears and shows "Cleared" 1.5 s. */
    private long resetArmedUntil, resetDoneUntil;
    private void resetTapped() {
        long now = System.currentTimeMillis();
        if (now < resetArmedUntil) { resetArmedUntil = 0; resetDoneUntil = now + 2000; actions.resetStats(); }
        else { resetArmedUntil = now + 3000; resetDoneUntil = 0; }
        invalidate();
    }

    /** Check for updates button label: "Checking…", then the result for a moment. null = the normal label. */
    private String checkLabel;
    private long checkLabelUntil;
    public void checkStatus(String label, long ms) { checkLabel = label; checkLabelUntil = System.currentTimeMillis() + ms; invalidate(); }
    /** The link on the Feedback page: every bundled release, newest first. */
    private void openAllNotes() { showReleaseNotes("What's new in EverSignal", ReleaseNotes.all(), null, null, BuildConfig.VERSION_NAME); }

    /** 1.0.10: release notes dialog. Scrolls (drag or wheel); tap outside or Close to dismiss. */
    /**
     * RN1: word-wraps a bullet whose first `bold` characters are drawn semibold, measuring each word in its own font.
     * Returns {line, bold chars in this line, first line?}.
     */
    private java.util.List<Object[]> wrapBold(String body, int bold, float size, float maxW) {
        java.util.List<Object[]> out = new java.util.ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int curBold = 0, pos = 0;
        float curW = 0, space = measure(" ", size, hanken400);
        for (String word : body.split(" ")) {
            int start = pos;
            pos += word.length() + 1;
            int wb = Math.max(0, Math.min(word.length(), bold - start));   // bold chars in this word
            float ww = measure(word.substring(0, wb), size, hanken600) + measure(word.substring(wb), size, hanken400);
            if (cur.length() > 0 && curW + space + ww > maxW) {
                out.add(new Object[]{cur.toString(), curBold, out.isEmpty()});
                cur.setLength(0); curBold = 0; curW = 0;
            }
            if (cur.length() > 0) {
                cur.append(' '); curW += space;
                if (start <= bold && curBold == cur.length() - 1) curBold++;   // the space inside the headline
            }
            if (curBold == cur.length()) curBold += wb;
            cur.append(word); curW += ww;
        }
        if (cur.length() > 0 || out.isEmpty()) out.add(new Object[]{cur.toString(), curBold, out.isEmpty()});
        return out;
    }

    private void drawNotes(Canvas c) {
        float w = Math.min(820, vw - 40), x = (vw - w) / 2f;
        float padX = 28, maxW = w - 2 * padX - 10;
        // lay out: {text, size, typeface, colour, gapBefore}
        java.util.List<Object[]> rows = new java.util.ArrayList<>();
        for (String line : notes) {
            if (line.startsWith("# ")) {
                rows.add(new Object[]{line.substring(2), 17f, hanken600, ACCENT, rows.isEmpty() ? 0f : 14f});
            } else if (line.startsWith("## ")) {   // 1.0.19: group title inside a release
                rows.add(new Object[]{line.substring(3), 16f, hanken600, 0xFFFFFFFF, rows.isEmpty() ? 0f : 8f});
            } else {
                boolean bullet = line.startsWith("\u2022 ");
                String body = bullet ? line.substring(2) : line;
                // RN1 (Michael 12/15): "Bold the punch line at the beginning"; the headline is white semibold
                int hl = bullet ? ReleaseNotes.headlineEnd(body) : 0;
                for (Object[] part : wrapBold(body, hl, 16, maxW - (bullet ? 22 : 0))) {
                    rows.add(new Object[]{part[0], 16f, hanken400, 0xD9FFFFFF, 0f, bullet, part[2], part[1]});
                }
            }
        }
        float lh = 25, total = 0;
        for (Object[] r : rows) total += lh + (Float) r[4];
        // fits the content (a short confirmation is small), up to 420 tall; longer content scrolls
        float h = Math.min(420, 62 + total + 12 + 64), y = Math.max(30, (480 - h) / 2f);
        float bodyTop = y + 62, bodyBottom = y + h - 64;
        p.reset(); p.setColor(0xB3000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        // order matters: hits are searched last-first, so the buttons win, then the panel, then "outside"
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), (Runnable) this::closeNotes});
        hits.add(new Object[]{new RectF(X(x), Y(y), X(x + w), Y(y + h)), (Runnable) () -> { }});
        roundRect(c, x, y, w, h, 14, 0xFF1B1A19);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 14, 0x24FFFFFF, 1);
        fitText(c, notesTitle, x + padX, y + 40, 22, hanken600, Color.WHITE, maxW);

        notesMax = Math.max(0, total - (bodyBottom - bodyTop));
        notesScroll = Math.max(0, Math.min(notesMax, notesScroll));

        c.save();
        c.clipRect(X(x), Y(bodyTop), X(x + w), Y(bodyBottom));
        float yy = bodyTop - notesScroll;
        for (Object[] r : rows) {
            yy += (Float) r[4] + lh;
            if (yy < bodyTop - lh || yy > bodyBottom + lh) continue;
            boolean bullet = r.length > 5 && (Boolean) r[5];
            float tx = x + padX + (bullet ? 22 : 0);
            if (bullet && (Boolean) r[6]) text(c, "•", x + padX + 4, yy - 7, 16, hanken600, ACCENT, 20);
            int bold = r.length > 7 ? (Integer) r[7] : 0;
            String row = (String) r[0];
            if (bold > 0) {
                String head = row.substring(0, bold);
                text(c, head, tx, yy - 7, (Float) r[1], hanken600, Color.WHITE, maxW + 10);
                tx += measure(head, (Float) r[1], hanken600);
                row = row.substring(bold);
            }
            text(c, row, tx, yy - 7, (Float) r[1], (Typeface) r[2], (Integer) r[3], maxW + 10);
        }
        c.restore();
        if (notesMax > 0) {
            float track = bodyBottom - bodyTop, barH = Math.max(24, track * track / total);
            roundRect(c, x + w - 12, bodyTop + (track - barH) * (notesScroll / notesMax), 3, barH, 1.5f, 0x40FFFFFF);
        }

        // buttons, right-aligned: [Not now / Close] [Download ...]
        float bh = 40, by = y + h - bh - 14, bx = x + w - padX;
        if (notesButton != null) {
            float bw = measure(notesButton, 17, hanken600) + 36;
            bx -= bw;
            roundRect(c, bx, by, bw, bh, bh / 2, GREEN);
            drawCentered(c, notesButton, bx, by, bw, bh, 17, hanken600, DARK_TEXT);
            Runnable a = notesAction;
            hit(bx, by, bw, bh, () -> { closeNotes(); if (a != null) a.run(); });
            bx -= 12;
        }
        String close = notesCancel != null ? notesCancel : "Close";
        float cw = measure(close, 17, hanken600) + 36;
        bx -= cw;
        roundRect(c, bx, by, cw, bh, bh / 2, 0x1AFFFFFF);
        drawCentered(c, close, bx, by, cw, bh, 17, hanken600, Color.WHITE);
        hit(bx, by, cw, bh, this::closeNotes);
        if (notesPhoneUrl != null) {   // W1: "Read on phone", a visible pill directly left of Close
            String ph = "Read on phone";
            float pw = measure(ph, 17, hanken600) + 36;
            bx -= 12 + pw;
            roundRect(c, bx, by, pw, bh, bh / 2, 0x1AFFFFFF);
            strokeRect(c, bx, by, pw, bh, bh / 2, 0x4DFFFFFF, 1);
            drawCentered(c, ph, bx, by, pw, bh, 17, hanken600, Color.WHITE);
            final String url = notesPhoneUrl;
            hit(bx, by, pw, bh, () -> { phoneQr = url; invalidate(); });
        }
        if (notesMax > 0) text(c, "Scroll for more", x + padX, by + 26, 14, hanken400, 0x80FFFFFF, 200);
        if (phoneQr != null) drawPhoneQr(c);
    }

    /** W1: a big QR to the release page over the notes. Back, Close or a tap outside returns to the notes. */
    private void drawPhoneQr(Canvas c) {
        p.reset(); p.setColor(0xE6000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        Runnable back = () -> { phoneQr = null; invalidate(); };
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), back});
        float qs = 300, pw = 560, ph = 400, px = (vw - pw) / 2, py = 40;
        hits.add(new Object[]{new RectF(X(px), Y(py), X(px + pw), Y(py + ph)), (Runnable) () -> { }});
        roundRect(c, px, py, pw, ph, 14, 0xFF1B1A19);
        // beta.4-5 (Michael 12/11, his photo: "EverSignal 1.0.20-b…" cut off beside the QR): the version is the
        // title, across the top of the box, so it always fits; the QR and the line sit below it
        fitText(c, "EverSignal " + notesPhoneVersion, px + 24, py + 40, 22, hanken600, Color.WHITE, pw - 48);
        float qx = px + 24, qy = py + 64;
        roundRect(c, qx, qy, qs, qs, 12, Color.WHITE);
        Bitmap b = qrBitmap(phoneQr);
        if (b != null) {
            float innerPx = (qs - 20) * s;
            int mod = Math.max(1, (int) Math.floor(innerPx / b.getWidth()));
            float sizePx = mod * b.getWidth();
            float left = (float) Math.floor(X(qx + qs / 2f) - sizePx / 2f), topPx = (float) Math.floor(Y(qy + qs / 2f) - sizePx / 2f);
            Paint qp = new Paint();
            qp.setFilterBitmap(false); qp.setAntiAlias(false);
            c.drawBitmap(b, null, new RectF(left, topPx, left + sizePx, topPx + sizePx), qp);
        } else {
            drawCentered(c, "QR code unavailable", qx, qy, qs, qs, 13, hanken500, DARK_TEXT);
        }
        float tx = qx + qs + 24, tw = px + pw - 24 - tx, ty = qy + 24;
        for (String line : wrap("Scan with your phone to read or translate the full notes.", 16, hanken400, tw)) {
            text(c, line, tx, ty, 16, hanken400, 0xD9FFFFFF, tw + 4); ty += 24;
        }
        float bw = measure("Close", 17, hanken600) + 36, bh = 40, bxx = px + pw - 24 - bw, byy = py + ph - bh - 20;
        roundRect(c, bxx, byy, bw, bh, bh / 2, 0x1AFFFFFF);
        drawCentered(c, "Close", bxx, byy, bw, bh, 17, hanken600, Color.WHITE);
        hit(bxx, byy, bw, bh, back);
    }

    private void drawProgress(Canvas c, Poller.Snapshot sn, float x, float y, float w, float size) {
        Track t = sn.track;
        if (t != null && t.input) return;   // IN2: no track position on an input (it read 0:00 under an empty bar)
        long pos = position(sn);
        float frac = t.durationMs > 0 ? Math.min(1f, pos / (float) t.durationMs) : 0;
        roundRect(c, x, y, w, 4, 2, 0x24FFFFFF);
        float bf = bufferFrac(t.bufferMs, pos, t.durationMs);
        if (bf > 0) roundRect(c, x, y, w * bf, 4, 2, BUFFER_COLOUR);
        if (frac > 0) roundRect(c, x, y, w * frac, 4, 2, LIGHT);
        seekHit(sn, x, y, w);
        text(c, mss(pos), x, y + 4 + 6 + size, size, mono400, 0x9EFFFFFF, 90);
        String total = t.durationMs > 0 ? mss(t.durationMs) : "";
        float tw = measure(total, size, mono400);
        text(c, total, x + w - tw, y + 4 + 6 + size, size, mono400, 0x9EFFFFFF, tw + 2);
    }

    // ---- 1.0.16: seeking (Michael: tap the Simple bar; #838 Pierre C.: tap a lyric line, a bar under the lyrics)
    private float tapX;   // set on ACTION_UP before the hit runs, so a bar knows where along it you tapped
    static final long SEEK_SETTLE_MS = 3000;   // no seek in a track's first 3 s: on 1.5.90 a seek right after load
                                               // went silent while the player still said "playing" (Zidoo 103694)
    /** A fingertip-high tap strip around a thin bar at (x, y, w): the tap position becomes the time. */
    private void seekHit(Poller.Snapshot sn, float x, float y, float w) {
        Track t = sn.track;
        if (t == null || t.durationMs <= 0 || !t.canSeek) return;
        final float left = X(x), width = w * s;
        hit(x, y - 10, w, 24, () -> {
            float f = Math.max(0f, Math.min(1f, (tapX - left) / width));
            seek(Math.round(f * t.durationMs));
        });
    }

    /** One seek: guarded, then shown at once (the next poll confirms it). */
    private void seek(long ms) {
        Poller.Snapshot sn = snap;
        if (sn == null || sn.track == null) return;
        Track t = sn.track;
        if (!t.canSeek || t.durationMs <= 0) { toast("This track can't be skipped through"); return; }
        if (position(sn) < SEEK_SETTLE_MS) { toast("One moment, the track just started"); return; }
        ms = Math.max(0, Math.min(ms, t.durationMs - 1000));
        actions.seekTo(ms);
        t.positionMs = ms; sn.stateAt = System.currentTimeMillis();
        invalidate();
    }

    private static long position(Poller.Snapshot sn) {
        Track t = sn.track;
        long pos = t.positionMs;
        if (t.state == 3) pos += System.currentTimeMillis() - sn.stateAt;
        return t.durationMs > 0 ? Math.min(pos, t.durationMs) : pos;
    }

    private static String mss(long ms) {
        long sec = ms / 1000;
        return (sec / 60) + ":" + String.format(Locale.US, "%02d", sec % 60);
    }

    // ================================================================ Detail header + page 1 (Overview, as approved)

    private void drawDetail(Canvas c, Poller.Snapshot sn) {
        Track t = sn.track;
        p.reset(); p.setColor(0x8C080808);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        if (page == FEEDBACK_PAGE) { drawSettings(c, sn); return; }   // 1.0.12-3: Settings v3, own header

        float navLeft = drawNav(c, t);
        float px = navLeft - 12 - NAV_H;
        drawRoundButton(c, px, NAV_Y, NAV_H, true, t.state == 3 ? "pause" : "play");
        hit(px, NAV_Y, NAV_H, NAV_H, actions::playPause);

        float hx = 16, hy = 10;
        drawCover(c, sn.cover, hx, hy + 1, 50, 6, false);
        hit(hx, hy + 1, 50, 50, actions::openViewer);
        fitText(c, t.title == null ? "" : t.title, hx + 62, hy + 21, 20, hanken600, Color.WHITE, px - hx - 62 - 12);
        float by = hy + 31, bx = hx + 62;
        if (t.badge != Track.Badge.NONE) {
            tp.setTypeface(hanken600); tp.setTextSize(14 * s);
            float tw = tp.measureText(t.badgeText) / s;
            int col = badgeColor(t.badge);
            float bw = 7 + 6 + 6 + tw + 9;
            roundRect(c, bx, by, bw, 21, 10.5f, (col & 0x00FFFFFF) | 0x26000000);
            boolean checking = t.badge == Track.Badge.CHECKING;
            p.reset(); p.setAntiAlias(true); p.setColor(checking ? pulse(col) : col);
            c.drawCircle(X(bx + 7 + 3), Y(by + 10.5f), 3 * s, p);
            tp.setColor(col);
            c.drawText(t.badgeText, X(bx + 19), Y(by + 15.5f), tp);
            if (!checking) hit(bx, by, bw, 21, () -> showInfo(t));
            bx += bw + 10;
        }
        long pos = position(sn);
        float frac = t.durationMs > 0 ? Math.min(1f, pos / (float) t.durationMs) : 0;
        // 1.0.10: the bar gives way first, so the time never runs under the pause button
        // IN2: an input has no track position, so no time and no bar (it read "0:00 / –")
        String time = t.input ? "" : mss(pos) + " / " + (t.durationMs > 0 ? mss(t.durationMs) : "–");
        float timeW = measure(time, 14, mono400), room = px - 10 - bx;
        float barW = Math.min(200, room - timeW - 18);
        if (barW >= 30 && !t.input) {
            roundRect(c, bx, by + 9, barW, 3, 1.5f, 0x24FFFFFF);
            float bf = bufferFrac(t.bufferMs, pos, t.durationMs);
            if (bf > 0) roundRect(c, bx, by + 9, barW * bf, 3, 1.5f, BUFFER_COLOUR);
            if (frac > 0) roundRect(c, bx, by + 9, barW * frac, 3, 1.5f, LIGHT);
            bx += barW + 10;
        }
        text(c, time, bx, by + 15.5f, 14, mono400, 0xB3FFFFFF, Math.max(0, px - 4 - bx));

        drawDots(c);
        if (page == LEVEL_PAGE) { drawLevelPage(c, sn); return; }
        if (page > 0) { drawStatsPage(c, sn); return; }

        // Two columns, zoomed, scrolling. What you check at the rack comes first: Music + Source | Signal path;
        // then Session + Link | Device further down.
        beginContent(c);
        float musicH = 27 + 48 + (t.tags.isEmpty() ? 0 : 19) + 9 * 16.5f + 10, sourceH = 118, sessH = 268, linkH = 96, signalH = 388;
        float gap = 8;
        if (columns() == 3) {
            // wide screens (T10): Music + Source + Link | Signal path | Session + Device
            float cw = (contentW() - 2 * gap) / 3, xa = 0, xb = cw + gap, xc = 2 * (cw + gap);
            float ya = 0, yb = 0, yc = 0;
            drawMusic(c, sn, xa, ya, cw, musicH); ya += musicH + gap;
            drawSource(c, t, xa, ya, cw, sourceH); ya += sourceH + gap;
            drawLink(c, sn, xa, ya, cw, linkH); ya += linkH;
            drawSignal(c, t, xb, yb, cw, signalH); yb += signalH;
            drawSession(c, sn.session, xc, yc, cw, sessH); yc += sessH + gap;
            float deviceH = deviceHeight(sn.device, cw);
            drawDevice(c, sn.device, xc, yc, cw, deviceH); yc += deviceH;
            endContent(c, Math.max(ya, Math.max(yb, yc)));
            return;
        }
        float cw = (contentW() - gap) / 2, xa = 0, xb = cw + gap;
        float ya = 0, yb = 0;
        drawMusic(c, sn, xa, ya, cw, musicH); ya += musicH + gap;
        drawSource(c, t, xa, ya, cw, sourceH); ya += sourceH + gap;
        drawSession(c, sn.session, xa, ya, cw, sessH); ya += sessH + gap;
        drawLink(c, sn, xa, ya, cw, linkH); ya += linkH;
        drawSignal(c, t, xb, yb, cw, signalH); yb += signalH + gap;
        float deviceH = deviceHeight(sn.device, cw);
        drawDevice(c, sn.device, xb, yb, cw, deviceH); yb += deviceH;
        endContent(c, Math.max(ya, yb));
    }

    private float panel(Canvas c, String heading, float x, float y, float w, float h) {
        roundRect(c, x, y, w, h, 10, 0x0AFFFFFF);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 10, 0x12FFFFFF, 1);
        tp.setTypeface(hanken600); tp.setTextSize(10 * s); tp.setColor(ACCENT); tp.setLetterSpacing(0.16f);
        c.drawText(heading.toUpperCase(Locale.US), X(x + 11), Y(y + 9 + 9), tp);
        tp.setLetterSpacing(0);
        return y + 9 + 12 + 6;
    }

    /** Height of one key/value row: 1 line if both fit, else the value wraps in full under the key (never cut off). */
    private float rowH(String key, String value, float w) {
        String v = value == null ? "N/A" : value;
        float kw = measure(key, 11.5f, hanken400), vw = measure(v, 11.5f, mono400);
        return kw + 8 + vw <= w ? 16.5f : 16.5f + wrapLines(v, w - 8, 11.5f).size() * 16.5f;
    }

    private float row(Canvas c, String key, String value, float x, float y, float w) {
        boolean na = value == null;
        String v = na ? "N/A" : value;
        int vc = na ? 0x4DFFFFFF : 0xEBFFFFFF;
        float kw = measure(key, 11.5f, hanken400), vw = measure(v, 11.5f, mono400);
        if (kw + 8 + vw <= w) {
            text(c, key, x, y + 12, 11.5f, hanken400, 0x80FFFFFF, w);
            text(c, v, x + w - vw, y + 12, 11.5f, mono400, vc, vw + 2);
            return y + 16.5f;
        }
        text(c, key, x, y + 12, 11.5f, hanken400, 0x80FFFFFF, w);
        float ly = y + 16.5f;
        for (String line : wrapLines(v, w - 8, 11.5f)) {      // left-aligned under the label, as many lines as it takes
            text(c, line.trim(), x + 8, ly + 12, 11.5f, mono400, vc, w - 8);
            ly += 16.5f;
        }
        return ly;
    }

    private float divider(Canvas c, float x, float y, float w) {
        p.reset(); p.setColor(0x14FFFFFF);
        c.drawRect(X(x), Y(y + 4), X(x + w), Y(y + 5), p);
        return y + 8;
    }

    private void drawMusic(Canvas c, Poller.Snapshot sn, float x, float y, float w, float h) {
        Track t = sn.track;
        float iy = panel(c, "Music", x, y, w, h), ix = x + 11, iw = w - 22;
        text(c, t.title == null ? "N/A" : t.title, ix, iy + 11, 12.5f, hanken600, Color.WHITE, iw);
        text(c, t.artist == null ? "N/A" : t.artist, ix, iy + 26, 11.5f, hanken400, 0xBFFFFFFF, iw);
        text(c, t.album == null ? "Album: N/A" : t.album, ix, iy + 41, 11.5f, hanken400, 0x8CFFFFFF, iw);
        float ty = iy + 48;
        if (!t.tags.isEmpty()) {
            float cx = ix;
            for (String tag : t.tags) {
                float tw = measure(tag, 10.5f, mono400) + 10;
                if (cx + tw > ix + iw) break;
                roundRect(c, cx, ty, tw, 15, 4, 0x24D9B48A);
                text(c, tag, cx + 5, ty + 11.5f, 10.5f, mono400, TAG_TEXT, tw);
                cx += tw + 4;
            }
            ty += 19;
        }
        float ry = ty;
        ry = row1(c, "File", sn.fileName, ix, ry, iw);
        ry = row1(c, "Size", sn.sizeBytes != null ? sn.sizeBytes : t.fileSize, ix, ry, iw);
        ry = row1(c, "Genre", sn.genre, ix, ry, iw);
        ry = row1(c, "Disc", sn.disc, ix, ry, iw);
        ry = row1(c, "Track ID", t.ownPlayer ? t.trackId : null, ix, ry, iw);
        ry = row1(c, "Album ID", t.ownPlayer && !"0".equals(t.albumId) ? t.albumId : null, ix, ry, iw);
        ry = row1(c, "Favourite", t.ownPlayer ? (t.favourite ? "Yes" : "No") : null, ix, ry, iw);
        ry = row1(c, "Lyrics", t.ownPlayer ? (t.lyrics ? "Yes" : "No") : null, ix, ry, iw);
        row1(c, "ReplayGain", t.replayGain, ix, ry, iw);
    }

    /** Single-line row (page 1 keeps the approved fixed layout; long values ellipsize). */
    private float row1(Canvas c, String key, String value, float x, float y, float w) {
        boolean na = value == null;
        String v = na ? "N/A" : value;
        text(c, key, x, y + 12, 11.5f, hanken400, 0x80FFFFFF, w * 0.5f);
        float kw = Math.min(measure(key, 11.5f, hanken400), w * 0.5f);
        tp.setTypeface(mono400); tp.setTextSize(11.5f * s);
        String shown = TextUtils.ellipsize(v, tp, (w - kw - 8) * s, TextUtils.TruncateAt.END).toString();
        float vw = tp.measureText(shown) / s;
        text(c, shown, x + w - vw, y + 12, 11.5f, mono400, na ? 0x4DFFFFFF : 0xEBFFFFFF, vw + 2);
        return y + 16.5f;
    }

    private void drawSource(Canvas c, Track t, float x, float y, float w, float h) {
        float ry = panel(c, "Source", x, y, w, h), ix = x + 11, iw = w - 22;
        ry = row1(c, "Player", t.playerLabel, ix, ry, iw);
        ry = row1(c, "Service", t.ownPlayer ? (t.service == null ? "Local library" : Track.pretty(t.service)) : t.playerLabel, ix, ry, iw);
        ry = row1(c, "Quality", t.quality, ix, ry, iw);
        ry = row1(c, "Seek", t.canSeek ? "Yes" : "No", ix, ry, iw);
        row1(c, "Queue", t.hasQueue ? "Yes" : "No", ix, ry, iw);
    }

    private void drawSignal(Canvas c, Track t, float x, float y, float w, float h) {
        float ry = panel(c, "Signal path", x, y, w, h), ix = x + 11, iw = w - 22;
        // 1.0.16-beta.8 (F1): an app's stream as the player gets it (decoded by the app), rate only when EOS is proven on
        String appRate = t.eosOn() && t.appRateHz != null ? Track.rateText(t.appRateHz, false) : null;
        ry = row1(c, "Container", t.externalApp ? (t.appCodec == null ? null : "Decoded by the app") : t.container, ix, ry, iw);
        ry = row1(c, "Codec", t.externalApp ? t.appCodec : t.codec != null ? t.codec : (t.dsd ? Track.dsdName(t.rateHz) : t.container), ix, ry, iw);
        ry = row1(c, "Sample rate", t.externalApp ? appRate : t.rateHz == null ? null : Track.rateText(t.rateHz, t.dsd), ix, ry, iw);
        ry = row1(c, "Bit depth", t.bits == null ? null : Math.round(t.bits) + "-bit", ix, ry, iw);
        ry = row1(c, "Channels", t.chText() == null ? null : t.chText().replace(" ch", ""), ix, ry, iw);
        ry = row1(c, "Bitrate", t.bitrate, ix, ry, iw);
        ry = divider(c, ix, ry, iw);
        ry = row1(c, "Out codec", t.outCodec, ix, ry, iw);
        ry = row1(c, "Out rate", t.outRateHz == null ? null : Track.rateText(t.outRateHz, false), ix, ry, iw);
        ry = row1(c, "Out bit depth", null, ix, ry, iw);
        ry = row1(c, "Interface", t.iface, ix, ry, iw);
        // 1.0.16-beta.8: never "No" for an app; the player's MQA flag drops out mid-track there (2026-11-29)
        ry = row1(c, "MQA", t.externalApp ? (t.mqaOut ? "Flagged by the player" : t.outCodec == null ? null : "Not reported")
            : t.mqaOut ? "Yes" : (t.outCodec == null ? null : "No"), ix, ry, iw);
        ry = row1(c, "DSD", t.dsd ? (t.outCodec == null ? null : Track.isDsdCodec(t.outCodec) ? "Native" : Track.isDopCodec(t.outCodec) ? "Via DoP" : "Converted") : null, ix, ry, iw);
        ry = row1(c, "SACD area", t.sacdArea, ix, ry, iw);
        ry = row1(c, "EOS", !t.externalApp ? "Not in this path" : t.eosOn() ? "On (from the output rate)" : t.eosOffMaybe() ? Track.EOS_192_SHORT : "Can't be read", ix, ry, iw);
        ry = divider(c, ix, ry, iw);
        ry = row1(c, "EQ", t.eq ? (t.eqApplied() ? "On" : "On, bypassed") : "Off", ix, ry, iw);
        ry = row1(c, "DSP", t.dsp ? "On" : "Off", ix, ry, iw);
        ry = row1(c, "Subwoofer", t.sub ? "On" : "Off", ix, ry, iw);
        ry = divider(c, ix, ry, iw);
        ry = row1(c, "Volume", t.volume, ix, ry, iw);
        ry = row1(c, "Mute", t.mute ? "On" : "Off", ix, ry, iw);
        row1(c, "Passthrough", t.passthroughText(), ix, ry, iw);   // 1.0.18-beta.3 (B5): isLock is the Passthrough flag
    }

    private void drawDevice(Canvas c, Poller.Device d, float x, float y, float w, float h) {
        float ry = panel(c, "Device", x, y, w, h), ix = x + 11, iw = w - 22;
        synchronized (d) {
            ry = row1(c, "Model", d.model, ix, ry, iw);
            ry = row1(c, "Firmware", d.firmware, ix, ry, iw);
            ry = row1(c, "Android", d.android, ix, ry, iw);
            ry = row1(c, "Memory", d.ram, ix, ry, iw);
            ry = row1(c, "Storage", d.flash, ix, ry, iw);
            ry = row1(c, "Brightness", d.brightness, ix, ry, iw);
            ry += 6;
            label(c, "INPUTS", ix, ry + 9, 10.5f);
            ry = chips(c, d.inputs, d.inputIndex, ix, ry + 14, iw);
            ry += 6;
            label(c, "OUTPUTS", ix, ry + 9, 10.5f);
            ry = chips(c, d.outputs, d.outputIndex, ix, ry + 14, iw);
            // 1.0.4: never above the last chip row (models with more inputs wrapped into the footer)
            float fy = Math.max(y + h - 9 - 44, ry + 6);
            p.reset(); p.setColor(0x14FFFFFF);
            c.drawRect(X(ix), Y(fy), X(ix + iw), Y(fy + 1), p);
            String active = d.outputIndex >= 0 && d.outputIndex < d.outputs.size() ? d.outputs.get(d.outputIndex) : "Output";
            // 1.0.15-beta.3 (Pierre C., Michael picked H1): this is the player's own claim, passed through as reported
            // (outputInfo.format / sampleRate); "8ch" on the A6's HDMI is in doubt, so say whose words they are
            text(c, active + ", per the Eversolo", ix, fy + 15, 10.5f, hanken500, 0x80FFFFFF, iw);
            text(c, d.capFormat == null ? "N/A" : d.capFormat, ix, fy + 29, 11, mono400, 0xEBFFFFFF, iw);
            text(c, d.capMax == null ? "" : d.capMax, ix, fy + 42, 11, mono400, 0x9EFFFFFF, iw);
        }
    }

    /**
     * Height the Overview's Device panel needs: 300 on the A6, taller when a model lists more inputs or outputs
     * than fit on the A6's rows (1.0.4; seen on a model with six inputs). Mirrors drawDevice's layout:
     * header 27, six rows of 16.5, two chip blocks with their labels, then the "can do" footer.
     */
    private float deviceHeight(Poller.Device d, float w) {
        float iw = w - 22;
        synchronized (d) {
            return Math.max(300, 27 + 6 * 16.5f + 6 + 14 + chipsHeight(d.inputs, d.inputIndex, iw)
                + 6 + 14 + chipsHeight(d.outputs, d.outputIndex, iw) + 6 + 44 + 9);
        }
    }

    /** Height of a chip block, wrapped exactly as chips() wraps it. */
    private float chipsHeight(List<String> names, int active, float w) {
        float cx = 0, rows = 1;
        for (int i = 0; i < names.size(); i++) {
            String lbl = (i == active ? "● " : "") + names.get(i);
            float cw = measure(lbl, 10.5f, mono400) + 12;
            if (cx > 0 && cx + cw > w) { cx = 0; rows++; }
            cx += cw + 4;
        }
        return rows * 19;
    }

    private float chips(Canvas c, List<String> names, int active, float x, float y, float w) {
        float cx = x, cy = y;
        for (int i = 0; i < names.size(); i++) {
            boolean on = i == active;
            String lbl = (on ? "● " : "") + names.get(i);
            float cw = measure(lbl, 10.5f, mono400) + 12;
            if (cx > x && cx + cw > x + w) { cx = x; cy += 19; }
            if (on) roundRect(c, cx, cy, cw, 16, 4, CHIP_GREEN);
            else strokeRect(c, cx + 0.5f, cy + 0.5f, cw - 1, 15, 4, 0x29FFFFFF, 1);
            text(c, lbl, cx + 6, cy + 12, 10.5f, mono400, on ? 0xFF0B1A10 : 0x99FFFFFF, cw);
            cx += cw + 4;
        }
        return cy + 19;
    }

    private void drawSession(Canvas c, Session ss, float x, float y, float w, float h) {
        float ry = panel(c, "Session · today", x, y, w, h), ix = x + 11, iw = w - 22;
        if (ss == null) return;
        long mins = ss.listenedMs / 60000;
        String time = mins >= 60 ? (mins / 60) + " h " + (mins % 60) + " m" : mins + " m";
        text(c, time, ix, ry + 20, 22, mono500, Color.WHITE, iw);
        text(c, "listened · " + ss.tracks + (ss.tracks == 1 ? " track" : " tracks"), ix, ry + 36, 11, hanken400, 0x9EFFFFFF, iw);
        float by = ry + 46;
        long total = ss.hiresMs + ss.cdMs + ss.dsdMs + ss.lossyMs;
        long[] parts = {ss.hiresMs, ss.cdMs, ss.dsdMs, ss.lossyMs};
        int[] cols = {GREEN, BLUE, AMBER, ORANGE};
        String[] names = {"Hi-res", "CD", "DSD", "Lossy"};
        if (total > 0) {
            float bx = ix;
            int n = 0;
            for (long v : parts) if (v > 0) n++;
            float avail = iw - 2 * Math.max(0, n - 1);
            for (int i = 0; i < 4; i++) {
                if (parts[i] <= 0) continue;
                float sw = avail * parts[i] / total;
                roundRect(c, bx, by, sw, 6, 3, cols[i]);
                bx += sw + 2;
            }
        } else roundRect(c, ix, by, iw, 6, 3, 0x1AFFFFFF);
        float ly = by + 14;
        for (int i = 0; i < 4; i++) {
            float lx = ix + (i % 2) * (iw / 2);
            float yy = ly + (i / 2) * 16;
            p.reset(); p.setAntiAlias(true); p.setColor(cols[i]);
            c.drawCircle(X(lx + 3), Y(yy + 5), 3 * s, p);
            String pct = total > 0 ? Math.round(parts[i] * 100.0 / total) + "%" : "–";
            text(c, names[i] + " " + pct, lx + 10, yy + 9, 10.5f, hanken400, 0xBFFFFFFF, iw / 2 - 10);
        }
        float hy = ly + 40;
        label(c, "HIGHEST TODAY", ix, hy + 9, 10.5f);
        String top = ss.maxDsdHz > 0 ? Track.dsdName(ss.maxDsdHz) + " · " + Track.rateText(ss.maxDsdHz, true)
            : ss.maxPcmHz > 0 ? "PCM " + Track.rateText(ss.maxPcmHz, false) : "N/A";
        text(c, top, ix, hy + 26, 12, mono500, Color.WHITE, iw);
        if (ss.maxDsdHz > 0 && ss.maxPcmHz > 0) text(c, "PCM " + Track.rateText(ss.maxPcmHz, false), ix, hy + 41, 11, mono400, 0x9EFFFFFF, iw);
        float ry2 = hy + 54;
        label(c, "BITRATE TODAY", ix, ry2 + 9, 10.5f);
        String br = ss.maxBps > 0 ? Track.bpsText(ss.minBps) + " – " + Track.bpsText(ss.maxBps) : "N/A";
        text(c, br, ix, ry2 + 26, 12, mono500, Color.WHITE, iw);
        text(c, "lowest – highest file", ix, ry2 + 40, 10.5f, hanken400, 0x8CFFFFFF, iw);
    }

    private void drawLink(Canvas c, Poller.Snapshot sn, float x, float y, float w, float h) {
        float ry = panel(c, "Link", x, y, w, h), ix = x + 11, iw = w - 22;
        ry = row1(c, "Refresh", sn.online ? sn.rttMs + " ms" : null, ix, ry, iw);
        long ago = sn.lastUpdate == 0 ? -1 : (System.currentTimeMillis() - sn.lastUpdate) / 1000;
        ry = row1(c, "Last update", ago < 0 ? null : ago + " s ago", ix, ry, iw);
        float ey = ry;
        ry = row1(c, "Errors", String.valueOf(sn.errors), ix, ry, iw);
        if (sn.errors == 0) {
            tp.setTypeface(mono400); tp.setTextSize(11.5f * s);
            float vw = tp.measureText("0") / s;
            text(c, "0", ix + iw - vw, ey + 12, 11.5f, mono400, GREEN, vw + 2);
        }
        // 1.0.10: Stay in front moved to the Settings & about page (it was hard to find here)
    }

    // ================================================================ Detail carousel: stats pages

    /**
     * A block on a stats page. Placement (fill the screen above the fold):
     * FULL = full width across the top; FLOW = into the currently shortest column; STICK = right under the
     * section before it (same column) when that still fits the screen, else into the shortest column.
     * Sections are never hidden: N/A rows stay ("stats for nerds ... another source might have it").
     */
    static final int FULL = -1, FLOW = 0, STICK = 1;

    private static final class Section {
        final String title;
        final int kind;
        boolean list;                                       // chips drawn one per row (Track flags only)
        boolean rowsFirst;                                  // 1.0.12.13: rows, then text, then wraps (Dynamic range)
        boolean buttonsTop;                                 // 1.0.15-beta.3: buttons right under the rows (rowsFirst only)
        float wrapSize = 11;                                // 1.0.12.15: smaller explanation text (Dynamic range)
        final List<String[]> rows = new ArrayList<>();
        final List<String> text = new ArrayList<>();
        final List<String[]> wraps = new ArrayList<>();     // {key, value}: value wrapped in full
        final List<String[]> chips = new ArrayList<>();     // {label, raw or null, "true"/"false"}
        final List<Object[]> buttons = new ArrayList<>();   // 1.0.12.12: {label, Runnable}, one row at the bottom
        Section button(String label, Runnable r) { buttons.add(new Object[]{label, r}); return this; }
        Section(String title, int kind) { this.title = title; this.kind = kind; }
        Section row(String k, String v) { rows.add(new String[]{k, v}); return this; }
        Section wrap(String k, String v) { if (v != null) wraps.add(new String[]{k, v}); return this; }
        /** EL1: one coloured verdict line above everything else (the Rip section). */
        String lead;
        int leadColor;
        boolean empty() { return lead == null && rows.isEmpty() && text.isEmpty() && wraps.isEmpty() && chips.isEmpty() && buttons.isEmpty(); }
    }

    private void drawDots(Canvas c) {
        int n = carousel();
        float d = 7, gap = 10, total = n * d + (n - 1) * gap;
        float x = (vw - total) / 2f, y = 469;
        if (page == FEEDBACK_PAGE) { text(c, PAGES[page], 16, y + 8, 13, hanken500, 0x99FFFFFF, 330); return; }
        // VN1 (Michael 12/13: "so we can clearly see what version they are running"): the version, bottom right, on every
        // Detail page but the first (its swipe hint sits there). It stays: a tester's photo should always show it.
        if (page != 0) {
            String ver = "EverSignal " + BuildConfig.VERSION_NAME;
            text(c, ver, vw - 16 - measure(ver, 12, hanken400), y + 8, 12, hanken400, 0x59FFFFFF, 260);
        }
        // PD1: shown for 5 s after arriving, a swipe or a touch, then faded out (and not tappable while hidden)
        long now = System.currentTimeMillis();
        if (page != dotsPage) { dotsPage = page; dotsAt = now; }
        long since = now - dotsAt;
        float a = dotsAlpha(since);
        if (a < 1f && a > 0f) redrawIn(16);
        else if (a == 1f) redrawIn(DOTS_SHOW_MS - since + 1);
        if (a <= 0f) return;
        for (int i = 0; i < n; i++) {
            p.reset(); p.setAntiAlias(true); p.setColor(alpha(i == page ? LIGHT : 0x40FFFFFF, a));
            c.drawCircle(X(x + d / 2), Y(y + d / 2), d / 2 * s, p);
            final int target = i;
            hit(x - 4, y - 6, d + 8, d + 12, () -> { page = target; invalidate(); });
            x += d + gap;
        }
        text(c, (page + 1) + " / " + n + "  " + PAGES[page], 16, y + 8, 13, hanken500, alpha(0x99FFFFFF, a), 330);
        // 1.0.20: the hint names the next page, so Dynamic range is found from the first screen of Detail
        if (page == 0) text(c, SWIPE_HINT, vw - 16 - measure(SWIPE_HINT, 13, hanken500), y + 8, 13, hanken500, alpha(0x73FFFFFF, a), 260);
    }

    private void drawStatsPage(Canvas c, Poller.Snapshot sn) {
        List<Section> sections;
        switch (page) {
            case 1: sections = drPage(sn); break;   // 1.0.20
            case 2: sections = trackPage(sn); break;
            case 3: sections = queuePage(sn); break;
            case 4: sections = devicePage(sn); break;
            default: sections = ioPage(sn);
        }
        // virtual (zoomed) coordinates: 0..contentW() wide, y from the top of the scrolled content
        final int n = columns();
        final float gap = 8, fullW = contentW(), colW = (fullW - (n - 1) * gap) / n, viewH = contentH();
        // fix10 (Michael): "Measure again" clears a long list, so jump back to the top of Dynamic range first
        if (drScrollTop) {
            drScrollTop = false;
            float ty = 0;
            for (Section sec : sections) {
                if (sec.kind != FULL) continue;
                if ("Dynamic range".equals(sec.title)) { if (scroll[page] > ty) scroll[page] = ty; break; }
                ty += sectionHeight(sec, fullW) + gap;
            }
        }
        // 1.0.16-beta.1 (Michael): while an album is measuring, keep the newest result in view. The list is the
        // bottom of the Dynamic range section, so keep that edge on screen. Only ever scrolls DOWN; scrolling up by
        // hand pauses it (so you can read earlier tracks), scrolling back to the bottom resumes it.
        drFollowTarget = -1;
        if (drAlbum != null && drAlbum.running) {
            float ty = 0;
            for (Section sec : sections) {
                if (sec.kind != FULL) continue;
                float sh = sectionHeight(sec, fullW);
                if ("Dynamic range".equals(sec.title)) { drFollowTarget = Math.max(0, ty + sh + DR_FOLLOW_MARGIN - viewH); break; }
                ty += sh + gap;
            }
            if (drFollowTarget >= 0 && !drFollowPaused && scroll[page] < drFollowTarget) scroll[page] = drFollowTarget;
        }
        float off = scroll[page];
        beginContent(c);
        float fy = 0;
        for (Section sec : sections) {
            if (sec.kind != FULL) continue;
            float h = sectionHeight(sec, fullW);
            drawSection(c, sec, 0, fy, fullW, h);
            fy += h + gap;
        }
        float[] colY = new float[n];
        java.util.Arrays.fill(colY, fy);
        int prevCol = -1;
        for (Section sec : sections) {
            if (sec.kind == FULL) continue;
            float h = sectionHeight(sec, colW);
            int col = shortest(colY);
            if (sec.kind == STICK && prevCol >= 0 && colY[prevCol] + h <= viewH) col = prevCol;
            float x = col * (colW + gap), y = colY[col];
            if (y + h > off - 20 && y < off + viewH + 20) drawSection(c, sec, x, y, colW, h);
            colY[col] += h + gap;
            prevCol = col;
        }
        float bottom = 0;
        for (float y : colY) bottom = Math.max(bottom, y);
        endContent(c, bottom);
    }

    /** The column with the least content so far; ties go to the leftmost (keeps reading order). */
    private static int shortest(float[] colY) {
        int best = 0;
        for (int i = 1; i < colY.length; i++) if (colY[i] < colY[best] - 0.5f) best = i;
        return best;
    }

    private static final float LIST_ROW = 29;

    private List<String> wrapLines(String v, float widthDp, float size) {
        List<String> out = new ArrayList<>();
        tp.setTypeface(mono400); tp.setTextSize(size * s);
        String rest = v;
        while (!rest.isEmpty()) {
            int n = tp.breakText(rest, true, widthDp * s, null);
            if (n <= 0) break;
            if (n < rest.length()) {            // prefer a word break; URLs/paths without spaces still break anywhere
                int sp = rest.lastIndexOf(' ', n);
                if (sp > n / 2) n = sp + 1;
            }
            out.add(rest.substring(0, n));
            rest = rest.substring(n);
        }
        return out;
    }

    private static final float CHIP_H = 34, CHIP_GAP = 4;

    private float chipW(String[] ch) {
        float a = measure(ch[0], 11, hanken500), b = ch[1] == null ? 0 : measure(ch[1], 10, mono400);
        return Math.max(a, b) + 14;
    }

    private int chipRows(List<String[]> chips, float w) {
        int rows = 1;
        float cx = 0;
        for (String[] ch : chips) {
            float cw = chipW(ch);
            if (cx + cw > w && cx > 0) { rows++; cx = 0; }
            cx += cw + CHIP_GAP;
        }
        return rows;
    }

    private float sectionHeight(Section sec, float w) {
        float iw = w - 22, h = 27 + 9;
        if (sec.lead != null) h += wrap(sec.lead, LEAD_SIZE, hanken600, iw).size() * LEAD_LINE + 6;
        h += sec.text.size() * 15;
        for (String[] r : sec.rows) h += rowH(r[0], r[1], iw);
        for (String[] wr : sec.wraps) h += (wr[0] == null ? 0 : 15) + wrapLines(wr[1], iw, sec.wrapSize).size() * (sec.wrapSize + 3) + 2;
        if (!sec.chips.isEmpty()) h += sec.list ? sec.chips.size() * LIST_ROW + 2 : chipRows(sec.chips, iw) * (CHIP_H + CHIP_GAP) + 2;
        if (sec.empty()) h += 15;
        if (!sec.buttons.isEmpty()) h += BTN_H + 8;
        if (sec.rowsFirst) h += (sec.text.isEmpty() ? 0 : 8) + (sec.wraps.isEmpty() ? 0 : 8);   // the dividers
        return h;
    }

    private float drawWraps(Canvas c, Section sec, float ix, float ry, float iw) {
        for (String[] wr : sec.wraps) {
            if (wr[0] != null) { text(c, wr[0], ix, ry + 11, 11.5f, hanken400, 0x80FFFFFF, iw); ry += 15; }
            int q = wr[1].indexOf('?');     // the query part (a signed token) is drawn dimmer
            int at = 0;
            for (String line : wrapLines(wr[1], iw, sec.wrapSize)) {
                float lx = ix;
                tp.setTypeface(mono400); tp.setTextSize(sec.wrapSize * s);
                int split = q < 0 ? line.length() : Math.max(0, Math.min(line.length(), q - at));
                String a = line.substring(0, split), b = line.substring(split);
                if (!a.isEmpty()) { tp.setColor(0xEBFFFFFF); c.drawText(a, X(lx), Y(ry + sec.wrapSize), tp); lx += tp.measureText(a) / s; }
                if (!b.isEmpty()) { tp.setColor(0x66FFFFFF); c.drawText(b, X(lx), Y(ry + sec.wrapSize), tp); }
                at += line.length();
                ry += sec.wrapSize + 3;
            }
            ry += 2;
        }
        return ry;
    }

    private float drawText(Canvas c, Section sec, float ix, float ry, float iw) {
        for (String line : sec.text) {
            int tab = line.indexOf('	');
            if (tab < 0) { text(c, line, ix, ry + 11, 11, mono400, 0xEBFFFFFF, iw); ry += 15; continue; }
            // "title · artist" on the left (cut with … if needed), the format right-aligned and dimmer
            String right = line.substring(tab + 1);
            float rw = right.isEmpty() ? 0 : measure(right, 11, mono400);
            text(c, line.substring(0, tab), ix, ry + 11, 11, mono400, 0xEBFFFFFF, iw - rw - (rw > 0 ? 10 : 0));
            if (rw > 0) text(c, right, ix + iw - rw, ry + 11, 11, mono400, 0x99FFFFFF, rw + 2);
            ry += 15;
        }
        return ry;
    }

    private static final float BTN_H = 26;

    private void drawButtons(Canvas c, Section sec, float bx, float byy) {
        for (Object[] b : sec.buttons) {
            String label = (String) b[0];
            float bw = measure(label, 11.5f, hanken600) + 24;
            roundRect(c, bx, byy, bw, BTN_H, BTN_H / 2, 0x1FFFFFFF);
            strokeRect(c, bx + 0.5f, byy + 0.5f, bw - 1, BTN_H - 1, BTN_H / 2, 0x33FFFFFF, 1);
            text(c, label, bx + 12, byy + 17, 11.5f, hanken600, LIGHT, bw);
            final Runnable r = (Runnable) b[1];
            hit(bx, byy, bw, BTN_H, () -> { r.run(); invalidate(); });
            bx += bw + 8;
        }
    }

    private static final float LEAD_SIZE = 13, LEAD_LINE = 18;

    private void drawSection(Canvas c, Section sec, float x, float y, float w, float h) {
        float ry = panel(c, sec.title, x, y, w, h), ix = x + 11, iw = w - 22;
        if (sec.lead != null) {   // EL1: the verdict, coloured, then the rows
            for (String line : wrap(sec.lead, LEAD_SIZE, hanken600, iw)) { text(c, line, ix, ry + LEAD_SIZE, LEAD_SIZE, hanken600, sec.leadColor, iw + 4); ry += LEAD_LINE; }
            ry += 6;
        }
        // 1.0.12.12: action buttons along the bottom of the panel; 1.0.15-beta.3: or right under the rows (buttonsTop)
        if (!sec.buttons.isEmpty() && !sec.buttonsTop) drawButtons(c, sec, ix, y + h - 9 - BTN_H);
        if (sec.rowsFirst) {
            for (String[] r : sec.rows) ry = row(c, r[0], r[1], ix, ry, iw);
            if (!sec.buttons.isEmpty() && sec.buttonsTop) { drawButtons(c, sec, ix, ry + 4); ry += BTN_H + 8; }
            if (!sec.text.isEmpty()) ry = divider(c, ix, ry, iw);    // 1.0.12.14: results | list | explanation
            ry = drawText(c, sec, ix, ry, iw);
            if (!sec.wraps.isEmpty()) ry = divider(c, ix, ry, iw);
            ry = drawWraps(c, sec, ix, ry, iw);
        } else {
            ry = drawWraps(c, sec, ix, ry, iw);
            ry = drawText(c, sec, ix, ry, iw);
            for (String[] r : sec.rows) ry = row(c, r[0], r[1], ix, ry, iw);
        }
        if (sec.empty()) text(c, "None reported", ix, ry + 11, 11, mono400, 0x4DFFFFFF, iw);
        if (sec.list) {
            // one flag per row: pretty name, raw name dimmer under it, state on the right (Track flags)
            float cy = ry + 2;
            for (String[] ch : sec.chips) {
                boolean on = "true".equalsIgnoreCase(ch[2]);
                String state = on ? "Yes" : "No";
                float sw = measure(state, 11, mono500);
                text(c, ch[0], ix, cy + 11, 11, hanken500, on ? 0xEBFFFFFF : 0x99FFFFFF, iw - sw - 12);
                if (ch[1] != null) text(c, ch[1], ix, cy + 24, 10, mono400, 0x73FFFFFF, iw - sw - 12);
                text(c, state, ix + iw - sw, cy + 15, 11, mono500, on ? GREEN : 0x66FFFFFF, sw + 2);
                cy += LIST_ROW;
            }
            return;
        }
        if (!sec.chips.isEmpty()) {
            float cx = ix, cy = ry + 2;
            for (String[] ch : sec.chips) {
                boolean on = "true".equalsIgnoreCase(ch[2]);
                float cw = chipW(ch);
                if (cx + cw > ix + iw && cx > ix) { cx = ix; cy += CHIP_H + CHIP_GAP; }
                if (on) roundRect(c, cx, cy, cw, CHIP_H, 5, 0x3D4CC27A);
                else strokeRect(c, cx + 0.5f, cy + 0.5f, cw - 1, CHIP_H - 1, 5, 0x24FFFFFF, 1);
                boolean two = ch[1] != null;
                text(c, ch[0], cx + 7, cy + (two ? 14 : 21.5f), 11, hanken500, on ? GREEN : 0x99FFFFFF, cw);
                if (two) text(c, ch[1], cx + 7, cy + 28, 10, mono400, on ? 0xA65FD08B : 0x73FFFFFF, cw);
                cx += cw + CHIP_GAP;
            }
        }
    }

    private static String v(Map<String, String> m, String k) { return m == null ? null : Flat.str(m, k); }

    /** Flag chips. pretty = pretty name with the raw name underneath (flags only). */
    private static void flags(Section sec, Map<String, String> m, String prefix, boolean pretty, String... exclude) {
        if (m == null) return;
        outer:
        for (Map.Entry<String, String> e : m.entrySet()) {
            if (!e.getKey().startsWith(prefix) || !Raw.isBool(e.getValue())) continue;
            for (String x : exclude) if (e.getKey().startsWith(x)) continue outer;
            String raw = Raw.shortKey(e.getKey());
            String name = pretty ? Names.of(raw) : null;
            sec.chips.add(name == null ? new String[]{raw, null, e.getValue()} : new String[]{name, raw, e.getValue()});
        }
    }

    /** Remaining non-flag values under prefix, as raw rows (device names, as reported). */
    private static void rest(Section sec, Map<String, String> m, String prefix, Set<String> used, String... exclude) {
        if (m == null) return;
        outer:
        for (Map.Entry<String, String> e : m.entrySet()) {
            String k = e.getKey();
            if (!k.startsWith(prefix) || used.contains(k) || Raw.isBool(e.getValue())) continue;
            for (String x : exclude) if (k.startsWith(x) || k.toLowerCase(Locale.US).contains(x.toLowerCase(Locale.US))) continue outer;
            if (e.getValue() == null || e.getValue().isEmpty()) continue;
            sec.row(k.substring(prefix.length()), e.getValue());
        }
    }

    private static Set<String> set(String... keys) { return new java.util.HashSet<>(java.util.Arrays.asList(keys)); }
    /**
     * 1.0.19-beta.13 (Justin, DMP-A8 crash on Qobuz / Spotify): the bitrate in Mbps for the Compression row, the
     * library's exact figure first, else the player's, else null. Plain ifs on purpose: the old one-line ternary mixed
     * a double and a Double, so Java unboxed the null and threw when a lossless stream had neither figure.
     */
    static Double bitrateMbps(Double exactBps, Double playerBps) {
        if (exactBps != null) return exactBps / 1e6;
        if (playerBps != null) return playerBps / 1e6;
        return null;
    }

    private static String nz(String v) { return v == null || "0".equals(v) || "-1".equals(v) ? null : v; }

    /** 1.0.12.12: Dynamic Range (Pierre C.). Two buttons (Michael): this track, or the whole album folder. */
    private Section drSection(Track t) {
        Section d = new Section("Dynamic range", FULL);
        d.rowsFirst = true;   // 1.0.12.13 (Michael): the results first, the explanation last
        if (drDsd) {   // 1.0.14 (Pierre C.): was the misleading "files on the Eversolo only" message
            d.wrapSize = 13;   // fix8: wrapped, a plain text line was cut off (Michael)
            d.wrap(null, "Can't tell which track of this SACD ISO is playing yet. Give it a moment, or skip to the next track and back.");
            return d;
        }
        if (drUnsupported != null) {   // 1.0.16 (Michael): was the streams message for an .mp2 on the Eversolo
            d.wrapSize = 13;
            d.wrap(null, "DR isn't available for " + drUnsupported + " files.");
            return d;
        }
        if (!drLocal) {
            d.wrapSize = 13;
            d.wrap(null, "For files on the Eversolo only (not streams, casts or apps).");
            return d;
        }
        if (!filesAllowed || !filesOn) {
            d.wrapSize = 13;
            d.wrap(null, "Needs File access (Settings), to read the music file.");
            // 1.0.20 (Ola L., D1b: "Didn't find that setting at first"): a button straight to Settings, not just the words
            d.buttonsTop = true;
            d.button("Open Settings", actions::openSettings);
            return d;
        }
        DrScan.Album a = drAlbum;
        long now = System.currentTimeMillis();
        // 1.0.20-beta.3-3 (Michael): the file's type on both rows, and while measuring what is being read and for how long
        d.row("This track", trackDrLabel(drTrackRunning, drTrack, drWhy, a, drFormat, drDsdName, drTrackStartedAt, now));
        d.row("Album", albumDrLabel(a, now));
        String src = drSourceLabel(a);   // 1.0.20-beta.5 (F6, Michael: "say somewhere that the results came from foobar DR log")
        if (src != null) d.row("Source", src);
        if (drTrackRunning || (a != null && a.running)) postInvalidateDelayed(500);   // the running clock ticks
        // 1.0.15-beta.3 (Michael + Pierre C.): a single measured track is listed too (was hidden until two)
        // 1.0.19 (Michael's crash, track 7 of Blood, Sweat & Tears): one snapshot per draw. The old code read the live
        // lists twice, and a track that finished in between asked for a name that wasn't built (Index 5, Size 5).
        DrScan.Album.Rows rows = a == null ? null : a.rows();
        if (rows != null && (!rows.items.isEmpty() || !rows.failedNames.isEmpty())) {
            List<String> shortN = rows.shortNames;
            for (int k = 0; k < rows.items.size(); k++) {
                DrScan.Item i = rows.items.get(k);
                d.text.add(shortN.get(k) + "\t" + String.format(Locale.US, "DR%d · %.1f / %.1f dB", i.rounded(), i.peakDb, i.rmsDb)
                    + (i.foobar ? " · foobar" : ""));   // 1.0.20-beta.5 (F6)
            }
            // 1.0.14 (Pierre C.): files that couldn't be read are listed too, instead of silently missing
            // 1.0.20: a DST file's row says "DST not supported" (Václav H.), a real failure still says "can't read"
            for (int k = 0; k < rows.failedNames.size(); k++) d.text.add(shortN.get(rows.items.size() + k) + "\t" + rows.failedLabels.get(k));
        }
        // 1.0.15-beta.3 (Michael, Pierre C. "too much text"): the explanation moved behind the Info button, and the
        // buttons sit right under the results instead of below the list
        d.buttonsTop = true;
        if (drTrackRunning || (a != null && a.running)) d.button("Cancel", actions::cancelDr);
        else {
            if (drTrack == null && drWhy == null) d.button("Measure track", actions::measureDrTrack);
            // 1.0.19-beta.9 (Michael: "in case you just have 1 flac or mp3"): a measured track can be measured afresh
            else if (drTrack != null) d.button("Re-measure track", actions::remeasureDrTrack);
            d.button(a != null && a.value() != null ? "Re-measure album" : "Measure album",
                () -> { drScrollTop = true; drFollowPaused = false; actions.measureDrAlbum(); });
            // 1.0.14 (Pierre C.): a foobar-style text log in Download, to compare with foobar / the DR database
            if (a != null && !a.items.isEmpty()) d.button("Save to Download", actions::exportDr);
        }
        d.button("Info", () -> showInfoLines(DR_INFO));
        return d;
    }

    /** 1.0.15-beta.3: the Dynamic range explanation (was four lines on screen; 1.0.12.15 wording) + where saves go. */
    // 1.0.20 (Michael 12/09: "works the player hard" reads scary; "a very block of dense text. But helpful"): bullets,
    // one idea each, and the pause explained as what it is for. wrap() hangs a bullet's continuation lines under its text.
    static final String[] DR_INFO = {
        "Dynamic range",
        "• DR = how much the master was compressed, roughly the gap between the loud passages and the peaks."
            + " 14+ very dynamic, 8-13 healthy, 7 or below heavily compressed.",
        "• Peak = the loudest moment. The same peak on every track (often -1.0 dB) means a limiter.",
        "• Already measured in foobar? Keep its DR log (foo_dr.txt, or any foo_dr…txt) in the album folder, and EverSignal"
            + " shows those results, marked foobar log. Re-measure to measure on the player instead.",
        "• RMS = the average loudness. The closer to 0, the louder and more squashed.",
        // Michael 12/09 (Pierre C.: "will the A6 give a value on PCM?"): say it's the file, not the output
        "• Measured from the file itself, with the same method and numbers as foobar's DR Meter, so it doesn't matter"
            + " what the Eversolo sends to your DAC or receiver.",
        "• Playback pauses while it measures, so the player does one job at a time and finishes sooner.",
        "• DSD, SACD ISO, ALAC and AIFF are decoded by EverSignal itself. DSD and ISO take longest; an ISO counts as"
            + " one album (its stereo area). DST-compressed SACDs aren't supported yet.",
        "• Save to Download writes a foobar-style .txt to Files › Storage › Download › EverSignal.",
    };

    /**
     * The "This track" DR row. 1.0.16-beta.6 (Pierre C.'s screenshot: "not measured" while the album run was at 3 of 7
     * and tracks 1-2 already had results): while an album run is going and hasn't reached this track, say so.
     */
    static String trackDrLabel(boolean running, DrScan.Item t, String why, DrScan.Album a) {
        return trackDrLabel(running, t, why, a, null, null, -1, 0);
    }

    /**
     * 1.0.20-beta.3-3 (Michael: "I'd like to see the format", "measuring... could show a bit more detail.. incl. format"):
     * fmt = the file's type ("FLAC"), dsd = its DSD rate as the player reports it ("DSD64") for DSD and ISO files, which
     * EverSignal decodes itself and so take longest; startMs = when this track's measuring started (-1 = no clock).
     */
    static String trackDrLabel(boolean running, DrScan.Item t, String why, DrScan.Album a, String fmt, String dsd, long startMs, long now) {
        if (running) {
            String what = fmt == null ? null : dsd == null ? fmt : fmt + " (" + dsd + "), converting DSD";
            String clk = startMs >= 0 ? clock(now - startMs) : null;
            if (what == null && clk == null) return "measuring…";
            return "measuring " + (what == null ? clk : clk == null ? what : what + " · " + clk) + "…";
        }
        // 1.0.20-beta.5 (F6): a result read from a foobar log says so, never passed off as EverSignal's own
        if (t != null) return (fmt != null ? fmt + " · " : "") + (t.foobar ? "foobar log · " : "")
            + String.format(Locale.US, "DR%d   peak %.1f dB · rms %.1f dB", t.rounded(), t.peakDb, t.rmsDb);
        if (why != null) return "can't measure: " + why;
        if (a != null && a.running) return "waiting, album at " + Math.min(a.done + 1, a.total) + " of " + a.total + "…";
        return "not measured";
    }

    /** 1.0.20-beta.5 (F6): where the album's results came from, when any came from a foobar DR log; else null. */
    static String drSourceLabel(DrScan.Album a) {
        if (a == null || a.fromFoobar <= 0) return null;
        if (a.fromFoobar >= a.items.size()) return "foobar's DR log (foo_dr.txt) in the album folder";
        return a.fromFoobar + " from foobar's DR log (foo_dr.txt), the rest measured here";
    }

    /** The "Album" DR row. 1.0.20-beta.3-3: the files' type(s), and a running clock while measuring. */
    static String albumDrLabel(DrScan.Album a, long now) {
        if (a == null) return "not measured";
        if (a.running) return "measuring " + Math.min(a.done + 1, a.total) + " of " + a.total
            + (a.formats != null ? " · " + a.formats : "") + (a.startedAt > 0 ? " · " + clock(now - a.startedAt) : "") + "…";
        Integer v = a.value();
        if (v != null) return (a.formats != null ? a.formats + " · " : "") + "DR" + v + "   (" + DrScan.trackCount(a.items.size())
            + (a.failed > 0 ? ", " + a.failed + " unreadable" : "")
            + (a.fromFoobar <= 0 ? "" : a.fromFoobar >= a.items.size() ? " · foobar log" : ", " + a.fromFoobar + " from foobar log")
            + (a.tookMs > 0 ? " · took " + clock(a.tookMs) : "") + ")";   // F7 (Pierre C.): the whole album's measuring time
        // fix14 (Pierre C.'s screenshot: "4 of 4 tracks measured" with nothing below, all four were Dolby)
        if (a.items.isEmpty() && a.failed > 0 && a.done >= a.total)
            return "can't measure: " + (a.failWhy != null ? a.failWhy : "no track could be decoded")
                + " (" + a.failed + (a.failed == 1 ? " track)" : " tracks)");
        if (a.done > 0) return a.done + " of " + DrScan.trackCount(a.total) + " measured";
        return "not measured (" + DrScan.trackCount(a.total) + ")";
    }

    /** "0:04", "1:05". */
    static String clock(long ms) {
        long sec = Math.max(0, ms) / 1000;
        return (sec / 60) + ":" + String.format(Locale.US, "%02d", sec % 60);
    }

    static final String TAP_TO_CLOSE = "Tap anywhere to close.";
    static final String UNTIMED_NOTE = "These lyrics aren't timed, so they don't follow the song.";

    private void showInfoLines(String[] lines) {
        // 1.0.16-beta.6 (Pierre C.): no timer, the panel stays until tapped (or Back); the dim last line says so
        String[] l = java.util.Arrays.copyOf(lines, lines.length + 1);
        l[lines.length] = TAP_TO_CLOSE;
        info = l;
        infoScroll = 0;
        infoOk = false;
        infoUntil = Long.MAX_VALUE;
        invalidate();
    }

    /** 1.0.16-beta.6 (Pierre C.): a message that stays until tapped, e.g. where the DR log was saved (a 5 s toast was too short for long paths). */
    public void showMessage(String... lines) { showInfoLines(lines); infoOk = true; }   // 1.0.18-beta.3 (B1): with an OK button
    private boolean infoOk;

    static final String SWIPE_HINT = "swipe for Dynamic range →";

    // ---- 1.0.20: page 2, Dynamic range (was a section of Track & file)
    private List<Section> drPage(Poller.Snapshot sn) {
        List<Section> out = new ArrayList<>();
        out.add(drSection(sn == null ? null : sn.track));
        return out;
    }

    // ---- page 3: Track & file
    private List<Section> trackPage(Poller.Snapshot sn) {
        List<Section> out = new ArrayList<>();
        Track t = sn.track;
        Map<String, String> q = sn.queueItem, st = sn.stateRaw;

        Section from = new Section("Playing from", FULL);
        from.wrap(null, sn.playingFrom);
        String service = t.ownPlayer ? (t.service == null ? "Local library" : Track.pretty(t.service)) : t.playerLabel;
        if (t.playerLabel != null && t.playerLabel.equals(service)) from.row("Source", service);   // one row, not two
        else from.row("Player", t.playerLabel).row("Service", service);
        if (sn.audioHost != null) {
            boolean airable = sn.playingFrom != null && sn.playingFrom.contains("airable.io");
            String svc = t.service == null ? "the service" : Track.pretty(t.service);
            from.row("Route", (airable ? "Requested via Airable → audio from " + svc : "Audio from " + svc) + " (" + sn.audioHost + ")");
        }
        if (sn.playingFrom == null) from.row("Path", null);
        out.add(from);

        // the Credits values, worked out once: Credits shows them, Metadata (TG1) skips only the ones that have a value
        Map<String, String> cr = new java.util.LinkedHashMap<>();
        cr.put("Title", t.title); cr.put("Artist", t.artist); cr.put("Album artist", v(q, "albumArtist"));
        cr.put("Album", v(q, "album") != null ? v(q, "album") : t.album); cr.put("Composer", v(q, "composer"));
        cr.put("Year", v(q, "date")); cr.put("Genre", v(q, "genreName")); cr.put("Track no.", nz(v(q, "number")));
        cr.put("Disc", nz(v(q, "diskNumber")));

        // 1.0.21-beta.3 (TG1, Michael 12/13): the file's own tags, full width under Playing from. Everything non-empty
        // in the file except what Credits already shows; a Credits row that reads N/A gets the file's value here.
        int isoTrack = -1;   // an SACD ISO plays from the .iso itself; the track is the queue item's number
        try { if (v(q, "number") != null) isoTrack = Integer.parseInt(v(q, "number").trim()); } catch (NumberFormatException ignored) { }
        java.util.List<String[]> fileTags = actions == null ? null : actions.fileTags(sn.playingFrom, isoTrack);
        if (fileTags != null) {
            Section meta = new Section("Metadata (from the file)", FULL);
            if (fileTags == TAGS_READING) meta.row("Tags", "reading the file…");
            else {
                for (String[] kv : fileTags) {
                    String shown = cr.get(kv[0]);
                    if (shown != null && !shown.trim().isEmpty()) continue;   // Credits has it already
                    meta.row(kv[0], kv[1]);
                }
            }
            // Michael 12/13: "if any meta-data field is empty don't show it": empty tags never get here (SongTags drops
            // them), and with nothing left the section isn't shown at all
            if (!meta.empty()) out.add(meta);
        }

        // EL1 (Michael 12/15: "add it to the details screen. Besides the meta-data info, and also read the log from
        // eversolo"): how this CD was ripped, from EAC's log or the Eversolo ripper's report in the album folder. Shown
        // only when a log provably belongs to this file; nothing while it reads (a rip log is a bonus, not a wait).
        RipLog.Match rip = actions == null ? null : actions.ripLog(sn.playingFrom);
        if (rip != null && rip != RIP_READING) {
            Section rs = new Section("Rip", FULL);
            rs.lead = RipText.verdict(rip);
            int tone = RipText.tone(rip);
            rs.leadColor = tone == RipText.GOOD ? GREEN : tone == RipText.WARN ? AMBER : 0xD9FFFFFF;
            for (String[] r : RipText.rows(rip)) rs.row(r[0], r[1]);
            out.add(rs);
        }

        Section credits = new Section("Credits", FLOW);
        for (Map.Entry<String, String> e : cr.entrySet()) credits.row(e.getKey(), e.getValue());
        if (!t.tags.isEmpty()) credits.row("Edition", String.join(" · ", t.tags));
        out.add(credits);

        Section file = new Section("File", STICK);
        // Two bitrates from two places (e.g. 927,060 bps vs 529.71 kbps on one track): the library's exact
        // figure, and the player's own report, which can lag or differ. Labelled by source, not merged.
        file.row("File name", v(q, "fileName")).row("Type", v(q, "displayExtension") != null ? v(q, "displayExtension") : t.container)
            .row("Size", Raw.bytes(v(q, "fileSize")) != null ? Raw.bytes(v(q, "fileSize")) : t.fileSize)
            .row("Exact bitrate (library)", Raw.bps(v(q, "bitrate"))).row("Bitrate (player)", t.bitrate)
            .row("Codec", v(q, "codec") != null ? v(q, "codec") : t.codec)
            .row("Modified", Raw.date(v(q, "modifiedTime")));
        if (t.rateHz != null && t.bits != null && t.channels != null && !t.dsd && !t.lossy) {
            double raw = t.rateHz * t.bits * t.channels / 1e6;
            Double br = bitrateMbps(sn.exactBps, t.bitrateBps);   // beta.13: was a ternary that unboxed a null (Justin's A8 crash)
            file.row("Uncompressed rate", String.format(Locale.US, "%.2f Mbps", raw));
            if (br != null && br > 0 && br < raw) file.row("Compression", Math.round(100 - br * 100 / raw) + "% smaller than uncompressed (lossless)");
        }
        out.add(file);

        Section lib = new Section("Library", FLOW);
        lib.row("Added", Raw.date(v(q, "addedTime"))).row("Play count", v(q, "playTimes"))
            .row("Last played", q == null ? null : Raw.date(v(q, "lastPlayTime")) == null ? "never" : Raw.date(v(q, "lastPlayTime")))
            .row("Favourite", t.ownPlayer ? (t.favourite ? "Yes" : "No") : null).row("Track ID", v(q, "id") != null ? v(q, "id") : t.trackId)
            .row("Database ID", nz(v(q, "databaseId"))).row("Album ID", nz(v(q, "albumId"))).row("Folder ID", nz(v(q, "folderId")))
            .row("MusicBrainz release", v(q, "releaseMid"))
            .row("CUE track", q == null ? null : "true".equals(v(q, "isLocalCueSong")) ? "#" + v(q, "cueindex") : "No")
            .row("ReplayGain (album)", v(q, "replayGainAlbum")).row("MQA ReplayGain", v(q, "MQAReplayGain"));
        out.add(lib);

        {   // always shown, N/A when the source has no library entry
            Section other = new Section("Other library fields", STICK);
            Set<String> shown = set("albumArtist", "album", "composer", "date", "genreName", "number", "diskNumber", "fileName",
                "displayExtension", "fileSize", "bitrate", "codec", "modifiedTime", "addedTime", "playTimes", "lastPlayTime", "id",
                "databaseId", "albumId", "folderId", "releaseMid", "cueindex", "replayGainAlbum", "MQAReplayGain", "title", "artist",
                "path", "url", "uri", "albumArt");
            rest(other, q, "", shown);
            out.add(other);
        }

        Section flagsSec = new Section("Track flags", FLOW);
        flagsSec.list = true;
        flags(flagsSec, st, "playingMusic.", true);
        if (q != null) for (Map.Entry<String, String> e : q.entrySet()) {
            if (!Raw.isBool(e.getValue())) continue;
            String name = Names.of(e.getKey());
            flagsSec.chips.add(name == null ? new String[]{e.getKey(), null, e.getValue()} : new String[]{name, e.getKey(), e.getValue()});
        }
        out.add(flagsSec);
        return out;
    }

    // ---- page 3: Queue & playback
    private List<Section> queuePage(Poller.Snapshot sn) {
        List<Section> out = new ArrayList<>();
        Track t = sn.track;
        Map<String, String> st = sn.stateRaw;
        Section q = new Section("Queue", FLOW);
        q.row("Position", sn.queuePos > 0 ? sn.queuePos + (sn.queueTotal > 0 ? " of " + sn.queueTotal : "") : null)
            .row("Queue length", sn.queueDurationMs > 0 ? hm(sn.queueDurationMs) : null)
            .row("Queue available", t.hasQueue ? "Yes" : "No");
        out.add(q);
        Section next = new Section("Up next", STICK);
        for (String[] n : sn.upNext) {
            next.text.add(n[0] + (n[1] == null || n[1].isEmpty() ? "" : " · " + n[1]) + "	" + (n[2] == null ? "" : n[2]));
        }
        if (sn.upNext.isEmpty()) next.row("Next", null);
        out.add(next);

        Section play = new Section("Playback state", FLOW);
        String state = t.state == 3 ? "Playing" : t.state == 4 ? "Paused" : "Stopped";
        play.row("State", state + " (" + v(st, "state") + ")").row("Position", mss(t.positionMs) + " / " + mss(t.durationMs))
            .row("playType", v(st, "playType")).row("Source label", v(st, "everSoloPlayInfo.playTypeSubtitle"))
            .row("loopModel", v(st, "loopModel")).row("playMode", v(st, "everSoloPlayInfo.playMode"))
            .row("trackIndex", v(st, "trackIndex")).row("currentOutput", v(st, "currentOutput"))
            .row("vuDisplayMode", v(st, "vuDisplayMode")).row("spDisplayMode", v(st, "spDisplayMode"))
            .row("mqaMode", v(st, "mqaMode"));
        out.add(play);
        Section audio = new Section("Connect source (raw)", FLOW);
        rest(audio, st, "everSoloPlayInfo.everSoloPlayAudioInfo.", set(), "url");
        rest(audio, st, "everSoloPlayInfo.everSoloPlayOutputInfo.", set());
        out.add(audio);
        Section other = new Section("Other state values", FLOW);
        Set<String> used = set("state", "playType", "loopModel", "trackIndex", "currentOutput", "vuDisplayMode", "spDisplayMode",
            "mqaMode", "position", "duration", "everSoloPlayInfo.playMode", "everSoloPlayInfo.playTypeSubtitle");
        rest(other, st, "", used, "playingMusic.", "volumeData.", "deviceInfo.", "everSoloPlayInfo.everSoloPlay");
        out.add(other);

        Section f1 = new Section("Player flags", FLOW);
        flags(f1, st, "", true, "playingMusic.", "volumeData.", "deviceInfo.", "everSoloPlayInfo.");
        out.add(f1);
        Section f2 = new Section("Now-playing screen flags", FLOW);
        flags(f2, st, "everSoloPlayInfo.", true);
        out.add(f2);
        return out;
    }

    private static String hm(long ms) {
        long m = ms / 60000;
        return m >= 60 ? (m / 60) + " h " + (m % 60) + " m" : m + " m";
    }

    // ---- page 4: Device
    private List<Section> devicePage(Poller.Snapshot sn) {
        List<Section> out = new ArrayList<>();
        Map<String, String> m = sn.modelRaw, st = sn.stateRaw;
        Section dev = new Section("Device", FLOW);
        dev.row("Model", v(m, "model")).row("Display model", v(m, "disModel")).row("Name", v(m, "deviceName"))
            .row("Firmware", v(m, "firmware"))
            // 1.0.3: screen size, so owners of other models can tell us what to lay out for
            .row("Screen", screenSize()).row("App area", appArea()).row("EverSignal", BuildConfig.VERSION_NAME).row("Android", v(m, "androidversion")).row("Memory", v(m, "ram"))
            .row("Storage", v(m, "flash")).row("IP address", v(m, "ip")).row("Language", v(m, "language"))
            .row("Region code", v(m, "nationcode")).row("App code", v(m, "appcode")).row("Device type", v(m, "dType"))
            // shown on purpose: useful to the owner. Mask them before sharing a screenshot.
            .row("Ethernet MAC", v(m, "net_mac")).row("Wi-Fi MAC", v(m, "wif_mac")).row("Device ID", v(m, "duuid"));
        out.add(dev);
        Section info = new Section("Device info (from state)", STICK);
        rest(info, st, "deviceInfo.", set());
        out.add(info);
        Section disp = new Section("Display", STICK);
        if (sn.displayRaw != null) for (Map.Entry<String, String> e : sn.displayRaw.entrySet()) {
            if (e.getKey().endsWith("styles")) disp.wrap(e.getKey(), e.getValue()); else disp.row(e.getKey(), e.getValue());
        }
        out.add(disp);
        Section caps = new Section("Capabilities", FLOW);
        flags(caps, m, "", true, "device.");
        out.add(caps);
        Section other = new Section("Other model fields", FLOW);
        // configUrl not shown: it points to the vendor's service catalog
        rest(other, m, "", set("model", "disModel", "deviceName", "firmware", "androidversion", "ram", "flash", "ip", "language",
            "nationcode", "appcode", "dType", "status", "configUrl", "net_mac", "wif_mac", "duuid"));
        out.add(other);
        return out;
    }

    // ---- page 5: Inputs, outputs & volume
    private List<Section> ioPage(Poller.Snapshot sn) {
        List<Section> out = new ArrayList<>();
        Map<String, String> io = sn.ioRaw, st = sn.stateRaw;
        Double ii = Flat.num(v(io, "inputIndex")), oi = Flat.num(v(io, "outputIndex"));
        int inIdx = ii == null ? -1 : ii.intValue(), outIdx = oi == null ? -1 : oi.intValue();

        Section ins = new Section("Inputs", FLOW);
        // state first, the API's tag after it (the tag alone is not meaningful)
        for (int i = 0; v(io, "inputData[" + i + "].name") != null; i++) {
            String state = i == inIdx ? "Active" : "Available";
            ins.row((i == inIdx ? "● " : "") + v(io, "inputData[" + i + "].name"), state);
        }
        out.add(ins);
        Section outs = new Section("Outputs", STICK);
        for (int i = 0; v(io, "outputData[" + i + "].name") != null; i++) {
            String en = v(io, "outputData[" + i + "].enable");
            String state = i == outIdx ? "Active" : "false".equals(en) ? "Disabled" : "Enabled";
            outs.row((i == outIdx ? "● " : "") + v(io, "outputData[" + i + "].name"), state);
        }
        out.add(outs);

        // the active output's own settings page, as the player reports it (read-only, get-address only)
        if (sn.outputSettings != null) {
            String t = sn.outputSettingsTitle == null ? "" : " (" + sn.outputSettingsTitle.replaceAll("(?i)\\s*output$", "") + ")";
            Section os = new Section("Output settings" + t, STICK);
            for (String[] r : sn.outputSettings) os.row(r[0], r[1]);
            out.add(os);
        }

        Section act = new Section("Active output", FLOW);
        boolean hasList = v(io, "outputInfo.infolist[0].title") != null;
        for (int i = 0; v(io, "outputInfo.infolist[" + i + "].title") != null; i++) {
            act.row(v(io, "outputInfo.infolist[" + i + "].title").replace("：", "").replace(":", ""), v(io, "outputInfo.infolist[" + i + "].value"));
        }
        rest(act, io, "outputInfo.", hasList ? set("outputInfo.format", "outputInfo.sampleRate") : set(), "infolist");
        flags(act, io, "outputInfo.", false);
        out.add(act);

        // each chip names its input/output (otherwise it just reads "enabled" five times)
        Section ioFlags = new Section("Input & output flags", FLOW);
        for (int i = 0; v(io, "inputData[" + i + "].name") != null; i++) {
            String e = v(io, "inputData[" + i + "].isEdit");
            if (e != null) ioFlags.chips.add(new String[]{v(io, "inputData[" + i + "].name") + " · " + ("true".equals(e) ? "editable" : "not editable"),
                "inputData[" + i + "].isEdit", e});
        }
        for (int i = 0; v(io, "outputData[" + i + "].name") != null; i++) {
            String e = v(io, "outputData[" + i + "].enable");
            if (e != null) ioFlags.chips.add(new String[]{v(io, "outputData[" + i + "].name") + " · " + ("true".equals(e) ? "enabled" : "disabled"),
                "outputData[" + i + "].enable", e});
        }
        out.add(ioFlags);

        Section vol = new Section("Volume & input", FLOW);
        rest(vol, st, "volumeData.", set());
        out.add(vol);
        Section vflags = new Section("Volume flags", STICK);
        flags(vflags, st, "volumeData.", true);
        out.add(vflags);
        return out;
    }

    // ================================================================ shared pieces

    // 1.0.19-beta.10: the cover shadow (a blurred dark rounded rect, as before) drawn once into a bitmap in software,
    // where BlurMaskFilter always works, then reused every frame on the GPU. One per size; Simple uses two.
    private final java.util.HashMap<String, Bitmap> shadows = new java.util.HashMap<>();

    static float shadowPad(float blurPx) { return (float) Math.ceil(blurPx * 2); }

    private Bitmap shadowBitmap(float w, float h, float radius, float blur) {
        String key = Math.round(w) + "x" + Math.round(h) + "r" + Math.round(radius) + "b" + Math.round(blur);
        Bitmap bm = shadows.get(key);
        if (bm != null) return bm;
        float pad = shadowPad(blur);
        bm = Bitmap.createBitmap(Math.round(w + 2 * pad), Math.round(h + 2 * pad), Bitmap.Config.ARGB_8888);
        Canvas sc = new Canvas(bm);
        Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
        sp.setColor(0x8C000000);
        sp.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
        sc.drawRoundRect(new RectF(pad, pad, pad + w, pad + h), radius, radius, sp);
        if (shadows.size() > 6) shadows.clear();   // sizes only change with the layout; keep it small
        shadows.put(key, bm);
        return bm;
    }

    private void drawCover(Canvas c, Bitmap b, float x, float y, float size, float radius, boolean shadow) {
        RectF r = new RectF(X(x), Y(y), X(x + size), Y(y + size));
        if (shadow) {
            Bitmap sb = shadowBitmap(r.width(), r.height(), radius * s, 30 * s);
            float pad = shadowPad(30 * s);
            p.reset(); p.setFilterBitmap(true);
            c.drawBitmap(sb, r.left - pad, r.top + 24 * s - pad, p);
        }
        p.reset(); p.setAntiAlias(true);
        if (b != null) {
            BitmapShader sh = new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float sc = Math.max(r.width() / b.getWidth(), r.height() / b.getHeight());
            Matrix m = new Matrix();
            m.setScale(sc, sc);
            m.postTranslate(r.left + (r.width() - b.getWidth() * sc) / 2f, r.top + (r.height() - b.getHeight() * sc) / 2f);
            sh.setLocalMatrix(m);
            p.setShader(sh);
        } else p.setColor(0xFF1C1A19);
        c.drawRoundRect(r, radius * s, radius * s, p);
        p.setShader(null);
        if (b != null && frame) {
            // 1.0.13 (Simple v4): the frame is an inner line, 2 wide, in a LIGHTER colour taken from the art
            float[] hsv = new float[3];
            Color.colorToHSV(frameColour(b), hsv);
            hsv[2] = Math.min(0.9f, Math.max(0.6f, hsv[2] * 1.45f));
            float sw = size >= 100 ? 2f : 1.5f;
            strokeRect(c, x + sw / 2, y + sw / 2, size - sw, size - sw, radius, Color.HSVToColor(hsv), sw);
        }
        strokeRect(c, x + 0.5f, y + 0.5f, size - 1, size - 1, radius, 0x0FFFFFFF, 1);
    }

    /**
     * 1.0.12: a frame colour that belongs to the picture. Václav's example (Whitesnake "Trouble") is a white cover in a
     * deep red frame taken from the art, not from the white edge, so the most saturated colours weigh most; a
     * colourless cover falls back to its average. Kept mid-dark so the frame reads as an edge, not a second picture.
     */
    /** 1.0.14: three stops of one hue for the lyrics background; 0 (no art) = a neutral warm grey. */
    static int[] lyricGradient(int hue) {
        float[] hsv = new float[3];
        Color.colorToHSV(hue == 0 ? 0xFF2A2725 : hue, hsv);
        float s = Math.min(hsv[1], 0.65f);   // keep it calm, never neon
        return new int[]{
            Color.HSVToColor(new float[]{hsv[0], s, 0.42f}),
            Color.HSVToColor(new float[]{hsv[0], s, 0.20f}),
            Color.HSVToColor(new float[]{hsv[0], s * 0.8f, 0.07f})};
    }

    private int frameColour(Bitmap b) {
        Integer known = frameColours.get(b);
        if (known != null) return known;
        Bitmap sm = Bitmap.createScaledBitmap(b, 24, 24, true);
        float[] hsv = new float[3];
        double wr = 0, wg = 0, wb = 0, wt = 0, ar = 0, ag = 0, ab = 0;
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            int px = sm.getPixel(x, y);
            Color.colorToHSV(px, hsv);
            double w = hsv[1] * hsv[1] * Math.max(0.2, hsv[2]);
            wr += Color.red(px) * w; wg += Color.green(px) * w; wb += Color.blue(px) * w; wt += w;
            ar += Color.red(px); ag += Color.green(px); ab += Color.blue(px);
        }
        int col = wt > 24 * 24 * 0.04
            ? Color.rgb((int) (wr / wt), (int) (wg / wt), (int) (wb / wt))
            : Color.rgb((int) (ar / 576), (int) (ag / 576), (int) (ab / 576));
        Color.colorToHSV(col, hsv);
        hsv[2] = Math.min(0.72f, Math.max(0.30f, hsv[2] * 0.85f));
        int out = Color.HSVToColor(hsv);
        frameColours.put(b, out);
        return out;
    }

    /**
     * 1.0.12: full-screen album art. The picture fits the screen above a reduced stats line (Michael: "a reduced
     * player stats line below it... simpler version, key stats"): badge, format, time, then title and artist.
     */
    private void drawViewer(Canvas c, Poller.Snapshot sn) {
        long now = System.currentTimeMillis();
        int n = viewer.size();
        // fix16 (Pierre C., 2026-11-24): once lyrics are switched on they stay on, and a track with no .lrc (instrumental,
        // a name that doesn't match, an ISO) says "No lyrics" like the Eversolo apps do, instead of silently showing art.
        boolean lyricsShown = lyricsOn && sn != null && sn.track != null;
        // 1.0.14 (Pierre C.): no flipping underneath lyrics, the page you were on stays when lyrics close
        // 1.0.15 (Michael: "Just want to see album art"): the slideshow's own flip hides the stats line; a single picture
        // hides it when it would have flipped. A new track and a manual step bring it back; lyrics keep it.
        boolean newTrack = sn != null && sn.track != null && vChrome.track(sn.track.key, now);
        // 1.0.19-beta.3: a zoomed picture holds still (no flip) and has the whole screen; lyrics end the zoom
        if (lyricsShown && zoom.zoomed()) { zoom.reset(); zDetail.clear(); }
        // 1.0.20 (Q4, Michael 12/09: "if I'm zoomed into artwork ... I don't think it should rotate automatically out
        // until you're back zoomed out"): no slideshow while zoomed. This replaces the 1.0.19 rule (left alone, flip
        // and zoom back out). Every way out of the zoom (ZOOM, double tap, pinch in, Back) restarts the interval.
        if (zoom.zoomed()) vChrome.hide(now);
        if (n >= 1 && now >= vNextAt && !lyricsShown && !zoom.zoomed()) {
            if (n > 1 && vPromo) {   // M6: the Open card times out the way it came; the slideshow itself never shows it
                vPromo = false;
                if (vOpenFromEnd) step(1); else vNextAt = now + slideMs();
            } else if (n > 1) step(1); else { vNextAt = now + slideMs(); zoom.reset(); zDetail.clear(); vPromo = false; }
            vChrome.hide(now);
        }
        // 1.0.19-beta.3 (Michael: "Lyrics should work like album, after a while hide the rest so just lyrics show"):
        // under lyrics the chrome (stats line, COVER, SAVE LYRICS) fades on the slideshow's timer too, and the lyrics
        // take the freed room. A new track, a touch on the lyrics (drag, wheel, arrows, a line, the bar) brings it back.
        if (lyricsShown) {
            if (newTrack) lyricsChromeBack(now);
            else if (now >= vNextAt) { vNextAt = now + slideMs(); vChrome.hide(now); }
        }
        Bitmap b = viewer.get(vIdx);
        if (b == null && viewer.failed(vIdx) && n > 1) { step(1); b = viewer.get(vIdx); }
        float ca = vChrome.alpha(now);   // 1 = stats line shown, 0 = the picture has the whole screen

        p.reset(); p.setColor(0xFF000000);
        c.drawRect(0, 0, getWidth(), getHeight(), p);
        // 1.0.24 (BG1, Pierre C. + Michael 12/20): the ART page gets the same blurred, tinted cover backdrop the lyrics page
        // has, from the one shared drawLyricsBackdrop, so the two pages never disagree. Always the album cover, so it holds
        // still while the slideshow flips. Not under a zoomed picture (it has the whole screen) or the Open card.
        if (!lyricsShown && !zoom.zoomed() && !vPromo) {
            Bitmap bgCover = viewer.get(0) != null ? viewer.get(0) : b;
            if (bgCover != null) drawLyricsBackdrop(c, bgCover, 480, true);
        }

        // 408 with the stats line, 468 without. 1.0.20 (A3): 392 when the cover view also shows its seek bar.
        float top = 12, bottom = 468 - (coverBar(sn, lyricsShown) ? 76 : 60) * ca, l = 16, r = vw - 16;
        if (vPromo && !lyricsShown) {
            drawArtPromo(c, false);   // 1.0.20 (M3/M4): the card, after a swipe
        } else if (b != null) {
            float aw = r - l, ah = bottom - top;
            float sc = Math.min(aw / b.getWidth(), ah / b.getHeight());
            float w = b.getWidth() * sc, h = b.getHeight() * sc, x = l + (aw - w) / 2, y = top + (ah - h) / 2;
            vF = new float[]{x, y, x + w, y + h};
            vA = new float[]{0, 0, vw, 480};   // a zoomed picture may use the whole screen
            if (zoom.zoomed() && !lyricsShown) {
                // 1.0.19-beta.3: zoomed. The held bitmap scaled up, then the sharp tile of the visible part over it.
                zoom.clamp(vF, vA);
                float[] d = zoom.shown(vF);
                p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
                c.drawBitmap(b, null, new RectF(X(d[0]), Y(d[1]), X(d[2]), Y(d[3])), p);
                ZoomDetail.Tile t = zDetail.tile();
                if (t != null && t.idx == vIdx && t.bmp != null) {
                    float dw = d[2] - d[0], dh = d[3] - d[1];
                    c.drawBitmap(t.bmp, null, new RectF(
                        X(d[0] + t.src[0] * dw / t.srcW), Y(d[1] + t.src[1] * dh / t.srcH),
                        X(d[0] + t.src[2] * dw / t.srcW), Y(d[1] + t.src[3] * dh / t.srcH)), p);
                }
            } else if (!lyricsShown) {   // 1.0.19-beta.10: under lyrics the cover is hidden anyway, and its frame peeked out
                if (frame) {
                    float bw = Math.max(3f, Math.min(w, h) * 0.012f);
                    roundRect(c, x - bw, y - bw, w + 2 * bw, h + 2 * bw, 2, frameColour(b));
                }
                p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
                c.drawBitmap(b, null, new RectF(X(x), Y(y), X(x + w), Y(y + h)), p);
            }
        } else if (n == 0 && viewer.folder != null && !lyricsShown) {
            // 1.0.20 (M5): no art at all, so the card fills the empty screen, no swipe needed
            drawCentered(c, "No album art for this track", 0, 38, vw, 30, 18, hanken500, 0x99FFFFFF);
            drawArtPromo(c, true);
        } else if (n == 0) {
            drawCentered(c, "No album art for this track", 0, 200, vw, 30, 18, hanken500, 0x99FFFFFF);
        }

        // 1.0.12: lyrics over the dimmed art, and the LYRICS button (top left) when the track has an .lrc
        if (lyrics != null || lyricsOn || lyricsFetch != FETCH_NONE) {
            if (lyricsShown) {
                // 1.0.14 (Pierre C. / Michael): lyrics sit on one calm colour taken from the album, not on pictures with
                // changing contrast. The hue is picked once per viewer and never changes behind the text.
                // 1.0.14 (Michael 2026-11-25, after Pierre C. found the blurred art busy): no picture at all behind
                // lyrics, just a gradient in the album's own hue (the frame colour: its most saturated colours weigh
                // most), lighter at the top and near-black at the bottom. Taken once per album, never changes.
                // 1.0.20-beta.2 (Pierre C. 12/08 "2b/c" + 12/10 "ambiance cimetière"; design 2c): the cover is back
                // behind the lyrics, but heavily blurred and dimmed in a soft round medallion, so the text stays
                // readable (the 1.0.14 objection was a sharp, busy picture). No art = the 1.0.14 album-hue gradient.
                Bitmap cover = viewer.get(0) != null ? viewer.get(0) : b;
                if (cover != null) drawLyricsBackdrop(c, cover, bottom + 4);
                else {
                    if (lyricHue == 0 && b != null) lyricHue = frameColour(b);
                    RectF area = new RectF(X(0), Y(0), X(vw), Y(bottom + 4));
                    p.reset(); p.setAntiAlias(true);
                    p.setShader(new android.graphics.LinearGradient(0, area.top, 0, area.bottom,
                        lyricGradient(lyricHue), new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
                    c.drawRect(area, p);
                    p.setShader(null);
                }
                // 1.0.20-beta.2 (design 2c): the header (cover thumbnail, title, artist, time); lyrics start below it
                float lyrTop = Math.max(top + 40, drawLyricsHeader(c, sn, cover));
                if (lyrics != null) { drawLyrics(c, sn, lyrTop, bottom - 24); drawLyricsBar(c, sn, bottom - 12, now); }
                else if (b != null) {
                    // 1.0.24 (LC1 + LY4, Michael 12/20): no lyrics = no big middle cover (the small one top right stays); just the
                    // actions, centred in the freed room, clear of the seek bar so a tap meant for a button can't skip the track
                    float nb = bottom - 40;
                    drawNoLyricsBlock(c, lyrTop, nb);
                    drawLyricsBar(c, sn, bottom - 12, now);   // D1
                } else {
                    float mid = (top + bottom) / 2;
                    drawCentered(c, "No lyrics", 0, mid - 44, vw, 40, 28, hanken500, 0x99FFFFFF);
                    drawFetchLyrics(c, mid + 12);
                    drawLyricsBar(c, sn, bottom - 12, now);   // D1
                }
            }
        }

        // 1.0.15: everything below is the chrome, drawn in one layer so it fades as one; gone = no taps on it either
        vAnim = vChrome.fading(now);
        // 1.0.19 (Pierre C. + Michael): LYRICS / COVER and SAVE LYRICS dim but never vanish, and stay tappable
        // 1.0.20 (A2): a tap on the picture also brings them up (ViewerChrome.buttonsAlpha), zoomed or not
        // 1.0.20 (Q3): left alone they fade right out; gone = not drawn, and no taps on them
        float ba = ViewerChrome.buttonsAlpha(ca, now - btnWakeAt);
        if (ba < 1f && ba > 0f) vAnim = true;
        if (ba > 0f) {
            int blayer = ba < 1f ? c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * ba)) : -1;
            try {
                drawViewerButtons(c, lyricsShown, b != null, ViewerChrome.live(ba));
            } finally {
                if (blayer >= 0) c.restoreToCount(blayer);
            }
        }
        if (ca <= 0f) return;
        int layer = ca < 1f ? c.saveLayerAlpha(0, 0, getWidth(), getHeight(), Math.round(255 * ca)) : -1;
        try {
            drawViewerChrome(c, sn, now, n, lyricsShown, ca);
        } finally {
            if (layer >= 0) c.restoreToCount(layer);
        }
    }

    /**
     * 1.0.20: the More art card (design page "More Art Promo"). noArt = M5, the album has no picture at all; else M3
     * (AddMyCoverArt not installed: a QR to its page, scanned with a phone, like Feedback) or M4 (installed: Open).
     */
    private void drawArtPromo(Canvas c, boolean noArt) {
        if (!noArt && viewer != null && viewer.size() > 1) { drawOpenCard(c); return; }   // M6
        boolean inst = amcaInstalled;
        String title = noArt ? "Add the art" : "Just the cover?";
        String body = noArt
            ? "AddMyCoverArt, another free app I made, finds the cover, back, booklet and disc for this album and saves them next to the music."
            : inst ? "AddMyCoverArt, my other app, can find the back cover, booklet and disc for this album. They show up right here."
            : "AddMyCoverArt, another free app I made, finds the back cover, booklet and disc for this album and saves them next to the music. They show up right here.";
        // Michael (test 4): "make the QR code bigger, so it's better to scan via phone": 230 / 210 (was 170 / 160), a
        // wider white border (the quiet zone a phone needs to lock on), and a wider card so the text keeps its room
        float qs = noArt ? 210 : 230;
        float w = inst ? 540 : 740, h = noArt ? (inst ? 250 : 300) : (inst ? 290 : 330);
        float x = (vw - w) / 2, y = noArt ? 84 : (inst ? 78 : 58);
        roundRect(c, x, y, w, h, 16, 0xFF1B1A19);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 16, 0x24FFFFFF, 1);
        float tx = x + 36, textW = w - 72 - (inst ? 0 : qs + 36);
        float ty = y + 34 + 24;
        text(c, title, tx, ty, noArt ? 24 : 26, hanken600, Color.WHITE, textW);
        float by = ty + 12;
        for (String line : wrap(body, 17, hanken400, textW)) { by += 26; text(c, line, tx, by, 17, hanken400, 0xD9FFFFFF, textW); }
        if (!noArt && !inst) {   // what it adds, as outlines: back, booklet, disc
            float sx = tx, sy = by + 20;
            String[] names = {"BACK", "BOOKLET", "DISC"};
            for (int i = 0; i < 3; i++) {
                if (i < 2) strokeRect(c, sx, sy, 62, 62, 4, 0x66FFFFFF, 1);
                else {
                    p.reset(); p.setAntiAlias(true); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(s); p.setColor(0x66FFFFFF);
                    c.drawCircle(X(sx + 31), Y(sy + 31), 31 * s, p);
                }
                drawCentered(c, names[i], sx, i < 2 ? sy + 40 : sy + 22, 62, 18, 10, mono500, 0xB3FFFFFF);
                sx += 72;
            }
        }
        if (inst) {
            String bt = "Open AddMyCoverArt";
            float bw = measure(bt, 16, hanken600) + 44, bx = tx, bty = by + 24;
            roundRect(c, bx, bty, bw, 44, 22, ACCENT);
            drawCentered(c, bt, bx, bty, bw, 44, 16, hanken600, 0xFF0B0A0A);
            hit(bx - 4, bty - 6, bw + 8, 56, actions::openCoverApp);
        } else {
            float qx = x + w - 36 - qs, qy = y + 30;
            roundRect(c, qx, qy, qs, qs, 8, Color.WHITE);
            Bitmap q = qrBitmap(AMCA_URL);
            if (q != null) {
                p.reset(); p.setFilterBitmap(false);
                c.drawBitmap(q, null, new RectF(X(qx + 16), Y(qy + 16), X(qx + qs - 16), Y(qy + qs - 16)), p);
            }
            float cy = qy + qs + 8;
            for (String line : wrap("Scan with your phone to get AddMyCoverArt", 13, hanken400, qs)) {
                drawCentered(c, line, qx, cy, qs, 18, 13, hanken400, 0xB3FFFFFF);
                cy += 18;
            }
        }
        if (!noArt) text(c, "Swipe back for the cover", tx, y + h - 26, 13, hanken400, 0x99FFFFFF, textW);
    }

    /** M6: the quiet card past the last picture of an album that already has art: one line and the Open button. */
    private void drawOpenCard(Canvas c) {
        float w = 540, h = 200, x = (vw - w) / 2, y = 120;
        roundRect(c, x, y, w, h, 16, 0xFF1B1A19);
        strokeRect(c, x + 0.5f, y + 0.5f, w - 1, h - 1, 16, 0x24FFFFFF, 1);
        float tx = x + 36, textW = w - 72;
        text(c, "Find more art", tx, y + 58, 24, hanken600, Color.WHITE, textW);
        text(c, "Opens this album in AddMyCoverArt.", tx, y + 88, 17, hanken400, 0xD9FFFFFF, textW);
        String bt = "Open AddMyCoverArt";
        float bw = measure(bt, 16, hanken600) + 44, bty = y + 108;
        roundRect(c, tx, bty, bw, 44, 22, ACCENT);
        drawCentered(c, bt, tx, bty, bw, 44, 16, hanken600, 0xFF0B0A0A);
        hit(tx - 4, bty - 6, bw + 8, 56, actions::openCoverApp);
        text(c, "Swipe for the pictures", tx, y + h - 22, 13, hanken400, 0x99FFFFFF, textW);
    }

    /**
     * 1.0.16-beta.7 (Michael, I4): under "No lyrics", a pill that asks LRCLIB. Only a tap sends anything; the state
     * says what happened (looking, not found, no connection: tap again to retry).
     */
    private void drawFetchLyrics(Canvas c, float y) {
        if (lyricsFetch == FETCH_NONE) return;
        // 1.0.20-beta.5 (C1-A + E2): the result is a plain line for 5 s, then gone ("No lyrics" above stays); no box
        if (isFetchResult(lyricsFetch)) {
            if (fetchResultShowing(lyricsFetch, fetchResultAt, System.currentTimeMillis()))
                drawCentered(c, fetchResultText(lyricsFetch), 0, y, vw, 40, 16, hanken500, 0x99FFFFFF);
            return;
        }
        if (lyricsFetch == FETCH_BUSY) { drawCentered(c, "Looking up lyrics…", 0, y, vw, 40, 16, hanken500, 0x99FFFFFF); return; }
        String label = lyricsFetch == FETCH_BUSY ? "Looking up lyrics…"
            : lyricsFetch == FETCH_NOT_FOUND ? "Not found on LRCLIB"
            : lyricsFetch == FETCH_FAILED ? "Couldn't reach LRCLIB, tap to retry" : "Fetch lyrics";
        boolean tappable = lyricsFetch == FETCH_READY || lyricsFetch == FETCH_FAILED;
        float w = measure(label, 16, hanken600) + 40, x = (vw - w) / 2;
        roundRect(c, x, y, w, 40, 20, tappable ? 0x33FFFFFF : 0x14FFFFFF);
        strokeRect(c, x, y, w, 40, 20, tappable ? 0x80FFFFFF : 0x33FFFFFF, 1);
        drawCentered(c, label, x, y, w, 40, 16, hanken600, tappable ? LIGHT : 0x99FFFFFF);
        if (tappable) hit(x, y, w, 40, actions::fetchLyrics);
        if (lyricsFetch != FETCH_BUSY)
            drawCentered(c, "Looks the track up on lrclib.net", 0, y + 48, vw, 24, 13, hanken400, 0x66FFFFFF);
    }

    // 1.0.20 (Michael 12/09, the Full Screen Zoom design page): the buttons stay 34 drawn, but their touch areas are
    // bigger and run out to the screen edges, where nothing else is (Pierre C.: too small over the phone mirror).
    // ✕ 74 square in the top-left corner; LYRICS starts at 90 so its area (from 80) never overlaps the ✕'s, and a
    // missed LYRICS tap can't close full screen; ZOOM 96 square in the top-right corner. The touch handler adds 6 on
    // every side of a hit rect, so the rects below are 6 smaller than those areas.
    static final float VB_LYRICS_X = 90;

    /** ✕ top left, LYRICS / ART and SAVE LYRICS after it, ZOOM top right. Faded by the caller; tappable while live. */
    private void drawViewerButtons(Canvas c, boolean lyricsShown, boolean picture, boolean live) {
        // 1.0.20 (A2): close. Only while the buttons show (Q3: left alone they are gone; a tap brings them back)
        // 1.0.20-beta.2 (Pierre C. 12/10, big fingers over the mirror): 40 drawn (was 34); they fade when left alone
        roundRect(c, 18, 18, 40, 40, 20, 0xA6000000); strokeRect(c, 18, 18, 40, 40, 20, 0x59FFFFFF, 1);
        drawIcon(c, 31, 31, 1f, 2f, ICON_CLOSE);
        // A1 (Michael 12/10): more room below the ✕ (nothing else is under it); the drawing doesn't move
        if (live) hit(0, 0, 68, 110, this::closeViewer);
        if (!vPromo && (lyrics != null || lyricsOn || lyricsFetch != FETCH_NONE)) {   // 1.0.20: not over the card
            // 1.0.14 (Pierre C. #843): the button names where a tap TAKES you. With lyrics up it reads COVER, so
            // "No lyrics" never sits next to a "LYRICS" button and the way back to the art is obvious.
            // 1.0.20 (Q2, Michael + Pierre C.): COVER → ART; the view flips through booklet pages too, not only the cover
            String btn = lyricsOn ? "ART" : "LYRICS";
            float bx = VB_LYRICS_X, bw = measure(btn, 14, hanken600) + 28;
            roundRect(c, bx, 18, bw, 40, 20, 0xA6000000); strokeRect(c, bx, 18, bw, 40, 20, 0x59FFFFFF, 1);
            drawCentered(c, btn, bx, 18, bw, 40, 15, hanken600, LIGHT);
            // A1 (Michael 12/10): more room to the right; with SAVE LYRICS next to it the old width stays (SAVE wins overlaps)
            boolean saveNext = lyricsShown && lyrics != null && lyricsSavable;
            if (live) hit(bx - 4, 6, bw + (saveNext ? 8 : 48), 62, () -> { lyricsOn = !lyricsOn; lyrSeekAt = System.currentTimeMillis(); lyrBrowsing = false; lyrGlideAt = 0; lyricsChromeBack(lyrSeekAt); invalidate(); });
            // 1.0.18-beta.2 (Pierre C. / Michael, "this track only"): fetched lyrics can be saved as an .lrc in Download
            // 1.0.18-beta.5 (Michael 2026-12-03: "always show the Save lyrics, it's odd to disappear and clunky"): it stays
            // up next to COVER whenever the shown lyrics can be saved; one tap saves. (beta.2-4 faded it like the seek bar.)
            if (lyricsShown && lyrics != null && lyricsSavable) {
                String sv = saveLyricsLabel(lyricsSaved);
                float sx = bx + bw + 10, sw = measure(sv, 14, hanken600) + 28;
                roundRect(c, sx, 18, sw, 40, 20, 0xA6000000); strokeRect(c, sx, 18, sw, 40, 20, 0x59FFFFFF, 1);
                drawCentered(c, sv, sx, 18, sw, 40, 15, hanken600, LIGHT);
                if (live) hit(sx, 6, sw + 4, 62, () -> actions.saveLyrics());
            }
        }
        // 1.0.20 (A1, Michael 12/08: "the approach is right"): FIT becomes one ZOOM button, always there over a picture
        // (not under lyrics, where zoom doesn't work). Expand arrows = 2x on the centre; shrink arrows while zoomed =
        // back to the whole picture. Pinch and double tap still work.
        if (picture && !lyricsShown && canZoom()) {
            // 1.0.20-beta.2 (Pierre C. 12/10): 26 further from the right edge, away from the Eversolo's own spinning
            // now-playing disc at the top of its sidebar, which sits right next to this corner; 40 drawn (was 34)
            float zx = vw - 80;
            roundRect(c, zx, 18, 40, 40, 20, 0xA6000000); strokeRect(c, zx, 18, 40, 40, 20, 0x59FFFFFF, 1);
            drawIcon(c, zx + 12, 30, 1f, 1.8f, zoom.zoomed() ? ICON_SHRINK : ICON_EXPAND);
            // A1 (Michael 12/10): alone in its corner, so a bigger area, growing left and down only (the right edge
            // stays clear of the Eversolo's disc)
            if (live) hit(vw - 150, 0, 118, 130, () -> {
                long now = System.currentTimeMillis();
                btnWakeAt = now;
                if (zoom.zoomed()) {
                    zoom.reset(); zDetail.clear();
                    vNextAt = now + slideMs();   // a full interval before the slideshow moves on
                } else if (vF != null && vA != null) {
                    zoom.zoomCentre(vF, vA);
                    zoomSettled();
                }
                invalidate();
            });
        }
    }

    // 1.0.20: the button icons, as stroked polylines {x0, y0, x1, y1, ...} in their own small box (the design page's SVGs)
    static final float[][] ICON_CLOSE = {{2, 2, 12, 12}, {12, 2, 2, 12}};
    static final float[][] ICON_EXPAND = {{9.5f, 2.5f, 13.5f, 2.5f, 13.5f, 6.5f}, {13.5f, 2.5f, 9, 7},
                                          {6.5f, 13.5f, 2.5f, 13.5f, 2.5f, 9.5f}, {2.5f, 13.5f, 7, 9}};
    static final float[][] ICON_SHRINK = {{13.5f, 6.5f, 9.5f, 6.5f, 9.5f, 2.5f}, {9.5f, 6.5f, 14, 2},
                                          {2.5f, 9.5f, 6.5f, 9.5f, 6.5f, 13.5f}, {6.5f, 9.5f, 2, 14}};

    private void drawIcon(Canvas c, float x, float y, float unit, float stroke, float[][] lines) {
        p.reset(); p.setAntiAlias(true); p.setColor(LIGHT); p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(stroke * s); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        for (float[] l : lines) {
            path.moveTo(X(x + l[0] * unit), Y(y + l[1] * unit));
            for (int i = 2; i + 1 < l.length; i += 2) path.lineTo(X(x + l[i] * unit), Y(y + l[i + 1] * unit));
        }
        c.drawPath(path, p);
    }

    /** 1.0.20 (A3): the cover view has a seek bar when the track can be skipped through. */
    // 1.0.20-beta.2, design 2c: base colour, medallion size and dimming behind the lyrics
    static final int LYR_BASE = 0xFF16181B;
    static final float LYR_MEDALLION = 620, LYR_DIM = 0.55f;   // 1.0.24 (BG1): 0.45 -> 0.55, a little more cover shows through, lyrics stay clear
    // beta.2-4 (Michael 12/10: "I like the notches, but they are a tad too loud"): 30% white (was 50%), 2 past the bar
    // beta.4-3 (Michael 12/11, on the A6 itself: "I can almost not see them on the screen, read fine on my PC"): back
    // to 50% (the beta.2-4 "quieter" 30% read fine on a PC monitor but washes out on the player's screen)
    static final int TICK_COLOUR = 0x80FFFFFF;
    /** 1.0.24-beta.3 (Michael): a light grayish blue, so the bar reads white (played), grayish blue (loaded), dark gray (not yet). */
    static final int BUFFER_COLOUR = 0xB3667D98;
    /**
     * How much of the bar is loaded: bufferMs over duration, 0..1. Zero (nothing drawn) when the player reports
     * no buffer (local files read 0), no length, or a buffer that is not ahead of the position.
     */
    static float bufferFrac(long bufferMs, long positionMs, long durationMs) {
        if (bufferMs <= 0 || durationMs <= 0 || bufferMs <= positionMs) return 0f;
        return Math.min(1f, bufferMs / (float) durationMs);
    }
    /** beta.4-4 (Michael 12/11, on the A6: "a tad wider maybe 2x width from now, then we are good"): 3 wide (was 1.5). */
    static final float TICK_W = 3f;
    /** beta.4 (L2): a tick on the played (near-white) part of the bar, dark so it stays visible. */
    static final int TICK_PLAYED = 0x8C000000;

    /** The 2c backdrop: dark base, then the cover blurred and dimmed in a round medallion that fades into the base. */
    private void drawLyricsBackdrop(Canvas c, Bitmap cover, float bottom) { drawLyricsBackdrop(c, cover, bottom, false); }

    /** 1.0.24 (BG1): wide = the ART page, the same blurred cover and the same dim, but stretched over the whole frame
     *  (the round medallion hides behind the big cover there), fading only a little in the corners. */
    private void drawLyricsBackdrop(Canvas c, Bitmap cover, float bottom, boolean wide) {
        p.reset(); p.setColor(LYR_BASE);
        c.drawRect(X(0), Y(0), X(vw), Y(bottom), p);
        if (lyrBlur == null || lyrBlurSrc != cover) {
            // cheap, strong blur: shrink to a few pixels, then let bilinear filtering spread them when drawn large
            Bitmap tiny = Bitmap.createScaledBitmap(cover, 12, 12, true);
            lyrBlur = Bitmap.createScaledBitmap(tiny, 48, 48, true);
            lyrBlurSrc = cover;
        }
        float d = LYR_MEDALLION, cx = vw / 2f, cy = bottom / 2f;
        RectF r = wide ? new RectF(X(0), Y(0), X(vw), Y(bottom))
                       : new RectF(X(cx - d / 2), Y(cy - d / 2), X(cx + d / 2), Y(cy + d / 2));
        // 1.0.21-beta.4-5 (LY2, Michael's photo 12/13): the 620 square is taller than the lyrics area, so it spilled into
        // the stats strip below, blurred in the middle and black either side. Keep it inside the backdrop.
        c.save();
        c.clipRect(X(0), Y(0), X(vw), Y(bottom));
        p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
        android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
        m.setScale(LYR_DIM, LYR_DIM, LYR_DIM, 1f);
        p.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
        c.drawBitmap(lyrBlur, null, r, p);
        p.setColorFilter(null);
        // radial fade: clear in the middle, the base colour at the rim, so the square never shows
        if (wide) p.setShader(new RadialGradient(r.centerX(), r.centerY(), (float) Math.hypot(r.width(), r.height()) / 2,
            new int[]{LYR_BASE & 0x00FFFFFF, LYR_BASE & 0x00FFFFFF, (LYR_BASE & 0x00FFFFFF) | 0x99000000}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        else p.setShader(new RadialGradient(r.centerX(), r.centerY(), r.width() / 2,
            new int[]{LYR_BASE & 0x00FFFFFF, LYR_BASE & 0x00FFFFFF, LYR_BASE}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(null);
        c.restore();
    }

    /**
     * 1.0.20-beta.2 (Pierre C. "2b/c", Michael 12/10 picked H1 "and then I can visually inspect", "build it such that
     * we can move if needed"): where the lyrics header (small cover, title, artist, time) sits. One switch:
     * HEADER_RIGHT = H1, top right, opposite the ✕ / ART / SAVE LYRICS buttons; HEADER_ROW = H3, its own row under them.
     * (H2, top left as in the 2c render, would also move the buttons, so it is not a switch here.)
     */
    static final int HEADER_RIGHT = 1, HEADER_ROW = 3;
    static int lyrHeader = HEADER_RIGHT;
    static final float LYR_THUMB = 112, HDR_TITLE = 26, HDR_LINE2 = 18, HDR_TIME = 16, HDR_SLACK = 6;

    /** Draws the header; returns the y the lyrics may start at, so they never run under it. */
    private float drawLyricsHeader(Canvas c, Poller.Snapshot sn, Bitmap cover) {
        Track t = sn.track;
        String title = t.title == null || t.title.isEmpty() ? "Unknown track" : t.title;
        String time = t.durationMs > 0 ? mss(position(sn)) + " / " + mss(t.durationMs) : mss(position(sn));
        String artist = t.artist == null ? "" : t.artist;
        // L2 (Michael 12/10 device test, "like 2x"): 112 thumbnail, the design's size; text scaled with it
        float aw = measure(artist, HDR_LINE2, hanken500), mw = measure(time, HDR_TIME, mono500);
        boolean right = lyrHeader == HEADER_RIGHT;
        float thumbY = right ? 20 : 70;
        float maxW = right ? vw - 16 - LYR_THUMB - 14 - 320 : vw - 60 - LYR_THUMB;   // right: clear of ✕ + ART + SAVE LYRICS
        float tw = Math.min(maxW, measure(title, HDR_TITLE, hanken600));
        float line2 = Math.min(maxW, aw + (aw > 0 ? 10 : 0) + mw);
        float block = Math.max(tw, line2);
        // L5 (Michael 12/10, after trying L3-a: "the thumbnail to the left feels weird, let's just move it back to the
        // right - but 2x feels fine"): cover at the far right, text right-aligned to its left. H3 (row): cover left.
        float thumbX = right ? vw - 16 - LYR_THUMB : 20;
        float textEdge = right ? thumbX - 14 : thumbX + LYR_THUMB + 14;
        if (cover != null) {
            p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
            c.drawBitmap(cover, null, new RectF(X(thumbX), Y(thumbY), X(thumbX + LYR_THUMB), Y(thumbY + LYR_THUMB)), p);
            strokeRect(c, thumbX, thumbY, LYR_THUMB, LYR_THUMB, 6, 0x33FFFFFF, 1);
        }
        float mid = thumbY + LYR_THUMB / 2;
        // L1 (Michael 12/10: "Agnes Ob..." with room to spare): ellipsize at the measured width rounds just under it,
        // so every width passed down gets a little slack; only a really long name is cut
        float tx = right ? textEdge - tw : textEdge, lx = right ? textEdge - line2 : textEdge;
        text(c, title, tx, mid - 6, HDR_TITLE, hanken600, LIGHT, tw + HDR_SLACK);
        float artistW = Math.max(0, line2 - mw - (aw > 0 ? 10 : 0));
        if (aw > 0) text(c, artist, lx, mid + 26, HDR_LINE2, hanken500, 0xB3FFFFFF, artistW + HDR_SLACK);
        text(c, time, lx + line2 - mw, mid + 26, HDR_TIME, mono500, 0x99FFFFFF, mw + HDR_SLACK);
        return thumbY + LYR_THUMB + 14;
    }

    /** 1.0.20-beta.2 (Pierre C., design 2c): ticks every whole minute; every 5 minutes past half an hour. */
    static int tickStepMinutes(long durationMs) {
        return durationMs > 30 * 60_000L ? 5 : 1;
    }

    /**
     * Minute ticks on a seek bar from x, w wide, centred on y.
     * beta.4 (L2, Pierre C. 12/11: "les marques de minutes disparaissent au fur et à mesure"): a light tick vanished on
     * the near-white played part, so a tick the song has passed is drawn dark (playedColour) instead.
     */
    private void drawMinuteTicks(Canvas c, long durationMs, float x, float w, float y, float h, int colour,
                                 float playedFrac, int playedColour) {
        int step = tickStepMinutes(durationMs);
        for (long m = step; m * 60_000L < durationMs; m += step) {
            float fx = x + w * (m * 60_000L) / (float) durationMs;
            int col = tickPlayed(m, durationMs, playedFrac) ? playedColour : colour;
            roundRect(c, fx - TICK_W / 2, y - h / 2, TICK_W, h, TICK_W / 2, col);
        }
    }

    /** beta.4 (L2): the tick at minute m sits on the played (light) part of the bar. */
    static boolean tickPlayed(long minute, long durationMs, float playedFrac) {
        return durationMs > 0 && minute * 60_000L <= playedFrac * durationMs;
    }

    private static boolean coverBar(Poller.Snapshot sn, boolean lyricsShown) {
        return !lyricsShown && sn != null && sn.track != null && sn.track.durationMs > 0 && sn.track.canSeek;
    }

    /**
     * 1.0.20 (A3, Pierre C. 12/08: long classical tracks, no seek bar in cover view; Michael: reuse Simple's): a
     * tap-to-seek bar across the bottom, above the dots and stats line. It shows and fades with them, and only takes
     * taps while they are showing; a tap on the picture brings it back.
     */
    private void drawCoverBar(Canvas c, Poller.Snapshot sn, boolean live) {
        Track t = sn.track;
        // 1.0.20-beta.2 (Pierre C. 12/10: "barre pas assez épaisse"): 10 thick (was 6), a taller touch strip, minute ticks
        float x = 20, w = vw - 40, y = 398, bh = 10;
        float frac = Math.min(1f, position(sn) / (float) t.durationMs);
        roundRect(c, x, y, w, bh, bh / 2, 0x33FFFFFF);
        float bf = bufferFrac(t.bufferMs, position(sn), t.durationMs);
        if (bf > 0) roundRect(c, x, y, w * bf, bh, bh / 2, BUFFER_COLOUR);
        if (frac > 0) roundRect(c, x, y, w * frac, bh, bh / 2, 0xE6FFFFFF);
        drawMinuteTicks(c, t.durationMs, x, w, y + bh / 2, bh + 4, TICK_COLOUR, frac, TICK_PLAYED);   // beta.2-4: quieter (Michael)
        if (!live) return;
        final float left = X(x), width = w * s;
        hit(x, y - 16, w, bh + 28, () -> {
            wakeControls();   // a full interval of controls after a seek
            float f = Math.max(0f, Math.min(1f, (tapX - left) / width));
            seek(Math.round(f * t.durationMs));
        });
    }

    /** 1.0.20 (A4): "No lyrics" and, when there is one, the LRCLIB pill, side by side and centred, one row at y. */
    /**
     * 1.0.20 (A4): "No lyrics" and, when there is one, the LRCLIB pill, side by side and centred, one row at y.
     * LY1 (Michael's screenshot 12/13, "we have a lot of room here"): the "Auto-fetch this album" pill sits right of
     * the LRCLIB pill, lit (filled) while armed. Shown whenever the track can be looked up, or while armed.
     */
    /**
     * 1.0.24 (LC1, Michael 12/20 device pass): with no big cover there is room, so the note is a real sentence and the
     * buttons sit on their own row under it, all centred in the free space between the header and the seek bar.
     * A lookup state (busy / not found / result) is one plain line between the sentence and the buttons.
     */
    private void drawNoLyricsBlock(Canvas c, float top, float bottom) {
        String sentence = viewer.folder != null ? "No lyrics found in the music folder" : "No lyrics found for this track";
        boolean tappable = lyricsFetch == FETCH_READY || lyricsFetch == FETCH_FAILED;
        String status = null;
        if (isFetchResult(lyricsFetch)) {
            if (fetchResultShowing(lyricsFetch, fetchResultAt, System.currentTimeMillis())) status = fetchResultText(lyricsFetch);
        } else if (fetchLabel() != null && !tappable) status = fetchLabel();
        String fl = tappable ? fetchLabel() : null;
        String auto = lyricsFetch != FETCH_NONE || autoFetch ? (autoFetch ? AUTO_ON : AUTO_OFF) : null;
        float fw = fl == null ? 0 : measure(fl, 15, hanken600) + 32;
        float aw = auto == null ? 0 : measure(auto, 15, hanken600) + 32;
        boolean pills = fw > 0 || aw > 0;
        float sh = 30, gap = 14, th = 36;
        float blockH = sh + (status != null ? 28 : 0) + (pills ? gap + th : 0);
        float y = top + (bottom - top - blockH) / 2;
        drawCentered(c, sentence, 0, y, vw, sh, 20, hanken500, 0xCCFFFFFF);
        y += sh;
        if (status != null) { drawCentered(c, status, 0, y, vw, 28, 15, hanken500, 0x99FFFFFF); y += 28; }
        if (!pills) return;
        y += gap;
        float x = (vw - fw - aw - (fw > 0 && aw > 0 ? 12 : 0)) / 2;
        if (fw > 0) {
            roundRect(c, x, y, fw, th, 18, 0x33FFFFFF);
            strokeRect(c, x, y, fw, th, 18, 0x80FFFFFF, 1);
            drawCentered(c, fl, x, y, fw, th, 15, hanken600, LIGHT);
            hit(x, y - 4, fw, th + 8, actions::fetchLyrics);   // LY4: taller tap area than the pill
            x += fw + 12;
        }
        if (aw > 0) {
            roundRect(c, x, y, aw, th, 18, autoFetch ? LIGHT : 0x33FFFFFF);
            strokeRect(c, x, y, aw, th, 18, autoFetch ? LIGHT : 0x80FFFFFF, 1);
            drawCentered(c, auto, x, y, aw, th, 15, hanken600, autoFetch ? 0xFF111111 : LIGHT);
            hit(x, y - 4, aw, th + 8, actions::toggleAutoFetch);
        }
    }

    private void drawNoLyricsRow(Canvas c, float y) {
        String auto = lyricsFetch != FETCH_NONE || autoFetch ? (autoFetch ? AUTO_ON : AUTO_OFF) : null;
        float aw = auto == null ? 0 : measure(auto, 15, hanken600) + 32;
        float end = drawNoteRow(c, "No lyrics", fetchLabel(), y, aw > 0 ? aw + 12 : 0);
        if (auto == null) return;
        float ax = end + 12;
        roundRect(c, ax, y, aw, 36, 18, autoFetch ? LIGHT : 0x33FFFFFF);
        strokeRect(c, ax, y, aw, 36, 18, autoFetch ? LIGHT : 0x80FFFFFF, 1);
        drawCentered(c, auto, ax, y, aw, 36, 15, hanken600, autoFetch ? 0xFF111111 : LIGHT);
        hit(ax, y - 4, aw, 44, actions::toggleAutoFetch);   // 1.0.24 (LY4)
    }

    /** beta.4 (L1): the same row under untimed text from a file beside the song: a short note and the LRCLIB pill. */
    private void drawNoteRow(Canvas c, String note, String label, float y) { drawNoteRow(c, note, label, y, 0); }

    /** The note row centred with `extra` room kept on its right (LY1); returns where the row's content ends. */
    private float drawNoteRow(Canvas c, String note, String label, float y, float extra) {
        // 1.0.20-beta.5 (C1-A + E2): a lookup result is one plain line in the row for 5 s, then just the note; a state
        // that can't be tapped never wears a pill (only real buttons get a box)
        if (isFetchResult(lyricsFetch)) {
            boolean showing = fetchResultShowing(lyricsFetch, fetchResultAt, System.currentTimeMillis());
            String line = showing ? fetchResultText(lyricsFetch) : note;
            float tw = measure(line, 16, hanken500) + 4, tx = (vw - tw - extra) / 2;
            drawCentered(c, line, tx, y, tw, 36, 16, hanken500, 0x99FFFFFF);
            return tx + tw;
        }
        float nw = measure(note, 16, hanken500) + 4;
        boolean tappable = lyricsFetch == FETCH_READY || lyricsFetch == FETCH_FAILED;
        if (label != null && !tappable) {   // "Looking up lyrics…": plain text beside the note, no box
            float lw = measure(label, 15, hanken500);
            float lx = (vw - nw - 16 - lw - extra) / 2;
            drawCentered(c, note, lx, y, nw, 36, 16, hanken500, 0x99FFFFFF);
            drawCentered(c, label, lx + nw + 16, y, lw, 36, 15, hanken500, 0x99FFFFFF);
            return lx + nw + 16 + lw;
        }
        float pw = label == null ? 0 : measure(label, 15, hanken600) + 32;
        float x0 = (vw - nw - (pw > 0 ? 16 + pw : 0) - extra) / 2;
        drawCentered(c, note, x0, y, nw, 36, 16, hanken500, 0x99FFFFFF);
        if (label == null) return x0 + nw;
        float px = x0 + nw + 16;
        roundRect(c, px, y, pw, 36, 18, tappable ? 0x33FFFFFF : 0x14FFFFFF);
        strokeRect(c, px, y, pw, 36, 18, tappable ? 0x80FFFFFF : 0x33FFFFFF, 1);
        drawCentered(c, label, px, y, pw, 36, 15, hanken600, tappable ? LIGHT : 0x99FFFFFF);
        if (tappable) hit(px, y - 4, pw, 44, actions::fetchLyrics);   // 1.0.24 (LY4): taller tap area than the pill
        return px + pw;
    }

    /** The LRCLIB pill's text for the current fetch state, null when there is no pill. */
    private String fetchLabel() {
        if (lyricsFetch == FETCH_NONE) return null;
        return lyricsFetch == FETCH_BUSY ? "Looking up lyrics…"
            : lyricsFetch == FETCH_NOT_FOUND ? "Not found on LRCLIB"
            : lyricsFetch == FETCH_NO_TIMED ? "No timed lyrics on LRCLIB"
            : lyricsFetch == FETCH_FAILED ? "Couldn't reach LRCLIB, tap to retry" : "Fetch lyrics";
    }

    /** beta.4 (L1): the pill under untimed text from the owner's own file asks for TIMED lyrics. */
    private String timedFetchLabel() {
        return lyricsFetch == FETCH_READY ? "Look for timed lyrics" : fetchLabel();
    }

    /** beta.4 (L1): untimed text from a file beside the song (not fetched) gets the LRCLIB pill under it. */
    static boolean offerTimedFetch(boolean synced, boolean fetchedFromLrclib, int fetchState) {
        return !synced && !fetchedFromLrclib && fetchState != FETCH_NONE;
    }

    private void drawViewerChrome(Canvas c, Poller.Snapshot sn, long now, int n, boolean lyricsShown, float ca) {
        boolean live = ca > 0.5f;   // half faded: taps go to the picture (show controls), not to a bar you can barely see
        // (1.0.19: LYRICS / COVER and SAVE LYRICS moved to drawViewerButtons, never fully faded)
        if (vPromo && !lyricsShown) {   // 1.0.20 (M3/M4): two dots, the card is the second; no stats line over it
            if (n > 1) return;   // M6: the Open card says where the pictures are; no dot row
            p.reset(); p.setAntiAlias(true);
            for (int i = 0; i < 2; i++) {
                p.setColor(alpha(i == 1 ? LIGHT : 0x4DFFFFFF, ca));
                c.drawCircle(X(vw / 2 - 7 + i * 14), Y(418), (i == 1 ? 4f : 3f) * s, p);
            }
            return;
        }
        if (coverBar(sn, lyricsShown)) drawCoverBar(c, sn, live);   // 1.0.20 (A3)

        // 1.0.13.1: "3 / 12 · Scan/03.jpg" moved OFF the picture into the dot row (Václav H. 2026-11-23: the top label
        // disturbed the booklet). It cross-fades with the dots: in over LABEL_IN, holds, out over LABEL_OUT (Michael: "soft").
        if (n > 1 && !lyricsShown) {   // 1.0.14: the dots belong to the pictures, which are hidden under lyrics
            float dy = 418;
            long since = now - vChangedAt;
            float la = n > 12 ? 1f   // counter mode: the label just stays (Michael: fading back only drops the file name)
                    : since < LABEL_IN ? since / (float) LABEL_IN
                    : since < LABEL_MS - LABEL_OUT ? 1f
                    : since < LABEL_MS ? (LABEL_MS - since) / (float) LABEL_OUT : 0f;
            if (la > 0f && n <= 12) vAnim = true;
            float da = 1f - la;
            if (da > 0f) {
                if (n <= 12) {
                    float gap = 14, dx = vw / 2 - (n - 1) * gap / 2;
                    p.reset(); p.setAntiAlias(true);
                    for (int i = 0; i < n; i++) {
                        p.setColor(alpha(i == vIdx ? LIGHT : 0x4DFFFFFF, da));
                        c.drawCircle(X(dx + i * gap), Y(dy), (i == vIdx ? 4f : 3f) * s, p);
                    }
                } else {
                    drawCentered(c, (vIdx + 1) + " / " + n, 0, dy - 9, vw, 18, 13, mono400, alpha(0xB3FFFFFF, da));
                }
            }
            if (la > 0f) {
                String lab = viewer.label(vIdx);
                String cnt = (vIdx + 1) + " / " + n + (lab != null ? "  ·  " + lab : "");
                tp.setTypeface(mono400); tp.setTextSize(13 * s);
                String fit = TextUtils.ellipsize(cnt, tp, (vw - 80) * s, TextUtils.TruncateAt.MIDDLE).toString();
                drawCentered(c, fit, 0, dy - 9, vw, 18, 13, mono400, alpha(0xD9FFFFFF, la));
            }
        } else if (n == 1 && !lyricsShown && viewer.folder != null) {
            // 1.0.20 (M1): one picture. Where bigger albums show "3 / 12 · file", a hint fades in and out the same way
            long since = now - vChangedAt;
            float la = since < LABEL_IN ? since / (float) LABEL_IN
                    : since < LABEL_MS - LABEL_OUT ? 1f
                    : since < LABEL_MS ? (LABEL_MS - since) / (float) LABEL_OUT : 0f;
            if (la > 0f) {
                vAnim = true;
                drawCentered(c, PROMO_HINT, 0, 418 - 9, vw, 18, 13, mono400, alpha(0xD9FFFFFF, la));
            }
        }

        // reduced stats line. 1.0.12: Quality first (Michael: "a mini version of Quality"), then badge, format,
        // channels and time. No progress bar on purpose: the time already says where you are.
        if (sn == null || sn.track == null) return;
        Track t = sn.track;
        // badge first, then Quality (Michael 2026-11-20: "show Bit-perfect first, then quality")
        float y = 434, lx = 20;
        if (t.badge != Track.Badge.NONE) {
            boolean checking = t.badge == Track.Badge.CHECKING;
            lx += drawBadge(c, t.badgeText, badgeColor(t.badge), lx, y, 15, checking) + 12;
        }
        String q = quality(t);
        if (q != null) {
            text(c, q, lx, y + 21, 16, hanken600, ACCENT, 140);
            lx += Math.min(140, measure(q, 16, hanken600)) + 12;
        }
        // 1.0.13.1 (Michael 2026-11-23): tighter line, the title gets the room. Format in the proportional font, only
        // the time keeps fixed-width digits; thin separators. If the title still doesn't fit, the stats give way:
        // stereo "2 ch" first, then the total time (elapsed only). Badge, quality word and rate always stay.
        String base = t.formatShort == null ? "" : t.formatShort;
        int ch = t.channels != null && t.channels >= 1 ? (int) Math.round(t.channels) : 0;
        String title = t.title == null ? "" : t.title;
        String artist = t.artist == null || t.artist.isEmpty() ? "" : "  ·  " + t.artist;
        float titleW = measure(title, 17, hanken500) + measure(artist, 17, hanken500);
        long pos = position(sn);
        String tmFull = t.durationMs > 0 ? mss(pos) + " / " + mss(t.durationMs) : t.state == 3 ? "" : "Paused";
        String tmShort = t.durationMs > 0 ? mss(pos) : tmFull;
        String fmt = base, tm = tmFull;
        for (int step = 0; step < 3; step++) {
            fmt = ch >= 1 && (ch != 2 || t.channelsSecond != null || step == 0) ? (base.isEmpty() ? "" : base + " · ") + t.chText() : base;
            tm = step < 2 ? tmFull : tmShort;
            float used = lx + measure(fmt, 16, hanken500) + (fmt.isEmpty() ? 0 : 14) + measure(tm, 16, mono400) + 20;
            if (titleW <= vw - 20 - used) break;
        }
        if (!fmt.isEmpty()) {
            text(c, fmt, lx, y + 21, 16, hanken500, 0xD9FFFFFF, 400);
            lx += Math.min(400, measure(fmt, 16, hanken500)) + 14;
        }
        if (!tm.isEmpty()) {
            text(c, tm, lx, y + 21, 16, mono400, 0xB3FFFFFF, 200);
            lx += Math.min(200, measure(tm, 16, mono400)) + 20;
        }
        drawTitleLine(c, title, artist, lx, vw - 20, y + 21);
    }

    // 1.0.13.1: the viewer's title scrolls gently only when it doesn't fit (Michael: "subtly so, not annoying").
    private static final long LABEL_MS = 3700, LABEL_IN = 600, LABEL_OUT = 800;   // fix3: slower fades (Michael)
    private static final float TITLE_SPEED = 25f;          // canvas units per second; the one knob to tune on the A6
    // fix4 (Michael 2026-11-23): first scroll 3 s after the track starts, then a long REST between repeats, so it
    // doesn't keep moving ("you don't need to constantly see it scroll, maybe every 5 or even 10 seconds").
    private static final long TITLE_HOLD_FIRST = 3000, TITLE_REST = 8000, TITLE_HOLD_END = 2000, TITLE_FADE = 300;
    private boolean vAnim;

    /** One scrolling slot (viewer stats line, Simple title): which text it is showing and when that started. */
    private static final class Marquee { String key; long start; Bitmap bmp; String bmpKey; }
    private final Marquee vMarquee = new Marquee(), sMarquee = new Marquee();
    private boolean sAnim;   // Simple: the title is moving, ask for vsync frames

    private static int alpha(int col, float a) {
        int al = Math.round(((col >>> 24) & 0xFF) * Math.max(0f, Math.min(1f, a)));
        return (al << 24) | (col & 0xFFFFFF);
    }

    private void drawTitleLine(Canvas c, String title, String artist, float x0, float x1, float baseline) {
        if (x1 - x0 < 40) return;
        if (marquee(c, vMarquee, new String[]{title, artist}, new int[]{LIGHT, 0xB3FFFFFF}, hanken500, 17, 0, x0, x1, baseline))
            vAnim = true;   // resting phases need no frames: the viewer already redraws every 250 ms
    }

    /** Set by marquee(): when a resting title next starts moving (0 = never), so a still screen wakes for it. */
    private long lastWake;

    /**
     * Draws the parts on one line from x0. If they fit: plain, returns false. If not: holds, scrolls gently to the
     * end, holds, fades back to the start, rests, repeats. Soft edges are an alpha mask, so any background works.
     * Returns true while the text is MOVING or fading (the caller asks for vsync frames then).
     */
    private boolean marquee(Canvas c, Marquee m, String[] parts, int[] cols, Typeface tf, float size, float spacing,
                            float x0, float x1, float baseline) {
        float avail = x1 - x0;
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setLetterSpacing(spacing);
        float[] w = new float[parts.length];
        float total = 0;
        for (int i = 0; i < parts.length; i++) { w[i] = parts[i] == null ? 0 : tp.measureText(parts[i]) / s; total += w[i]; }
        if (total <= avail) {
            float x = x0;
            for (int i = 0; i < parts.length; i++) {
                if (parts[i] == null || parts[i].isEmpty()) continue;
                tp.setColor(cols[i]);
                c.drawText(parts[i], X(x), Y(baseline), tp);
                x += w[i];
            }
            tp.setLetterSpacing(0);
            m.key = null;
            lastWake = 0;
            return false;
        }
        StringBuilder kb = new StringBuilder();
        for (String pt : parts) kb.append(pt).append('|');
        String key = kb.toString();
        // fix5: animation frame time (when this frame is shown), not the wall clock at draw time: even steps
        long now = android.view.animation.AnimationUtils.currentAnimationTimeMillis();
        if (!key.equals(m.key)) { m.key = key; m.start = now; }
        float dist = total - avail + 8;
        long scrollMs = (long) (dist / TITLE_SPEED * 1000);
        long first = TITLE_HOLD_FIRST + scrollMs + TITLE_HOLD_END + TITLE_FADE;
        long e = now - m.start, ph, hold;
        boolean repeat = e >= first;
        if (!repeat) { ph = e; hold = TITLE_HOLD_FIRST; }
        else { ph = (e - first) % (TITLE_REST + scrollMs + TITLE_HOLD_END + TITLE_FADE); hold = TITLE_REST; }
        float off, a = 1f;
        boolean moving;
        long wall = System.currentTimeMillis();
        if (ph < hold) {
            off = 0;
            moving = repeat && ph < TITLE_FADE;
            if (moving) a = ph / (float) TITLE_FADE;
            lastWake = wall + (hold - ph);
        } else if (ph < hold + scrollMs) { off = (ph - hold) / 1000f * TITLE_SPEED; moving = true; }
        else if (ph < hold + scrollMs + TITLE_HOLD_END) { off = dist; moving = false; lastWake = wall + (hold + scrollMs + TITLE_HOLD_END - ph); }
        else { off = dist; a = 1f - (ph - hold - scrollMs - TITLE_HOLD_END) / (float) TITLE_FADE; moving = true; }

        float top = baseline - size * 1.4f, bot = baseline + size * 0.5f;
        // fix5: the text is drawn ONCE into a bitmap per title (and size); each frame slides it with one draw call.
        // fix4 made a fresh off-screen layer every frame for the soft edges, which is what made both screens choppy.
        String bk = key + size + "|" + s;
        if (m.bmp == null || !bk.equals(m.bmpKey)) {
            if (m.bmp != null) m.bmp.recycle();
            int bw = (int) Math.ceil(total * s) + 4, bh = (int) Math.ceil((bot - top) * s);
            m.bmp = Bitmap.createBitmap(Math.max(1, bw), Math.max(1, bh), Bitmap.Config.ARGB_8888);
            Canvas bc = new Canvas(m.bmp);
            tp.setSubpixelText(true);
            float x = 2;
            for (int i = 0; i < parts.length; i++) {
                if (parts[i] == null || parts[i].isEmpty()) continue;
                tp.setColor(cols[i]);
                bc.drawText(parts[i], x, (baseline - top) * s, tp);
                x += w[i] * s;
            }
            tp.setSubpixelText(false);
            m.bmpKey = bk;
        }
        tp.setLetterSpacing(0);
        BitmapShader bs = new BitmapShader(m.bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        Matrix mx = new Matrix();
        mx.setTranslate(X(x0 - off) - 2, Y(top));
        bs.setLocalMatrix(mx);
        // soft edges in the same draw: a mask over the slot (DST_IN), left edge only once it has moved
        float fe = 18 / avail;
        int lc = off > 0.5f ? 0x00000000 : 0xFF000000, rc = off < dist - 0.5f ? 0x00000000 : 0xFF000000;
        Shader mask = new android.graphics.LinearGradient(X(x0), 0, X(x1), 0,
                new int[]{lc, 0xFF000000, 0xFF000000, rc}, new float[]{0f, fe, 1f - fe, 1f}, Shader.TileMode.CLAMP);
        p.reset(); p.setAntiAlias(true); p.setFilterBitmap(true);
        p.setShader(new android.graphics.ComposeShader(bs, mask, android.graphics.PorterDuff.Mode.DST_IN));
        p.setAlpha(Math.round(255 * Math.max(0f, Math.min(1f, a))));
        c.drawRect(X(x0), Y(top), X(x1), Y(bot), p);
        p.setShader(null);
        return moving;
    }

    /**
     * 1.0.12: lyrics, large, for reading across the room. Synced: the current line big and bright with two lines
     * before and three after, dimmer. Unsynced (no timestamps): the text scrolls with the track's progress.
     */
    /** 1.0.16 (#838, Pierre C.): tapping a synced lyric line jumps to it. Unsynced text has no times to jump to. */
    private void lineHit(int i, float x, float y, float w, float h) {
        final long ms = lyrics.lines.get(i).ms;
        if (snap != null && snap.track != null && snap.track.canSeek) hit(x, y, w, h, () -> { lyrSeekAt = System.currentTimeMillis(); lyricsChromeBack(lyrSeekAt); lyrEndBrowse(); seek(ms); });
    }

    /** 1.0.19-beta.3: a touch on the lyrics brings the chrome back until the slideshow's next tick. */
    private void lyricsChromeBack(long now) { vNextAt = now + slideMs(); vChrome.show(now); }

    // 1.0.16 (#838): a bar under the lyrics. Shown when lyrics open or on a touch; 1.0.19-beta.9: thicker, then dims (never gone).
    private long lyrSeekAt;
    // 1.0.16-beta.4: look-ahead state for synced lyrics
    private Lrc lyrFor;
    private boolean lyrBrowsing, lyrDragging;
    private float lyrViewY, lyrViewMid, lyrDownMid, lyrGlideFrom;
    private long lyrTouchAt, lyrGlideAt;
    static final long LYR_RETURN_MS = 4000, LYR_GLIDE_MS = 450;
    private void lyrEndBrowse() {
        if (lyrBrowsing) { lyrBrowsing = false; lyrGlideFrom = lyrViewY; lyrGlideAt = System.currentTimeMillis(); }
    }
    /** 1.0.16-beta.5 (Michael): Up/Down arrows scroll synced lyrics one line, no seek. False = not in lyrics. */
    public boolean lyricsStep(int dir) {
        if (!lyricsScrollable()) return false;
        lyrBrowse(lyrBrowsing ? lyrViewY : lyrViewMid, dir * LyricSize.ctxRow());   // one line per press
        return true;
    }
    private boolean lyricsScrollable() { return viewer != null && lyricsOn && lyrics != null && lyrics.synced; }
    /** Move the lyrics by dy content units without seeking (drag or mouse wheel). */
    private void lyrBrowse(float fromMid, float dy) {
        lyrBrowsing = true; lyrGlideAt = 0;
        lyrViewY = fromMid + dy;
        lyrTouchAt = System.currentTimeMillis();
        lyricsChromeBack(lyrTouchAt);
        invalidate();
    }
    // 1.0.19-beta.9: shown ViewerChrome.BAR_SHOW_MS after a touch, then dimmed (never gone), see ViewerChrome.barAlpha
    private float lyrBarAlpha(long now) { return ViewerChrome.barAlpha(now - lyrSeekAt); }
    private void drawLyricsBar(Canvas c, Poller.Snapshot sn, float y, long now) {
        Track t = sn.track;
        if (t == null || t.durationMs <= 0 || !t.canSeek) return;
        float a = lyrBarAlpha(now), x = 70, w = vw - 140;
        // 1.0.19-beta.9 (Pierre C. / Michael): 8 thick (was 4), a 40-tall touch strip (was 24), and it only dims, so a
        // tap always seeks
        float bh = 8, by = y - 2;
        long posMs = position(sn);
        float frac = Math.min(1f, posMs / (float) t.durationMs);
        roundRect(c, x, by, w, bh, bh / 2, alpha(0x33FFFFFF, a));
        float bf = bufferFrac(t.bufferMs, posMs, t.durationMs);
        if (bf > 0) roundRect(c, x, by, w * bf, bh, bh / 2, alpha(BUFFER_COLOUR, a));
        if (frac > 0) roundRect(c, x, by, w * frac, bh, bh / 2, alpha(0xE6FFFFFF, a));
        // 1.0.20-beta.2 (Pierre C. 12/08: "a tick every minute"; design 2c): minute ticks, and the times at both ends
        drawMinuteTicks(c, t.durationMs, x, w, by + bh / 2, bh + 4, alpha(TICK_COLOUR, a), frac, alpha(TICK_PLAYED, a));   // beta.2-4: quieter (Michael)
        text(c, mss(posMs), 16, by + bh / 2 + 5, 14, mono500, alpha(0x99FFFFFF, a), 52);
        String end = mss(t.durationMs);
        text(c, end, vw - 16 - measure(end, 14, mono500), by + bh / 2 + 5, 14, mono500, alpha(0x99FFFFFF, a), 52);
        if (a < 1f && a > ViewerChrome.BUTTON_DIM) vAnim = true;
        final float left = X(x), width = w * s;
        hit(x, by - 16, w, 40, () -> {
            lyrSeekAt = System.currentTimeMillis();
            lyricsChromeBack(lyrSeekAt);
            float f = Math.max(0f, Math.min(1f, (tapX - left) / width));
            seek(Math.round(f * t.durationMs));
        });
    }

    private void drawLyrics(Canvas c, Poller.Snapshot sn, float top, float bottom) {
        Track t = sn.track;
        long pos = position(sn);
        float w = vw - 140, cx = 70;
        if (lyrics.synced) {
            // 1.0.16-beta.4 (Michael, like Tidal / Apple Music): the lyrics are one list. Drag or mouse-wheel to read
            // ahead or back without seeking; LYR_RETURN_MS after the last touch it glides back to the current line.
            // A tap on a line still jumps there; the current line stays big and white wherever it is.
            int cur = lyrics.indexAt(pos);
            long now = System.currentTimeMillis();
            float mid = (top + bottom) / 2;
            int n = lyrics.lines.size();
            if (lyrics != lyrFor) { lyrFor = lyrics; lyrBrowsing = false; lyrGlideAt = 0; }
            // layout: every line CTX_ROW tall, the current one wrapped to up to 2 rows, PAD of room either side of it.
            // 1.0.19-beta.3 (Michael, "too small from the couch"): sizes from LyricSize; a current line that needs more
            // than 2 rows shrinks (down to the old 34) before anything is cut.
            String curText = cur >= 0 && !lyrics.lines.get(cur).text.isEmpty() ? lyrics.lines.get(cur).text : "\u266a";
            float curSize = LyricSize.cur();
            List<String> curRows = wrap(curText, curSize, hanken600, w);
            while (curRows.size() > 2 && curSize > LyricSize.CUR_MIN) {
                curSize = Math.max(LyricSize.CUR_MIN, curSize - 4);
                curRows = wrap(curText, curSize, hanken600, w);
            }
            if (curRows.size() > 2) curRows = curRows.subList(0, 2);
            float curRow = LyricSize.curRow(curSize);
            float[] lt = new float[n], lh = new float[n];
            float acc = 0;
            for (int i = 0; i < n; i++) {
                if (i == cur) acc += LyricSize.pad();
                lt[i] = acc; lh[i] = i == cur ? curRows.size() * curRow : LyricSize.ctxRow();
                acc += lh[i];
                if (i == cur) acc += LyricSize.pad();
            }
            float follow = cur >= 0 ? lt[cur] + lh[cur] / 2 : (n > 0 ? lt[0] : 0);
            if (lyrBrowsing && !lyrDragging && now - lyrTouchAt > LYR_RETURN_MS) {
                lyrBrowsing = false; lyrGlideFrom = lyrViewY; lyrGlideAt = now;
            }
            float view;
            if (lyrBrowsing) {
                float lo = n > 0 ? lt[0] + 16 : 0, hi = n > 0 ? lt[n - 1] + lh[n - 1] / 2 : 0;
                lyrViewY = Math.max(lo, Math.min(hi, lyrViewY));
                view = lyrViewY;
            } else if (lyrGlideAt > 0 && now - lyrGlideAt < LYR_GLIDE_MS) {
                float k = (now - lyrGlideAt) / (float) LYR_GLIDE_MS, e = 1 - (1 - k) * (1 - k) * (1 - k);
                view = lyrGlideFrom + (follow - lyrGlideFrom) * e;
                vAnim = true;
            } else {
                lyrGlideAt = 0;
                view = follow;
            }
            lyrViewMid = view;
            for (int i = 0; i < n; i++) {
                float y = mid + lt[i] - view;
                // 1.0.19-beta.11 (B3, Pierre C.: the seek bar sat on the last line): only lines that fit above the
                // bottom are drawn, so nothing runs under the bar
                // L4 (Michael 12/10 device test, beta.2-2: a 2-row current line pushed the line above it under the
                // header): a line that doesn't fully fit below the top isn't drawn either. The current line keeps the
                // old rule (dropped only when wholly above), so it never vanishes while you read ahead.
                if (y + lh[i] > bottom || (i == cur ? y + lh[i] < top : y < top)) continue;
                if (i == cur) {
                    float ry = y;
                    for (String r : curRows) { drawCentered(c, r, cx, ry, w, curRow, curSize, hanken600, Color.WHITE); ry += curRow; }
                } else {
                    // 1.0.19-beta.3 (Michael: "a shade darker so current really pops"): next line 60→45%, the rest 50→35%
                    int col = lyrBrowsing ? 0x80FFFFFF : (i == cur + 1 ? 0x73FFFFFF : 0x59FFFFFF);
                    String txt = lyrics.lines.get(i).text;
                    float sz = LyricSize.fit(LyricSize.ctx(), LyricSize.CTX_MIN, measure(txt, LyricSize.ctx(), hanken500), w);
                    drawCentered(c, txt, cx, y, w, LyricSize.ctxRow(), sz, hanken500, col);
                }
                lineHit(i, cx, y, w, lh[i]);
            }
        } else {
            // 1.0.18-beta.4 (B9, Michael's Dorian (Daniel Matz Rework): LRCLIB only has untimed text) say why it doesn't follow
            if (offerTimedFetch(lyrics.synced, lyricsSavable, lyricsFetch)) {
                // beta.4 (L1, Pierre C.): untimed text from a file beside the song; LRCLIB may have a timed version
                drawNoteRow(c, "Not timed", timedFetchLabel(), bottom - 38);
                bottom -= 46;
            } else {
                drawCentered(c, UNTIMED_NOTE, cx, bottom - 26, w, 26, 16, hanken500, 0x80FFFFFF);
                bottom -= 34;
            }
            float frac = t.durationMs > 0 ? Math.min(1f, pos / (float) t.durationMs) : 0f;
            float row = LyricSize.plainRow();
            int n = lyrics.lines.size(), rows = Math.max(1, (int) ((bottom - top) / row));
            int first = Math.max(0, Math.min(n - rows, Math.round(frac * n) - rows / 2));
            float y = top;
            for (int i = first; i < n && y + row <= bottom; i++, y += row) {
                String txt = lyrics.lines.get(i).text;
                float sz = LyricSize.fit(LyricSize.plain(), LyricSize.PLAIN_MIN, measure(txt, LyricSize.plain(), hanken500), w);
                drawCentered(c, txt, cx, y, w, row, sz, hanken500, 0xD9FFFFFF);
            }
        }
    }

    private void drawToggle(Canvas c, float x, float y) {
        float h = NAV_H, segW = (TOG_W - 8) / 2;
        roundRect(c, x, y, TOG_W, h, h / 2, 0x1AFFFFFF);
        // 1.0.10: on Settings & about neither side is selected; Detail then goes back to page 1
        boolean settings = detail && page == FEEDBACK_PAGE;
        if (!settings) {
            float ax = detail ? x + 4 + segW : x + 4;
            roundRect(c, ax, y + 4, segW, h - 8, (h - 8) / 2, LIGHT);
        }
        drawCentered(c, "Simple", x + 4, y + 4, segW, h - 8, 17, hanken600, detail || settings ? 0xBFFFFFFF : DARK_TEXT);
        drawCentered(c, "Detail", x + 4 + segW, y + 4, segW, h - 8, 17, hanken600, detail && !settings ? DARK_TEXT : 0xBFFFFFFF);
        hit(x, y, TOG_W / 2, h, () -> { if (detail) { if (page == FEEDBACK_PAGE) { dropFeedback(); page = pageBeforeSettings; } actions.toggleMode(); } });
        hit(x + TOG_W / 2, y, TOG_W / 2, h, () -> { if (!detail) actions.toggleMode(); else if (page == FEEDBACK_PAGE) leaveSettings(); });
    }

    private void drawVu(Canvas c, float x, float y, float w) {
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, NAV_H - 1.5f, 10, 0x59FFFFFF, 1.5f);
        drawCentered(c, "VU", x, y, w, NAV_H, 18, mono500, Color.WHITE);
        hit(x, y, w, NAV_H, actions::vu);
    }

    /** 1.0.10: gear button, opens Settings & about. Lit while that page is showing. */
    private void drawGear(Canvas c, float x, float y, float w, boolean here) {
        int col = here ? ACCENT : Color.WHITE;
        if (here) roundRect(c, x, y, w, NAV_H, 10, 0x24D9B48A);
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, NAV_H - 1.5f, 10, here ? ACCENT : 0x59FFFFFF, 1.5f);
        float cx = x + w / 2, cy = y + NAV_H / 2;
        p.reset(); p.setAntiAlias(true); p.setColor(col);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(3.6f * s);
        for (int i = 0; i < 8; i++) {                 // teeth
            double a = i * Math.PI / 4;
            float ix = (float) Math.cos(a), iy = (float) Math.sin(a);
            c.drawLine(X(cx + ix * 9.5f), Y(cy + iy * 9.5f), X(cx + ix * 12.5f), Y(cy + iy * 12.5f), p);
        }
        p.setStrokeWidth(3f * s);
        c.drawCircle(X(cx), Y(cy), 7.5f * s, p);       // ring
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(X(cx), Y(cy), 2.2f * s, p);       // hub
        p.setStrokeCap(Paint.Cap.BUTT);
        hit(x, y, w, NAV_H, actions::openSettings);
    }

    /** 1.0.6: opens the Eversolo's own EQ app (on/off per output lives there). Lit like the "EQ active" badge when on. */
    private void drawEq(Canvas c, float x, float y, float w, boolean active, String label) {
        int col = badgeColor(Track.Badge.EQ_ACTIVE);
        if (active) roundRect(c, x, y, w, NAV_H, 10, (col & 0x00FFFFFF) | 0x26000000);   // same tint as the badge
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, NAV_H - 1.5f, 10, active ? col : 0x59FFFFFF, 1.5f);
        drawCentered(c, label, x, y, w, NAV_H, 18, mono500, active ? col : Color.WHITE);
        hit(x, y, w, NAV_H, actions::eq);
    }

    private void drawPill(Canvas c, String text, float x, float y, float size, Typeface tf, int bg, int fg, float padX, float tracking) {
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setLetterSpacing(tracking);
        float tw = tp.measureText(text) / s, h = size + 12.5f;
        roundRect(c, x, y + 3, tw + 2 * padX, h, h / 2, bg);
        tp.setColor(fg);
        c.drawText(text, X(x + padX), Y(y + 3 + h / 2 + size * 0.35f), tp);
        tp.setLetterSpacing(0);
    }

    private void drawRoundButton(Canvas c, float x, float y, float d, boolean primary, String icon) {
        p.reset(); p.setAntiAlias(true);
        if (primary) { p.setColor(LIGHT); c.drawCircle(X(x + d / 2), Y(y + d / 2), d / 2 * s, p); }
        p.setColor(primary ? DARK_TEXT : Color.WHITE);
        float cx = x + d / 2, cy = y + d / 2, k = d >= 44 ? 1f : 0.75f;
        Path path = new Path();
        switch (icon) {
            case "play":
                path.moveTo(X(cx - 6 * k), Y(cy - 9 * k)); path.lineTo(X(cx + 9 * k), Y(cy)); path.lineTo(X(cx - 6 * k), Y(cy + 9 * k)); path.close();
                c.drawPath(path, p); break;
            case "pause":
                c.drawRect(X(cx - 7 * k), Y(cy - 8 * k), X(cx - 2 * k), Y(cy + 8 * k), p);
                c.drawRect(X(cx + 2 * k), Y(cy - 8 * k), X(cx + 7 * k), Y(cy + 8 * k), p); break;
            case "next":
                path.moveTo(X(cx - 7), Y(cy - 8)); path.lineTo(X(cx + 5), Y(cy)); path.lineTo(X(cx - 7), Y(cy + 8)); path.close();
                c.drawPath(path, p); c.drawRect(X(cx + 5), Y(cy - 8), X(cx + 8), Y(cy + 8), p); break;
            default:
                path.moveTo(X(cx + 7), Y(cy - 8)); path.lineTo(X(cx - 5), Y(cy)); path.lineTo(X(cx + 7), Y(cy + 8)); path.close();
                c.drawPath(path, p); c.drawRect(X(cx - 8), Y(cy - 8), X(cx - 5), Y(cy + 8), p);
        }
    }

    private void drawLock(Canvas c, float x, float y, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f * s);
        c.drawArc(new RectF(X(x + 2.5f), Y(y), X(x + 9.5f), Y(y + 9)), 180, 180, false, p);
        p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(X(x), Y(y + 5), X(x + 12), Y(y + 13)), 1.5f * s, 1.5f * s, p);
    }

    /** 1.0.18-beta.3: the same lock with its shackle lifted and swung open (Passthrough off). */
    private void drawLockOpen(Canvas c, float x, float y, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.6f * s);
        c.drawArc(new RectF(X(x + 5.5f), Y(y - 2.5f), X(x + 12.5f), Y(y + 6.5f)), 180, 180, false, p);
        c.drawLine(X(x + 12.5f), Y(y + 2), X(x + 12.5f), Y(y + 5), p);
        p.setStyle(Paint.Style.FILL);
        c.drawRoundRect(new RectF(X(x), Y(y + 5), X(x + 12), Y(y + 13)), 1.5f * s, 1.5f * s, p);
    }

    private void drawArrow(Canvas c, float x, float y, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * s);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(X(x), Y(y), X(x + 13), Y(y), p);
        c.drawLine(X(x + 9), Y(y - 4), X(x + 13), Y(y), p);
        c.drawLine(X(x + 9), Y(y + 4), X(x + 13), Y(y), p);
    }

    private void drawToast(Canvas c) {
        tp.setTypeface(hanken600); tp.setTextSize(17 * s);
        float tw = tp.measureText(toast) / s;
        float w = Math.min(vw - 40, tw + 36), x = (vw - w) / 2f;
        // 1.0.15-beta.3 (Pierre C.): a long saved path wraps (up to 3 lines) instead of being cut off
        java.util.List<String> lines = wrap(toast, 17, hanken600, w - 36);
        if (lines.size() > 3) lines = lines.subList(0, 3);
        float h = 42 + (lines.size() - 1) * 22, y = 454 - h;
        roundRect(c, x, y, w, h, 12, LIGHT);
        tp.setTypeface(hanken600); tp.setTextSize(17 * s);
        tp.setColor(DARK_TEXT);
        for (int i = 0; i < lines.size(); i++)
            c.drawText(TextUtils.ellipsize(lines.get(i).trim(), tp, (w - 36) * s, TextUtils.TruncateAt.END).toString(), X(x + 18), Y(y + 27 + i * 22), tp);
    }

    /** A tracked capitals label that shrinks (to 75%) before it would run past maxW. */
    private void fitLabel(Canvas c, String text, float x, float baseline, float size, float maxW) {
        float sz = size;
        tp.setTypeface(hanken600); tp.setLetterSpacing(0.14f);
        tp.setTextSize(sz * s);
        while (tp.measureText(text) > maxW * s && sz > size * 0.75f) { sz -= 0.5f; tp.setTextSize(sz * s); }
        tp.setLetterSpacing(0);
        label(c, text, x, baseline, sz);
    }

    // ================================================================ Feedback page (1.0.3)

    /** Full screen in pixels (getRealMetrics: the whole panel, not just our window) plus density. */
    private String screenSize() {
        android.util.DisplayMetrics dm = new android.util.DisplayMetrics();
        android.view.Display d = getDisplay();
        if (d != null) d.getRealMetrics(dm); else dm = getResources().getDisplayMetrics();
        return FeedbackLink.sizeText(dm.widthPixels, dm.heightPixels) + ", " + dm.densityDpi + " dpi";
    }

    /** The part of the screen the player gives the app (it keeps its own sidebar). */
    private String appArea() { return getWidth() > 0 ? FeedbackLink.sizeText(getWidth(), getHeight()) : null; }

    // ---------------------------------------------------------------- Settings & about v3 (1.0.12-3)
    // Designer handoff 2026-11-20 (hifi/files/eversolo-now-playing/design/settings-v3-handoff-2026-11-20.zip), from
    // Michael's call: Feedback moves behind a "Send feedback" row and slides in over the settings, so the settings
    // get the full width in two columns and every item (coming ones too) fits with no scrolling. Grid units, panel
    // x 16 -> W-16, y 64-468. Deliberate departures: Stay in front toggles on the switch only (1.0.11 rule, Michael
    // turned it off by accident tapping the row); no focus ring yet (the app has no remote focus system).

    private static final float SP_TOP = 64, SP_H = 404;
    private static final int FB_FILL = 0xFF131110, DIV = 0x14F4F1EC, BTN_STROKE = 0x47F4F1EC, DESC = 0x9EF4F1EC;
    private boolean filesAllowed;

    // 1.0.12.12: Dynamic Range for the playing track and its album folder (set by MainActivity)
    private DrScan.Item drTrack;
    private DrScan.Album drAlbum;
    private boolean drTrackRunning, drLocal, drDsd;
    private boolean drScrollTop;   // fix10: set by Measure album / again, consumed by the next Detail draw
    private boolean drFollowPaused;   // 1.0.16-beta.1: the user scrolled up during an album measure
    // beta.2 (Michael's screenshot: the newest row sat half under the bottom edge): keep about one row of room below it
    private static final float DR_FOLLOW_MARGIN = 18;
    private float drFollowTarget = -1;   // scroll that puts the newest DR result at the bottom; -1 = not following
    /** A hand scroll during an album measure: up pauses the follow, back down to the newest result resumes it. */
    private void drHandScrolled() {
        if (drFollowTarget >= 0) drFollowPaused = scroll[page] < drFollowTarget - 1;
    }
    private String drWhy;
    private String drUnsupported;   // 1.0.16: "MP2" etc., a local file DR can't read
    /** 1.0.20-beta.3-3: the current DR file's type ("FLAC"), its DSD rate for DSD/ISO files, and when its measure started. */
    private String drFormat, drDsdName;
    private long drTrackStartedAt = -1;
    public void setDrDetail(String format, String dsdName, long trackStartedAt) {
        drFormat = format; drDsdName = dsdName; drTrackStartedAt = trackStartedAt; invalidate();
    }
    public void setDr(boolean local, boolean dsd, String unsupported, DrScan.Item track, String why, boolean trackRunning, DrScan.Album album) {
        drUnsupported = unsupported;
        drLocal = local; drDsd = dsd; drTrack = track; drWhy = why; drTrackRunning = trackRunning; drAlbum = album; invalidate();
    }
    private int slideSecs = 10;
    static final int[] SLIDE_STEPS = { 0, 5, 10, 20, 30, 60 };   // 1.0.14 (Pierre C.): 0 = Off, the slideshow stays put

    private boolean filesOn = true;
    public void setFilesAllowed(boolean granted, boolean on) { filesAllowed = granted; filesOn = on; invalidate(); }
    public void setSlideSecs(int secs) { slideSecs = secs; invalidate(); }
    long slideMs() { return slideSecs <= 0 ? 1_000_000_000_000L : slideSecs * 1000L; }   // Off: never flips on its own
    public boolean feedbackOpen() { return false; }   // 1.0.23 (Settings v6): Feedback and My free apps are sections, not sub-pages
    public void openFeedback() { setSec = 3; invalidate(); }
    private int appSel = FreeApps.FIRST;   // FreeApps tile picked for the big QR (beta.2-2: always one)
    public void openApps() { setSec = 4; appSel = FreeApps.FIRST; invalidate(); }
    public void closeFeedback() { }
    private void dropFeedback() { setSec = 0; qrBigUrl = null; }   // every visit to Settings starts on Display


    private void drawSettings(Canvas c, Poller.Snapshot sn) {
        maxScroll = 0;
        long now = System.currentTimeMillis();
        Track t = sn.track;

        // ---- top bar: the Simple v4 right cluster (cog lit), compact now-playing on the left
        float navLeft = drawNav(c, t);
        float rowEnd = Math.min(navLeft - 12, vw - 476);
        float pbx = rowEnd - 44;
        drawRoundButton(c, pbx, 12, 44, true, t.state == 3 ? "pause" : "play");
        hit(pbx, 12, 44, 44, actions::playPause);
        drawCover(c, sn.cover, 16, 12, 44, 6, false);
        float tx = 16 + 44 + 10, tw = pbx - 10 - tx;
        fitText(c, t.title == null ? "" : t.title, tx, 12 + 16, 16, hanken600, LIGHT, tw);
        float ly = 12 + 23, lx = tx;
        if (t.badge != Track.Badge.NONE && t.badgeText != null) {
            int col = badgeColorV4(t.badge);
            float bw = 7 + 6 + 6 + measure(t.badgeText, 13, hanken600) + 9;
            bw = Math.min(bw, tw);
            roundRect(c, lx, ly, bw, 20, 10, (col & 0x00FFFFFF) | 0x26000000);
            p.reset(); p.setAntiAlias(true); p.setColor(t.badge == Track.Badge.CHECKING ? pulse(col) : col);
            c.drawCircle(X(lx + 7 + 3), Y(ly + 10), 3 * s, p);
            text(c, t.badgeText, lx + 19, ly + 14.5f, 13, hanken600, col, bw - 19 - 9);
            lx += bw + 8;
        }
        long pos = position(sn);
        String time = t.input ? "" : mss(pos) + " / " + (t.durationMs > 0 ? mss(t.durationMs) : "–");   // IN2
        float timeW = measure(time, 13, mono400);
        if (!t.input && pbx - 10 - lx >= 64 + 8 + timeW) {          // the mini bar gives way first
            float frac = t.durationMs > 0 ? Math.min(1f, pos / (float) t.durationMs) : 0;
            roundRect(c, lx, ly + 8.5f, 64, 3, 1.5f, 0x24F4F1EC);
            float bf = bufferFrac(t.bufferMs, pos, t.durationMs);
            if (bf > 0) roundRect(c, lx, ly + 8.5f, 64 * bf, 3, 1.5f, BUFFER_COLOUR);
            if (frac > 0) roundRect(c, lx, ly + 8.5f, 64 * frac, 3, 1.5f, LIGHT);
            lx += 64 + 8;
        }
        text(c, time, lx, ly + 14.5f, 13, mono400, 0xB8F4F1EC, Math.max(0, pbx - 6 - lx));

        // ---- panel: the section rail and the picked section (Settings v6)
        float px = 16, pw = vw - 32;
        roundRect(c, px, SP_TOP, pw, SP_H, 12, 0x0AF4F1EC);
        strokeRect(c, px + 0.5f, SP_TOP + 0.5f, pw - 1, SP_H - 1, 12, 0x12F4F1EC, 1);
        drawSettingsBody(c, sn, now, px, pw);
        if (donateOpen) drawDonate(c);   // DN1: over the settings, Back / Close / a tap outside closes it
        if (helpOpen) drawHelp(c);   // HP1: same, a QR code to the help page
        if (qrBigUrl != null) drawBigQr(c);   // a tapped QR, full size
    }

    // ---- 1.0.21-beta.3 (DN1, Michael 12/13): Donate. The player can't pay or browse, so it shows two QR codes.
    private boolean donateOpen;
    static final String DONATE_PAYPAL = "https://paypal.me/malberseversolo";
    static final String DONATE_YOUTUBE = "https://www.youtube.com/@malbers?sub_confirmation=1";
    /** Michael-approved 12/13, the README's Donate section plus how it helps. */
    static final String DONATE_TEXT = "EverSignal is free. If it has become part of how you listen and you'd like to say "
        + "thanks, scan to buy me a coffee. Not a PayPal person? Subscribing to my YouTube channel helps too. It keeps me "
        + "building and testing new features, and your feedback helps just as much (Settings › Feedback). Thank you!";

    private void drawDonate(Canvas c) {
        p.reset(); p.setColor(0xE6000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        Runnable back = () -> { donateOpen = false; invalidate(); };
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), back});
        float qs = 210, pw = Math.min(vw - 40, 820), ph = 420, px = (vw - pw) / 2, py = 30;
        hits.add(new Object[]{new RectF(X(px), Y(py), X(px + pw), Y(py + ph)), (Runnable) () -> { }});
        roundRect(c, px, py, pw, ph, 14, 0xFF1B1A19);
        fitText(c, "Enjoying EverSignal?", px + 24, py + 40, 22, hanken600, Color.WHITE, pw - 48);
        // text on the left, the two codes on the right
        float tw = pw - 48 - 2 * qs - 24 - 24, tx = px + 24, ty = py + 76;
        for (String line : wrap(DONATE_TEXT, 16, hanken400, tw)) { text(c, line, tx, ty, 16, hanken400, 0xD9FFFFFF, tw + 4); ty += 24; }
        float qx = px + pw - 24 - 2 * qs - 24, qy = py + 64;
        drawQrTile(c, DONATE_PAYPAL, qx, qy, qs, "Buy me a coffee", "PayPal");
        drawQrTile(c, DONATE_YOUTUBE, qx + qs + 24, qy, qs, "Subscribe", "YouTube · How to Hi-Fi");
        float bw = measure("Close", 17, hanken600) + 36, bh = 40, bxx = px + pw - 24 - bw, byy = py + ph - bh - 20;
        roundRect(c, bxx, byy, bw, bh, bh / 2, 0x1AFFFFFF);
        drawCentered(c, "Close", bxx, byy, bw, bh, 17, hanken600, Color.WHITE);
        hit(bxx, byy, bw, bh, back);
    }

    // ---- 1.0.21-beta.4 (HP1, Michael 12/13): Help. The player has no browser, so a QR code opens the help page on a phone.
    private boolean helpOpen;
    static final String HELP_URL = "https://malbers.github.io/eversignal/help/?src=app";   // 1.0.24 (HQ1): GoatCounter reads src as the source, so in-app Help taps split from web visits
    static final String HELP_TEXT = "Scan with your phone for the EverSignal help page: what every screen shows, what you "
        + "can tap, and answers to the questions owners ask most. Made to read on your phone while you look at the Eversolo.";

    private void drawHelp(Canvas c) {
        p.reset(); p.setColor(0xE6000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        Runnable back = () -> { helpOpen = false; invalidate(); };
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), back});
        float pw = Math.min(vw - 40, 820), ph = 420, px = (vw - pw) / 2, py = 30;
        hits.add(new Object[]{new RectF(X(px), Y(py), X(px + pw), Y(py + ph)), (Runnable) () -> { }});
        roundRect(c, px, py, pw, ph, 14, 0xFF1B1A19);
        // beta.4-2 (Michael 12/13, his photo: "make the QR bigger... right half should all be QR for small screen and
        // better scanning"): the code fills the right half, full height; text, the address and Close on the left
        float qs = Math.min(ph - 40, pw / 2 - 24), qx = px + pw - 20 - qs, qy = py + (ph - qs) / 2;
        float tx = px + 24, tw = qx - 24 - tx;
        fitText(c, "Help on your phone", tx, py + 40, 22, hanken600, Color.WHITE, tw);
        float ty = py + 76;
        for (String line : wrap(HELP_TEXT, 16, hanken400, tw)) { text(c, line, tx, ty, 16, hanken400, 0xD9FFFFFF, tw + 4); ty += 24; }
        fitText(c, "malbers.github.io/eversignal/help", tx, ty + 14, 14, hanken500, 0x99FFFFFF, tw);
        drawQrTile(c, HELP_URL, qx, qy, qs, null, null);
        float bw = measure("Close", 17, hanken600) + 36, bh = 40, bxx = qx - 24 - bw, byy = py + ph - bh - 20;
        roundRect(c, bxx, byy, bw, bh, bh / 2, 0x1AFFFFFF);
        drawCentered(c, "Close", bxx, byy, bw, bh, 17, hanken600, Color.WHITE);
        hit(bxx, byy, bw, bh, back);
    }

    /** DN1: one white QR tile with a caption under it (same drawing as the W1 phone QR). */
    private void drawQrTile(Canvas c, String url, float qx, float qy, float qs, String title, String sub) {
        roundRect(c, qx, qy, qs, qs, 12, Color.WHITE);
        Bitmap b = qrBitmap(url);
        if (b != null) {
            float innerPx = (qs - 20) * s;
            int mod = Math.max(1, (int) Math.floor(innerPx / b.getWidth()));
            float sizePx = mod * b.getWidth();
            float left = (float) Math.floor(X(qx + qs / 2f) - sizePx / 2f), topPx = (float) Math.floor(Y(qy + qs / 2f) - sizePx / 2f);
            Paint qp = new Paint();
            qp.setFilterBitmap(false); qp.setAntiAlias(false);
            c.drawBitmap(b, null, new RectF(left, topPx, left + sizePx, topPx + sizePx), qp);
        } else drawCentered(c, "QR code unavailable", qx, qy, qs, qs, 13, hanken500, DARK_TEXT);
        if (title == null) return;   // HP1: Help's tile has no caption, the QR takes the space
        drawCentered(c, title, qx, qy + qs + 8, qs, 26, 17, hanken600, Color.WHITE);
        drawCentered(c, sub, qx, qy + qs + 34, qs, 22, 13, hanken400, 0x99FFFFFF);
    }

    private boolean reducedMotion() {
        try {
            return android.provider.Settings.Global.getFloat(getContext().getContentResolver(),
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        } catch (Exception e) { return false; }
    }




    /** Check for updates: idle, Checking… (pulsing blue dot), Up to date (green check), "x available" (tan, tap updates). */
    private void drawCheckButton(Canvas c, long now, float x, float y, float w, boolean live) {
        String cl = checkLabel != null && now < checkLabelUntil ? checkLabel : null;
        if (cl != null) redrawIn(100);
        if (cl == null) { button(c, "Check for updates", x, y, w, BTN_STROKE, LIGHT, live ? actions::checkUpdates : null); return; }
        // 1.0.18 (Michael): "Install x" after a download is tappable like "x available", so Settings installs in-app
        // the way the Simple pill does (fix13), instead of leaving people to find the APK in Download
        if (cl.endsWith("available") || cl.startsWith("Install ")) {
            roundRect(c, x, y, w, 44, 10, 0x1FD9B48A);
            strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, 42.5f, 10, ACCENT, 1.5f);
            float cw = 16 + 6 + measure(cl, 15, hanken600), cx = x + (w - cw) / 2;
            drawUpArrowCircle(c, cx, y + 14, ACCENT);
            text(c, cl, cx + 22, y + 27, 15, hanken600, ACCENT, w - 22);
            if (live) hit(x, y, w, 44, actions::update);
            return;
        }
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, 42.5f, 10, BTN_STROKE, 1.5f);
        boolean checking = cl.startsWith("Checking");
        boolean ok = cl.startsWith("Up to date");
        float lead = checking ? 8 + 8 : ok ? 16 + 6 : 0;
        float cw = lead + measure(cl, 15, hanken600), cx = x + (w - cw) / 2;
        if (checking) {
            float ph = (now % 1200) / 1200f, a = 0.3f + 0.7f * (float) (0.5 + 0.5 * Math.cos(ph * 2 * Math.PI));
            p.reset(); p.setAntiAlias(true); p.setColor(BLUE); p.setAlpha(Math.round(255 * a));
            c.drawCircle(X(cx + 4), Y(y + 22), 4 * s, p);
        } else if (ok) {
            drawCheck(c, cx, y + 14, 16, GREEN);
        }
        text(c, cl, cx + lead, y + 27, 15, hanken600, checking ? 0xB8F4F1EC : LIGHT, w - lead);
    }


    // ---- 1.0.22-beta.2 (Michael's design v4b): My free apps. Same frame as Feedback: Back, heading, rows on the
    // left, one big QR code on the right: the picked tile's README (beta.2-2: EverEQ picked on open, always one).

    private static final int[] APP_ICONS = { R.drawable.ic_app_evereq, R.drawable.ic_app_addmycoverart, R.drawable.ic_app_fixmyrips };
    /** Each app's own launcher background (its res/values ic_background). */
    private static final int[] APP_ICON_BG = { 0xFF0B0A0A, 0xFF1F2430, 0xFF1F2430 };
    private final android.graphics.drawable.Drawable[] appIcons = new android.graphics.drawable.Drawable[3];


    /** The app's own launcher icon: its background colour, its foreground vector, clipped to a 52 rounded square. */
    private void drawAppIcon(Canvas c, int i, float x, float y, float sz) {
        roundRect(c, x, y, sz, sz, 12, APP_ICON_BG[i]);
        if (appIcons[i] == null) {
            try { appIcons[i] = getContext().getDrawable(APP_ICONS[i]); } catch (Exception e) { appIcons[i] = null; }
        }
        if (appIcons[i] != null) {
            // adaptive icon: the 108-unit foreground shows its middle 72, so draw it 108/72 of the tile, centred
            float full = sz * 108f / 72f, off = (full - sz) / 2;
            c.save();
            Path clip = new Path();
            clip.addRoundRect(new RectF(X(x), Y(y), X(x + sz), Y(y + sz)), 12 * s, 12 * s, Path.Direction.CW);
            c.clipPath(clip);
            appIcons[i].setBounds(Math.round(X(x - off)), Math.round(Y(y - off)), Math.round(X(x - off + full)), Math.round(Y(y - off + full)));
            appIcons[i].draw(c);
            c.restore();
        }
        strokeRect(c, x + 0.5f, y + 0.5f, sz - 1, sz - 1, 12, 0x14F4F1EC, 1);
    }

    // ================================================================ Settings v6 (1.0.23, Michael's section rail)
    // One screen per section, picked from a rail on the left. A new setting is a row in a section; a new section is a
    // name in SEC_NAMES, an icon case, and a case in drawSettingsBody. Feedback and My free apps are sections now, not
    // sliding sub-pages, so Back and the cog only ever leave Settings (feedbackOpen() is always false).
    private int setSec;
    private static final String[] SEC_NAMES = { "Display", "Playback & app", "Updates", "Help & feedback", "My free apps" };
    private static final float RAIL_W = 236;

    private void drawSettingsBody(Canvas c, Poller.Snapshot sn, long now, float px, float pw) {
        roundRect(c, px + RAIL_W - 1, SP_TOP, 1, SP_H, 0, 0x14F4F1EC);
        for (int i = 0; i < SEC_NAMES.length; i++) {
            float rx = px + 10, ry = SP_TOP + 12 + i * 56, rw = RAIL_W - 20;
            boolean cur = i == setSec;
            if (cur) roundRect(c, rx, ry, rw, 52, 10, 0x29D9B48A);
            int fg = cur ? 0xFFF0D3B0 : 0xD9F4F1EC;
            drawRailIcon(c, i, rx + 14, ry + 15, fg);
            boolean counted = i == 4;
            text(c, SEC_NAMES[i], rx + 14 + 22 + 12, ry + 31.5f, 16, hanken600, fg, rw - 14 - 22 - 12 - (counted ? 36 : 14));
            if (counted) {
                String n = String.valueOf(FreeApps.APPS.length);
                float nw = measure(n, 13, mono500);
                text(c, n, rx + rw - 14 - nw, ry + 30.5f, 13, mono500, (fg & 0x00FFFFFF) | 0xB3000000, nw + 2);
            }
            final int idx = i;
            hit(rx, ry, rw, 52, () -> { setSec = idx; invalidate(); });
        }
        float x = px + RAIL_W + 22, w = pw - RAIL_W - 44, y = SP_TOP + 14;
        groupHeading(c, SEC_NAMES[setSec].toUpperCase(Locale.US), x, y - 5);
        y += 28;
        switch (setSec) {
            case 0:   // Display
                y = switchRow(c, "Frame covers", "A thin border in a colour from the album art.", x, y, w, frame, actions::toggleFrame, false);
                y = switchRow(c, "Large lyrics", LyricSize.large() ? "On: easy to read from across the room." : "Off: normal size, for a nearby screen.",
                    x, y, w, LyricSize.large(), actions::toggleLyricsSize, true);
                rowDivider(c, x, y, w);
                rowText(c, "Slideshow speed", "Full-Screen Album Mode", x, y, 62, w - 148 - 14);
                drawStepper(c, x + w - 148, y + 9, true);
                break;
            case 1:   // Playback & app
                y = switchRow(c, "Stay in front", "Comes back a moment after you start music from the Eversolo phone app or AirPlay.", x, y, w, stayOn, actions::toggleStay, false);
                y = switchRow(c, "Reopen on last screen", "Opens on the screen you last used, instead of Simple.", x, y, w, reopen, actions::toggleReopen, true);
                rowDivider(c, x, y, w);
                if (filesAllowed) {   // 1.0.12-5: a real On/Off switch once Android has granted it
                    String fdesc = filesOn ? "Needed for DR, album art and lyrics files. Never changes your music."
                        : "Off: reads no files. To remove the permission too, use Android Settings › Apps.";
                    rowText(c, "File access", fdesc, x, y, 62, w - 52 - 14);
                    drawSwitch(c, x + w - 52, y + 15, filesOn, actions::toggleFiles);
                } else {
                    float aw = Math.max(92, measure("Allow", 15, hanken600) + 32);
                    rowText(c, "File access", "Needed for DR, album art and lyrics files. Never changes your music.", x, y, 62, w - aw - 14);
                    button(c, "Allow", x + w - aw, y + 9, aw, BTN_STROKE, LIGHT, actions::allowFiles);
                }
                y += 62;
                rowDivider(c, x, y, w);
                drawResetRow(c, now, x, y, w);
                break;
            case 2: {   // Updates
                text(c, "Version", x, y + 27.5f, 16, hanken600, LIGHT, w / 2);
                String ver = BuildConfig.VERSION_NAME;
                float verW = measure(ver, 16, mono500);
                text(c, ver, x + w - verW, y + 27.5f, 16, mono500, LIGHT, verW + 2);
                float by = y + 44 + 4, bw = (w - 8) / 2;
                drawCheckButton(c, now, x, by, bw, true);
                button(c, "Release notes", x + bw + 8, by, bw, BTN_STROKE, LIGHT, this::openAllNotes);
                y = by + 44 + 12;
                switchRow(c, "Beta updates", betaOn ? "On: also offers test builds before they're released. Expect rough edges."
                    : "Off: stable releases only. On also offers test builds early.", x, y, w, betaOn, actions::toggleBeta, true);
                break;
            }
            case 3:   // Help & feedback
                y = buttonRow(c, "Help", "How EverSignal works, and fixes for common problems.", "Help", x, y, w, () -> { helpOpen = true; invalidate(); }, false);
                y = buttonRow(c, "Donate", "EverSignal is free. A tip or a YouTube subscribe both help.", "Donate", x, y, w, () -> { donateOpen = true; invalidate(); }, true);
                rowDivider(c, x, y, w);
                drawFeedbackBlock(c, sn, x, y + 14, w);
                break;
            default:   // My free apps
                drawAppsBlock(c, x, y, w);
        }
    }

    /** A 62 dp row: title and description on the left, a switch on the right. Returns the y of the next row. */
    private float switchRow(Canvas c, String title, String desc, float x, float y, float w, boolean on, Runnable r, boolean divider) {
        if (divider) rowDivider(c, x, y, w);
        rowText(c, title, desc, x, y, 62, w - 52 - 14);
        drawSwitch(c, x + w - 52, y + 15, on, r);
        return y + 62;
    }

    /** A 62 dp row: title and description on the left, an outlined button on the right. Returns the y of the next row. */
    private float buttonRow(Canvas c, String title, String desc, String label, float x, float y, float w, Runnable r, boolean divider) {
        if (divider) rowDivider(c, x, y, w);
        float bw = measure(label, 15, hanken600) + 32;
        rowText(c, title, desc, x, y, 62, w - bw - 14);
        button(c, label, x + w - bw, y + 9, bw, BTN_STROKE, LIGHT, r);
        return y + 62;
    }

    private void drawResetRow(Canvas c, long now, float x, float y, float w) {
        boolean armed = now < resetArmedUntil, done = now < resetDoneUntil;
        if (armed || done) redrawIn(200);
        String rl = done ? "Cleared" : armed ? "Tap to confirm" : "Reset";
        float rbw = Math.max(92, measure(rl, 15, hanken600) + 32 + (done ? 22 : 0));
        String rdesc = done ? "Today's stats are cleared." : armed ? "Tap again to clear today's stats." : "Clears the Session panel on the Detail screen.";
        rowText(c, "Today's listening stats", rdesc, x, y, 62, w - rbw - 14, armed ? AMBER : DESC);
        float rby = y + 9;
        if (armed) {
            roundRect(c, x + w - rbw, rby, rbw, 44, 10, 0x26E7C15A);
            button(c, rl, x + w - rbw, rby, rbw, AMBER, AMBER, this::resetTapped);
        } else if (done) {
            strokeRect(c, x + w - rbw + 0.75f, rby + 0.75f, rbw - 1.5f, 42.5f, 10, BTN_STROKE, 1.5f);
            float cw = 16 + 6 + measure(rl, 15, hanken600), cx = x + w - rbw + (rbw - cw) / 2;
            drawCheck(c, cx, rby + 14, 16, GREEN);
            text(c, rl, cx + 22, rby + 27, 15, hanken600, LIGHT, rbw);
        } else {
            button(c, rl, x + w - rbw, rby, rbw, BTN_STROKE, LIGHT, this::resetTapped);
        }
    }

    /** A QR code tapped to expand (Michael 12/18): one big tile over Settings. Any tap, or Back, closes it. */
    private String qrBigUrl, qrBigTitle;
    private void drawBigQr(Canvas c) {
        p.reset(); p.setColor(0xF2000000);
        c.drawRect(X(0), Y(0), X(vw), Y(480), p);
        Runnable back = () -> { qrBigUrl = null; invalidate(); };
        hits.add(new Object[]{new RectF(0, 0, getWidth(), getHeight()), back});
        float qs = 360, qx = (vw - qs) / 2f;
        drawQrTile(c, qrBigUrl, qx, 20, qs, qrBigTitle, "Tap anywhere to close");
    }

    /** "Tap to expand" under a small QR, and the tap target over the QR itself. */
    private void qrExpandHint(Canvas c, String url, String title, float qx, float qy, float qs) {
        drawCentered(c, "Tap to expand", qx, qy + qs + 2, qs, 18, 12, hanken500, 0xB8F4F1EC);
        hit(qx, qy, qs, qs + 22, () -> { qrBigUrl = url; qrBigTitle = title; invalidate(); });
    }

    /** White rounded tile with the QR code inside, every module a whole number of screen pixels (1.0.11 Q2). */
    private void drawQr(Canvas c, String url, float qx, float qy, float qs, float margin) {
        roundRect(c, qx, qy, qs, qs, 10, Color.WHITE);
        Bitmap b = qrBitmap(url);
        if (b != null) {
            float innerPx = (qs - 2 * margin) * s;
            int mod = Math.max(1, (int) Math.floor(innerPx / b.getWidth()));
            float sizePx = mod * b.getWidth();
            float left = (float) Math.floor(X(qx + qs / 2f) - sizePx / 2f), topPx = (float) Math.floor(Y(qy + qs / 2f) - sizePx / 2f);
            Paint qp = new Paint();
            qp.setFilterBitmap(false); qp.setAntiAlias(false);
            c.drawBitmap(b, null, new RectF(left, topPx, left + sizePx, topPx + sizePx), qp);
        } else {
            drawCentered(c, "QR code unavailable", qx, qy, qs, qs, 13, hanken500, DARK_TEXT);
        }
    }

    /** Help & feedback: the feedback QR (156 tile) with the filled-in details beside it. */
    private void drawFeedbackBlock(Canvas c, Poller.Snapshot sn, float x, float y, float w) {
        Map<String, String> m = sn.modelRaw;
        String model = v(m, "model"), dis = v(m, "disModel"), fw = v(m, "firmware");
        String choice = FeedbackLink.modelChoice(dis, model);
        String screen = screenSize();
        String details = FeedbackLink.details(BuildConfig.VERSION_NAME, model, dis, fw, v(m, "androidversion"), screen, appArea(), downloadDiag, crashSummary);
        String url = FeedbackLink.url(choice, fw, details);
        final float qs = 156;
        drawQr(c, url, x, y, qs, 8);
        qrExpandHint(c, url, "Send feedback", x, y, qs);
        float tx = x + qs + 18, tw = w - qs - 18, ty = y;
        text(c, "Send feedback", tx, ty + 15, 16, hanken600, LIGHT, tw);
        ty += 22;
        for (String line : wrap("Found a bug, or got it working on your model? Scan with your phone. These details are filled in for you:", 13, hanken400, tw)) {
            text(c, line, tx, ty + 13, 13, hanken400, DESC, tw + 4); ty += 18;
        }
        ty += 10;
        String modelV = choice != null ? choice : dis != null ? dis : model;
        String[][] cells = { {"MODEL", modelV}, {"FIRMWARE", fw != null ? fw : "N/A"}, {"EVERSIGNAL", BuildConfig.VERSION_NAME}, {"SCREEN", screen} };
        float cellW = (tw - 16) / 2;
        for (int r = 0; r < 2; r++) {
            float rowH = 0;
            for (int k = 0; k < 2; k++) {
                String[] cell = cells[r * 2 + k];
                float cx = tx + k * (cellW + 16), cy = ty;
                tp.setTypeface(hanken600); tp.setTextSize(12 * s); tp.setColor(ACCENT); tp.setLetterSpacing(0.1f);
                c.drawText(cell[0], X(cx), Y(cy + 12), tp);
                tp.setLetterSpacing(0);
                cy += 16;
                boolean pick = r == 0 && k == 0 && choice == null;
                String val = cell[1] == null ? "" : cell[1];
                for (String line : wrap(pick ? (val.isEmpty() ? "(pick yours)" : val + " (pick yours)") : val, 13, mono400, cellW)) {
                    if (pick && line.endsWith("(pick yours)")) {
                        String head = line.substring(0, line.length() - "(pick yours)".length());
                        text(c, head, cx, cy + 13, 13, mono400, LIGHT, cellW + 4);
                        text(c, "(pick yours)", cx + measure(head, 13, mono400), cy + 13, 13, mono400, 0x80F4F1EC, cellW + 4);
                    } else text(c, line, cx, cy + 13, 13, mono400, LIGHT, cellW + 4);
                    cy += 17;
                }
                rowH = Math.max(rowH, cy - ty);
            }
            ty += rowH + 8;
        }
        ty += 4;
        for (String line : wrap("EverSignal sends nothing. Your phone opens the form only if you scan. No account needed.", 13, hanken400, tw)) {
            text(c, line, tx, ty + 13, 13, hanken400, 0xB8F4F1EC, tw + 4); ty += 18;
        }
    }

    /** My free apps: three tappable rows (the picked one drives the QR) and one QR tile on the right. */
    private void drawAppsBlock(Canvas c, float x, float y, float w) {
        final float qs = 150, listW = w - 20 - qs;
        float pillW = measure("Free", 13, hanken600) + 20, capW = listW - 44 - 14 - 14 - pillW;
        int maxLines = 1;   // the rows grow with the longest caption (the 1.0.22 rule), so 3-line captions never overlap
        for (FreeApps.App a : FreeApps.APPS) maxLines = Math.max(maxLines, wrap(a.caption, 13, hanken400, capW).size());
        final float th = Math.max(62, 20 + 2 + maxLines * 18 + 14);
        for (int i = 0; i < FreeApps.APPS.length; i++) {
            FreeApps.App a = FreeApps.APPS[i];
            float ty = y + i * th;
            boolean sel = i == appSel;
            if (sel) {
                roundRect(c, x - 8, ty + 3, listW + 16, th - 6, 10, 0x1AD9B48A);
                strokeRect(c, x - 8 + 0.75f, ty + 3.75f, listW + 16 - 1.5f, th - 7.5f, 10, ACCENT, 1.5f);
            } else if (i > 0 && i - 1 != appSel) rowDivider(c, x, ty, listW);
            drawAppIcon(c, i, x, ty + (th - 44) / 2, 44);
            java.util.List<String> cl = wrap(a.caption, 13, hanken400, capW);
            float top = ty + (th - (20 + 2 + cl.size() * 18)) / 2, nx = x + 44 + 14;
            text(c, a.name, nx, top + 15, 16, hanken600, LIGHT, capW);
            float ly = top + 20 + 2 + 13;
            for (String line : cl) { text(c, line, nx, ly, 13, hanken400, DESC, capW + 4); ly += 18; }
            float pxl = x + listW - pillW;
            roundRect(c, pxl, ty + (th - 24) / 2, pillW, 24, 12, 0x265FD08B);
            drawCentered(c, "Free", pxl, ty + (th - 24) / 2, pillW, 24, 13, hanken600, GREEN);
            final int idx = i;
            hit(x - 8, ty, listW + 16, th, () -> { appSel = idx; invalidate(); });
        }
        float qx = x + w - qs, qy = y + 6;
        drawQr(c, FreeApps.qrUrl(appSel), qx, qy, qs, 8);
        qrExpandHint(c, FreeApps.qrUrl(appSel), FreeApps.APPS[appSel].name, qx, qy, qs);
        float py = qy + qs + 8 + 18;
        for (String line : wrap(FreeApps.qrCaption(appSel), 13, hanken400, qs)) { text(c, line, qx, py + 13, 13, hanken400, 0xB8F4F1EC, qs + 4); py += 18; }
        for (String line : wrap(FreeApps.HINT, 13, hanken400, qs)) { text(c, line, qx, py + 13, 13, hanken400, DESC, qs + 4); py += 18; }
    }

    /** The rail's 22 dp line icons (the design's 24-unit drawings). */
    private void drawRailIcon(Canvas c, int i, float x, float y, int col) {
        final float k = 22f / 24f;
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f * k * s); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path pa = new Path();
        switch (i) {
            case 0:   // monitor
                c.drawRoundRect(new RectF(X(x + 3 * k), Y(y + 4 * k), X(x + 21 * k), Y(y + 17 * k)), 2 * k * s, 2 * k * s, p);
                pa.moveTo(X(x + 8 * k), Y(y + 21 * k)); pa.lineTo(X(x + 16 * k), Y(y + 21 * k));
                pa.moveTo(X(x + 12 * k), Y(y + 17 * k)); pa.lineTo(X(x + 12 * k), Y(y + 21 * k));
                c.drawPath(pa, p); break;
            case 1:   // play in a circle
                c.drawCircle(X(x + 12 * k), Y(y + 12 * k), 9 * k * s, p);
                pa.moveTo(X(x + 10 * k), Y(y + 8.5f * k)); pa.lineTo(X(x + 10 * k), Y(y + 15.5f * k)); pa.lineTo(X(x + 16 * k), Y(y + 12 * k)); pa.close();
                c.drawPath(pa, p); break;
            case 2:   // refresh
                c.drawArc(new RectF(X(x + 4 * k), Y(y + 4 * k), X(x + 20 * k), Y(y + 20 * k)), 0, 315, false, p);
                pa.moveTo(X(x + 20 * k), Y(y + 4 * k)); pa.lineTo(X(x + 20 * k), Y(y + 8 * k)); pa.lineTo(X(x + 16 * k), Y(y + 8 * k));
                c.drawPath(pa, p); break;
            case 3:   // question mark in a circle
                c.drawCircle(X(x + 12 * k), Y(y + 12 * k), 9 * k * s, p);
                c.drawArc(new RectF(X(x + 9.5f * k), Y(y + 7 * k), X(x + 14.5f * k), Y(y + 12 * k)), 160, 250, false, p);
                pa.moveTo(X(x + 13.2f * k), Y(y + 11.6f * k)); pa.lineTo(X(x + 12 * k), Y(y + 13.2f * k)); pa.lineTo(X(x + 12 * k), Y(y + 14 * k));
                pa.moveTo(X(x + 12 * k), Y(y + 17.5f * k)); pa.lineTo(X(x + 12 * k), Y(y + 17.52f * k));
                c.drawPath(pa, p); break;
            default:   // three squares and a plus
                c.drawRoundRect(new RectF(X(x + 3 * k), Y(y + 3 * k), X(x + 10.5f * k), Y(y + 10.5f * k)), 2 * k * s, 2 * k * s, p);
                c.drawRoundRect(new RectF(X(x + 13.5f * k), Y(y + 3 * k), X(x + 21 * k), Y(y + 10.5f * k)), 2 * k * s, 2 * k * s, p);
                c.drawRoundRect(new RectF(X(x + 3 * k), Y(y + 13.5f * k), X(x + 10.5f * k), Y(y + 21 * k)), 2 * k * s, 2 * k * s, p);
                pa.moveTo(X(x + 17.25f * k), Y(y + 13.5f * k)); pa.lineTo(X(x + 17.25f * k), Y(y + 21 * k));
                pa.moveTo(X(x + 13.5f * k), Y(y + 17.25f * k)); pa.lineTo(X(x + 21 * k), Y(y + 17.25f * k));
                c.drawPath(pa, p);
        }
    }

    // ---- v3 building blocks

    private void groupHeading(Canvas c, String t, float x, float y) {
        tp.setTypeface(hanken600); tp.setTextSize(13 * s); tp.setColor(ACCENT); tp.setLetterSpacing(0.12f);
        c.drawText(t, X(x), Y(y + 24 - 4 - 3), tp);
        tp.setLetterSpacing(0);
    }

    private void rowDivider(Canvas c, float x, float y, float w) { roundRect(c, x, y, w, 1, 0, DIV); }

    private void rowText(Canvas c, String title, String desc, float x, float y, float h, float w) { rowText(c, title, desc, x, y, h, w, DESC); }

    /** Title (16/20) over a description (13/18), centred in the row. */
    private void rowText(Canvas c, String title, String desc, float x, float y, float h, float w, int descCol) {
        java.util.List<String> lines = wrap(desc, 13, hanken400, w);
        float ch = 20 + 2 + lines.size() * 18, top = y + (h - ch) / 2;
        text(c, title, x, top + 15, 16, hanken600, LIGHT, w);
        float dy = top + 22;
        for (String line : lines) { text(c, line, x, dy + 13, 13, hanken400, descCol, w + 4); dy += 18; }
    }

    /** Outlined button: 44 tall, radius 10, 1.5 stroke, Hanken 600 15. r == null draws it without a tap target. */
    private void button(Canvas c, String label, float x, float y, float w, int stroke, int textCol, Runnable r) {
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, 42.5f, 10, stroke, 1.5f);
        drawCentered(c, label, x, y, w, 44, 15, hanken600, textCol);
        if (r != null) hit(x, y, w, 44, r);
    }

    /** Switch: track 52 x 32, knob 26 inset 3. Tap target: the switch plus a margin, 44 tall. */
    private void drawSwitch(Canvas c, float x, float y, boolean on, Runnable r) {
        roundRect(c, x, y, 52, 32, 16, on ? CHIP_GREEN : 0x2EF4F1EC);
        p.reset(); p.setAntiAlias(true); p.setColor(LIGHT);
        c.drawCircle(X(on ? x + 52 - 3 - 13 : x + 3 + 13), Y(y + 16), 13 * s, p);
        if (r != null) hit(x - 12, y + 16 - 22, 52 + 24, 44, r);
    }

    private void drawStepper(Canvas c, float x, float y, boolean live) {
        int i = 0;
        for (int k = 0; k < SLIDE_STEPS.length; k++) if (SLIDE_STEPS[k] == slideSecs) i = k;
        boolean minEnd = i == 0, maxEnd = i == SLIDE_STEPS.length - 1;
        final int idx = i;
        stepBtn(c, x, y, false, minEnd, live ? () -> actions.setSlideSecs(SLIDE_STEPS[idx - 1]) : null);
        String v = slideSecs <= 0 ? "Off" : slideSecs + " s";
        drawCentered(c, v, x + 44, y, 60, 44, 16, mono500, LIGHT);
        stepBtn(c, x + 44 + 60, y, true, maxEnd, live ? () -> actions.setSlideSecs(SLIDE_STEPS[idx + 1]) : null);
    }

    private void stepBtn(Canvas c, float x, float y, boolean plus, boolean end, Runnable r) {
        int a = end ? 0x4D : 0xFF;
        int stroke = (Math.round(0x47 * a / 255f) << 24) | 0xF4F1EC, col = (a << 24) | 0xF4F1EC;
        strokeRect(c, x + 0.75f, y + 0.75f, 42.5f, 42.5f, 10, stroke, 1.5f);
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f * s); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(X(x + 22 - 8), Y(y + 22), X(x + 22 + 8), Y(y + 22), p);
        if (plus) c.drawLine(X(x + 22), Y(y + 22 - 8), X(x + 22), Y(y + 22 + 8), p);
        p.setStrokeCap(Paint.Cap.BUTT);
        if (!end && r != null) hit(x, y, 44, 44, r);
    }

    private void drawCheck(Canvas c, float x, float y, float sz, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2f * s);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        path.moveTo(X(x + sz * 0.15f), Y(y + sz * 0.52f));
        path.lineTo(X(x + sz * 0.40f), Y(y + sz * 0.78f));
        path.lineTo(X(x + sz * 0.88f), Y(y + sz * 0.24f));
        c.drawPath(path, p);
        p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeJoin(Paint.Join.MITER);
    }

    private void drawUpArrowCircle(Canvas c, float x, float y, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * s); p.setStrokeCap(Paint.Cap.ROUND);
        c.drawCircle(X(x + 8), Y(y + 8), 7.25f * s, p);
        c.drawLine(X(x + 8), Y(y + 11.5f), X(x + 8), Y(y + 4.5f), p);
        c.drawLine(X(x + 5), Y(y + 7.5f), X(x + 8), Y(y + 4.5f), p);
        c.drawLine(X(x + 11), Y(y + 7.5f), X(x + 8), Y(y + 4.5f), p);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** Chevron in a 16 (right) or 18 (left) box. */
    private void drawChevron(Canvas c, float x, float y, int col, boolean right) {
        float sz = right ? 16 : 18;
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f * s);
        p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND);
        Path path = new Path();
        float a = sz * 0.36f, b = sz * 0.64f;
        if (right) { path.moveTo(X(x + a), Y(y + sz * 0.2f)); path.lineTo(X(x + b), Y(y + sz / 2)); path.lineTo(X(x + a), Y(y + sz * 0.8f)); }
        else { path.moveTo(X(x + b), Y(y + sz * 0.2f)); path.lineTo(X(x + a), Y(y + sz / 2)); path.lineTo(X(x + b), Y(y + sz * 0.8f)); }
        c.drawPath(path, p);
        p.setStrokeCap(Paint.Cap.BUTT); p.setStrokeJoin(Paint.Join.MITER);
    }

    /** 24-unit QR line icon: three 7-unit finder squares plus a few modules bottom right. */
    private void drawQrIcon(Canvas c, float x, float y, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.5f * s);
        float[][] sq = {{2, 2}, {15, 2}, {2, 15}};
        for (float[] q : sq) c.drawRoundRect(new RectF(X(x + q[0]), Y(y + q[1]), X(x + q[0] + 7), Y(y + q[1] + 7)), 1 * s, 1 * s, p);
        p.setStyle(Paint.Style.FILL);
        float[][] mods = {{15, 15}, {19.5f, 15}, {15, 19.5f}, {19.5f, 19.5f}};
        for (int i = 0; i < mods.length; i++) if (i != 1) c.drawRect(X(x + mods[i][0]), Y(y + mods[i][1]), X(x + mods[i][0] + 2.5f), Y(y + mods[i][1] + 2.5f), p);
    }

    /** Outlined button (design: radius 8, 1.5 border), label centred; at least 44 tall for the hit target. */
    private void outlineButton(Canvas c, String label, float x, float y, float w, float h, int border, int textCol, Runnable r) {
        strokeRect(c, x + 0.75f, y + 0.75f, w - 1.5f, h - 1.5f, 8, border, 1.5f);
        drawCentered(c, label, x, y, w, h, 15, hanken600, textCol);
        hit(x, y, w, h, r);
    }

    /** The QR code as a 1-pixel-per-module bitmap, drawn scaled up without smoothing. Rebuilt only when the link changes. */
    private Bitmap qrBitmap(String url) {
        if (url.equals(qrFor)) return qr;
        qrFor = url;
        qr = null;
        try {
            Map<com.google.zxing.EncodeHintType, Object> hints = new java.util.EnumMap<>(com.google.zxing.EncodeHintType.class);
            hints.put(com.google.zxing.EncodeHintType.MARGIN, 0);
            hints.put(com.google.zxing.EncodeHintType.ERROR_CORRECTION, com.google.zxing.qrcode.decoder.ErrorCorrectionLevel.L);
            com.google.zxing.common.BitMatrix mx = new com.google.zxing.qrcode.QRCodeWriter()
                .encode(url, com.google.zxing.BarcodeFormat.QR_CODE, 0, 0, hints);
            int w = mx.getWidth(), h = mx.getHeight();
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = mx.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
            qr = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
        } catch (com.google.zxing.WriterException e) {
            qr = null;
        }
        return qr;
    }

    private void label(Canvas c, String text, float x, float baseline, float size) {
        tp.setTypeface(hanken600); tp.setTextSize(size * s); tp.setColor(ACCENT); tp.setLetterSpacing(0.14f);
        c.drawText(text, X(x), Y(baseline), tp);
        tp.setLetterSpacing(0);
    }

    private void text(Canvas c, String text, float x, float baseline, float size, Typeface tf, int col, float maxW) {
        if (text == null) return;
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setColor(col);
        c.drawText(TextUtils.ellipsize(text, tp, maxW * s, TextUtils.TruncateAt.END).toString(), X(x), Y(baseline), tp);
    }

    /** Shrinks the text until it fits: sample rates and bit depths must never be cut off. */
    private void fitText(Canvas c, String text, float x, float baseline, float size, Typeface tf, int col, float maxW) {
        if (text == null || text.isEmpty()) return;
        tp.setTypeface(tf); tp.setColor(col);
        float sz = size;
        tp.setTextSize(sz * s);
        while (tp.measureText(text) > maxW * s && sz > size * 0.65f) { sz -= 0.5f; tp.setTextSize(sz * s); }
        c.drawText(TextUtils.ellipsize(text, tp, maxW * s, TextUtils.TruncateAt.END).toString(), X(x), Y(baseline), tp);
    }

    private void drawCentered(Canvas c, String text, float x, float y, float w, float h, float size, Typeface tf, int col) {
        tp.setTypeface(tf); tp.setTextSize(size * s); tp.setColor(col);
        float tw = tp.measureText(text);
        Paint.FontMetrics fm = tp.getFontMetrics();
        c.drawText(text, X(x) + (w * s - tw) / 2f, Y(y) + (h * s - (fm.descent + fm.ascent)) / 2f, tp);
    }

    /** Word-wraps one line to maxW; continuation lines repeat the line's leading indent. */
    private java.util.List<String> wrap(String line, float size, Typeface tf, float maxW) {
        java.util.List<String> out = new java.util.ArrayList<>();
        int n = 0;
        while (n < line.length() && line.charAt(n) == ' ') n++;
        String indent = line.substring(0, n), cur = indent;
        // 1.0.20: a "• " line's continuations hang under its text, not under the bullet
        String hang = line.startsWith("• ", n) ? indent + "   " : indent;
        boolean first = true;
        for (String word : line.substring(n).split(" ")) {
            String lead = first ? indent : hang;
            String next = cur.equals(lead) ? cur + word : cur + " " + word;
            if (!cur.equals(lead) && measure(next, size, tf) > maxW) { out.add(cur); cur = hang + word; first = false; }
            else cur = next;
        }
        out.add(cur);
        return out;
    }

    private float measure(String text, float size, Typeface tf) {
        if (text == null) return 0;
        tp.setTypeface(tf); tp.setTextSize(size * s);
        return tp.measureText(text) / s;
    }

    private void roundRect(Canvas c, float x, float y, float w, float h, float r, int col) {
        p.reset(); p.setAntiAlias(true); p.setColor(col);
        c.drawRoundRect(new RectF(X(x), Y(y), X(x + w), Y(y + h)), r * s, r * s, p);
    }

    private void strokeRect(Canvas c, float x, float y, float w, float h, float r, int col, float sw) {
        p.reset(); p.setAntiAlias(true); p.setColor(col); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(sw * s);
        c.drawRoundRect(new RectF(X(x), Y(y), X(x + w), Y(y + h)), r * s, r * s, p);
    }

    private void hit(float x, float y, float w, float h, Runnable r) {
        RectF rect = new RectF(X(x), Y(y), X(x + w), Y(y + h));
        if (hitClip != null) {          // scrolled content: only what is on screen can be tapped
            if (!rect.intersect(hitClip)) return;
        }
        hits.add(new Object[]{rect, r});
    }

    // ================================================================ Detail zoom (1.0.2: readable at the rack)

    /**
     * Detail content is drawn 1.4x larger than the design canvas (most text 11.5 -> ~16), in a narrower virtual
     * area that scrolls. Everything inside uses the normal X()/Y()/measure() helpers; beginContent swaps the scale.
     */
    static final float Z = 1.8f;
    private static final float TOP = 70, BOTTOM = 462;
    private RectF hitClip;
    private float savedS, savedOx, savedOy;

    private float contentW() { return (vw - 30) / Z; }
    /** Columns on the stats pages: 2 on the A6, 3 once the canvas is wide enough (T10). */
    private int columns() { return vw >= 1150 ? 3 : 2; }
    private static float contentH() { return (BOTTOM - TOP) / Z; }

    private void beginContent(Canvas c) {
        c.save();
        c.clipRect(X(16), Y(TOP), X(vw - 14), Y(BOTTOM));
        hitClip = new RectF(X(16), Y(TOP), X(vw - 14), Y(BOTTOM));
        savedS = s; savedOx = ox; savedOy = oy;
        float x0 = X(16), y0 = Y(TOP);
        s = savedS * Z;
        ox = x0;
        oy = y0 - scroll[page] * s;
    }

    /** Restores the normal scale, then sets the scroll range from the content height and draws the scrollbar. */
    private void endContent(Canvas c, float content) {
        s = savedS; ox = savedOx; oy = savedOy;
        hitClip = null;
        c.restore();
        maxScroll = Math.max(0, content - contentH());
        if (scroll[page] > maxScroll) scroll[page] = maxScroll;
        if (maxScroll > 0) {
            float track = BOTTOM - TOP, barH = Math.max(24, track * contentH() / content);
            float barY = TOP + (track - barH) * (scroll[page] / maxScroll);
            roundRect(c, vw - 11, barY, 3, barH, 1.5f, 0x40FFFFFF);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        // 1.0.19-beta.3: two fingers on a picture = zoom; nothing else acts on that touch (no swipe, no close)
        if (canZoom()) scaleDet().onTouchEvent(e);
        if (viewer != null && e.getPointerCount() > 1) { zGesture = true; return true; }
        switch (e.getAction()) {
            case MotionEvent.ACTION_DOWN:
                gate.down();
                if (detail) { dotsAt = System.currentTimeMillis(); invalidate(); }   // PD1: a touch brings the dots back
                downInfoScroll = infoScroll; infoDragged = false;
                trimDown = viewer == null && info == null && notes == null && queueRows == null && trimRegion != null
                        && trimRegion.contains(e.getX(), e.getY());   // 1.0.24 (RZ1): a drag that starts on the L/R bars is the trim, not a page swipe
                trimDrag = false; trimStart = trimExtra;
                downX = e.getX(); downY = e.getY(); downScroll = notes != null || queueRows != null ? notesScroll : scroll[page]; dragging = false;
                lyrDownMid = lyrBrowsing ? lyrViewY : lyrViewMid; lyrDragging = false;
                zGesture = false; zPanning = false; zLastX = e.getX(); zLastY = e.getY();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (!gate.moving()) return true;   // B4: no touch-down seen, so downX/downY belong to an older touch
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (trimDown && (trimDrag || (Math.abs(dx) > 10 * s && Math.abs(dx) > Math.abs(dy) * 1.5f))) {
                    trimDrag = true;   // the end of the bars follows the finger
                    double v = TrimScale.drag(trimStart, dx / s, trimW);
                    if (v != trimExtra) { trimExtra = v; invalidate(); }
                    return true;
                }
                if (info != null) {   // B3: a drag scrolls a tall badge panel; nothing behind it moves
                    if (infoMax > 0 && (infoDragged || Math.abs(dy) > 8 * s)) {
                        infoDragged = true;
                        infoScroll = clampScroll(downInfoScroll - dy / s, infoMax);
                        invalidate();
                    }
                    return true;
                }
                if (viewer != null) {
                    if (info != null) return true;   // 1.0.18-beta.3: no lyric scrolling behind a dialog
                    if (zGesture) return true;
                    if (zoom.zoomed() && canZoom()) {   // zoomed: one finger moves the picture around
                        zoom.pan((e.getX() - zLastX) / s, (e.getY() - zLastY) / s, vF, vA);
                        zLastX = e.getX(); zLastY = e.getY();
                        vNextAt = System.currentTimeMillis() + slideMs();   // no flip mid-drag
                        if (Math.abs(dx) > 8 * s || Math.abs(dy) > 8 * s) { zPanning = true; zDetail.clear(); }
                        invalidate();
                        return true;
                    }
                    if (lyricsScrollable() && (lyrDragging || (Math.abs(dy) > 8 * s && Math.abs(dy) > Math.abs(dx)))) {
                        lyrDragging = true;
                        lyrBrowse(lyrDownMid, -dy / s);
                    }
                    return true;
                }
                if (notes != null || queueRows != null) {
                    if (Math.abs(dy) > 8 * s) {
                        dragging = true;
                        notesScroll = Math.max(0, Math.min(notesMax, downScroll - dy / s));
                        invalidate();
                    }
                    return true;
                }
                if (info == null && detail && Math.abs(dy) > 8 * s && Math.abs(dy) > Math.abs(dx)) {
                    dragging = true;
                    scroll[page] = Math.max(0, Math.min(maxScroll, downScroll - dy / (s * Z)));
                    drHandScrolled();
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!gate.up()) return true;   // B4: a lift without its touch-down: never a swipe or a tap
                if (trimDrag) {   // 1.0.24 (RZ1): the end of a trim swipe, never a tap or a page swipe
                    trimDrag = false; trimDown = false;
                    saveTrim();
                    return true;
                }
                trimDown = false;
                if (info != null && infoDragged) { infoDragged = false; return true; }   // B3: a scroll, not a close
                float dx = e.getX() - downX, dy = e.getY() - downY;
                tapX = e.getX();
                if (viewer != null && info != null && System.currentTimeMillis() < infoUntil) {   // 1.0.18-beta.3 (B1)
                    lyrDragging = false; info = null; invalidate(); performClick(); return true;
                }
                if (viewer != null && lyrDragging) { lyrDragging = false; lyrTouchAt = System.currentTimeMillis(); return true; }
                if (viewer != null && zGesture) { zGesture = false; return true; }   // the end of a pinch
                if (viewer != null && zoom.zoomed() && canZoom()) {
                    // 1.0.19-beta.3: zoomed. A drag ends (fetch the sharp part); a double tap goes back to fitted; a
                    // single tap does nothing, so reading a booklet never closes it by accident.
                    if (zPanning) { zPanning = false; zoomSettled(); return true; }
                    // beta.13 (Michael: "the FIT button on zoom doesn't seem to work"): a tap on a button acts while
                    // zoomed too. This branch returned before the button check, so FIT was drawn but never tapped.
                    for (int i = hits.size() - 1; i >= 0; i--) {
                        RectF r = (RectF) hits.get(i)[0];
                        RectF big = new RectF(r.left - 6 * s, r.top - 6 * s, r.right + 6 * s, r.bottom + 6 * s);
                        if (big.contains(e.getX(), e.getY())) { lastTapAt = 0; ((Runnable) hits.get(i)[1]).run(); performClick(); return true; }
                    }
                    long now = System.currentTimeMillis();
                    if (now - lastTapAt < DOUBLE_TAP_MS && Math.hypot(e.getX() - lastTapX, e.getY() - lastTapY) < 40 * s) {
                        lastTapAt = 0; zoom.reset(); zoomSettled();
                    } else {
                        lastTapAt = now; lastTapX = e.getX(); lastTapY = e.getY();
                        wakeControls();   // 1.0.20 (A2): a single tap brings the buttons up, the picture stays zoomed
                    }
                    performClick();
                    return true;
                }
                if (viewer != null) {   // 1.0.12: swipe steps, a button acts; 1.0.20: any other tap shows the controls
                    if (Math.abs(dx) > 60 * s && Math.abs(dx) > Math.abs(dy) * 1.5f) { viewerStep(dx < 0 ? 1 : -1); return true; }
                    for (int i = hits.size() - 1; i >= 0; i--) {
                        RectF r = (RectF) hits.get(i)[0];
                        RectF big = new RectF(r.left - 6 * s, r.top - 6 * s, r.right + 6 * s, r.bottom + 6 * s);
                        if (big.contains(e.getX(), e.getY())) { ((Runnable) hits.get(i)[1]).run(); performClick(); return true; }
                    }
                    if (canZoom()) {
                        // 1.0.19-beta.3: a second tap within DOUBLE_TAP_MS zooms in there; otherwise the tap (1.0.20)
                        // shows the controls, DOUBLE_TAP_MS later so a double tap doesn't flash them first
                        long now = System.currentTimeMillis();
                        if (now - lastTapAt < DOUBLE_TAP_MS && Math.hypot(e.getX() - lastTapX, e.getY() - lastTapY) < 40 * s) {
                            removeCallbacks(wakeLater);
                            lastTapAt = 0;
                            zoom.toggle((e.getX() - ox) / s, (e.getY() - oy) / s, vF, vA);
                            zoomSettled();
                        } else {
                            lastTapAt = now; lastTapX = e.getX(); lastTapY = e.getY();
                            postDelayed(wakeLater, DOUBLE_TAP_MS);
                        }
                        performClick();
                        return true;
                    }
                    wakeControls(); performClick();   // 1.0.20 (A2): was closeViewer(), the tap that kept leaving
                    return true;
                }
                if (dragging) return true;
                if (notes == null && queueRows == null && info == null && detail && !feedbackOpen() && Math.abs(dx) > 60 * s && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    page = nextPage(page, showMeter(), dx < 0 ? 1 : -1);
                    invalidate();
                    return true;
                }
                for (int i = hits.size() - 1; i >= 0; i--) {
                    RectF r = (RectF) hits.get(i)[0];
                    RectF big = new RectF(r.left - 6 * s, r.top - 6 * s, r.right + 6 * s, r.bottom + 6 * s);
                    if (big.contains(e.getX(), e.getY())) { ((Runnable) hits.get(i)[1]).run(); performClick(); return true; }
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:   // B4: Android took the touch away; nothing about it counts
                gate.cancel();
                dragging = false; lyrDragging = false; zGesture = false; zPanning = false; infoDragged = false;
                trimDown = false; trimDrag = false;
                return true;
            default: return true;
        }
    }

    /**
     * 1.0.4: mouse wheel (the A6's PC control in a browser, or a USB mouse). Touch drags never covered it:
     * a wheel arrives as ACTION_SCROLL, not as a touch. Vertical scrolls the Detail page; horizontal
     * (Shift + wheel, or a trackpad swipe) changes page, like a swipe.
     */
    @Override public boolean onGenericMotionEvent(MotionEvent e) {
        // 1.0.20-beta.3-2 (B3): the wheel scrolls a tall badge panel first
        if (e.getAction() == MotionEvent.ACTION_SCROLL && info != null && infoMax > 0) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v != 0) { infoScroll = clampScroll(infoScroll - v * WHEEL_STEP, infoMax); invalidate(); }
            return true;
        }
        // 1.0.16-beta.5 (Michael): with lyrics up, the vertical wheel reads ahead and never seeks. It must come before
        // the 1.0.12 viewer branch, which took every wheel event and flipped the hidden pictures under the lyrics.
        if (e.getAction() == MotionEvent.ACTION_SCROLL && lyricsScrollable()) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v != 0) { lyrBrowse(lyrBrowsing ? lyrViewY : lyrViewMid, -v * LyricSize.ctxRow() * 1.25f); return true; }
        }
        if (e.getAction() == MotionEvent.ACTION_SCROLL && viewer != null) {   // 1.0.12: wheel steps the viewer
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL), h = e.getAxisValue(MotionEvent.AXIS_HSCROLL);
            float d = h != 0 ? h : -v;
            if (d != 0) viewerStep(d > 0 ? 1 : -1);
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_SCROLL && (notes != null || queueRows != null)) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL);
            if (v != 0) { notesScroll = Math.max(0, Math.min(notesMax, notesScroll - v * 50)); invalidate(); }
            return true;
        }
        if (e.getAction() == MotionEvent.ACTION_SCROLL && detail && info == null) {
            float v = e.getAxisValue(MotionEvent.AXIS_VSCROLL), h = e.getAxisValue(MotionEvent.AXIS_HSCROLL);
            if (h != 0 && !feedbackOpen()) {
                page = nextPage(page, showMeter(), h > 0 ? 1 : -1);
                invalidate();
                return true;
            }
            if (v != 0) {
                scroll[page] = Math.max(0, Math.min(maxScroll, scroll[page] - v * WHEEL_STEP));
                drHandScrolled();
                invalidate();
                return true;
            }
        }
        return super.onGenericMotionEvent(e);
    }

    /** Virtual (zoomed) units per wheel notch: about two rows of stats. */
    private static final float WHEEL_STEP = 36;

    @Override public boolean performClick() { return super.performClick(); }
}
