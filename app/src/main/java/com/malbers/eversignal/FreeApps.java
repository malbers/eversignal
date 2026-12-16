package com.malbers.eversignal;

/**
 * 1.0.22-beta.2 (Michael 12/15, his design Settings v4a/v4b): Settings › More › "My free apps", a quiet entry that
 * slides in like Feedback. One tile per app; tap a tile and the big QR code switches to that app's README, tap it
 * again and it goes back to all of them. Never a pop-up, banner or nag (Michael: "never 3 yes!"). Pure Java.
 */
final class FreeApps {
    private FreeApps() {}

    static final class App {
        final String name, caption, url;
        App(String name, String caption, String url) { this.name = name; this.caption = caption; this.url = url; }
    }

    /** Row subtitle and panel title. */
    static final String LABEL = "Free apps I made for the Eversolo";

    /** No apps page yet (Michael 12/15): the README's "Also from me" section lists all of them with links. */
    static final String ALL_URL = "https://github.com/malbers/eversignal#also-from-me";

    /** EverEQ first. Each link goes to the README, never the bare repo (Michael 12/15). */
    static final App[] APPS = {
        new App("EverEQ",
            "Turns your hearing test into an EQ made for your ears, and puts it on your player. Backs up and copies EQs too.",
            "https://github.com/malbers/evereq#readme"),
        new App("AddMyCoverArt",
            "Fills in missing covers on your rips, and finds back covers, booklets and disc art, right on the player.",
            "https://github.com/malbers/addmycoverart#readme"),
        new App("FixMyRips",
            "Fixes the broken tags and track numbers the Eversolo CD Ripper leaves, and tells you which discs to re-rip.",
            "https://github.com/malbers/fixmyrips#readme"),
    };

    static boolean valid(int i) { return i >= 0 && i < APPS.length; }

    /** The big QR: the picked app's README, or all of them when none is picked. */
    static String qrUrl(int selected) { return valid(selected) ? APPS[selected].url : ALL_URL; }

    static String qrCaption(int selected) {
        return valid(selected) ? "Scan to open " + APPS[selected].name + " on your phone, with install steps."
            : "Scan to see all of them on your phone.";
    }

    /** The second line under the QR: how the tiles work (they don't look like buttons). */
    static String qrHint(int selected) {
        return valid(selected) ? "Tap " + APPS[selected].name + " again for all of them." : "Tap an app for its own code.";
    }

    /** Tapping the picked tile again goes back to all of them. */
    static int tap(int selected, int tapped) { return selected == tapped ? -1 : tapped; }
}
