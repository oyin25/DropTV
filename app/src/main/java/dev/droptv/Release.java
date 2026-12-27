package dev.droptv;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.os.Build;
import android.net.Uri;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Never accept an arbitrary download URL from the release notes. */
final class Release {
    static final String REPO = "tanishdt/DropTV";
    static final long MAX = 128L * 1024 * 1024;
    final String tag, sha;
    final long bytes;

    Release(String tag, String sha, long bytes) {
        if (!tag.matches("v[0-9]{1,8}([.][0-9]{1,8}){2}") || !sha.matches("[a-f0-9]{64}")
                || bytes <= 0 || bytes > MAX) throw new IllegalArgumentException("Invalid update");
        this.tag = tag;
        this.sha = sha;
        this.bytes = bytes;
    }

    Uri download() {
        return Uri.parse("https://github.com/" + REPO + "/releases/download/"
                + tag + "/DropTV-" + tag + ".apk");
    }

    static boolean newer(String tag, String installed) {
        if (!tag.matches("v[0-9]{1,8}([.][0-9]{1,8}){2}")
                || !installed.matches("[0-9]{1,8}([.][0-9]{1,8}){2}")) return false;
        String[] remote = tag.substring(1).split("[.]");
        String[] current = installed.split("[.]");
        for (int i = 0; i < 3; i++) {
            int diff = Integer.parseInt(remote[i]) - Integer.parseInt(current[i]);
            if (diff != 0) return diff > 0;
        }
        return false;
    }

    static Release parse(JSONObject release, String installed) throws JSONException {
        String tag = release.getString("tag_name");
        if (release.optBoolean("draft") || release.optBoolean("prerelease") || !newer(tag, installed)) {
            return null;
        }
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (("DropTV-" + tag + ".apk").equals(asset.optString("name"))
                    && "uploaded".equals(asset.optString("state"))) {
                String digest = asset.optString("digest");
                if (!digest.startsWith("sha256:")) throw new JSONException("Missing checksum");
                return new Release(tag, digest.substring(7), asset.getLong("size"));
            }
        }
        return null;
    }

    static Release latest(String installed) throws Exception {
        URL url = new URL("https://api.github.com/repos/" + REPO + "/releases/latest");
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(6000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "DropTV/" + installed);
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
                return parse(new JSONObject(body.toString("UTF-8")), installed);
            }
        } finally {
            connection.disconnect();
        }
    }

    // The installer only gets the verified internal copy, never the download location.
    File verify(Context context, InputStream in) throws Exception {
        File dir = new File(context.getCacheDir(), "updates");
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No update cache");
        File apk = new File(dir, "DropTV.apk");
        boolean passed = false;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            long size = 0;
            try (FileOutputStream out = new FileOutputStream(apk)) {
                byte[] buffer = new byte[65536];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if ((size += n) > bytes) throw new IOException("Oversized APK");
                    digest.update(buffer, 0, n);
                    out.write(buffer, 0, n);
                }
            }
            StringBuilder actual = new StringBuilder(64);
            for (byte b : digest.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (size != bytes || !sha.contentEquals(actual)) throw new IOException("Checksum mismatch");
            verifyPackage(context, apk);
            passed = true;
            return apk;
        } finally {
            if (!passed) apk.delete();
        }
    }

    @SuppressWarnings("deprecation")
    private void verifyPackage(Context context, File apk) throws Exception {
        PackageManager pm = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28 ? PackageManager.GET_SIGNING_CERTIFICATES
                : PackageManager.GET_SIGNATURES;
        PackageInfo current = pm.getPackageInfo(context.getPackageName(), flags);
        PackageInfo candidate = pm.getPackageArchiveInfo(apk.getPath(), flags);
        if (candidate == null || !current.packageName.equals(candidate.packageName)
                || !tag.equals("v" + candidate.versionName) || !newer(tag, current.versionName)
                || (Build.VERSION.SDK_INT >= 28 ? candidate.getLongVersionCode() <= current.getLongVersionCode()
                : candidate.versionCode <= current.versionCode)
                || !sameSigner(signers(current), signers(candidate))) {
            throw new IOException("This APK cannot update the installed app.");
        }
    }

    static boolean sameSigner(Signature[] current, Signature[] candidate) {
        return current != null && candidate != null && current.length == 1 && candidate.length == 1
                && current[0] != null && current[0].equals(candidate[0]);
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signers(PackageInfo pkg) {
        if (Build.VERSION.SDK_INT < 28) return pkg.signatures;
        return pkg.signingInfo == null ? null : pkg.signingInfo.getApkContentsSigners();
    }
}
