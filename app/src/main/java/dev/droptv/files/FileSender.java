package dev.droptv.files;

import dev.droptv.install.Installer;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.LongConsumer;

/** Streams a caller-owned document into the TV's shared Downloads folder. */
public final class FileSender {
    // The remote shell resolves this alias on the TV. Environment refers to the phone.
    @SuppressWarnings("SdCardPath")
    private static final String DIRECTORY = "/sdcard/Download";

    private FileSender() {}

    /** A negative size indicates that the document provider supplied no length. */
    public static String send(Installer.Device device, InputStream stream, String displayName,
                              long knownSize, LongConsumer onTotalBytesSent) throws IOException {
        String name = safeName(displayName);
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = name.substring(base.length());

        String ready = device.shell("mkdir -p " + DIRECTORY + " && echo OK").trim();
        if (!ready.equals("OK")) {
            throw new IOException("Cannot open Downloads on the TV. " + ready);
        }

        String temp = DIRECTORY + "/.droptv-" + UUID.randomUUID() + ".part";
        try {
            device.push(stream, temp, onTotalBytesSent);
            String result = device.shell(publish(temp, knownSize, base, extension)).trim();
            if (result.equals("INCOMPLETE")) {
                throw new IOException("The file size on the TV differs from the original.");
            }
            if (!result.matches("OK [0-9]{1,3}")) {
                throw new IOException("Could not save the file in Downloads. " + result);
            }
            int number = Integer.parseInt(result.substring(3));
            return number == 0 ? name : base + " (" + number + ")" + extension;
        } catch (IOException | RuntimeException failure) {
            try {
                device.shell("rm -f " + temp);
            } catch (IOException | RuntimeException cleanup) {
                if (failure != cleanup) failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    // Find a free name on the TV in one round trip. mv -n can succeed without moving
    // anything if a competing writer wins the race, so check both paths afterwards.
    private static String publish(String temp, long size, String base, String extension) {
        String check = size < 0 ? "" :
                "[ \"$(stat -c %s " + temp + ")\" = " + size + " ] || { echo INCOMPLETE; exit 1; }; ";
        return "cd " + DIRECTORY + " || exit 1; " + check
                + "base=" + quote(base) + "; ext=" + quote(extension) + "; n=0; f=\"$base$ext\"; "
                + "while [ -e \"$f\" ] || [ -L \"$f\" ]; do "
                + "[ $n -lt 999 ] || { echo 'Too many copies.'; exit 1; }; "
                + "n=$((n+1)); f=\"$base ($n)$ext\"; done; "
                + "mv -n " + temp + " \"./$f\" && [ ! -e " + temp + " ] "
                + "&& [ -f \"./$f\" ] && echo \"OK $n\"";
    }

    private static String quote(String text) {
        return "'" + text.replace("'", "'\\''") + "'";
    }

    static String safeName(String raw) {
        // SAF display names are untrusted, and shared storage restricts FAT characters.
        String name = raw == null ? "" : raw.replaceAll("[\\p{Cc}\\p{Cs}\"*/:<>?\\\\|]", "_")
                .replaceAll("[\\u202A-\\u202E\\u2066-\\u2069]", "");
        int start = 0;
        int stop = name.length();
        while (start < stop && ". ".indexOf(name.charAt(start)) >= 0) start++;
        while (stop > start && ". ".indexOf(name.charAt(stop - 1)) >= 0) stop--;
        if (start == stop) return "file";
        name = name.substring(start, stop);

        // Reserve six bytes for " (999)" and avoid splitting a UTF-8 code point.
        int limit = 255 - 6;
        byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= limit) return name;
        int dot = name.lastIndexOf('.');
        String suffix = dot > 0 && name.length() - dot <= 16 ? name.substring(dot) : "";
        int end = limit - suffix.getBytes(StandardCharsets.UTF_8).length;
        while ((bytes[end] & 0xc0) == 0x80) end--;
        return new String(bytes, 0, end, StandardCharsets.UTF_8) + suffix;
    }
}
