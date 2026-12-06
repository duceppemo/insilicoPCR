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
        assertEquals(1, gate.megabytesFor(0, 0, 5), "at least a megabyte");
        assertEquals(5, gate.megabytesFor(1024 * 1024 / 600, 1024 * 1024, 5), "600 bytes a read, 4 a byte of FASTA");
        assertEquals(5, gate.megabytesFor(1024 * 1024 / 600, 1024 * 1024, 1), "fewer oligos: no less");
        // 64 bytes a read more for each oligo past 5: 1 million reads, 40 oligos, 2,840 bytes a read.
        assertEquals((int) Math.ceil(1_000_000 * 2840.0 / (1024 * 1024)), new HeapGate(100_000)
                .megabytesFor(1_000_000, 0, 40));
        assertEquals(100, gate.megabytesFor(1L << 30, 1L << 40, 5), "the whole gate at most");

        Path reads = Files.write(dir.resolve("reads.fasta"), new byte[5 * 1024 * 1024]);
        try (HeapGate.Lease lease = gate.reserve(reads, 0, 5)) {
            assertEquals(80, gate.available());
            assertEquals(16, lease.threads(16, 1), "alone, all the threads");
            assertEquals(16, lease.threads(16, 1), "decided once");
            try (HeapGate.Lease second = gate.reserveMegabytes(10)) {
                // Two searches now: half each, but the first holds them all: the second takes its stage's share.
                assertEquals(1, second.threads(16, 1));
                assertEquals(17, gate.threadsInUse());
            }
            assertEquals(16, gate.threadsInUse());
            lease.close(); // closing twice gives it back once
        }
        assertEquals(100, gate.available());
        assertEquals(0, gate.threadsInUse());
        // Staggered searches together stay within the run's threads (and their shares).
        try (HeapGate.Lease a = gate.reserveMegabytes(1); HeapGate.Lease b = gate.reserveMegabytes(1)) {
            assertEquals(8, a.threads(16, 1));
            assertEquals(8, b.threads(16, 1));
            try (HeapGate.Lease c = gate.reserveMegabytes(1)) {
                assertEquals(1, c.threads(16, 1));
            }
        }
        try (HeapGate.Lease alone = gate.reserveMegabytes(1)) {
            assertEquals(1, alone.threads(1, 1), "-t 1");
        }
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
        // 30 GB by default (Java's, at most about 32 GB), of 503: double it.
        String text = String.join("\n", RunFailure.outOfHeapLines(30 * gib, 503 * gib, false, null));
        assertTrue(text.startsWith("Error: insilicoPCR ran out of memory: its heap holds at most 30 GB, of the"
                + " computer's 503 GB (by default, Java gives a program a quarter of the computer's memory, at most"
                + " about 32 GB)."), text);
        assertTrue(text.contains("JDK_JAVA_OPTIONS=-Xmx60g run-insilicoPCR.sh") && text.contains("$env:JDK_JAVA_OPTIONS"),
                text);
        // 200 GB given, of 503: no more than 60% of the computer's memory (BBTools' programs need theirs).
        text = String.join("\n", RunFailure.outOfHeapLines(200 * gib, 503 * gib, true, null));
        assertTrue(text.contains("-Xmx309043m") && !text.contains("by default"), text);
        // Already about all the computer can give beside BBTools: fewer samples, or a larger computer.
        text = String.join("\n", RunFailure.outOfHeapLines(300 * gib, 503 * gib, true, null));
        assertTrue(text.contains("about as much as this computer can give") && !text.contains("-Xmx"), text);
        // Small heaps: a decimal, and the suggestion in megabytes rather than said to be at the limit.
        text = String.join("\n", RunFailure.outOfHeapLines(512L * 1024 * 1024, 2 * gib, false, null));
        assertTrue(text.contains("at most 0.5 GB, of the computer's 2.0 GB") && text.contains("-Xmx1228m"), text);
        assertTrue(RunFailure.outOfHeapLines(1536L * 1024 * 1024, 8 * gib, true, null).getFirst()
                .contains("at most 1.5 GB, of the computer's 8.0 GB."));
        // _JAVA_OPTIONS decides the heap whatever JDK_JAVA_OPTIONS says: unset it.
        text = String.join("\n", RunFailure.outOfHeapLines(4 * gib, 64 * gib, true, "-Xmx4g"));
        assertTrue(text.contains("_JAVA_OPTIONS is set (-Xmx4g)") && text.contains("Unset it"), text);
    }
}
