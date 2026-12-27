package dev.droptv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

/** Android may defer periodic checks. Never open UI or download an APK from a job. */
public final class UpdateJob extends JobService {
    static final int NOTICE = 82;
    private static final String CHANNEL = "app_updates";
    private static final int JOB = 810;
    private JobParameters active;

    static void schedule(Context context, boolean enabled) {
        JobScheduler jobs = context.getSystemService(JobScheduler.class);
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        try {
            if (!enabled || !notifications.areNotificationsEnabled()) {
                jobs.cancel(JOB);
                notifications.cancel(NOTICE);
                return;
            }
            if (jobs.getPendingJob(JOB) == null) {
                jobs.schedule(new JobInfo.Builder(JOB, new ComponentName(context, UpdateJob.class))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPeriodic(6 * 3600_000L).build());
            }
        } catch (IllegalStateException | SecurityException ignored) {
            // The foreground checker still works with background scheduling restricted.
        }
    }

    @Override public boolean onStartJob(JobParameters params) {
        SharedPreferences prefs = Updates.preferences(this);
        if (!prefs.getBoolean("auto", true) || prefs.contains("download")) return false;
        active = params;
        new Thread(() -> {
            Release result = null;
            boolean fetched = false;
            try {
                result = Release.latest(Updates.version(this));
                fetched = true;
            } catch (Exception ignored) { }
            Release release = result;
            boolean success = fetched;
            new Handler(Looper.getMainLooper()).post(() -> {
                if (active != params) return;
                active = null;
                try {
                    if (success && prefs.getBoolean("auto", true) && !prefs.contains("download")) {
                        Updates.remember(prefs, release);
                        if (release != null && !(release.tag.equals(prefs.getString("later", ""))
                                && System.currentTimeMillis() < prefs.getLong("until", 0))) {
                            notifyUser(release);
                        }
                    }
                } finally {
                    jobFinished(params, false);
                }
            });
        }, "droptv-releases").start();
        return true;
    }

    private void notifyUser(Release release) {
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel(CHANNEL,
                "DropTV updates", NotificationManager.IMPORTANCE_DEFAULT));
        PendingIntent open = PendingIntent.getActivity(this, NOTICE,
                new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        try {
            manager.notify(NOTICE, new Notification.Builder(this, CHANNEL)
                    .setSmallIcon(R.drawable.ic_tv).setContentTitle(getString(R.string.update_title, release.tag))
                    .setContentText("Open DropTV to review the update.").setContentIntent(open)
                    .setAutoCancel(true).setOnlyAlertOnce(true).build());
        } catch (SecurityException ignored) {
            // Notification permission may have been revoked during the check.
        }
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (active == params) active = null;
        return false;
    }
}
