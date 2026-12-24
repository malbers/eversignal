package com.malbers.eversignal;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** EverSignal: a now-playing and signal-path screen for the Eversolo DMP-A6, Simple + Detail. */
public class MainActivity extends Activity implements ScreenView.Actions {

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService commands = Executors.newSingleThreadExecutor();
    private ScreenView view;
    private Poller poller;
    private Session session;
    private Api api;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        api = new Api(host());
        view = new ScreenView(this, this);
        view.setDownloadDiag(prefs().getString("dl_diag", null));
        live = this;
        installCrashLog();
        view.setCrashSummary(CrashLog.forFeedback(prefs().getString("crash_summary", null),
            prefs().getString("crash_version", null), BuildConfig.VERSION_NAME));
        if (prefs().getBoolean("crash_new", false)) {   // once, on the next open after a crash
            prefs().edit().putBoolean("crash_new", false).apply();
            // Michael: stays up with an OK (a 9 s toast was easy to miss)
            ui.postDelayed(() -> view.showMessage("EverSignal closed unexpectedly last time.",
                "To send me the crash report, tap the gear, then Feedback, and scan the code with your phone. The report is already filled in: add what you were doing and press Submit.",
                "A copy is also saved in Download › EverSignal."), 500);
            prefs().edit().putBoolean("hang_new", false).apply();   // a crash message says enough
        } else {
            checkLastExit();   // 1.0.20-beta.3 (Q5): Android's "not responding" record, or a hang the watch saw
        }
        Poller.onCycle = this::hangTick;   // 1.0.20-beta.3 (Q5): the Poller pings the screen thread
        // fix9 (Michael 2026-11-23): a fresh open always starts on Simple. Landing in Detail was jarring, and opening
        // Settings saves "detail" too, so a peek at the gear decided the next launch. Switching back to the app (no
        // new onCreate) or Android recreating it (b != null) keeps the screen you were on.
        // 1.0.24-beta.4 (LS1): "Reopen on last screen" (off by default) opens on the saved screen instead.
        int startPage = StartScreen.pageFor(reopenOn(), prefs().getInt("last_screen", StartScreen.SIMPLE));
        if (b == null) prefs().edit().putBoolean("detail", startPage != StartScreen.SIMPLE).apply();
        view.setDetail(prefs().getBoolean("detail", false));
        if (b == null && startPage != StartScreen.SIMPLE) view.showPage(startPage);
        view.setReopen(reopenOn());
        if (b == null) restoreView = StartScreen.viewerFor(reopenOn(), prefs().getInt("last_screen", StartScreen.SIMPLE));
        restoreFrom = android.os.SystemClock.elapsedRealtime();
        view.setRestoring(restoreView != StartScreen.NO_VIEWER);
        view.setScreenSaver(prefs().getInt("last_screen", StartScreen.SIMPLE), v -> prefs().edit().putInt("last_screen", v).apply());
        view.setStayOn(stayOn());
        view.setFrame(prefs().getBoolean("frame", true));
        view.setBeta(prefs().getBoolean("beta", false));
        view.setLyricsLarge(prefs().getBoolean("lyrics_large", true));
        view.setHolidaySwitch(prefs().getBoolean("holiday_deco", true));
        view.setLevelNumbers(LevelStats.numbers(levelStore()));   // 1.0.21 (R1): BARS unless NUMBERS was chosen
        view.setMeterTrim(prefs().getInt("meter_trim", 0), v -> prefs().edit().putInt("meter_trim", v).apply());   // 1.0.24 (RZ1): meter trim, display only
        view.setSlideSecs(prefs().getInt("slide_s", 10));
        view.setFilesAllowed(hasFilePermission(), filesOn());
        DrScan.init(getFilesDir());
        setContentView(view);
        session = new Session(this);
        poller = new Poller(api, session, snap -> ui.post(() -> { last = snap; view.setSnapshot(snap); followAlbum(); meterActive(); }));
        poller.setFilesOn(filesOn());
        Thread t = new Thread(poller, "poller");
        t.setDaemon(true);
        t.start();
        // 1.0.17: level meter, its own thread and Api; asks the player only while the meter is on screen
        meterPoller = new MeterPoller(new Api(host()), r -> ui.post(() -> onMeter(r)));
        Thread mt = new Thread(meterPoller, "meter");
        mt.setDaemon(true);
        mt.start();
        showUpdate();
        checkForUpdate();
        whatsNewAfterUpdate();
        offerInstallerCleanup();
    }

    // ---- 1.0.20-beta.4-6 (A1-b, see ApkCleanup): old installers, once per version, only on a tap.
    // beta.4-4/4-5 tried Android 11's delete request for every installer in Download; the Gen 1 refused both times
    // ("All requested items must be referenced by specific ID": on Android 11 that request takes photos, music and
    // videos only). So EverSignal removes only the installers it downloaded itself (its own DownloadManager entries,
    // which an app may remove with no extra permission) and points to Files › Download for any copied in another way.

    private static final class OwnInstaller {
        final long id; final String name; final long size;
        OwnInstaller(long id, String name, long size) { this.id = id; this.name = name; this.size = size; }
    }

    private void offerInstallerCleanup() {
        final int code = BuildConfig.VERSION_CODE;
        if (prefs().getInt("apk_clean_seen", 0) >= code) return;
        new Thread(() -> {
            final java.util.List<OwnInstaller> own = ownOldInstallers();
            java.util.Set<String> ownNames = new java.util.HashSet<>();
            for (OwnInstaller o : own) ownNames.add(o.name.toLowerCase(java.util.Locale.ROOT));
            int copied = 0;
            if (hasFilePermission()) {
                File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                for (File f : ApkCleanup.oldInstallers(dl == null ? null : dl.listFiles(), BuildConfig.VERSION_NAME))
                    if (!ownNames.contains(f.getName().toLowerCase(java.util.Locale.ROOT))) copied++;
            }
            if (own.isEmpty() && copied == 0) return;
            final int copiedN = copied;
            ui.postDelayed(new Runnable() {
                int waited;
                @Override public void run() {
                    // never on top of What's New or another dialog: wait until the screen is free (up to 2 minutes)
                    if (view.dialogOpen() && waited++ < 120) { ui.postDelayed(this, 1000); return; }
                    prefs().edit().putInt("apk_clean_seen", code).apply();   // once per version, whatever the answer
                    if (own.isEmpty()) view.toast(ApkCleanup.copiedNote(copiedN, false), 8000);
                    else askInstallerCleanup(own, copiedN);
                }
            }, 2500);
        }, "apk-clean").start();
    }

    /** EverSignal's own finished downloads of old installers (DownloadManager only lists this app's own downloads). */
    private java.util.List<OwnInstaller> ownOldInstallers() {
        java.util.List<OwnInstaller> out = new java.util.ArrayList<>();
        DownloadManager dm = getSystemService(DownloadManager.class);
        if (dm == null) return out;
        try (Cursor c = dm.query(new DownloadManager.Query().setFilterByStatus(DownloadManager.STATUS_SUCCESSFUL))) {
            while (c != null && c.moveToNext()) {
                String local = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                if (local == null) continue;
                Uri u = Uri.parse(local);
                String name = u.getLastPathSegment();
                if (!ApkCleanup.isOld(name, BuildConfig.VERSION_NAME)) continue;
                if ("file".equals(u.getScheme()) && u.getPath() != null && !new File(u.getPath()).exists()) continue;   // already gone
                out.add(new OwnInstaller(c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)), name,
                    c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))));
            }
        } catch (Exception ignored) { }
        out.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        return out;
    }

    private void askInstallerCleanup(java.util.List<OwnInstaller> own, int copied) {
        java.util.List<String> names = new java.util.ArrayList<>();
        java.util.List<Long> sizes = new java.util.ArrayList<>();
        for (OwnInstaller o : own) { names.add(o.name); sizes.add(o.size); }
        String msg = ApkCleanup.message(names, sizes, 12) + (copied > 0 ? "\n\n" + ApkCleanup.copiedNote(copied, true) : "");
        android.app.AlertDialog ad = new android.app.AlertDialog.Builder(this, android.app.AlertDialog.THEME_DEVICE_DEFAULT_DARK)
            .setTitle("Remove old EverSignal installers?")
            .setMessage(msg)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Remove", (x, y) -> removeOwnInstallers(own))
            .create();
        ad.show();
        android.widget.Button cancel = ad.getButton(android.app.AlertDialog.BUTTON_NEGATIVE);
        if (cancel != null) cancel.requestFocus();   // the safe choice has the focus (remote OK = Cancel)
    }

    /** DownloadManager.remove deletes the file and its download entry; only EverSignal's own downloads are passed. */
    private void removeOwnInstallers(java.util.List<OwnInstaller> own) {
        new Thread(() -> {
            int removed = 0;
            DownloadManager dm = getSystemService(DownloadManager.class);
            if (dm != null) {
                long[] ids = new long[own.size()];
                for (int i = 0; i < ids.length; i++) ids[i] = own.get(i).id;
                try { removed = dm.remove(ids); } catch (Exception ignored) { }
            }
            final int n = removed;
            ui.post(() -> view.toast(n > 0 ? "Removed " + n + (n == 1 ? " old installer." : " old installers.")
                : "Nothing was removed. Delete them in Files › Download.", 5000));
        }, "apk-remove").start();
    }

    /**
     * 1.0.10 (A1): the first time a new version opens after an UPDATE, show what's new once. A fresh install shows
     * nothing (firstInstallTime == lastUpdateTime). Remembered per versionCode.
     */
    private void whatsNewAfterUpdate() {
        int code = BuildConfig.VERSION_CODE;
        if (prefs().getInt("notes_seen", 0) >= code) return;
        prefs().edit().putInt("notes_seen", code).apply();
        try {
            android.content.pm.PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (pi.firstInstallTime == pi.lastUpdateTime) return;
        } catch (Exception e) {
            return;
        }
        // 1.0.12: file access is asked for HERE, after the notes say why (Michael 2026-11-20: set the expectation
        // first, never a bare prompt at launch). Already granted = the plain notes dialog.
        if (hasFilePermission()) {   // switched Off is a choice already made: no Allow button
            ui.postDelayed(() -> view.showReleaseNotes("Updated to EverSignal " + BuildConfig.VERSION_NAME + ". What's new:",
                ReleaseNotes.all(), null, null, BuildConfig.VERSION_NAME), 800);
        } else {
            ui.postDelayed(() -> view.showReleaseNotes("Updated to EverSignal " + BuildConfig.VERSION_NAME + ". What's new:",
                ReleaseNotes.all(), "Allow file access", this::askFiles, BuildConfig.VERSION_NAME), 800);
        }
    }

    // ---------------------------------------------------------------- update check

    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final String USER_AGENT = "EverSignal/" + BuildConfig.VERSION_NAME + " ( https://youtube.com/@malbers )";
    private long downloadId = -1;
    private String downloadState; // null, "running", "done", "failed"
    /** 1.0.11: the words after the state: "42%", "waiting for network", "not enough space", "stalled". */
    private String downloadDetail;
    private DownloadStatus.Stall stall;

    /** At most once a day, ask GitHub for the latest release; the answer is kept for the pill. */
    private void checkForUpdate() {
        long now = System.currentTimeMillis();
        if (now - prefs().getLong("upd_checked", 0) < DAY_MS) return;
        Thread t = new Thread(() -> {
            UpdateCheck.Release r = UpdateCheck.newest(new UpdateCheck.UrlHttp(USER_AGENT), prefs().getBoolean("beta", false));
            if (r == null) return;   // 1.0.17-beta.4: a failed check doesn't use up the day, the next launch asks again
            prefs().edit().putLong("upd_checked", now).putString("upd_version", r.version).putString("upd_url", r.url)
                .putString("upd_notes", r.notes).apply();
            ui.post(this::showUpdate);
        }, "update-check");
        t.setDaemon(true);
        t.start();
    }

    /** The newer version on GitHub, or null when this build is current. */
    private String newerVersion() {
        String v = prefs().getString("upd_version", null);
        if (v == null || prefs().getString("upd_url", null) == null) return null;
        return UpdateCheck.isNewer(v, BuildConfig.VERSION_NAME) ? v : null;
    }

    private void showUpdate() {
        String v = newerVersion();
        if (v == null) { view.setUpdate(null, 0); return; }
        String d = downloadDetail == null ? "" : " · " + downloadDetail;
        if ("running".equals(downloadState)) view.setUpdate("Downloading " + v + d, ScreenView.UPDATE_BUSY);
        else if ("done".equals(downloadState)) view.setUpdate("Install " + v, ScreenView.UPDATE_OFFER);   // fix13
        else if ("failed".equals(downloadState)) view.setUpdate("Download failed" + d + " · tap to try again", ScreenView.UPDATE_FAILED);
        else view.setUpdate("Update to " + v, ScreenView.UPDATE_OFFER);   // fix5: the long form was cut to "Down…" (Michael)
        // 1.0.11: the same state on Settings' Check for updates button. 1.0.10 started downloads there but only
        // the Simple pill ever said what happened, and the Eversolo has no notification shade.
        if ("running".equals(downloadState)) view.checkStatus(downloadDetail == null ? "Downloading…" : "Downloading " + downloadDetail, 3000);
        else if ("done".equals(downloadState)) view.checkStatus("Install " + v, 600000);   // 1.0.18: tap installs (fix13 path)
        else if ("failed".equals(downloadState)) view.checkStatus("Failed: " + downloadDetail, 10000);
    }

    /**
     * Saves the APK to the shared Download folder with Android's own download service, so no browser is needed
     * (most Eversolos have none). Only ever runs when the pill is tapped. Falls back to a browser if that service is missing.
     */
    @Override public void update() {
        // 1.0.10 (A2): the offer shows what's new in that version first; Download in the dialog starts it
        String v = newerVersion();
        if (v != null && downloadState == null) {
            java.util.List<String> lines = ReleaseNotes.fromMarkdown(prefs().getString("upd_notes", null));
            if (!lines.isEmpty()) {
                view.showReleaseNotes("EverSignal " + v + " is available. What's new:", lines, "Download " + v, this::download, v);
                return;
            }
        }
        download();
    }

    /** fix13: hand the downloaded APK to Android's installer. False = not possible here (use the Files path). */
    private boolean installDownloaded(String v) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                // one time: Android's own "Install unknown apps" switch for EverSignal
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                view.toast("Allow EverSignal to install apps, then come back and tap Install " + v + " again");
                return true;
            }
            DownloadManager dm = getSystemService(DownloadManager.class);
            Uri apk = downloadId >= 0 ? dm.getUriForDownloadedFile(downloadId) : null;
            if (apk == null) return false;
            startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(apk, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** fix11: the launcher app called "Files" (Eversolo's file manager), found by its name, not a guessed package. */
    private boolean openFilesApp() {
        // fix12: on the A6, "Files" is a screen INSIDE the Eversolo player, not an app with its own icon (adb, 2026-11-23:
        // com.zidoo.streamer/.file.browse.BrowseActivity, exported via action "zidoo.action.file.browse").
        try {
            Intent i = new Intent("zidoo.action.file.browse").addCategory(Intent.CATEGORY_DEFAULT)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(getPackageManager()) != null) { startActivity(i); return true; }
        } catch (Exception ignored) { }
        // other players / firmware: a launcher app named "Files"
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            android.content.pm.ResolveInfo best = null;
            for (android.content.pm.ResolveInfo ri : pm.queryIntentActivities(main, 0)) {
                String label = String.valueOf(ri.loadLabel(pm)).trim().toLowerCase(java.util.Locale.US);
                if (label.equals("files")) { best = ri; break; }
                if (best == null && (label.equals("file manager") || label.equals("file explorer"))) best = ri;
            }
            if (best == null) return false;
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setClassName(best.activityInfo.packageName, best.activityInfo.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void download() {
        String v = newerVersion();
        String url = prefs().getString("upd_url", null);
        if (v == null || url == null) return;
        if ("running".equals(downloadState)) return;
        KeepOnTopService.suspended = true;   // the user is about to open Files; don't pull the app back over it
        if ("done".equals(downloadState)) {
            // fix13 (Michael: owners aren't Android people): install straight from the pill. Android asks once,
            // "Allow EverSignal to install apps?"; the Files path stays as the fallback if anything is refused.
            if (installDownloaded(v)) return;
            boolean opened = openFilesApp();
            view.toast((opened ? "In Files: " : "Open Files › ") + "Storage › Download › EverSignal-" + v + ".apk");
            return;
        }
        DownloadManager dm = getSystemService(DownloadManager.class);
        try {
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url))
                .setTitle("EverSignal " + v)
                .setMimeType("application/vnd.android.package-archive")
                .addRequestHeader("User-Agent", USER_AGENT)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "EverSignal-" + v + ".apk");
            downloadId = dm.enqueue(req);
        } catch (Exception e) {
            // Android's download service is missing or switched off on this player: try a browser instead
            saveDiag(DownloadStatus.diag(v, "no-dm", 0));
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
                finishDownload("failed", "no download service", null);
            }
            return;
        }
        downloadState = "running";
        downloadDetail = null;
        stall = new DownloadStatus.Stall(System.currentTimeMillis());
        showUpdate();
        pollDownload(dm, v);
    }

    private void pollDownload(DownloadManager dm, String v) {
        ui.postDelayed(() -> {
            int status = -1, reason = 0;
            long bytes = 0, total = -1;
            try (Cursor c = dm.query(new DownloadManager.Query().setFilterById(downloadId))) {
                if (c != null && c.moveToFirst()) {
                    status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    reason = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON));
                    bytes = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                }
            } catch (Exception ignored) { }
            if (status == DownloadManager.STATUS_SUCCESSFUL) {
                finishDownload("done", null, DownloadStatus.diag(v, "ok", 0));
                view.toast("Downloaded. Tap Install " + v + " to install it");   // 1.0.18: pill and Settings both install in-app
                return;
            }
            if (status == DownloadManager.STATUS_FAILED) {
                finishDownload("failed", DownloadStatus.failReason(reason), DownloadStatus.diag(v, "failed", reason));
                return;
            }
            if (status == -1) {   // the download vanished (cancelled, or the service lost it)
                finishDownload("failed", "cancelled", DownloadStatus.diag(v, "gone", 0));
                return;
            }
            if (stall.stalled(bytes, System.currentTimeMillis())) {
                try { dm.remove(downloadId); } catch (Exception ignored) { }
                String why = DownloadStatus.waitReason(status, reason);
                finishDownload("failed", why == null ? "stalled" : "stalled, " + why,
                    DownloadStatus.diag(v, "stalled", status == DownloadManager.STATUS_PAUSED ? reason : 0));
                return;
            }
            String wait = DownloadStatus.waitReason(status, reason);
            downloadDetail = wait != null ? wait : DownloadStatus.progress(bytes, total);
            showUpdate();
            pollDownload(dm, v);
        }, 500);
    }

    /** Ends a download: state for the pill + Settings button, a toast on failure, and the one-line diag for the QR. */
    private void finishDownload(String state, String detail, String diag) {
        downloadState = state;
        downloadDetail = detail;
        if (diag != null) saveDiag(diag);
        if ("failed".equals(state)) view.toast("Download failed: " + detail + ". Get it from github.com/malbers/eversignal");
        showUpdate();
    }

    private void saveDiag(String diag) {
        prefs().edit().putString("dl_diag", diag).apply();
        view.setDownloadDiag(diag);
    }

    @Override protected void onResume() {
        super.onResume();
        immersive();
        KeepOnTopService.activityVisible = true;
        KeepOnTopService.suspended = false;
        view.setFilesAllowed(hasFilePermission(), filesOn());
        if (poller != null) poller.recheckVerdict();   // 1.0.12-2: EQ/output may have changed while away
        if (stayPending) {
            stayPending = false;
            if (Settings.canDrawOverlays(this) && !stayOn()) setStay(true);   // granted while away: finish the tap
        }
        if (stayOn() && Settings.canDrawOverlays(this)) startForegroundService(new Intent(this, KeepOnTopService.class));
        view.setStayOn(stayOn());
        // 1.0.20-beta.5 (D2, Pierre C. 12/12): pictures may have been added while away (AddMyCoverArt), so count again
        countedFolder = null;
        countArt();
        resumed = true;
        meterActive();
    }

    // ---- 1.0.17: level meter
    private MeterPoller meterPoller;
    private final MeterState meterState = new MeterState();
    private boolean meterSeen, resumed;

    /** Polls the meter only while it is on screen (checked on every snapshot, ~2x a second, and on resume/pause). */
    private void meterActive() {
        if (meterPoller == null) return;
        Track t = last == null ? null : last.track;
        meterPoller.setPlaying(t != null && t.state == 3);   // 1.0.19: idle = one meter read a second
        meterPoller.setActive(view.meterVisible(resumed));
    }

    private void onMeter(MeterPoller.Reading r) {
        if (!r.supported) { view.setMeter(null, false); meterActive(); return; }
        Track t = last == null ? null : last.track;
        if (t == null) return;
        if (r.l != null) meterSeen = true;
        meterState.setScale(LevelScale.forModel(t.model));   // 1.0.19-beta.1: the DMP-A8 reads 50 dB, linear
        // 1.0.19-beta.10 (Michael's pause video: bars bounced -15/-10 then froze at -12 dB for over a second): any
        // not-playing state counts as paused at once (was the PAUSED badge only, which lags), so the bars glide to empty
        // instead of drawing the player's last, frozen readings.
        meterState.update(System.currentTimeMillis(), MeterState.keyFor(t), t.state != 3 || t.badge == Track.Badge.PAUSED, r.l, r.r, r.spectrum);
        view.setMeter(meterSeen ? meterState : null, true);
    }

    /** 1.0.21 (R1, Rich P.): the Level page's BARS | NUMBERS switch, kept in prefs. */
    @Override public void toggleLevelView() {
        view.setLevelNumbers(LevelStats.toggle(levelStore()));
    }

    private LevelStats.Store levelStore() {
        return new LevelStats.Store() {
            @Override public boolean get(String key, boolean def) { return prefs().getBoolean(key, def); }
            @Override public void put(String key, boolean value) { prefs().edit().putBoolean(key, value).apply(); }
        };
    }

    @Override public void openLevel() {
        if (!prefs().getBoolean("detail", false)) toggleMode();
        view.showPage(ScreenView.LEVEL_PAGE);
        meterActive();
    }

    @Override protected void onPause() {
        resumed = false;
        meterActive();
        super.onPause();
        KeepOnTopService.hiddenAt = System.currentTimeMillis();
        KeepOnTopService.activityVisible = false;
    }

    @Override protected void onDestroy() {
        if (poller != null) poller.stop();
        if (meterPoller != null) meterPoller.stop();
        commands.shutdown();
        super.onDestroy();
    }

    /**
     * 1.0.11: Back just leaves; Stay in front stays as set (Michael kept losing it by switching it on, then pressing
     * Back). No trap: the app only returns after a phone-app or AirPlay start, and the switch turns it off.
     */
    @Override public void onBackPressed() {
        // 1.0.15 (Michael): one level at a time, see BackStep. Settings goes back exactly as the gear's second tap does.
        // Stay in front is untouched: Back from Simple still just leaves, as since 1.0.11.
        switch (BackStep.of(view.viewerOpen(), view.dialogOpen(), view.feedbackOpen(), view.onSettings(),
                prefs().getBoolean("detail", false))) {
            case CLOSE_VIEWER:                                  // 1.0.12; 1.0.20 (Q1, Michael): zoomed, Back zooms out first
                if (!view.viewerZoomOut()) view.closeViewer();
                return;
            case CLOSE_DIALOG: view.closeDialog(); return;
            case CLOSE_FEEDBACK: view.closeFeedback(); return;  // 1.0.12-3
            case LEAVE_SETTINGS: openSettings(); return;        // the gear's second tap: back to Simple or the Detail page
            case TO_SIMPLE: toggleMode(); return;
            default: super.onBackPressed();
        }
    }

    /** 1.0.12: remote / keyboard left-right step the art viewer. */
    @Override public boolean onKeyDown(int code, android.view.KeyEvent e) {
        // 1.0.20-beta.3-2 (B3): Up/Down scroll a badge panel that is taller than the screen
        if (code == android.view.KeyEvent.KEYCODE_DPAD_DOWN && view.infoScrollStep(1)) return true;
        if (code == android.view.KeyEvent.KEYCODE_DPAD_UP && view.infoScrollStep(-1)) return true;
        if (view.viewerOpen()) {
            // 1.0.16-beta.5 (Michael): Up/Down read the lyrics ahead or back, never seek
            if (code == android.view.KeyEvent.KEYCODE_DPAD_DOWN && view.lyricsStep(1)) return true;
            if (code == android.view.KeyEvent.KEYCODE_DPAD_UP && view.lyricsStep(-1)) return true;
            if (code == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { view.viewerStep(1); return true; }
            if (code == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { view.viewerStep(-1); return true; }
        }
        return super.onKeyDown(code, e);
    }

    // ---------------------------------------------------------------- album art (1.0.12)

    private volatile Poller.Snapshot last;

    /** 1.0.19-beta.11: the activity on screen, so the crash handler can say where it was. */
    private static volatile MainActivity live;
    private static boolean crashLogInstalled;

    /**
     * 1.0.19-beta.11 (Michael, Justin's A8 crash): when EverSignal closes by itself, save what went wrong, then let
     * Android close it exactly as before. A text file in Download/EverSignal, plus a one-line summary kept for the
     * Feedback QR code. Nothing is sent from the player.
     */
    /** {screen, device, what was playing} for a crash or hang report; any part that can't be read is null. Never throws. */
    private static String[] crashContext(MainActivity a) {
        String where = null, device = null, playing = null;
        try { if (a != null && a.view != null) where = a.view.crashWhere(); } catch (Throwable ignored) { }
        try {
            Poller.Snapshot s = a == null ? null : a.last;
            java.util.Map<String, String> m = s == null ? null : s.modelRaw;
            if (m != null) device = Flat.str(m, "disModel") + " / " + Flat.str(m, "model") + ", firmware "
                + Flat.str(m, "firmware") + ", Android " + android.os.Build.VERSION.RELEASE;
        } catch (Throwable ignored) { }
        try {   // beta.13 (Michael): source, format, bitrate and song, so a crash on one stream type shows it
            Poller.Snapshot s = a == null ? null : a.last;
            Track t = s == null ? null : s.track;
            if (t != null) {
                String src = t.ownPlayer ? (t.service == null ? "Local library" : Track.pretty(t.service)) : t.playerLabel;
                playing = CrashLog.playing(src, t.container != null ? t.container : t.codec, t.rateHz, t.bits, t.dsd, t.lossy,
                    s.queueItem != null && Flat.str(s.queueItem, "fileName") != null, t.bitrateBps, t.title, t.artist);
            }
        } catch (Throwable ignored) { }
        return new String[]{where, device, playing};
    }

    // ---------------------------------------------------------------- 1.0.20-beta.3 (Q5): hang watch (see HangWatch)

    private final HangWatch hangWatch = new HangWatch();
    private final Runnable hangAnswer = hangWatch::answered;

    /** Poller thread, once a cycle: ping the screen thread, or report it once it has been stuck HangWatch.STUCK_MS. */
    private void hangTick() {
        long now = android.os.SystemClock.uptimeMillis();   // stops while the player sleeps: waking is never a hang
        if (hangWatch.stuck(now)) { reportHang(hangWatch.stuckFor(now)); return; }
        if (hangWatch.shouldPing(now)) ui.post(hangAnswer);
    }

    /** Poller thread: where the screen thread is stuck, into the Feedback summary and a file in Download/EverSignal. */
    private void reportHang(long stuckMs) {
        try {
            Throwable h = HangWatch.asThrowable(stuckMs, android.os.Looper.getMainLooper().getThread().getStackTrace());
            String[] ctx = crashContext(this);
            long now = System.currentTimeMillis();
            String summary = CrashLog.withPlaying(CrashLog.summary(h, ctx[0]), ctx[2]);
            prefs().edit().putString("crash_summary", summary).putString("crash_version", BuildConfig.VERSION_NAME)
                .putBoolean("hang_new", true).commit();
            ui.post(() -> view.setCrashSummary(summary));   // runs once the screen thread is free again
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                String text = CrashLog.report(h, now, BuildConfig.VERSION_NAME, ctx[1], ctx[0], ctx[2])
                    .replaceFirst("EverSignal crash report", "EverSignal hang report");
                saveOurs(CrashLog.fileName(now).replace("crash", "hang"), text, null, "text/plain");
            }
        } catch (Throwable ignored) { }   // never let the watch itself cause trouble
    }

    static final String REPORT_HOWTO = "To send me the report, tap the gear, then Feedback, and scan the code with your phone. The report is already filled in: add what you were doing and press Submit.";

    /**
     * On open, off the screen thread: Android's own record of why EverSignal last closed (API 30+). A "not responding"
     * (ANR) close newer than the last one seen comes with the system's trace: its file goes to Download/EverSignal and
     * its main-thread lines into the Feedback summary. Otherwise a hang the watch saw last time gets its message.
     * The first open of a version only marks the time, so records from before it never show up.
     */
    private void checkLastExit() {
        new Thread(() -> {
            boolean shown = false;
            try {
                if (android.os.Build.VERSION.SDK_INT >= 30) shown = checkAnr();
            } catch (Throwable ignored) { }
            if (!shown && prefs().getBoolean("hang_new", false)) {
                ui.postDelayed(() -> view.showMessage("EverSignal got stuck last time.",
                    "Its screen stopped responding for a few seconds. " + REPORT_HOWTO, "A copy is also saved in Download › EverSignal."), 500);
            }
            prefs().edit().putBoolean("hang_new", false).apply();
        }, "last-exit").start();
    }

    @android.annotation.TargetApi(30)
    private boolean checkAnr() throws Exception {
        android.content.SharedPreferences p = prefs();
        long seen = p.getLong("anr_seen", -1);
        if (seen < 0) { p.edit().putLong("anr_seen", System.currentTimeMillis()).apply(); return false; }
        android.app.ActivityManager am = getSystemService(android.app.ActivityManager.class);
        if (am == null) return false;
        android.app.ApplicationExitInfo newest = null;
        for (android.app.ApplicationExitInfo e : am.getHistoricalProcessExitReasons(null, 0, 5)) {
            if (e.getReason() == android.app.ApplicationExitInfo.REASON_ANR && e.getTimestamp() > seen
                    && (newest == null || e.getTimestamp() > newest.getTimestamp())) newest = e;
        }
        if (newest == null) return false;
        String trace = null;
        try (java.io.InputStream in = newest.getTraceInputStream()) {
            if (in != null) {
                java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0 && bo.size() < 512 * 1024) bo.write(buf, 0, n);
                trace = bo.toString("UTF-8");
            }
        } catch (Exception ignored) { }   // the trace buffer is shared and may be gone: the record alone still counts
        // beta.4 (Q5-B): Android's reason + the main thread + the drawing thread, not just the main thread
        String summary = HangWatch.anrSummary(newest.getDescription(), trace, CrashLog.SUMMARY_MAX);
        p.edit().putLong("anr_seen", newest.getTimestamp()).putString("crash_summary", summary)
            .putString("crash_version", BuildConfig.VERSION_NAME).apply();
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            String text = "EverSignal not-responding report (from Android)\nVersion: " + BuildConfig.VERSION_NAME
                + "\nDescription: " + newest.getDescription() + "\n\n" + (trace == null ? "(no trace kept)" : trace);
            try { saveOurs(CrashLog.fileName(newest.getTimestamp()).replace("crash", "not responding"), text, null, "text/plain"); }
            catch (Exception ignored) { }
        }
        final String s = summary;
        ui.postDelayed(() -> {
            view.setCrashSummary(s);
            view.showMessage("Android closed EverSignal last time, because it stopped responding.",
                REPORT_HOWTO, "A copy is also saved in Download › EverSignal.");
        }, 500);
        return true;
    }

    private void installCrashLog() {
        if (crashLogInstalled) return;
        crashLogInstalled = true;
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        final android.content.SharedPreferences p = prefs();
        Thread.setDefaultUncaughtExceptionHandler((th, ex) -> {
            try {
                MainActivity a = live;
                String[] ctx = crashContext(a);
                String where = ctx[0], device = ctx[1], playing = ctx[2];
                long now = System.currentTimeMillis();
                // commit(), not apply(): the process is about to end
                p.edit().putString("crash_summary", CrashLog.withPlaying(CrashLog.summary(ex, where), playing))
                    .putString("crash_version", BuildConfig.VERSION_NAME).putBoolean("crash_new", true).commit();
                if (a != null && android.os.Build.VERSION.SDK_INT >= 29) {
                    String text = CrashLog.report(ex, now, BuildConfig.VERSION_NAME, device, where, playing), name = CrashLog.fileName(now);
                    // 1.0.20 (Michael's 12/08 crash report landed in plain Download): same retries as every other
                    // save, so it goes to Download/EverSignal; only if that fails three times does it fall back, and
                    // then the report says why, so the next one can be fixed.
                    try { a.saveOurs(name, text, null, "text/plain"); }
                    catch (Throwable e1) {
                        try { a.saveText(name, text + CrashLog.fallbackNote(e1), Environment.DIRECTORY_DOWNLOADS); } catch (Throwable ignored) { }
                    }
                }
            } catch (Throwable ignored) {
                // never let the crash log hide the crash
            }
            if (prev != null) prev.uncaughtException(th, ex);
            else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10); }
        });
    }
    private final ExecutorService artExec = Executors.newSingleThreadExecutor();
    private static final String READ = android.Manifest.permission.READ_EXTERNAL_STORAGE;

    private boolean hasFilePermission() { return checkSelfPermission(READ) == android.content.pm.PackageManager.PERMISSION_GRANTED; }
    /** 1.0.12-5: Settings › File access. Android cannot take a permission back from inside the app, so Off is EverSignal's own promise. */
    private boolean filesOn() { return prefs().getBoolean("files_on", true); }
    /** Every file read goes through this: Android has granted it AND the switch is On. */
    private boolean canReadFiles() { return hasFilePermission() && filesOn(); }

    /**
     * The album a track's pictures belong to: its folder, or for an SACD ISO the ISO itself (1.0.15: every ISO is its
     * own album, so going from one Depeche Mode ISO to the next in the same folder reloads the viewer and the "+N").
     */
    private static String folderOf(String path) {
        if (!ArtLoader.isLocal(path)) return null;
        if (ArtFiles.isIso(path)) return path;
        File p = new File(path).getParentFile();
        return p == null ? null : p.getPath();
    }

    /**
     * 1.0.12: file access is never asked for bare. After an UPDATE the What's new dialog explains it and carries the
     * "Allow file access" button; on a fresh install (no notes dialog) the first tap on the cover explains it.
     * Declined = EverSignal behaves as 1.0.11; the cover tap explains again, at most once per launch.
     */
    static final String WHY_FILES = "To show the art in your album folders (and lyrics files), EverSignal needs to read your files. It never changes or deletes anything.";
    private boolean explainedThisLaunch, openAfterGrant;

    private void askFiles() { requestPermissions(new String[]{READ}, 12); }

    /**
     * Tap on the cover. The pictures come from the playing file's folder; without file access (or for a stream)
     * the viewer still opens with the cover the player gave us.
     */
    @Override public void openViewer() {
        if (!hasFilePermission() && !explainedThisLaunch && ArtLoader.isLocal(last == null ? null : last.playingFrom)) {
            explainedThisLaunch = true;
            java.util.List<String> why = new java.util.ArrayList<>();
            why.add(WHY_FILES);
            view.showNotes("Album art from your folders", why, "Allow file access",
                () -> { openAfterGrant = true; askFiles(); });
            return;
        }
        loadViewer(last, false);
    }

    /** 1.0.13.1: the track the open viewer's pictures were collected for, and whether any came from inside it. */
    private String viewerTrack;
    private boolean viewerEmbedded;

    private void loadViewer(Poller.Snapshot sn, boolean replace) {
        if (sn == null) return;
        String path = sn.playingFrom, folder = folderOf(path);
        android.graphics.Bitmap cover = sn.cover;
        viewerTrack = path;   // set now, so a second poll for the same track doesn't queue another load
        artExec.execute(() -> {
            java.util.List<ArtLoader.Item> items = canReadFiles() ? ArtLoader.collect(path) : new java.util.ArrayList<>();
            boolean emb = false;
            for (ArtLoader.Item it : items) if (it.data != null) { emb = true; break; }
            final boolean hasEmbedded = emb;
            ui.post(() -> {
                if (path != null && !path.equals(viewerTrack)) return;   // a newer track's load is on its way
                viewerEmbedded = hasEmbedded;
                if (replace && !view.viewerOpen()) return;   // closed while loading
                int maxDim = Math.max(getWindow().getDecorView().getWidth(), getWindow().getDecorView().getHeight());
                view.openViewer(new ArtShow(folder, items, cover, Math.max(720, maxDim), view::postInvalidate));
            });
        });
    }

    /**
     * 1.0.12: how many pictures the playing album has, for the "+N" hint on the Simple cover (Michael 2026-11-20:
     * nothing told you a tap shows more). Counted once per album folder, off the UI thread.
     */
    private String countedFolder;
    private void countArt() {
        if (last == null) return;
        String path = last.playingFrom, f = folderOf(path);
        String key = f == null ? "" : f;
        if (key.equals(countedFolder)) return;
        countedFolder = key;
        if (f == null || !canReadFiles()) { view.setArtCount(0); return; }
        artExec.execute(() -> {
            int n = ArtLoader.collect(path).size();
            ui.post(() -> { if (key.equals(countedFolder)) view.setArtCount(n); });
        });
    }

    // ---------------------------------------------------------------- 1.0.12.12: Dynamic Range (Pierre C.)

    private final ExecutorService drExec = Executors.newSingleThreadExecutor();
    private volatile boolean drCancel;
    private String drFor;                 // the track path the DR state belongs to
    private DrScan.Item drTrack;
    private DrScan.Album drAlbum;
    private boolean drTrackRunning;
    private String drTrackWhy;            // 1.0.14: why the playing track can't be measured (null = it can, or unknown)

    private File drFile() {
        String p = last == null ? null : last.playingFrom;
        if (ArtLoader.isLocal(p) && DrScan.isIso(p)) {
            // 1.0.19-beta.8: an SACD ISO track = "<iso>#<n>"; n is the queue entry's "number" (measured 2026-12-05:
            // the playing id matches the queue item with number 2 = track 2, on Piano Man and The Nylon Curtain)
            String num = last.queueItem == null ? null : last.queueItem.get("number");
            try { int n = Integer.parseInt(num); loadIsoTitles(p); return n > 0 ? DrScan.isoTrackFile(new File(p), n) : null; }
            catch (Exception e) { return null; }
        }
        return ArtLoader.isLocal(p) && DrScan.isAudio(p) ? new File(p) : null;
    }

    private final java.util.Set<String> isoTitlesLoaded = java.util.Collections.synchronizedSet(new java.util.HashSet<>());

    /** 1.0.19-beta.8: the ISO's track titles from the player's queue, once per ISO (for the DR list). */
    private void loadIsoTitles(String iso) {
        if (!isoTitlesLoaded.add(iso)) return;
        drExec.execute(() -> {
            try {
                org.json.JSONArray a = new org.json.JSONObject(api.text(Api.queue(0, 255))).optJSONArray("array");
                for (int i = 0; a != null && i < a.length(); i++) {
                    org.json.JSONObject q = a.getJSONObject(i);
                    if (iso.equals(q.optString("path"))) DrScan.isoTitle(iso, q.optInt("number"), q.optString("title"));
                }
                ui.post(this::pushDr);
            } catch (Exception e) { isoTitlesLoaded.remove(iso); }
        });
    }

    private boolean drDsd() {
        String p = last == null ? null : last.playingFrom;
        return ArtLoader.isLocal(p) && DrScan.isDsd(p) && !DrScan.isAudio(p) && drFile() == null;   // beta.8: an ISO track we can't place
    }

    /** 1.0.16 (Michael, an .mp2 said "files on the Eversolo only"): a local file of a type DR can't read, e.g. "MP2". */
    private String drUnsupported() {
        String p = last == null ? null : last.playingFrom;
        if (!ArtLoader.isLocal(p) || DrScan.isAudio(p) || DrScan.isDsd(p)) return null;
        int dot = p.lastIndexOf('.'), slash = p.lastIndexOf('/');
        if (dot <= slash || dot >= p.length() - 1) return null;
        return p.substring(dot + 1).toUpperCase(java.util.Locale.US);
    }

    /** 1.0.20-beta.3-3 (Michael): the DR file's type ("FLAC"), read on the DR executor; when this track's measure started. */
    private String drFormat;
    private long drTrackStartedAt = -1;

    private void pushDr() {
        view.setDr(drFile() != null, drDsd(), drUnsupported(), drTrack, drTrackWhy, drTrackRunning, drAlbum);
        File f = drFile();
        Track t = last == null ? null : last.track;
        // DSD and ISO files are decoded by EverSignal itself, the slow ones: name the rate the player reports
        String dsd = f != null && t != null && t.dsd && (DrScan.isDsdFile(f.getName()) || DrScan.isIsoTrack(f)) ? Track.dsdName(t.rateHz) : null;
        view.setDrDetail(drFormat, dsd, drTrackRunning ? drTrackStartedAt : -1);
    }

    /** Executor side: the reason, only when the cache says this file is unreadable. */
    private static String why(File f) { return f != null && DrScan.knownUnreadable(f) ? DrScan.whyUnreadable(f) : null; }

    /** On every track change: what the cache already knows for this track and its folder (no decoding). */
    private void followDr() {
        File f = drFile();
        String key = f == null ? "" : f.getPath();
        if (key.equals(drFor)) return;
        String oldFolder = drAlbum == null ? null : drAlbum.folder;
        drFor = key;
        drTrack = null;
        drTrackWhy = null;
        drFormat = null;
        if (f == null || !canReadFiles()) { if (drAlbum != null && !drAlbum.running) drAlbum = null; pushDr(); return; }
        boolean sameFolder = DrScan.albumOf(f) != null && DrScan.albumOf(f).getPath().equals(oldFolder);
        if (!(sameFolder && drAlbum != null && drAlbum.running)) drAlbum = null;
        pushDr();
        restoreDrOnce();   // queued first on the single DR executor, so the cache read below already sees it
        final File ff = f;
        drExec.execute(() -> {
            DrScan.Item own = DrScan.cached(ff);
            DrScan.Album a = DrScan.fromCache(DrScan.albumOf(ff));
            DrScan.Item i = own != null ? own : DrScan.fromLog(a, ff);   // 1.0.20-beta.5 (F6): a foobar log fills it too
            String w = why(ff);
            String fmt = DrScan.formatLabel(ff);   // 1.0.20-beta.3-3 (an .m4a is read here, off the screen thread)
            ui.post(() -> {
                if (!key.equals(drFor)) return;
                drFormat = fmt;
                drTrack = i;
                drTrackWhy = w;
                if (drAlbum == null || !drAlbum.running) drAlbum = a;
                pushDr();
            });
        });
    }

    /** 1.0.19-beta.5 (Michael, 2026-12-05): measuring has to pause playback first ("No returns you, and just say we
     *  need to pause it"). beta.6 (Michael: "let's just pause the music!"): for every format, not only DSD, whenever
     *  something is playing and there's anything left to decode (a cached result needs no pause). */
    private File[] needsPause(File f, boolean album, boolean fresh) {
        Track t = last == null ? null : last.track;
        if (t == null || t.state != 3 || f == null) return null;
        // beta.7 (Michael, "agreed with pause rule"): a whole album, or a single DSD track; any other single track
        // takes seconds, and a prompt for that is just annoying
        if (!album && !DrScan.isDsdFile(f.getName()) && !DrScan.isIsoTrack(f)) return null;
        File[] fs = album && DrScan.albumOf(f) != null ? DrScan.tracks(DrScan.albumOf(f)) : new File[]{f};
        for (File x : fs) if (fresh || (DrScan.cached(x) == null && !DrScan.knownUnreadable(x))) return fs;
        return null;
    }

    private void askPause(File[] fs, Runnable measure) {
        boolean dsd = false;
        for (File x : fs) if (DrScan.isDsdFile(x.getName()) || DrScan.isIsoTrack(x)) { dsd = true; break; }
        java.util.List<String> lines = new java.util.ArrayList<>();
        lines.add("Measuring reads every file in full, so playback pauses while it runs. One job at a time is quicker.");
        if (dsd) lines.add("DSD takes longest: Android can't decode it, so EverSignal converts it itself.");
        view.showNotes("Measuring dynamic range", lines, "Pause and measure", () -> { playPause(); measure.run(); }, "Not now");
    }

    @Override public void measureDrTrack() {
        File f = drFile();
        File[] p = needsPause(f, false, false);
        if (p != null) { askPause(p, this::startDrTrack); return; }
        startDrTrack();
    }

    /** 1.0.19-beta.9 (Michael): "Re-measure track", for a lone FLAC or MP3 too: ignore the saved result, decode again. */
    @Override public void remeasureDrTrack() {
        File f = drFile();
        File[] p = needsPause(f, false, true);
        if (p != null) { askPause(p, () -> startDrTrack(true)); return; }
        startDrTrack(true);
    }

    private void startDrTrack() { startDrTrack(false); }

    private void startDrTrack(boolean fresh) {
        File f = drFile();
        if (f == null || !canReadFiles()) return;
        drCancel = false;
        drTrackRunning = true;
        drTrackStartedAt = System.currentTimeMillis();   // 1.0.20-beta.3-3: the running clock
        pushDr();
        final String key = f.getPath();
        drExec.execute(() -> {
            DrScan.Item measured = DrScan.measureTrack(f, () -> drCancel, fresh);
            backupDr();
            DrScan.Album a = DrScan.fromCache(DrScan.albumOf(f));
            DrScan.Item i = measured != null ? measured : DrScan.fromLog(a, f);   // F6: e.g. a DST track foobar could read
            String w = i == null ? why(f) : null;
            ui.post(() -> {
                drTrackRunning = false;
                if (key.equals(drFor)) { drTrack = i; drTrackWhy = w; if (drAlbum == null || !drAlbum.running) drAlbum = a; }
                pushDr();
            });
        });
    }

    @Override public void measureDrAlbum() {
        File f = drFile();
        boolean again = f != null && DrScan.albumOf(f) != null && drAlbum != null && drAlbum.value() != null && DrScan.albumOf(f).getPath().equals(drAlbum.folder);
        File[] p = needsPause(f, true, again);
        if (p != null) { askPause(p, this::startDrAlbum); return; }
        startDrAlbum();
    }

    private void startDrAlbum() {
        File f = drFile();
        if (f == null || !canReadFiles() || DrScan.albumOf(f) == null) return;
        drCancel = false;
        final File dir = DrScan.albumOf(f);
        // 1.0.12.13: a complete album = "Measure again": decode everything afresh (Michael wanted to re-run one)
        final boolean fresh = drAlbum != null && drAlbum.value() != null && dir.getPath().equals(drAlbum.folder);
        if (fresh) drTrack = null;
        drExec.execute(() -> {
            DrScan.measureAlbum(dir, a -> ui.post(() -> {
                if (drAlbum == null || dir.getPath().equals(drAlbum.folder) || !drAlbum.running) {
                    File now = drFile();
                    if (now != null && dir.getPath().equals(DrScan.albumOf(now).getPath())) {
                        drAlbum = a;
                        for (DrScan.Item i : a.items) if (i.name.equals(DrScan.nameOf(now))) drTrack = i;
                    }
                }
                pushDr();
            }), () -> drCancel, fresh);
            backupDr();
            // 1.0.14 (Pierre C.): the album pass may have found the PLAYING file unreadable: say why on its row
            File now = drFile();
            String w = now != null && dir.getPath().equals(DrScan.albumOf(now).getPath()) ? why(now) : null;
            ui.post(() -> { if (now != null && now.getPath().equals(drFor)) { drTrackWhy = w; pushDr(); } });
        });
    }

    @Override public void cancelDr() { drCancel = true; }

    /**
     * 1.0.15-beta.3 (Michael, 2026-11-26): copy the DR results to Download/EverSignal/dr-cache-backup.json after a
     * measure, so an uninstall doesn't lose them. Runs on the DR executor. Overwrites our own copy in place; after a
     * reinstall Android won't let us overwrite the old one, so a "(1)" copy is made and restore picks the newest.
     */
    private void backupDr() {
        if (android.os.Build.VERSION.SDK_INT < 29 || !DrScan.backupDue()) return;
        try {
            String json = DrScan.toJson();
            android.content.ContentResolver cr = getContentResolver();
            String rel = Environment.DIRECTORY_DOWNLOADS + "/EverSignal/";
            Uri u = null;
            try (android.database.Cursor cur = cr.query(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    new String[]{android.provider.MediaStore.MediaColumns._ID},
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ? AND "
                        + android.provider.MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                    new String[]{DrScan.BACKUP_PREFIX + "%.json", rel + "%"}, null)) {
                if (cur != null && cur.moveToFirst())
                    u = android.content.ContentUris.withAppendedId(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cur.getLong(0));
            }
            if (u != null) {
                try (java.io.OutputStream o = cr.openOutputStream(u, "wt")) {
                    if (o == null) throw new java.io.IOException("no stream");
                    o.write(json.getBytes(StandardCharsets.UTF_8));
                }
            } else {
                saveOurs(DrScan.BACKUP_PREFIX + ".json", json, null, "application/json");   // 1.0.20: three tries, never plain Download
            }
            DrScan.backedUp();
        } catch (Exception ignored) { }   // a backup that fails is retried after the next measure
    }

    /** Once File access is on: a fresh install takes its DR results back from the backup in Download. */
    private boolean drRestoreTried;
    private void restoreDrOnce() {
        if (drRestoreTried || !canReadFiles()) return;
        drRestoreTried = true;
        drExec.execute(() -> {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "EverSignal");
            DrScan.restoreIfFresh(dir);
            // 1.0.16-beta.7 (Michael, I2): saved DR logs fill in what the cache doesn't know (also from another Eversolo)
            int imported = DrScan.importLogs(dir, new File("/storage").listFiles(File::isDirectory));
            // 1.0.16-beta.7 (Michael, I1): results that never had a backup get one now, not after the next measure
            if (DrScan.needBackupNow(dir) || imported > 0) backupDr();
            if (imported > 0) ui.post(() -> { drFor = null; followDr(); view.toast(imported + " DR result" + (imported == 1 ? "" : "s") + " taken from saved DR logs", 4000); });
        });
    }

    /** 1.0.20 (Michael: "anything we write should go to the same place"): EverSignal's own folder in Download. */
    static final String OUR_DIR = Environment.DIRECTORY_DOWNLOADS + "/EverSignal";

    /**
     * 1.0.20: the one way EverSignal writes a file: into Download/EverSignal (or sub, a folder inside it). fix11: the
     * A6's storage can lag behind a folder it just made, so the first save of a session failed with ENOENT while the
     * next one worked. So: try, wait, try again, and once more. Returns the folder it landed in; throws the first
     * error if all three failed (the caller decides whether plain Download is an acceptable last resort).
     */
    private String saveOurs(String name, String text, String sub, String mime) throws Exception {
        String rel = sub == null || sub.isEmpty() ? OUR_DIR : OUR_DIR + "/" + sub;
        Exception first = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                if (attempt > 0) Thread.sleep(600L * attempt);
                saveText(name, text, rel, mime);
                return rel;
            } catch (Exception e) { if (first == null) first = e; }
        }
        throw first;
    }

    /** fix11: one MediaStore write into Download/<rel>; on any failure the half-made entry is removed. */
    private void saveText(String name, String text, String rel) throws Exception { saveText(name, text, rel, "text/plain"); }

    /** 1.0.18-beta.3 (B2): is there already a file with this name in that Download subfolder (one this app saved)? */
    private boolean savedAlready(String rel, String name) {
        if (android.os.Build.VERSION.SDK_INT < 29) return false;
        String r = rel.endsWith("/") ? rel : rel + "/";
        String sel = android.provider.MediaStore.MediaColumns.RELATIVE_PATH + "=? AND " + android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=?";
        try (android.database.Cursor c = getContentResolver().query(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                new String[]{android.provider.MediaStore.MediaColumns._ID}, sel, new String[]{r, name}, null)) {
            return c != null && c.moveToFirst();
        } catch (Exception e) {
            return false;   // can't tell: save as before
        }
    }

    private void saveText(String name, String text, String rel, String mime) throws Exception {
        android.content.ContentResolver cr = getContentResolver();
        Uri u = null;
        try {
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, name);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, rel);
            cv.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1);
            u = cr.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (u == null) throw new java.io.IOException("Android gave no file");
            try (java.io.OutputStream o = cr.openOutputStream(u, "w")) {
                if (o == null) throw new java.io.IOException("Android gave no stream");
                o.write(text.getBytes(StandardCharsets.UTF_8));
            }
            android.content.ContentValues done = new android.content.ContentValues();
            done.put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(u, done, null, null);
        } catch (Exception e) {
            if (u != null) { try { cr.delete(u, null, null); } catch (Exception ignored) { } }
            throw e;
        }
    }

    /**
     * 1.0.14 (Pierre C.): the album's DR results as a text log in Download/EverSignal, laid out like foobar's DR Meter
     * log so the two can be compared. Written through MediaStore, so no write permission is asked for; only on a tap.
     */
    @Override public void exportDr() {
        final DrScan.Album a = drAlbum;
        if (a == null || a.items.isEmpty()) return;
        drExec.execute(() -> {
            String name = "DR " + new File(a.folder).getName().replaceAll("[\\\\/:*?\"<>|]", "_") + " "
                + new java.text.SimpleDateFormat("yyyyMMdd-HHmm", java.util.Locale.US).format(new java.util.Date()) + ".txt";
            String text = DrScan.log(a, "EverSignal " + BuildConfig.VERSION_NAME);
            String msg, where = null;
            if (android.os.Build.VERSION.SDK_INT < 29) msg = "Saving needs Android 10 or newer";
            else {
                // fix8: the file stays PENDING until written; a failed try is deleted; the toast says why.
                // fix11: the FIRST save of a session failed with ENOENT on Michael's A6 (twice) while the next one
                // worked: the A6's storage lags behind a just-made entry. So: try, wait, try again, then fall back
                // to plain Download, which always exists.
                // 1.0.20: the shared save (Download/EverSignal, three tries); plain Download only as the last resort
                Exception last = null;
                msg = null;
                try {
                    saveOurs(name, text, null, "text/plain");
                    msg = "Saved: Download › EverSignal › " + name;
                    where = "Files › Storage › Download › EverSignal";
                } catch (Exception e) {
                    last = e;
                    try {
                        saveText(name, text, Environment.DIRECTORY_DOWNLOADS);
                        msg = "Saved: Download › " + name;
                        where = "Files › Storage › Download";
                    } catch (Exception e2) { last = e2; }
                }
                if (msg == null) {
                    String why = last == null || last.getMessage() == null ? "unknown" : last.getMessage();
                    msg = "Couldn't save the DR log: " + (why.length() > 80 ? why.substring(0, 80) + "…" : why);
                }
            }
            final String m = msg, folder = where;
            // 1.0.16-beta.6 (Pierre C.): the 5 s toast was still too short for long album names; a panel stays until tapped
            if (folder != null) ui.post(() -> view.showMessage("DR log saved", "In " + folder + ":", name));
            else ui.post(() -> view.showMessage(m));
        });
    }

    // ---- 1.0.24-beta.4 (F1, Michael 12/23): "Reopen on last screen" also comes back to Album art and Lyrics
    private int restoreView = StartScreen.NO_VIEWER;
    private long restoreFrom;

    private void stopRestore() {
        if (restoreView == StartScreen.NO_VIEWER) return;
        restoreView = StartScreen.NO_VIEWER;
        view.setRestoring(false);
    }

    /** On each poll after a fresh start, until the cover or lyrics are there, a touch, or RESTORE_MS. */
    private void restoreViewer() {
        if (view.viewerOpen() || StartScreen.gaveUp(android.os.SystemClock.elapsedRealtime() - restoreFrom)) { stopRestore(); return; }
        if (last == null || last.track == null) return;
        if (restoreView == StartScreen.LYRICS) loadLyrics(last.playingFrom);   // looked up once per track; opens nothing itself
        if (!StartScreen.ready(restoreView, true, view.dialogOpen(), last.cover != null, view.hasLyrics())) return;
        view.setLyricsOn(restoreView == StartScreen.LYRICS);
        stopRestore();
        loadViewer(last, false);
    }

    /** The viewer follows the music: a track from another album folder reloads its pictures; every track its lyrics. */
    private void followAlbum() {
        followDr();
        countArt();
        if (restoreView != StartScreen.NO_VIEWER) { restoreViewer(); if (restoreView != StartScreen.NO_VIEWER) return; }   // F1
        if (!view.viewerOpen() || last == null) { lyricsFor = null; return; }
        String f = folderOf(last.playingFrom);
        String shown = view.viewerFolder();
        if (f != null && !f.equals(shown)) loadViewer(last, true);
        // 1.0.13.1: embedded art belongs to ONE track. In a folder of tracks from different albums (Václav H.,
        // 2026-11-23) the viewer kept the first track's embedded cover (Hotel California while R.E.M. played),
        // because it only reloaded on a folder change. Folder-only galleries still don't reload, so a real album's
        // slideshow is never interrupted.
        else if (f != null && viewerEmbedded && last.playingFrom != null && !last.playingFrom.equals(viewerTrack))
            loadViewer(last, true);
        loadLyrics(last.playingFrom);
    }

    /** 1.0.12: the playing track's .lrc (Pierre C.), looked up once per track while the full-screen view is open. */
    private String lyricsFor;
    private void loadLyrics(String path) {
        Track t = last == null ? null : last.track;
        String key = (path == null ? "" : path) + "|" + (t == null ? "" : t.key);
        if (key.equals(lyricsFor)) return;
        lyricsFor = key;
        // 1.0.16-beta.7 (Michael, I4): any track with an artist and title can ask LRCLIB, local files and streams alike
        // 1.0.17-beta.5: a local file without an artist tag takes it from the artist folder (Michael's Black Keys)
        final String artist = t == null ? null : LrcLib.artistFor(t.artist, path), title = t == null ? null : t.title;
        boolean canFetch = artist != null && title != null && !title.trim().isEmpty();
        view.setLyricsFetch(canFetch ? ScreenView.FETCH_READY : ScreenView.FETCH_NONE);
        view.setLyricsSavable(false);
        boolean local = canReadFiles() && ArtLoader.isLocal(path);
        if (!local && !canFetch) { view.setLyrics(null); return; }
        lyricsUntimedFile = false;
        artExec.execute(() -> {
            Lrc l = local ? ArtLoader.lyrics(path) : null;            // the .lrc (or, beta.4 L1, the .txt) next to the track wins
            boolean fetched = false, fromFile = l != null;
            // beta.4 (L1): untimed text from the owner's own file can still be swapped for timed lyrics fetched before
            if ((l == null || !l.synced) && canFetch) {
                Lrc cached = LrcLib.cached(getFilesDir(), artist, title);
                if (cached != null && (l == null || cached.synced)) { l = cached; fetched = true; fromFile = false; }
            }
            final Lrc found = l;
            final boolean savable = fetched, untimedFile = fromFile && !l.synced;
            ui.post(() -> {
                if (!key.equals(lyricsFor)) return;
                lyricsUntimedFile = untimedFile;
                view.setLyrics(found);
                view.setLyricsSavable(savable);
                if (savable) checkLyricsSaved(key);   // C2-A
                if (found == null) autoFetchCheck(key);   // LY1: nothing of its own: ask LRCLIB if armed for this album
                else if (autoFetchAlbum != null) autoFetchCheck(null);   // LY1: still follow album changes
            });
        });
    }

    private static String lyricsNamePath(Poller.Snapshot s, Track t) {   // 1.0.24-beta.4 (LR1): both name the file alike
        return LrcExport.namePath(t.ownPlayer, t.service, s.playingFrom, s.fileName, s.queueItem == null ? null : s.queueItem.get("uri"));
    }

    /**
     * 1.0.20-beta.5 (C2-A, Pierre C. 12/12): is the song's lyrics file already in Download/EverSignal/Lyrics? Then SAVE
     * LYRICS reads LYRICS SAVED. Same name and folder saveLyrics() would use; checked off the screen thread.
     */
    private void checkLyricsSaved(String key) {
        Poller.Snapshot s = last;
        Track t = s == null ? null : s.track;
        if (t == null || t.title == null) return;
        final String path = s.playingFrom, artist = LrcLib.artistFor(t.artist, path), title = t.title, album = t.album;
        if (artist == null) return;
        final String named = lyricsNamePath(s, t);
        artExec.execute(() -> {
            String text = LrcLib.cachedText(getFilesDir(), artist, title);
            if (text == null) return;
            String cue = LrcExport.cuePathFor(path);
            if (named == null && LrcExport.nameUnknown(t.ownPlayer, t.service, path)) return;   // 1.0.24-beta.4 (LR1)
            boolean oneFile = LrcExport.oneFileAlbum(named, cue != null && new java.io.File(cue).isFile());
            Lrc parsed = Lrc.parse(text);
            boolean timed = parsed != null && parsed.synced;
            String name = LrcExport.fileName(named, artist, title, oneFile, timed), folder = LrcExport.folder(artist, album);
            boolean saved = savedAlready(Environment.DIRECTORY_DOWNLOADS + "/EverSignal/Lyrics/" + folder, name);
            ui.post(() -> { if (key != null && key.equals(lyricsFor)) view.setLyricsSaved(saved); });
        });
    }

    /** beta.4 (L1): the lyrics on screen are untimed text from a file beside the song (kept if LRCLIB has nothing better). */
    private boolean lyricsUntimedFile;

    /**
     * 1.0.21-beta.3 (LY1, Michael 12/13 + Jos V.): "Auto-fetch this album". Armed from the lyrics screen; while the same
     * album plays and the lyrics screen is up, a track with no lyrics of its own (no .lrc/.txt, nothing fetched before)
     * asks LRCLIB once by itself, as if "Fetch lyrics" were tapped. A new album or a restart switches it off.
     * Own untimed .txt files are never swapped automatically (beta.4 L1 rule: only on a tap).
     */
    private String autoFetchAlbum;

    /** LY1: what "this album" means: the album name plus, for a file, its folder (one ISO = one album folder). */
    static String albumKey(String album, String path) {
        String folder = null;
        if (path != null && !path.startsWith("http")) {
            String p = path.contains("#") ? path.substring(0, path.indexOf('#')) : path;   // SACD ISO track: <iso>#<n>
            int slash = p.lastIndexOf('/');
            folder = slash > 0 ? p.substring(0, slash) : null;
        }
        if ((album == null || album.trim().isEmpty()) && folder == null) return null;
        return (album == null ? "" : album.trim()) + "|" + (folder == null ? "" : folder);
    }

    /**
     * 1.0.21-beta.3 (TG1, Michael 12/13): the playing file's own tags for Detail › Track & file, read once per file off
     * the screen thread. Null = nothing to read (a stream, an input, no File access); TAGS_READING while it reads.
     */
    private String tagsPath;
    private java.util.List<String[]> tagsList;
    @Override public java.util.List<String[]> fileTags(String path, int isoTrack) {
        if (path == null || !canReadFiles() || !ArtLoader.isLocal(path)) return null;
        final String file = path.contains("#") ? path.substring(0, path.indexOf('#')) : path;   // DR's <iso>#<n> form
        final boolean iso = file.toLowerCase(java.util.Locale.US).endsWith(".iso");
        final int track = iso ? isoTrack : -1;
        final String key = file + "#" + track;   // an ISO: one disc file, many tracks
        if (key.equals(tagsPath)) return tagsList == null ? ScreenView.TAGS_READING : tagsList;
        tagsPath = key;
        tagsList = null;
        artExec.execute(() -> {
            java.io.File f = new java.io.File(file);
            // TG1 (Michael's Aerosmith "Rocks" ISO, 12/13): an SACD ISO has no tags; its text is on the disc itself
            java.util.List<String[]> l = iso ? SongTags.isoExtras(f, track) : SongTags.extras(f);
            ui.post(() -> { if (key.equals(tagsPath)) { tagsList = l; view.invalidate(); } });
        });
        return ScreenView.TAGS_READING;
    }

    /**
     * EL1 (Michael 12/15): the rip log for the playing file, from its album folder (EAC .log or the Eversolo ripper's
     * report.txt), read once per file off the screen thread. Null = nothing to show (a stream, an input, no File
     * access, an SACD ISO or DSD file, or no log that belongs to this file); RIP_READING while it reads.
     */
    // Michael 12/15 ("do the per-folder cache"): the album folder is read ONCE; the next track of the same album is
    // matched from memory. A folder change (another album) reads the new folder once. The cache lives until then, so
    // a log copied in while that album plays shows up the next time you come back to it from another folder.
    private String ripDir;
    private RipLog.Folder ripFolder;
    private boolean ripDirDone;
    private String ripPath;
    private RipLog.Match ripMatch;
    @Override public RipLog.Match ripLog(String path) {
        if (path == null || path.contains("#") || !canReadFiles() || !ArtLoader.isLocal(path)) return null;
        String low = path.toLowerCase(java.util.Locale.US);
        if (low.endsWith(".iso") || low.endsWith(".dsf") || low.endsWith(".dff")) return null;
        final java.io.File file = new java.io.File(path);
        final String dir = file.getParent();
        if (dir == null) return null;
        if (dir.equals(ripDir)) {
            if (!ripDirDone) return ScreenView.RIP_READING;
            if (!path.equals(ripPath)) { ripPath = path; ripMatch = ripFolder == null ? null : ripFolder.match(file.getName()); }
            return ripMatch;
        }
        ripDir = dir;
        ripDirDone = false;
        ripFolder = null;
        ripPath = null;
        ripMatch = null;
        artExec.execute(() -> {
            RipLog.Folder f = RipLog.scan(new java.io.File(dir));
            ui.post(() -> { if (dir.equals(ripDir)) { ripFolder = f; ripDirDone = true; view.invalidate(); } });
        });
        return ScreenView.RIP_READING;
    }

    @Override public void toggleAutoFetch() {
        if (autoFetchAlbum != null) { autoFetchAlbum = null; view.setAutoFetch(false); return; }
        Poller.Snapshot s = last;
        Track t = s == null ? null : s.track;
        String key = t == null ? null : albumKey(t.album, s.playingFrom);
        if (key == null) { view.toast("No album to follow for this track", 3000); return; }
        autoFetchAlbum = key;
        view.setAutoFetch(true);
        view.toast("Auto-fetch on for this album", 2500);
        fetchLyrics();   // the first tap also does what "Fetch lyrics" does for this track
    }

    /** LY1: called when a track's own lookup found nothing; keeps the toggle in step with the album. */
    private void autoFetchCheck(String key) {
        if (autoFetchAlbum == null) return;
        Poller.Snapshot s = last;
        Track t = s == null ? null : s.track;
        String album = t == null ? null : albumKey(t.album, s.playingFrom);
        if (album == null || !album.equals(autoFetchAlbum)) { autoFetchAlbum = null; view.setAutoFetch(false); return; }
        if (key != null && key.equals(lyricsFor) && view.lyricsScreenUp()) fetchLyrics();
    }

    /** 1.0.16-beta.7 (Michael, I4): the "Fetch lyrics" tap. Asks LRCLIB once, keeps the answer in app storage. */
    @Override public void fetchLyrics() {
        Poller.Snapshot s = last;
        Track t = s == null ? null : s.track;
        if (t == null || t.title == null) return;
        final String path = s.playingFrom;
        final String key = lyricsFor, artist = LrcLib.artistFor(t.artist, path), title = t.title, album = t.album;
        if (artist == null) return;
        final long dur = t.durationMs;
        final String playerArtist = t.artist;   // as the player gives it: candidates() works out the rest
        final boolean readTags = canReadFiles() && ArtLoader.isLocal(path);
        view.setLyricsFetch(ScreenView.FETCH_BUSY);
        artExec.execute(() -> {
            String text = null;
            boolean failed = false;
            try {
                SongTags tags = readTags ? SongTags.read(new java.io.File(path)) : SongTags.NONE;
                text = LrcLib.fetch(new UpdateCheck.UrlHttp(USER_AGENT), LrcLib.candidates(playerArtist, title, tags, path), album, dur);
            } catch (Exception e) { failed = true; }
            Lrc l = text == null ? null : Lrc.parse(text);
            if (l != null) LrcLib.store(getFilesDir(), artist, title, text);
            final boolean fail = failed;
            ui.post(() -> {
                if (key == null || !key.equals(lyricsFor)) return;   // the track changed meanwhile
                // beta.4 (L1, Pierre C.): the owner's own untimed file stays unless LRCLIB has TIMED lyrics
                if (l != null && lyricsUntimedFile && !l.synced) { view.setLyricsFetch(ScreenView.FETCH_NO_TIMED); return; }
                if (l != null) {
                    lyricsUntimedFile = false;
                    view.setLyrics(l); view.setLyricsSavable(true); view.toast("Lyrics from LRCLIB", 2500);
                    checkLyricsSaved(key);   // C2-A: saved on an earlier visit?
                }
                else view.setLyricsFetch(fail ? ScreenView.FETCH_FAILED
                    : lyricsUntimedFile ? ScreenView.FETCH_NO_TIMED : ScreenView.FETCH_NOT_FOUND);
            });
        });
    }

    /**
     * 1.0.18-beta.2 (Pierre C. asked how to get fetched lyrics into his album folders; Michael 2026-12-02: option A,
     * this track only): the SAVE LYRICS tap copies the fetched lyrics to Download/EverSignal/Lyrics/<Artist - Album>/,
     * named after the song, for the owner to move next to the song. MediaStore, so no write permission; never a music folder.
     */
    // ---- 1.0.20 (Michael 12/09): the More art card hands the playing album to AddMyCoverArt. The extras are a small
    // contract between the two apps: the album folder and the playing file (an SACD ISO's album is the .iso inside
    // the folder). An AddMyCoverArt that doesn't know them yet just opens on its home screen.
    static final String AMCA = "com.malbers.addmycoverart";
    static final String AMCA_ALBUM_DIR = AMCA + ".extra.ALBUM_DIR", AMCA_TRACK_PATH = AMCA + ".extra.TRACK_PATH";

    @Override public boolean coverAppInstalled() {
        try { return getPackageManager().getLaunchIntentForPackage(AMCA) != null; } catch (Exception e) { return false; }
    }

    @Override public void openCoverApp() {
        Intent i;
        try { i = getPackageManager().getLaunchIntentForPackage(AMCA); } catch (Exception e) { i = null; }
        if (i == null) { view.toast("AddMyCoverArt isn't installed"); return; }
        String track = last == null ? null : last.playingFrom;
        // already open in the background? Android would only bring it forward and drop the extras: start it afresh
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (ArtLoader.isLocal(track)) {
            File dir = new File(track).getParentFile();
            if (dir != null) i.putExtra(AMCA_ALBUM_DIR, dir.getPath());
            i.putExtra(AMCA_TRACK_PATH, track);
        }
        try { startActivity(i); } catch (Exception e) { view.toast("Couldn't open AddMyCoverArt"); }
    }

    @Override public void saveLyrics() {
        Poller.Snapshot s = last;
        Track t = s == null ? null : s.track;
        if (t == null || t.title == null) return;
        final String path = s.playingFrom, artist = LrcLib.artistFor(t.artist, path), title = t.title, album = t.album;
        if (artist == null) return;
        final String named = lyricsNamePath(s, t);
        artExec.execute(() -> {
            // 1.0.18-beta.3 (B7) / beta.4 (B8): an SACD ISO or a CUE album is one file for many songs, so name the file
            // after the song there; an ordinary track keeps the song file's name, so it matches when copied beside it
            String cue = LrcExport.cuePathFor(path);
            if (named == null && LrcExport.nameUnknown(t.ownPlayer, t.service, path)) {   // 1.0.24-beta.4 (LR1): never a second name
                ui.post(() -> view.showMessage("Couldn't read this song's file name yet. Try again in a moment."));
                return;
            }
            final boolean oneFile = LrcExport.oneFileAlbum(named, cue != null && new java.io.File(cue).isFile());
            final String songFolder = oneFile ? null : LrcExport.albumFolder(path);
            String text = LrcLib.cachedText(getFilesDir(), artist, title);
            Lrc parsed = text == null ? null : Lrc.parse(text);
            final boolean timed = parsed != null && parsed.synced;   // 1.0.18-beta.4 (B10): untimed → .txt
            String name = LrcExport.fileName(named, artist, title, oneFile, timed), folder = LrcExport.folder(artist, album);
            String where = null, msg = null;
            boolean already = false;
            String sub0 = Environment.DIRECTORY_DOWNLOADS + "/EverSignal/Lyrics/" + folder;
            if (text == null) msg = "No fetched lyrics to save for this track";
            else if (android.os.Build.VERSION.SDK_INT < 29) msg = "Saving needs Android 10 or newer";
            else if (savedAlready(sub0, name)) {   // 1.0.18-beta.3 (B2): a second tap made "<name>.lrc (1)", not a .lrc
                already = true;
                where = "Files › Storage › Download › EverSignal › Lyrics › " + folder;
            } else {
                // 1.0.20: the shared save (Download/EverSignal/Lyrics/<folder>, three tries); plain Download last resort
                // octet-stream: a text/plain type can make Android add ".txt" to the .lrc name
                String mime = timed ? "application/octet-stream" : "text/plain";
                Exception lastErr = null;
                try {
                    saveOurs(name, text, "Lyrics/" + folder, mime);
                    where = "Files › Storage › Download › EverSignal › Lyrics › " + folder;
                } catch (Exception e) {
                    lastErr = e;
                    try {
                        saveText(name, text, Environment.DIRECTORY_DOWNLOADS, mime);
                        where = "Files › Storage › Download";
                    } catch (Exception e2) { lastErr = e2; }
                }
                if (where == null) {
                    String why = lastErr == null || lastErr.getMessage() == null ? "unknown" : lastErr.getMessage();
                    msg = "Couldn't save the lyrics: " + (why.length() > 80 ? why.substring(0, 80) + "…" : why);
                }
            }
            final String w = where, m = msg;
            // 1.0.18-beta.3 (B1, Michael): a dialog with where it went, the file name, and what to do next
            final String next = !timed ? "These lyrics aren't timed, so they're saved as plain text (.txt), not .lrc."
                // 1.0.18 final (Pierre C., 12/04): "One file holds this whole album" read as "this .lrc holds the album"
                : oneFile ? "Lyrics for this song only. The album is one audio file, so the Eversolo can't use a .lrc next to it. Keep it for your PC or foobar."
                : songFolder != null ? "To keep it with your music, copy it into your album folder, next to the song: " + songFolder
                : "Copy it next to the song to keep it with your music.";
            // 1.0.20-beta.5 (C2-A, Pierre C. 12/12): a tap on LYRICS SAVED is only a reminder of where the file is, not
            // the big message again; the first save keeps the full message (12/07: it shows where it went)
            final boolean again = already;
            if (w != null && again) ui.post(() -> { view.setLyricsSaved(true); view.toast("Already saved in " + w, 5000); });
            else if (w != null) ui.post(() -> { view.setLyricsSaved(true); view.showMessage("Lyrics saved", "In " + w + ":", name, next); });
            else ui.post(() -> view.showMessage(m));
        });
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == 12 && hasFilePermission()) setFilesOn(true);   // asked for it just now: they want it on
        view.setFilesAllowed(hasFilePermission(), filesOn());
        if (code != 12) return;
        countedFolder = null;   // recount now that the folder can be read
        boolean open = openAfterGrant;
        openAfterGrant = false;
        if (!canReadFiles()) { if (open) loadViewer(last, false); return; }   // declined: the player's cover only
        if (poller != null) poller.retryCover();               // a cover the player had none for may be in the folder
        if (view.viewerOpen()) loadViewer(last, true);         // granted: fill the viewer
        else if (open) loadViewer(last, false);                // came from a cover tap: open it now
    }

    @Override public void setSlideSecs(int secs) {
        prefs().edit().putInt("slide_s", secs).apply();
        view.setSlideSecs(secs);
    }

    @Override public void allowFiles() { askFiles(); }

    /** 1.0.12-5 (Pierre C.): turn file reads off or back on without uninstalling. */
    @Override public void toggleFiles() {
        setFilesOn(!filesOn());
        view.setFilesAllowed(hasFilePermission(), filesOn());
        countedFolder = null;
        lyricsFor = null;
        countArt();
        if (poller != null) poller.retryCover();               // swap a folder cover for the player's, or back
        if (view.viewerOpen()) { loadViewer(last, true); if (last != null) loadLyrics(last.playingFrom); }
    }

    private void setFilesOn(boolean on) {
        prefs().edit().putBoolean("files_on", on).apply();
        if (poller != null) poller.setFilesOn(on);
    }

    /** 1.0.14: "Beta updates" (off by default). Switching re-checks at once, so the pill reflects the new channel. */
    @Override public void toggleBeta() {
        boolean on = !prefs().getBoolean("beta", false);
        prefs().edit().putBoolean("beta", on).remove("upd_version").remove("upd_url").remove("upd_notes").apply();
        view.setBeta(on);
        showUpdate();
        checkUpdates();
    }

    /** 1.0.19 (Pierre C.): Settings › Large lyrics. On by default (the beta.3 couch size). */
    @Override public void toggleLyricsSize() {
        boolean on = !prefs().getBoolean("lyrics_large", true);
        prefs().edit().putBoolean("lyrics_large", on).apply();
        view.setLyricsLarge(on);
    }

    /** 1.0.23: Settings > Seasonal decoration. Default on; the switch is only shown while HolidayTheme's window is open. */
    @Override public void toggleHoliday() {
        boolean on = !prefs().getBoolean("holiday_deco", true);
        prefs().edit().putBoolean("holiday_deco", on).apply();
        view.setHolidaySwitch(on);
    }

    /** 1.0.24-beta.4 (LS1): Settings > Playback & app > Reopen on last screen. */
    private boolean reopenOn() { return prefs().getBoolean("reopen_last", false); }
    @Override public void toggleReopen() {
        boolean on = !reopenOn();
        prefs().edit().putBoolean("reopen_last", on).apply();
        view.setReopen(on);
    }

    @Override public void toggleFrame() {
        boolean on = !prefs().getBoolean("frame", true);
        prefs().edit().putBoolean("frame", on).apply();
        view.setFrame(on);
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    private android.content.SharedPreferences prefs() { return getSharedPreferences("prefs", MODE_PRIVATE); }

    /** Download/EverSignal/host.txt overrides 127.0.0.1, so the same APK can run on a tablet later. */
    private String host() {
        try {
            File f = new File(new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "EverSignal"), "host.txt");
            if (f.isFile()) {
                String h = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8).trim();
                if (h.matches("[A-Za-z0-9.\\-]{1,64}")) return h;
            }
        } catch (Exception ignored) { }
        return "127.0.0.1";
    }

    // ---------------------------------------------------------------- actions

    @Override public void resetStats() { if (session != null) session.reset(); }

    /** 1.0.10: the same GitHub check as the daily one, on demand. A newer version opens the what's-new offer. */
    @Override public void checkUpdates() {
        view.checkStatus("Checking…", 20000);
        Thread t = new Thread(() -> {
            UpdateCheck.Release r = UpdateCheck.newest(new UpdateCheck.UrlHttp(USER_AGENT), prefs().getBoolean("beta", false));
            ui.post(() -> {
                if (r == null) { view.checkStatus("Couldn't reach GitHub", 1800); return; }
                prefs().edit().putLong("upd_checked", System.currentTimeMillis()).putString("upd_version", r.version)
                    .putString("upd_url", r.url).putString("upd_notes", r.notes).apply();
                showUpdate();
                String v = newerVersion();
                if (v != null) { view.checkStatus(v + " available", 60000); update(); }
                else view.checkStatus("Up to date", 3000);
            });
        }, "update-check-now");
        t.setDaemon(true);
        t.start();
    }

    /** Gear: opens Settings & about; a second tap goes back to where you were (Simple, or the Detail page). */
    private boolean settingsFromSimple;
    @Override public void openSettings() {
        if (view.feedbackOpen()) { view.closeFeedback(); return; }   // 1.0.12-3: the cog first closes Feedback
        if (view.onSettings()) {
            if (settingsFromSimple) { prefs().edit().putBoolean("detail", false).apply(); view.setDetail(false); }
            view.leaveSettings();
            return;
        }
        settingsFromSimple = !prefs().getBoolean("detail", false);
        view.showPage(ScreenView.FEEDBACK_PAGE);
        if (settingsFromSimple) {
            prefs().edit().putBoolean("detail", true).apply();
            view.setDetail(true);
        }
    }

    @Override public void toggleMode() {
        boolean d = !prefs().getBoolean("detail", false);
        prefs().edit().putBoolean("detail", d).apply();
        view.setDetail(d);
    }

    @Override public void playPause() { send(Api.PLAY_PAUSE); }
    @Override public void next() { send(Api.NEXT); }

    /** 1.0.21 (QU1, Michael 12/12): the whole play queue as a list (up to 255), the playing track marked. */
    @Override public void openQueue() {
        commands.execute(() -> {
            try {
                org.json.JSONArray a = new org.json.JSONObject(api.text(Api.queue(0, 255))).optJSONArray("array");
                java.util.List<String[]> rows = new java.util.ArrayList<>();
                int active = -1;
                if (a != null) {
                    Poller.Snapshot ls = last; Track t = ls == null ? null : ls.track;
                    active = t == null ? -1 : Poller.pick(a, t.trackId, t.title, t.artist, true);
                    if (active < 0 && t != null) active = Poller.pick(a, t.trackId, t.title, t.artist, false);
                    for (int i = 0; i < a.length(); i++) {
                        org.json.JSONObject q = a.optJSONObject(i);
                        if (q == null) continue;
                        String title = q.optString("title", "");
                        if (title.isEmpty()) title = q.optString("fileName", "Track " + (i + 1));
                        rows.add(new String[]{q.optString("id", ""), title, queueFormat(q), q.optString("type", ""),
                            Poller.words(q, "artist"), Poller.words(q, "album")});   // QU4
                    }
                }
                final int act = active;
                ui.post(() -> {
                    if (rows.isEmpty()) view.toast("The queue is empty");
                    else view.showQueue(rows, act);
                });
            } catch (Exception e) {
                ui.post(() -> view.toast("Couldn't read the queue from the player"));
            }
        });
    }

    /** "FLAC · 44.1 kHz · 24-bit", same shape as Up Next's format line. */
    static String queueFormat(org.json.JSONObject q) {
        String ext = q.optString("displayExtension", q.optString("extension", ""));
        double sr = q.optDouble("sampleRateNumber", q.optDouble("SampleRate", 0));
        int bits = q.optInt("bits", 0);
        return ext.toUpperCase(java.util.Locale.US) + (sr > 0 ? " · " + Track.rateText(sr, false) : "")
            + (bits > 1 ? " · " + bits + "-bit" : "");
    }

    /**
     * 1.0.21 (QU1): play one queue item. The player's own web control (port 9599) does this with
     * /api/device/playback/queue/play?musicId= (musicId = the queue item's id on 9529, checked 2026-12-12).
     */
    @Override public void playQueueItem(String musicId, String musicType) {
        commands.execute(() -> {
            String err = null;
            try {
                String body = new String(Api.bytes(api.webUrl("api/device/playback/queue/play?musicId="
                    + java.net.URLEncoder.encode(musicId, "UTF-8")
                    // Q-A3 (measured 12/12 on the Gen 2): without musicType the player answers ok and plays nothing
                    + (musicType == null || musicType.isEmpty() ? "" : "&musicType=" + java.net.URLEncoder.encode(musicType, "UTF-8"))), 4000), "UTF-8");
                if (!body.contains("\"ok\":true")) err = body.length() > 120 ? body.substring(0, 120) : body;
            } catch (Exception e) { err = e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage()); }
            final String why = err;
            if (why != null) ui.post(() -> view.toast("The player didn't play it (" + why + ")"));
        });
    }
    @Override public void previous() { send(Api.PREVIOUS); }
    @Override public void seekTo(long ms) { send(Api.seek(ms)); }

    /** "made by @malbers" on the Simple screen: opens the YouTube channel in whatever browser/app handles it. */
    static final String CHANNEL_URL = "https://www.youtube.com/@malbers";

    @Override public void openChannel() {
        KeepOnTopService.suspended = true;   // the browser is wanted; don't pull the app back over it
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(CHANNEL_URL)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            view.toast("youtube.com/@malbers");
        }
    }

    /**
     * changVUDisplay CYCLES the player's screen (menu → song info → VU with info → VU only); one press landed on
     * "song info" on 2026-11-15. So press, then check isVuMode, and press again (max 2 more) until it reports VU.
     */
    @Override public void vu() {
        KeepOnTopService.suspended = true;   // the player's own VU screen is wanted; don't pull back over it
        Poller.Snapshot snap = last;   // 1.0.20-beta.2 (Jos V., A10): name the player actually in use
        view.toast("Opening the " + Track.playerName(snap == null || snap.track == null ? null : snap.track.model) + " VU meter…");
        // 1.0.12: at most two presses, each followed by up to 3 s of waiting for isVuMode (see VuPress: Pierre C.'s
        // player reached VU on press 2 and a third press switched it off again).
        commands.execute(() -> {
            try {
                Thread.sleep(300);
                VuPress vp = new VuPress();
                long until = System.currentTimeMillis() + 8000;
                while (System.currentTimeMillis() < until) {
                    long now = System.currentTimeMillis();
                    Boolean vu = null;
                    if (vp.presses() > 0) {
                        try {
                            vu = Flat.yes(Flat.of(new org.json.JSONObject(api.text(Api.STATE))), "everSoloPlayInfo.isVuMode");
                        } catch (Exception ignored) { }
                    }
                    VuPress.Step step = vp.next(now, vu);
                    if (step == VuPress.Step.DONE) break;
                    if (step == VuPress.Step.PRESS) { api.text(Api.VU); vp.pressed(System.currentTimeMillis()); }
                    Thread.sleep(250);
                }
            } catch (Exception ignored) { }
        });
    }

    /**
     * The Eversolo's EQ app (EQSettingActivity in the player app), where EQ is switched on/off per output.
     * Measured on the A6 2026-11-16 over adb: it is the only EQ/DSP screen the player lets other apps open;
     * the stock player's EQ console (EQGeqConsoleActivity) is not exported. Opening it changes no setting.
     * It reads one extra, "isDSP" (default true = the DSP Config tab); the Functions tab's EQ tile passes false.
     */
    static final String EQ_PKG = "com.zidoo.streamer", EQ_ACTIVITY = "com.zidoo.eq.activity.EQSettingActivity";

    /**
     * 1.0.20-beta.2 (Jos V., A10, form 17): "IllegalArgumentException: pointerIndex out of range" at
     * MotionEvent.nativeGetPointerId, with no EverSignal frame in the stack, so it is thrown inside Android's own touch
     * dispatch (splitting a multi-finger event between views), not in our handlers. Every touch passes through here
     * first, so a malformed event is dropped instead of taking the app down. Only that one exception type is caught.
     */
    @Override public boolean dispatchTouchEvent(android.view.MotionEvent ev) {
        stopRestore();   // F1: they are using the screen, don't open anything over it
        try {
            return super.dispatchTouchEvent(ev);
        } catch (IllegalArgumentException e) {
            if (!TouchGuard.isPointerIndexError(e)) throw e;
            return true;
        }
    }

    @Override public void eq() {
        KeepOnTopService.suspended = true;   // the player's EQ screen is wanted; don't pull back over it
        // 1.0.20-beta.2 (Rich P.): A8 family + A10 on XLR/RCA open the DSP Config tab, where their analog-out processing lives
        Poller.Snapshot s = last;
        boolean dsp = s != null && s.track != null && s.track.dspButton();
        try {
            startActivity(new Intent().setClassName(EQ_PKG, EQ_ACTIVITY).putExtra("isDSP", dsp)   // default true = DSP Config
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            KeepOnTopService.suspended = false;
            view.toast("This player's " + (dsp ? "DSP" : "EQ") + " screen can't be opened from here");
        }
    }

    private void send(String path) {
        commands.execute(() -> { try { api.text(path); } catch (Exception ignored) { } });
    }

    // ---------------------------------------------------------------- stay in front

    private boolean stayOn() { return prefs().getBoolean("stay", false); }
    /** 1.0.12: the Stay in front switch was tapped and sent the user to Android's overlay permission screen. */
    private boolean stayPending;

    private void setStay(boolean on) {
        prefs().edit().putBoolean("stay", on).apply();
        Intent svc = new Intent(this, KeepOnTopService.class);
        if (on) startForegroundService(svc); else stopService(svc);
        view.setStayOn(on);
    }

    @Override public void toggleStay() {
        if (stayOn()) { setStay(false); return; }
        if (!Settings.canDrawOverlays(this)) {
            try {
                // 1.0.12: remember the tap, so coming back with the permission granted switches it on (Michael
                // 2026-11-20: it stayed off after approving, and needed a second tap nobody expects)
                stayPending = true;
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                view.toast("Allow \"Display over other apps\", then come back");
            } catch (Exception e) {
                view.toast("This player has no \"Display over other apps\" setting");
            }
            return;
        }
        setStay(true);
    }
}
