package dev.droptv;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class PhoneApps {
    final String id, title;

    private PhoneApps(String id, String title) {
        this.id = id;
        this.title = title;
    }

    static List<PhoneApps> available(Context context) {
        PackageManager pm = context.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<PhoneApps> apps = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo activity : pm.queryIntentActivities(launcher, 0)) {
            ApplicationInfo app = activity.activityInfo.applicationInfo;
            if (!app.enabled || context.getPackageName().equals(app.packageName)
                    || !seen.add(app.packageName)) continue;
            String label = app.loadLabel(pm).toString().replaceAll("[\\p{Cntrl}\\p{Cf}]", " ").trim();
            if (label.length() > 80) label = label.substring(0, 80) + "…";
            apps.add(new PhoneApps(app.packageName, label + "\n" + app.packageName));
        }
        apps.sort((a, b) -> a.title.compareToIgnoreCase(b.title));
        return apps;
    }

    // Resolve paths at execution time. Never accept a caller-supplied filesystem path.
    static List<File> packages(PackageManager pm, String id) throws IOException {
        try {
            ApplicationInfo info = pm.getApplicationInfo(id, 0);
            if (info.sourceDir == null) throw new IOException("Base APK unavailable.");
            List<File> apks = new ArrayList<>();
            apks.add(new File(info.sourceDir));
            if (info.splitSourceDirs != null) {
                for (String split : info.splitSourceDirs) apks.add(new File(split));
            }
            return apks;
        } catch (PackageManager.NameNotFoundException e) {
            throw new IOException("App is no longer installed on this phone.", e);
        }
    }
}
