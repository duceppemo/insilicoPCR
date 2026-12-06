package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HeapGateTest {

    @Test
    void aSearchReservesHeapForItsReadsAndOneLargerThanTheGateRunsAlone(@TempDir Path dir) throws IOException {
        HeapGate gate = new HeapGate(100);
        assertEquals(1, gate.megabytesFor(0, 0), "at least a megabyte");
        assertEquals(5, gate.megabytesFor(1024 * 1024 / 600, 1024 * 1024), "600 bytes a read, 4 a byte of FASTA");
        assertEquals(100, gate.megabytesFor(1L << 30, 1L << 40), "the whole gate at most");

        Path reads = Files.write(dir.resolve("reads.fasta"), new byte[5 * 1024 * 1024]);
        try (HeapGate.Lease lease = gate.reserve(reads, 0)) {
            assertEquals(80, gate.available());
            assertEquals(16, gate.threadsEach(16), "alone, all the threads");
            try (HeapGate.Lease second = gate.reserveMegabytes(10)) {
                assertEquals(8, gate.threadsEach(16), "two searches, half each");
                assertEquals(1, gate.threadsEach(1));
            }
            lease.close(); // closing twice gives it back once
        }
        assertEquals(100, gate.available());
        assertEquals(16, gate.threadsEach(16));
    }

    @Test
    void aSearchWaitsWhileOthersHoldTheHeapAndACancelledOneStops() throws Exception {
        HeapGate gate = new HeapGate(10);
        HeapGate.Lease first = gate.reserveMegabytes(8);
        CountDownLatch started = new CountDownLatch(1);
        AtomicBoolean ran = new AtomicBoolean();
        Thread second = Thread.ofPlatform().start(() -> {
            started.countDown();
            try (HeapGate.Lease lease = gate.reserveMegabytes(5)) {
                ran.set(true);
            }
        });
        assertTrue(started.await(5, TimeUnit.SECONDS));
        second.join(300);
        assertFalse(ran.get(), "8 of 10 held: 5 more wait");
        first.close();
        second.join(5_000);
        assertTrue(ran.get());
        assertEquals(10, gate.available());

        // A run cancelled while a search waits: the search ends, the interrupt kept.
        HeapGate.Lease all = gate.reserveMegabytes(10);
        java.util.concurrent.atomic.AtomicReference<Throwable> ended = new java.util.concurrent.atomic.AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();
        Thread waiting = Thread.ofPlatform().start(() -> {
            try {
                gate.reserveMegabytes(1);
            } catch (RuntimeException e) {
                ended.set(e);
                interrupted.set(Thread.currentThread().isInterrupted());
            }
        });
        Thread.sleep(200);
        waiting.interrupt();
        waiting.join(5_000);
        assertTrue(ended.get() instanceof java.util.concurrent.CancellationException, String.valueOf(ended.get()));
        assertTrue(interrupted.get());
        all.close();
        assertEquals(10, gate.available());
    }

    @Test
    void theProgramsGateIsAShareOfItsHeap() {
        long heapMegabytes = Runtime.getRuntime().maxMemory() / (1024 * 1024);
        assertEquals((int) (heapMegabytes * HeapGate.SHARE), HeapGate.RUN.megabytes(), 1);
    }

    @Test
    void theUsersJavaOptionsAreNotPassedOnToTheProgramsItStarts() {
        ProcessBuilder builder = new ProcessBuilder("java", "-version");
        builder.environment().put("JDK_JAVA_OPTIONS", "-Xmx160g");
        builder.environment().put("KEPT", "yes");
        ExternalProgram.withoutUsersJavaOptions(builder);
        assertFalse(builder.environment().containsKey("JDK_JAVA_OPTIONS"));
        assertEquals("yes", builder.environment().get("KEPT"));
    }

    @Test
    void outOfHeapIsSaidWithHowToGiveTheProgramMore() {
        OutOfMemoryError heap = new OutOfMemoryError("Java heap space");
        assertTrue(RunFailure.ranOutOfHeap(heap));
        assertTrue(RunFailure.ranOutOfHeap(new PipelineException("Read-level amplicon search failed",
                new IllegalStateException(heap))));
        assertTrue(RunFailure.ranOutOfHeap(new OutOfMemoryError("GC overhead limit exceeded")));
        assertFalse(RunFailure.ranOutOfHeap(new OutOfMemoryError("unable to create native thread")));
        assertFalse(RunFailure.ranOutOfHeap(new OutOfMemoryError("Requested array size exceeds VM limit")),
                "an array too long for any heap");
        assertFalse(RunFailure.ranOutOfHeap(new PipelineException("other")));
        assertTrue(RunFailure.causedByError(new IllegalStateException(heap)));
        assertTrue(RunFailure.causedByError(new IllegalStateException(new StackOverflowError())));
        assertFalse(RunFailure.causedByError(new PipelineException("x", new java.io.IOException("y"))));

        long gib = 1024L * 1024 * 1024;
        // 30 GB by default, of 503: double it.
        String text = String.join("\n", RunFailure.outOfHeapLines(30 * gib, 503 * gib, false));
        assertTrue(text.startsWith("Error: insilicoPCR ran out of memory: its heap holds at most 30 GB, of the"
                + " computer's 503 GB (by default"), text);
        assertTrue(text.contains("JDK_JAVA_OPTIONS=-Xmx60g run-insilicoPCR.sh") && text.contains("$env:JDK_JAVA_OPTIONS"),
                text);
        // 300 GB given, of 503: no more than three quarters of the computer's memory.
        text = String.join("\n", RunFailure.outOfHeapLines(300 * gib, 503 * gib, true));
        assertTrue(text.contains("-Xmx377g") && !text.contains("by default"), text);
        // Already about all the computer can give: fewer samples, or a larger computer.
        text = String.join("\n", RunFailure.outOfHeapLines(380 * gib, 503 * gib, true));
        assertTrue(text.contains("about as much as this computer can give") && !text.contains("-Xmx"), text);
        // Small heaps with a decimal.
        assertTrue(RunFailure.outOfHeapLines(1536L * 1024 * 1024, 8 * gib, true).getFirst()
                .contains("at most 1.5 GB, of the computer's 8.0 GB."));
    }
}
