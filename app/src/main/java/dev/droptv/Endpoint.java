package dev.droptv;

/** A single user-entered numeric address. Never try to resolve a host name. */
final class Endpoint {
    final String ip;
    final int port;

    Endpoint(String address, String portText) {
        String[] parts = address.trim().split("\\.", -1);
        String error = "Enter the TV’s IP address, like 192.168.1.50.";
        if (parts.length != 4) throw new IllegalArgumentException(error);
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("[0-9]{1,3}")) throw new IllegalArgumentException(error);
            int value = Integer.parseInt(parts[i]);
            if (value > 255 || (i == 0 && (value == 0 || value == 127 || value >= 224))) {
                throw new IllegalArgumentException(error);
            }
            parts[i] = Integer.toString(value);
        }
        ip = String.join(".", parts);
        String p = portText.trim();
        port = p.matches("[0-9]{1,5}") ? Integer.parseInt(p) : -1;
        if (port < 1 || port > 65535) {
            throw new IllegalArgumentException("Enter a port between 1 and 65535.");
        }
    }

    @Override public String toString() {
        return ip + ":" + port;
    }
}
