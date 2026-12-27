package dev.droptv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Only contacts GitHub when requested from Help. Android handles installation. */
final class Updates {
    private static final String REPO = "tanishdt/DropTV";

    static void check(Activity activity) {
        AlertDialog checking = new AlertDialog.Builder(activity).setMessage("Checking GitHub…")
                .setNegativeButton(R.string.cancel, null).show();
        new Thread(() -> {
            try {
                String current = activity.getPackageManager()
                        .getPackageInfo(activity.getPackageName(), 0).versionName;
                String tag = available(latest(), current);
                activity.runOnUiThread(() -> {
                    if (!checking.isShowing() || activity.isDestroyed() || activity.isFinishing()) return;
                    checking.dismiss();
                    AlertDialog.Builder result = new AlertDialog.Builder(activity);
                    if (tag == null) {
                        result.setMessage("No newer release found. You have DropTV " + current + ".")
                                .setPositiveButton(android.R.string.ok, null).show();
                    } else {
                        result.setTitle("DropTV " + tag + " is available")
                                .setMessage("Download the APK from GitHub and open it to update DropTV.")
                                .setNegativeButton("Later", null)
                                .setPositiveButton("View update", (d, w) -> open(activity, tag)).show();
                    }
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!checking.isShowing() || activity.isDestroyed() || activity.isFinishing()) return;
                    checking.dismiss();
                    Toast.makeText(activity, "Couldn’t check GitHub. Try again later.",
                            Toast.LENGTH_LONG).show();
                });
            }
        }, "droptv-update").start();
    }

    private static void open(Activity activity, String tag) {
        Uri uri = Uri.parse("https://github.com/" + REPO + "/releases/tag/" + tag);
        try {
            activity.startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(activity, "No browser available.", Toast.LENGTH_SHORT).show();
        }
    }

    static String available(JSONObject release, String current) throws JSONException {
        String tag = release.getString("tag_name");
        if (release.optBoolean("draft") || release.optBoolean("prerelease")
                || !tag.matches("v[0-9]{1,8}([.][0-9]{1,8}){2}")) return null;
        String[] remote = tag.substring(1).split("[.]");
        String[] installed = current.split("[.]");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.parseInt(remote[i]) - Integer.parseInt(installed[i]);
            if (diff < 0) return null;
            if (diff == 0) continue;
            JSONArray assets = release.getJSONArray("assets");
            for (int j = 0; j < assets.length(); j++) {
                JSONObject asset = assets.getJSONObject(j);
                if (("DropTV-" + tag + ".apk").equals(asset.optString("name"))
                        && "uploaded".equals(asset.optString("state"))) return tag;
            }
            return null;
        }
        return null;
    }

    private static JSONObject latest() throws IOException, JSONException {
        URL url = new URL("https://api.github.com/repos/" + REPO + "/releases/latest");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "DropTV");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Release unavailable");
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (body.size() + n > 256 * 1024) throw new IOException("Response too large");
                    body.write(buffer, 0, n);
                }
                return new JSONObject(body.toString("UTF-8"));
            }
        } finally {
            connection.disconnect();
        }
    }
}
