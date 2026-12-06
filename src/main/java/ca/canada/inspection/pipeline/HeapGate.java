package ca.canada.inspection.pipeline;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Semaphore;

/**
 * The program's own heap, shared by the searches of reads that run at once (#184). Since 3.0 the primer sites are
 * searched in this program, not in a blastn of its own: a search of a sample's reads, and the calls made from its
 * sites, hold memory in proportion to the reads (each read's ID, sites and length), and several samples are searched
 * at once. Counted against the memory budget of BBTools' programs, as blastn was, dozens of large samples were
 * searched at once in a heap of 30 GB, which ran out.
 *
 * <p>A search reserves, before it starts, {@link #HEAP_PER_FASTA_BYTE} bytes of heap for each byte of the FASTA it
 * reads, out of {@link #SHARE} of the heap: it waits while other searches hold that, and one larger than all of it
 * runs alone. Its reservation is given back when its work is done.</p>
 */
final class HeapGate {

    /**
     * Heap held for each byte of the FASTA of reads searched: 5.8 to 6.3, measured on simulated read sets of 0.5 and
     * 2 million reads of 150 bases, each baited (1,054 to 1,079 and 2,563 to 2,668 MB at the most after a collection,
     * for FASTA files of 85 and 341 MB), rounded up: the most held between two collections is higher.
     */
    static final int HEAP_PER_FASTA_BYTE = 8;

    /** The share of the heap the searches of reads may hold at once: the rest is the run's own. */
    static final double SHARE = 0.7;

    private static final long MEGABYTE = 1024L * 1024;

    /** The gate of this program's runs, the heap it was started with. */
    static final HeapGate RUN = new HeapGate(Math.max(1, (int) Math.min(Integer.MAX_VALUE,
            (long) (Runtime.getRuntime().maxMemory() * SHARE / MEGABYTE))));

    private final int megabytes;
    private final Semaphore free;

    /** A gate of {@code megabytes} megabytes. */
    HeapGate(int megabytes) {
        this.megabytes = megabytes;
        this.free = new Semaphore(megabytes, true);
    }

    /** A reservation, given back when closed. */
    interface Lease extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Reserves the heap a search of {@code fasta} needs, waiting for it, all of the gate at most. A run cancelled
     * while it waits ends with a {@link CancellationException}, the thread's interrupt kept.
     */
    Lease reserve(Path fasta) {
        long bytes;
        try {
            bytes = Files.size(fasta);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return reserveMegabytes(megabytesFor(bytes));
    }

    /** The megabytes a search of a FASTA file of {@code bytes} bytes reserves: at least 1, the whole gate at most. */
    int megabytesFor(long bytes) {
        long wanted = (bytes * HEAP_PER_FASTA_BYTE + MEGABYTE - 1) / MEGABYTE;
        return (int) Math.clamp(wanted, 1, megabytes);
    }

    Lease reserveMegabytes(int wanted) {
        try {
            free.acquire(wanted);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("The run was cancelled while a search waited for memory.");
        }
        boolean[] closed = {false};
        return () -> {
            synchronized (closed) {
                if (!closed[0]) {
                    closed[0] = true;
                    free.release(wanted);
                }
            }
        };
    }

    /** Megabytes not reserved now. */
    int available() {
        return free.availablePermits();
    }

    /** The gate's size, in megabytes. */
    int megabytes() {
        return megabytes;
    }
}
