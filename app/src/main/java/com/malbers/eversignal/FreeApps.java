package com.malbers.eversignal;

/**
 * 1.0.22-beta.2 (Michael 12/15, his design Settings v4a/v4b): Settings › More › "My free apps", a quiet entry that
 * slides in like Feedback. One tile per app; the picked tile's README is the big QR code. Never a pop-up, banner or
 * nag (Michael: "never 3 yes!"). Pure Java.
 *
 * beta.2-2 (Michael, device pass: "have the first one selected too by default so it's a clear selector"): EverEQ is
 * picked on open and one app is always picked, so the all-apps QR (eversignal#also-from-me) is gone.
 */
final class FreeApps {
    private FreeApps() {}

    static final class App {
        final String name, caption, url;
        App(String name, String caption, String url) { this.name = name; this.caption = caption; this.url = url; }
    }

    /** Row subtitle and panel title. */
    static final String LABEL = "Free apps I made for the Eversolo";

    /** The second line under the QR: the tiles don't look like buttons. */
    static final String HINT = "Tap an app for its own code.";

    /** Picked when the panel opens. */
    static final int FIRST = 0;

    /**
     * EverEQ first. Each link goes to the README, never the bare repo (Michael 12/15). Captions from Michael's
     * device pass 12/15, each fact checked against the app's README.
     */
    static final App[] APPS = {
        new App("EverEQ",
            "Tunes your Eversolo to your headphones or your hearing test. New in beta: a tinnitus filter. Import and export EQs too, even across your network!",
            "https://github.com/malbers/evereq#readme"),
        new App("AddMyCoverArt",
            "Fills in missing covers on your rips, plus back covers, booklets and disc art from MusicBrainz and the Cover Art Archive.",
            "https://github.com/malbers/addmycoverart#readme"),
        new App("FixMyRips",
            "Fixes the broken tags and track numbers the Eversolo CD Ripper leaves, and adds real song titles and file names to discs it didn't recognise.",
            "https://github.com/malbers/fixmyrips#readme"),
    };

    static int clamp(int i) { return i >= 0 && i < APPS.length ? i : FIRST; }

    /** The big QR: the picked app's README. */
    static String qrUrl(int selected) { return APPS[clamp(selected)].url; }

    static String qrCaption(int selected) { return "Scan to open " + APPS[clamp(selected)].name + " on your phone, with install steps."; }
}
