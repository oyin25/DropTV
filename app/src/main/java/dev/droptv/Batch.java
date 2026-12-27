package dev.droptv;

import java.io.IOException;
import java.util.concurrent.CancellationException;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/** Runs on the single ADB worker. Only item-local errors may advance the queue. */
final class Batch {
    interface Operation {
        void run(int index) throws IOException;
    }

    int completed, failed;

    void run(int count, Operation operation, BooleanSupplier cancelled, BooleanSupplier disconnected,
             BiConsumer<Integer, Exception> report) throws IOException {
        if (count < 1) throw new IOException("Select at least one item.");
        for (int i = 0; i < count; i++) {
            if (cancelled.getAsBoolean()) throw new CancellationException();
            if (disconnected.getAsBoolean()) throw new IOException("TV disconnected.");
            try {
                operation.run(i);
                completed++;
            } catch (IOException | SecurityException | IllegalArgumentException e) {
                if (cancelled.getAsBoolean()) throw new CancellationException();
                failed++;
                report.accept(i, e);
                if (count == 1 || disconnected.getAsBoolean()) throw e;
            }
        }
    }

    String summary(boolean installing) {
        return completed + (installing ? " installed" : " sent to Downloads")
                + (failed == 0 ? "." : ", " + failed + " failed. See Logs.");
    }
}
