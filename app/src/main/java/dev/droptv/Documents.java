package dev.droptv;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import dev.droptv.install.Installer;

final class Documents {
    final String name;
    final long size;
    private final Uri uri;
    private final ContentResolver resolver;

    Documents(ContentResolver resolver, Uri uri) throws IOException {
        if (uri == null || !ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
            throw new IOException("Choose a file from the Android file picker.");
        }
        this.resolver = resolver;
        this.uri = uri;
        String display = null;
        long length = -1;
        try (Cursor cursor = resolver.query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int n = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int s = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (n >= 0) display = cursor.getString(n);
                if (s >= 0 && !cursor.isNull(s)) length = cursor.getLong(s);
            }
        }
        name = display == null || display.trim().isEmpty() ? "file" : display;
        size = length;
    }

    InputStream open() throws IOException {
        InputStream input = resolver.openInputStream(uri);
        if (input == null) throw new IOException("The selected file could not be opened.");
        return input;
    }

    // SAF may return a non-seekable pipe. Keep one private, temporary seekable
    // copy for ZipFile, without unpacking the split APKs to the phone's storage.
    void install(File cache, Installer.Device device, Installer.Progress progress) throws IOException {
        String lower = name.toLowerCase(Locale.ROOT);
        boolean bundle = lower.endsWith(".apkm");
        if (!bundle && !lower.endsWith(".apk")) throw new IOException("Choose an APK or APKM file.");
        File local = new File(cache, "install.tmp");
        try {
            // Do not evict other applications' caches to prepare an installation.
            @SuppressWarnings("UsableSpace")
            long available = cache.getUsableSpace() - 16 * 1024 * 1024L;
            String spaceError = "Free up space on this phone to prepare the app.";
            if (size > available) throw new IOException(spaceError);
            try (InputStream in = open(); FileOutputStream out = new FileOutputStream(local)) {
                byte[] buffer = new byte[128 * 1024];
                long copied = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    copied += n;
                    if (copied > available) throw new IOException(spaceError);
                    out.write(buffer, 0, n);
                    progress.update("Preparing app", copied, size);
                }
                if (size >= 0 && size != copied) throw new IOException("The selected file is incomplete.");
            }
            Installer.install(local, bundle, device, progress);
        } finally {
            local.delete();
        }
    }
}
