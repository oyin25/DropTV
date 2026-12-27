package dev.droptv;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CancellationException;
import org.junit.Test;

import static org.junit.Assert.*;

public class BatchTest {
    @Test public void localFailureAdvancesAndCountsOutcomes() throws Exception {
        Batch batch = new Batch();
        List<Integer> order = new ArrayList<>();
        batch.run(3, i -> {
            order.add(i);
            if (i == 1) throw new IOException("Bad package");
        }, () -> false, () -> false, (i, e) -> assertEquals(1, (int) i));
        assertEquals(Arrays.asList(0, 1, 2), order);
        assertEquals("2 installed, 1 failed. See Logs.", batch.summary(true));
        assertEquals("2 sent to Downloads, 1 failed. See Logs.", batch.summary(false));
    }

    @Test public void cancelStopsBeforeNextItem() {
        Batch batch = new Batch();
        assertThrows(CancellationException.class, () -> batch.run(3, i -> assertEquals(0, i),
                () -> batch.completed > 0, () -> false, (i, e) -> fail()));
        assertEquals(1, batch.completed);
        assertEquals(0, batch.failed);
    }

    @Test public void connectionLossStopsQueue() {
        Batch batch = new Batch();
        boolean[] lost = {false};
        assertThrows(IOException.class, () -> batch.run(3, i -> {
            assertEquals(0, i);
            lost[0] = true;
            throw new IOException("Disconnected");
        }, () -> false, () -> lost[0], (i, e) -> {}));
        assertEquals(1, batch.failed);
        assertEquals(0, batch.completed);
    }
}
