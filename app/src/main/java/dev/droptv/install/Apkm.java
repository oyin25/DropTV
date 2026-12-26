package dev.droptv.install;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Selects splits from a standard APKMirror ZIP without extracting files. */
final class Apkm {
    private static final long MAX_BYTES = 8L * 1024 * 1024 * 1024;
    private static final int MAX_APKS = 512;
    private static final Set<String> ABIS = new HashSet<>(Arrays.asList(
            "arm64_v8a", "armeabi_v7a", "armeabi", "x86", "x86_64", "mips", "mips64", "riscv64"));
    private static final Pattern CONFIG = Pattern.compile("^(?:split_)?(.*\\.)?config\\.([^.]+)\\.apk$");
    private static final Pattern DENSITY = Pattern.compile("(?i)(?:physical|override) density:\\s*(\\d{2,4})");

    private Apkm() {}

    static List<ZipEntry> select(ZipFile archive, Installer.Device device) throws IOException {
        ZipEntry base = null;
        List<ZipEntry> parts = new ArrayList<>();
        Map<String, Map<String, ZipEntry>> architectures = new LinkedHashMap<>();
        Map<String, Map<Integer, ZipEntry>> densities = new LinkedHashMap<>();
        Set<String> names = new HashSet<>();
        long remaining = MAX_BYTES;
        Enumeration<? extends ZipEntry> entries = archive.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String path = entry.getName();
            String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
            if (entry.isDirectory() || !name.endsWith(".apk")) continue;
            if (path.startsWith("/") || path.indexOf('\\') >= 0 || ("/" + path).contains("/../")) {
                throw new IOException("Invalid path in this APKM.");
            }
            if (!names.add(name)) throw new IOException("Duplicate APK in this bundle.");
            if (names.size() > MAX_APKS || entry.getSize() > remaining) {
                throw new IOException("APKM exceeds the limit of 512 APKs or 8 GiB unpacked.");
            }
            if (entry.getSize() <= 0 || entry.getCrc() == -1) {
                throw new IOException("Invalid or empty APKM part.");
            }
            remaining -= entry.getSize();
            if (name.equals("base.apk")) {
                base = entry;
                continue;
            }
            Matcher config = CONFIG.matcher(name);
            if (config.matches()) {
                String feature = config.group(1) == null ? "" : config.group(1);
                String variant = config.group(2).replace('-', '_');
                if (ABIS.contains(variant)) {
                    group(architectures, feature, variant, entry);
                    continue;
                }
                int density = densityDpi(variant);
                if (density != 0) {
                    group(densities, feature, density, entry);
                    continue;
                }
            }
            // Retain feature modules, languages and unrecognized configurations.
            parts.add(entry);
        }
        if (base == null) throw new IOException("This APKM has no base.apk.");
        parts.add(0, base);
        if (!architectures.isEmpty()) addArchitecture(device, architectures, parts);
        if (!densities.isEmpty()) addDensities(device, densities, parts);
        return parts;
    }

    private static <T> void group(Map<String, Map<T, ZipEntry>> groups, String feature, T variant,
                                  ZipEntry entry) throws IOException {
        Map<T, ZipEntry> group = groups.computeIfAbsent(feature, k -> new LinkedHashMap<>());
        if (group.put(variant, entry) != null) throw new IOException("Duplicate APKM configuration.");
    }

    private static void addArchitecture(Installer.Device device,
                                        Map<String, Map<String, ZipEntry>> groups,
                                        List<ZipEntry> parts) throws IOException {
        String supported = device.shell("getprop ro.product.cpu.abilist").trim();
        if (supported.isEmpty()) supported = device.shell("getprop ro.product.cpu.abi").trim();
        if (supported.isEmpty()) throw new IOException("Couldn't determine the TV's CPU type.");
        // All modules in the same app must target a common ABI.
        for (String abi : supported.split(",")) {
            String key = abi.trim().replace('-', '_');
            boolean compatible = true;
            for (Map<String, ZipEntry> group : groups.values()) {
                if (!group.containsKey(key)) compatible = false;
            }
            if (compatible) {
                for (Map<String, ZipEntry> group : groups.values()) parts.add(group.get(key));
                return;
            }
        }
        throw new IOException("This APKM doesn't match the TV's CPU (" + supported + ").");
    }

    private static void addDensities(Installer.Device device, Map<String, Map<Integer, ZipEntry>> groups,
                                     List<ZipEntry> parts) throws IOException {
        Matcher matcher = DENSITY.matcher(device.shell("wm density"));
        int target = 0;
        // wm reports the override after the physical density, when set.
        while (matcher.find()) target = Integer.parseInt(matcher.group(1));
        if (target == 0) {
            String property = device.shell("getprop ro.sf.lcd_density").trim();
            if (property.matches("[0-9]{2,4}")) target = Integer.parseInt(property);
        }
        for (Map<Integer, ZipEntry> group : groups.values()) {
            if (target == 0) {
                // Android can choose resources at runtime if the TV doesn't report DPI.
                parts.addAll(group.values());
                continue;
            }
            int closest = 0;
            for (int dpi : group.keySet()) {
                int diff = Math.abs(target - dpi);
                int best = Math.abs(target - closest);
                if (closest == 0 || diff < best || (diff == best && dpi > closest)) closest = dpi;
            }
            parts.add(group.get(closest));
        }
    }

    private static int densityDpi(String qualifier) {
        switch (qualifier) {
            case "ldpi": return 120;
            case "mdpi": return 160;
            case "tvdpi": return 213;
            case "hdpi": return 240;
            case "xhdpi": return 320;
            case "xxhdpi": return 480;
            case "xxxhdpi": return 640;
            default:
                return qualifier.matches("[0-9]{2,4}dpi") ?
                        Integer.parseInt(qualifier.substring(0, qualifier.length() - 3)) : 0;
        }
    }
}
