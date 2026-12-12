package com.malbers.eversignal;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 1.0.20-beta.4-4 (A1-a; Pierre C. 12/11 showed 18 old EverSignal installers in his Download folder; Michael: "A1-a
 * but lets test that"): after an update, offer to remove the installer files earlier versions left in Download.
 *
 * Rules (Michael's app rules, 2026-12-04: "the user is always in control"): nothing is removed without a tap; the
 * confirm names every file and its size, Cancel has the focus; only files named "EverSignal-<version>.apk" directly in
 * Download are ever considered; an installer for a version NEWER than the one installed (an update not yet installed)
 * is always left alone. beta.4-6 (A1-b): only installers EverSignal downloaded itself are removed (Android 11 refuses
 * a delete request for an .apk; see MainActivity); copied ones get a note pointing to Files › Download.
 * Pure Java (the selection and the wording), so it is unit tested.
 */
final class ApkCleanup {
    private ApkCleanup() {}

    private static final Pattern NAME = Pattern.compile("(?i)^EverSignal-(\\d+\\.\\d+\\.\\d+[\\w.\\-]*)\\.apk$");

    /** The version in an installer's file name, or null when the name isn't exactly "EverSignal-<version>.apk". */
    static String versionOf(String fileName) {
        if (fileName == null) return null;
        Matcher m = NAME.matcher(fileName);
        return m.matches() ? m.group(1) : null;
    }

    /** True for an EverSignal installer that the installed version no longer needs (same or older version). */
    static boolean isOld(String fileName, String installedVersion) {
        String v = versionOf(fileName);
        return v != null && !UpdateCheck.isNewer(v, installedVersion);
    }

    /** The old installers among files (files only, never folders), in name order. */
    static List<File> oldInstallers(File[] files, String installedVersion) {
        List<File> out = new ArrayList<>();
        if (files == null) return out;
        for (File f : files) if (f != null && f.isFile() && isOld(f.getName(), installedVersion)) out.add(f);
        out.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return out;
    }

    /**
     * beta.4-6 (A1-b): installers copied into Download another way (from a PC, a browser) can't be removed by EverSignal
     * on Android 11, so say how many and where to delete them. more = there's also a list of its own above.
     */
    static String copiedNote(int n, boolean more) {
        String what = n == 1 ? "old EverSignal installer was" : "old EverSignal installers were";
        return (more ? n + " more " : n + " ") + what + " copied into Download another way, so EverSignal can't remove "
            + (n == 1 ? "it" : "them") + ". Delete " + (n == 1 ? "it" : "them") + " in Files › Download if you like.";
    }

    static String mb(long bytes) { return String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0); }

    /** The confirm's text: every file with its size (at most max listed, then "and N more"), the total, the promise. */
    static String message(List<String> names, List<Long> sizes, int max) {
        StringBuilder b = new StringBuilder("Earlier EverSignal updates left these in Download. They aren't needed anymore:\n\n");
        long total = 0;
        for (int i = 0; i < names.size(); i++) {
            total += sizes.get(i);
            if (i < max) b.append(names.get(i)).append("  ·  ").append(mb(sizes.get(i))).append('\n');
        }
        if (names.size() > max) b.append("and ").append(names.size() - max).append(" more\n");
        b.append("\nTotal ").append(mb(total)).append(" in ").append(names.size()).append(names.size() == 1 ? " file" : " files")
            .append(".\n\nOnly these installers are removed. Your music and other files are never touched.");
        return b.toString();
    }
}
