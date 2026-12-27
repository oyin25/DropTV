package dev.droptv;

import java.io.IOException;

/** Preflight only. Never replay a push, install-write or commit. */
final class TransferTarget {
    interface Probe { String model() throws IOException; }
    interface Reconnect { String connect(Endpoint target) throws Exception; }

    final Endpoint endpoint;
    private final String expected;

    TransferTarget(String address, String model) throws IOException {
        if (address == null || model == null || model.isEmpty() || address.indexOf(':') < 0) {
            throw new IOException("Connect to your TV before sending.");
        }
        int split = address.indexOf(':');
        endpoint = new Endpoint(address.substring(0, split), address.substring(split + 1));
        expected = model;
    }

    static String name(String value) {
        String name = value.trim();
        return name.isEmpty() || name.length() > 80 ? "Android TV" : name;
    }

    String prepare(String currentAddress, Probe probe, Reconnect reconnect) throws Exception {
        if (!currentAddress.isEmpty() && !currentAddress.equals(endpoint.toString())) {
            throw new IOException("The connected TV changed. Nothing was sent.");
        }
        String actual = null;
        if (probe != null && !currentAddress.isEmpty()) {
            try {
                actual = name(probe.model());
            } catch (IOException stale) {
                // TCP can look open locally after a TV closes an idle connection.
            }
        }
        if (actual == null) actual = reconnect.connect(endpoint);
        if (!expected.equals(actual)) {
            throw new IOException("The TV model changed. Check the address. Nothing was sent.");
        }
        return actual;
    }
}
