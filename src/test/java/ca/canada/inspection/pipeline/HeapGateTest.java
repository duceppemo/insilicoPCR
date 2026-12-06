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
        assertEquals(1, gate.megabytesFor(0), "at least a megabyte");
        assertEquals(8, gate.megabytesFor(1024 * 1024), "8 bytes of heap a byte of FASTA");
        assertEquals(100, gate.megabytesFor(1L << 40), "the whole gate at most");

        Path reads = Files.write(dir.resolve("reads.fasta"), new byte[5 * 1024 * 1024]);
        try (HeapGate.Lease lease = gate.reserve(reads)) {
            assertEquals(60, gate.available());
            lease.close(); // closing twice gives it back once
        }
        assertEquals(100, gate.available());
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
        assertTrue(RunFailure.ranOutOfHeap(new PipelineException("Read-level amplicon search failed", heap)));
        assertFalse(RunFailure.ranOutOfHeap(new OutOfMemoryError("unable to create native thread")));
        assertFalse(RunFailure.ranOutOfHeap(new PipelineException("other")));
        java.util.List<String> lines = RunFailure.outOfHeapLines(30L * 1024 * 1024 * 1024);
        assertTrue(lines.getFirst().contains("its heap holds at most 30 GB"), lines.getFirst());
        assertTrue(String.join("\n", lines).contains("JDK_JAVA_OPTIONS=-Xmx60g"), String.join("\n", lines));
    }
}
