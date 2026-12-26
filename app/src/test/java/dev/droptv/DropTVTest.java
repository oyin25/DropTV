package dev.droptv;

import org.junit.Test;
import static org.junit.Assert.*;

public class DropTVTest {
    @Test public void acceptsIpv4AndNormalizesPort() {
        assertEquals("192.168.1.4:5555", new Endpoint("192.168.001.4", "05555").toString());
        assertEquals("10.0.0.9:6020", new Endpoint("10.0.0.9 ", "6020").toString());
    }

    @Test public void rejectsInvalidEndpointBeforeConnecting() {
        for (String ip : new String[]{"", "tv.local", "192.168.3", "1.2.3.4.", "255.255.255.255",
                "192.168.1.256", "127.0.0.1", "0.0.0.0", "192..1.4", "1.2.3.4:5555"}) {
            assertThrows(ip, IllegalArgumentException.class, () -> new Endpoint(ip, "5555"));
        }
        for (String p : new String[]{"-1", "0", "65536", "", "abc", "55555555555555"}) {
            assertThrows(p, IllegalArgumentException.class, () -> new Endpoint("192.168.1.2", p));
        }
    }

    @Test public void logsAreBoundedAndClearable() {
        EventLog log = new EventLog();
        log.add("oldest");
        for (int i = 0; i < 500; i++) log.add("command " + i);
        assertFalse(log.snapshot().contains("oldest"));
        assertTrue(log.snapshot().endsWith("command 499\n"));
        for (int i = 0; i < 100; i++) log.add(new String(new char[6000]).replace('\0', 'a'));
        assertTrue(log.snapshot().length() <= 65536);
        int before = log.version();
        log.clear();
        assertTrue(log.version() > before);
        assertEquals("", log.snapshot());
    }
}
