package dev.droptv;

import org.junit.Test;
import java.io.IOException;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class TransferTargetTest {
    private static final String ADDRESS = "192.168.1.56:5555";
    private static final String TV = "Living room TV";

    @Test public void healthySocketDoesNotReconnect() throws Exception {
        TransferTarget target = new TransferTarget(ADDRESS, TV);
        assertEquals(TV, target.prepare(ADDRESS, () -> TV + "\n", ep -> {
            throw new AssertionError("Unexpected reconnect");
        }));
    }

    @Test public void idleDisconnectReopensOnlyOnceBeforeSending() throws Exception {
        TransferTarget target = new TransferTarget(ADDRESS, TV);
        AtomicInteger attempts = new AtomicInteger();
        assertEquals(TV, target.prepare(ADDRESS, () -> { throw new IOException("Idle timeout"); }, ep -> {
            assertEquals(ADDRESS, ep.toString());
            attempts.incrementAndGet();
            return TV;
        }));
        assertEquals(1, attempts.get());
    }

    @Test public void recreatedServiceUsesOriginalDestination() throws Exception {
        TransferTarget target = new TransferTarget(ADDRESS, TV);
        assertEquals(TV, target.prepare("", null, ep -> {
            assertEquals(ADDRESS, ep.toString());
            return TV;
        }));
    }

    @Test public void wrongDeviceOrFailedReconnectCannotProceed() throws Exception {
        TransferTarget target = new TransferTarget(ADDRESS, TV);
        assertThrows(IOException.class, () -> target.prepare("192.168.1.57:5555", null, ep -> TV));
        assertThrows(IOException.class, () -> target.prepare(ADDRESS, null, ep -> "Other TV"));
        assertThrows(IOException.class, () -> target.prepare(ADDRESS, () -> "Other TV", ep -> TV));
        assertThrows(IOException.class, () -> target.prepare("", null, ep -> {
            throw new IOException("Wi-Fi off");
        }));
    }
}
