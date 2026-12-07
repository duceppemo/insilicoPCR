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
 * <p>A search reserves, before anything per read is held, {@link #HEAP_PER_READ} bytes of heap for each read (and
 * {@link #HEAP_PER_READ_AND_OLIGO} more for each oligo of the panel past {@link #OLIGOS_MEASURED}: a read can hold
 * sites of several oligos, each kept until the file is searched) and {@link #HEAP_PER_FASTA_BYTE} for each byte of
 * the FASTA it reads, out of {@link #SHARE} of the heap: it waits
 * while other searches hold that, and one larger than all of it runs alone. Its reservation is given back when its
 * work is done. A search granted its reservation takes the run's threads shared among the searches holding one,
 * within what the others took ({@link Lease#threads}): when the heap lets few run at once, they do not leave threads
 * idle, and together they do not take more than the run's.</p>
 */
final class HeapGate {

    /**
     * Heap held for each read and for each byte of the FASTA of reads searched. Measured as the smallest heap in
     * which one search of a sample's baited reads passed alone, in times its FASTA: 9.5 for reads of 2 x 50 bases,
     * 7.25 for 2 x 75, 6.3 for 2 x 100, 5.6 for 2 x 150, 4.2 for 2 x 250 (merged), about 450 bytes a read and 3.2 a
     * byte; the second bait's search needs less. Rounded up: a third more for reads of 2 x 150 bases, a fifth for
     * 2 x 50. Checked end to end: a sample of 2.5 million baited reads of 50 bases, alone in a heap the size of its
     * reservation (2,147 MB), passed, and ran out of memory in 80% of it; one of 1.8 million reads of 150 bases passed
     * in 80% of it.
     */
    static final int HEAP_PER_READ = 600;
    static final int HEAP_PER_FASTA_BYTE = 4;

    /**
     * The oligos of the panel the figures above were measured with (two assays, one with a probe), and the heap held
     * for each read for each oligo past them. Where several oligos have sites on the same reads (assays of one
     * target), each read holds a site of each: on 1.56 million reads of 100 bases, 5 oligos needed about 0.7 of the
     * reservation above, 40 oligos on the same target 2.7 times it, about 62 bytes a read for each oligo more. A
     * panel's oligos do not all sit on the same reads; how many do is not known before the search: each counts, an
     * upper bound (a large panel's samples run fewer at once).
     */
    static final int OLIGOS_MEASURED = 5;
    static final int HEAP_PER_READ_AND_OLIGO = 64;

    /** The share of the heap the searches of reads may hold at once: the rest is the run's own. */
    static final double SHARE = 0.7;

    private static final long MEGABYTE = 1024L * 1024;

    /** The gate of this program's runs, the heap it was started with. */
    static final HeapGate RUN = new HeapGate(Math.max(1, (int) Math.min(Integer.MAX_VALUE,
            (long) (Runtime.getRuntime().maxMemory() * SHARE / MEGABYTE))));

    private final int megabytes;
    private final Semaphore free;
    private final java.util.concurrent.atomic.AtomicInteger holders = new java.util.concurrent.atomic.AtomicInteger();
    /** The threads the searches holding a reservation took ({@link Lease#threads}); guarded by this gate. */
    private int threadsInUse;

    /** A gate of {@code megabytes} megabytes. */
    HeapGate(int megabytes) {
        this.megabytes = megabytes;
        this.free = new Semaphore(megabytes, true);
    }

    /** A reservation, given back when closed, with the threads its search took. */
    final class Lease implements AutoCloseable {
        private final int wanted;
        private final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean();
        private int threads;

        private Lease(int wanted) {
            this.wanted = wanted;
        }

        /**
         * The threads its search takes, decided once: the run's {@code runThreads} shared among the searches holding
         * a reservation now, within what the others took, and at least {@code share} (its stage's share, when every
         * sample runs at once).
         */
        int threads(int runThreads, int share) {
            synchronized (HeapGate.this) {
                if (threads == 0) {
                    int fair = Math.max(1, runThreads / Math.max(1, holders.get()));
                    threads = Math.max(Math.max(1, share), Math.min(fair, runThreads - threadsInUse));
                    threadsInUse += threads;
                }
                return threads;
            }
        }

        @Override
        public void close() {
            if (closed.compareAndSet(false, true)) {
                synchronized (HeapGate.this) {
                    threadsInUse -= threads;
                }
                holders.decrementAndGet();
                free.release(wanted);
            }
        }
    }

    /**
     * Reserves the heap a search of {@code reads} reads, written as {@code bytes} bytes of FASTA, for {@code oligos}
     * oligos (the sequences searched, a degenerate one's each), needs, waiting for it, all of the gate at most. A run
     * cancelled while it waits ends with a {@link CancellationException}, the thread's interrupt kept.
     */
    Lease reserve(long reads, long bytes, int oligos) {
        return reserveMegabytes(megabytesFor(reads, bytes, oligos));
    }

    /** {@link #reserve(long, long, int)} for a FASTA file. */
    Lease reserve(Path fasta, long reads, int oligos) {
        try {
            return reserve(reads, Files.size(fasta), oligos);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** The megabytes a search of {@code reads} reads in {@code bytes} bytes reserves: at least 1, the gate at most. */
    int megabytesFor(long reads, long bytes, int oligos) {
        long perRead = HEAP_PER_READ + (long) HEAP_PER_READ_AND_OLIGO * Math.max(0, oligos - OLIGOS_MEASURED);
        long wanted = (reads * perRead + bytes * HEAP_PER_FASTA_BYTE + MEGABYTE - 1) / MEGABYTE;
        return (int) Math.clamp(wanted, 1, megabytes);
    }

    Lease reserveMegabytes(int wanted) {
        // Made before the permits are taken: an allocation failing after would keep them for the program's life.
        Lease lease = new Lease(wanted);
        try {
            free.acquire(wanted);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new CancellationException("The run was cancelled while a search waited for memory.");
        }
        holders.incrementAndGet();
        return lease;
    }

    /** The threads the searches holding a reservation took. */
    synchronized int threadsInUse() {
        return threadsInUse;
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
