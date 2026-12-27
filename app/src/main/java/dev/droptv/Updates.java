package dev.droptv;

import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Installer UI runs only in a visible, idle activity. DownloadManager survives process death. */
final class Updates {
    private static final long HOUR = 3600_000L;
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private final MainActivity screen;
    private final SharedPreferences prefs;
    private final DownloadManager downloads;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean resumed, checking, querying, manual;
    private AlertDialog dialog;
    private File verified;
    private final Runnable tick = this::run;
    private static final int ALLOW = 210;

    Updates(MainActivity activity) {
        screen = activity;
        prefs = preferences(activity);
        downloads = activity.getSystemService(DownloadManager.class);
    }

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("updates", Context.MODE_PRIVATE);
    }

    static String version(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    static void remember(SharedPreferences prefs, Release release) {
        SharedPreferences.Editor edit = prefs.edit().putLong("checked", System.currentTimeMillis());
        if (release == null) edit.remove("tag").remove("sha").remove("bytes");
        else edit.putString("tag", release.tag).putString("sha", release.sha).putLong("bytes", release.bytes);
        edit.apply();
    }

    static Release stored(SharedPreferences prefs, String prefix) {
        try {
            return new Release(prefs.getString(prefix + "tag", ""), prefs.getString(prefix + "sha", ""),
                    prefs.getLong(prefix + "bytes", 0));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    boolean automatic() { return prefs.getBoolean("auto", true); }

    void automatic(boolean enabled) {
        prefs.edit().putBoolean("auto", enabled).apply();
        UpdateJob.schedule(screen, enabled);
        if (enabled) later(1000);
    }

    void resume() {
        resumed = true;
        UpdateJob.schedule(screen, automatic());
        later(800);
    }

    void pause() {
        resumed = false;
        main.removeCallbacks(tick);
    }

    void destroy() {
        pause();
        if (dialog != null) dialog.dismiss();
    }

    private void later(long delay) {
        main.removeCallbacks(tick);
        if (resumed) main.postDelayed(tick, delay);
    }

    private boolean showing() { return dialog != null && dialog.isShowing(); }

    private void run() {
        if (!resumed || checking || querying) return;
        if (showing()) {
            if (prefs.contains("download")) poll(prefs.getLong("download", -1));
            return;
        }
        if (!screen.canPrompt()) {
            later(3000);
            return;
        }
        long id = prefs.getLong("download", -1);
        if (id >= 0) {
            if (verified != null && verified.isFile()) install(id);
            else poll(id);
            return;
        }
        if (!automatic()) return;
        long now = System.currentTimeMillis();
        long elapsed = now - prefs.getLong("checked", 0);
        if (elapsed < 0 || elapsed >= HOUR) {
            check(false);
            return;
        }
        Release release = stored(prefs, "");
        if (release != null && Release.newer(release.tag, version(screen))
                && (!release.tag.equals(prefs.getString("later", "")) || now >= prefs.getLong("until", 0))) {
            offer(release);
        } else later(HOUR - elapsed);
    }

    void checkNow() {
        if (prefs.getLong("download", -1) >= 0) {
            showProgress();
            return;
        }
        check(true);
    }

    private void check(boolean requested) {
        if (requested) {
            manual = true;
            dialog = Dialogs.show(Dialogs.prompt(screen, "Checking for updates…", null)
                    .setNegativeButton(R.string.cancel, (d, w) -> manual = false)
                    .setOnCancelListener(d -> manual = false));
        }
        if (checking) return;
        checking = true;
        String version = version(screen);
        IO.execute(() -> {
            try {
                Release release = Release.latest(version);
                main.post(() -> checked(release, true));
            } catch (Exception unavailable) {
                main.post(() -> checked(null, false));
            }
        });
    }

    private void checked(Release release, boolean success) {
        checking = false;
        if (screen.isDestroyed() || screen.isFinishing()) return;
        boolean requested = manual;
        manual = false;
        if (requested && showing()) dialog.dismiss();
        if (success) remember(prefs, release);
        if (!resumed) return;
        if (requested && release != null) offer(release);
        else if (requested) {
            Dialogs.notice(screen, success ? "You’re up to date" : "Couldn’t check GitHub",
                    success ? "You have DropTV " + version(screen) + "." : "Check your connection and try again.");
            later(HOUR);
        } else later(success ? 250 : HOUR);
    }

    private void snooze(Release release) {
        prefs.edit().putString("later", release.tag)
                .putLong("until", System.currentTimeMillis() + 24 * HOUR).apply();
        later(HOUR);
    }

    private void offer(Release release) {
        screen.getSystemService(NotificationManager.class).cancel(UpdateJob.NOTICE);
        dialog = Dialogs.show(Dialogs.prompt(screen, screen.getString(R.string.update_title, release.tag),
                "Installed version " + version(screen))
                .setMessage("Download the update from GitHub. DropTV will verify it and open Android’s installer. Your settings will stay in place.")
                .setNegativeButton("Later", (d, w) -> snooze(release))
                .setOnCancelListener(d -> snooze(release))
                .setPositiveButton("Update", (d, w) -> {
                    snooze(release);
                    start(release);
                }));
    }

    private void start(Release release) {
        try {
            if (downloads == null) throw new IllegalStateException();
            DownloadManager.Request request = new DownloadManager.Request(release.download())
                    .setTitle("DropTV " + release.tag)
                    .setDescription("Downloading update")
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
                    .setDestinationInExternalFilesDir(screen, null, "update-" + System.currentTimeMillis() + ".apk");
            long id = downloads.enqueue(request);
            prefs.edit().putLong("download", id).putString("dl.tag", release.tag)
                    .putString("dl.sha", release.sha).putLong("dl.bytes", release.bytes).apply();
            showProgress();
        } catch (RuntimeException e) {
            Dialogs.notice(screen, "Couldn’t start the download", "Check that Android Download Manager is enabled.");
        }
    }

    private void showProgress() {
        dialog = Dialogs.show(Dialogs.prompt(screen, "Downloading update…",
                "You can keep using DropTV. Android will ask you before installation.")
                .setNegativeButton(R.string.cancel, (d, w) -> clear(prefs.getLong("download", -1)))
                .setPositiveButton("Hide", (d, w) -> later(200))
                .setOnCancelListener(d -> later(200)));
        poll(prefs.getLong("download", -1));
    }

    private void poll(long id) {
        if (!resumed || querying || id < 0 || prefs.getLong("download", -1) != id) return;
        querying = true;
        Release release = stored(prefs, "dl.");
        IO.execute(() -> {
            try (Cursor cursor = downloads.query(new DownloadManager.Query().setFilterById(id))) {
                if (release == null || cursor == null || !cursor.moveToFirst()) throw new IllegalStateException();
                int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                if (status == DownloadManager.STATUS_FAILED) throw new IllegalStateException();
                if (status != DownloadManager.STATUS_SUCCESSFUL) {
                    main.post(() -> {
                        querying = false;
                        if (resumed && prefs.getLong("download", -1) == id) {
                            later(1500);
                        }
                    });
                    return;
                }
                try (InputStream stream = screen.getContentResolver()
                        .openInputStream(downloads.getUriForDownloadedFile(id))) {
                    File apk = release.verify(screen.getApplicationContext(), stream);
                    main.post(() -> complete(id, apk));
                }
            } catch (Exception e) {
                main.post(() -> complete(id, null));
            }
        });
    }

    private void complete(long id, File apk) {
        querying = false;
        if (screen.isDestroyed() || screen.isFinishing() || prefs.getLong("download", -1) != id) return;
        if (showing()) dialog.dismiss();
        verified = apk;
        if (!resumed) return;
        if (apk == null) {
            clear(id);
            Dialogs.notice(screen, "Update stopped", "Download or verification failed. Nothing was installed. Try again from About.");
        } else later(250);
    }

    private void clear(long id) {
        if (id < 0 || prefs.getLong("download", -1) != id) return;
        prefs.edit().remove("download").remove("dl.tag").remove("dl.sha").remove("dl.bytes").apply();
        verified = null;
        IO.execute(() -> {
            try { downloads.remove(id); } catch (RuntimeException ignored) { }
        });
        later(HOUR);
    }

    private void install(long id) {
        try {
            if (!screen.getPackageManager().canRequestPackageInstalls()) {
                screen.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + screen.getPackageName())), ALLOW);
                return;
            }
            Uri uri = FileProvider.getUriForFile(screen, screen.getPackageName() + ".updates", verified);
            screen.startActivity(new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            clear(id);
        } catch (RuntimeException error) {
            clear(id);
            Dialogs.notice(screen, "Installer unavailable", "Open About to try again on a phone that allows app updates.");
        }
    }

    void onResult(int request) {
        if (request == ALLOW && !screen.getPackageManager().canRequestPackageInstalls()) {
            clear(prefs.getLong("download", -1));
            Dialogs.notice(screen, "Update cancelled", "Allow installs from DropTV to update this phone. You can try again from About.");
        }
    }
}
