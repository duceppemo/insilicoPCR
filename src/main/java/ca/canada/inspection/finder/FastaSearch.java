package ca.canada.inspection.finder;

import ca.canada.inspection.util.FastaScanner;
import ca.canada.inspection.util.SequenceFileUtils;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Semaphore;
import java.util.function.Predicate;

/**
 * Searches the sequences of a FASTA file for the oligos of a {@link SiteFinder}: contigs, reads and extended reads
 * alike. The file is read once, as every reader of the program reads it ({@link FastaScanner}: a position here is
 * the one the reports give), and long sequences are searched in chunks on several threads. The sites come back in
 * the file's order, then by place, whatever the threads: the same file gives the same list.
 */
public final class FastaSearch {

    /** Bases searched by one task: small enough for the chromosome of a bacterium to occupy every thread. */
    static final int CHUNK = 200_000;

    /** A site and the sequence it is on, by its ID. */
    public record Found(String sequence, Candidate site) {
    }

    private FastaSearch() {
    }

    /**
     * The sites of {@code finder}'s oligos in {@code fasta}.
     *
     * @param circles the sequences searched as circles, by ID, each with its length as a circle (a sequence's first
     *                bases; the rest repeats its start)
     * @param threads how many threads search
     */
    public static List<Found> search(Path fasta, Map<String, Integer> circles, SiteFinder finder, int threads)
            throws IOException {
        return search(fasta, circles, finder, threads, finder::scan);
    }

    /**
     * {@link #search}, with the scans made by {@code newScan} (a test makes one that fails). A task that fails,
     * with an exception or an {@link Error} such as {@code OutOfMemoryError}, ends the search with that failure
     * once the reader sees it: at the latest after reading one more sequence, before searching it. The reader does
     * not wait for a permit a failed task would never give back (#185).
     */
    static List<Found> search(Path fasta, Map<String, Integer> circles, SiteFinder finder, int threads,
                              java.util.function.Function<SiteFinder.Nearest, SiteFinder.Scan> newScan)
            throws IOException {
        List<String> ids = new ArrayList<>();
        // Each sequence's length when it is a circle, 0 when it is not.
        List<Integer> circleLengths = new ArrayList<>();
        List<List<Future<List<Candidate>>>> pending = new ArrayList<>();
        ConcurrentLinkedQueue<SiteFinder.Scan> idle = new ConcurrentLinkedQueue<>();
        List<SiteFinder.Scan> scans = java.util.Collections.synchronizedList(new ArrayList<>());
        // The scans of this file share which places are worth keeping as their oligo's nearest to a site.
        SiteFinder.Nearest nearest = finder.nearest();
        ExecutorService pool = Executors.newFixedThreadPool(Math.max(1, threads), task -> {
            Thread thread = new Thread(task, "site-search");
            thread.setDaemon(true);
            return thread;
        });
        // No more sequences in memory than the threads can search: the reader waits for them.
        Semaphore inFlight = new Semaphore(Math.max(1, threads) * 4);
        // The first failure of a task, which the reader stops on.
        java.util.concurrent.atomic.AtomicReference<Throwable> failed = new java.util.concurrent.atomic.AtomicReference<>();
        try {
            try (FastaScanner scanner = new FastaScanner(List.of(fasta))) {
                String header = scanner.nextHeader(null);
                Bases bases = new Bases();
                while (header != null) {
                    String id = SequenceFileUtils.fastaId(header);
                    bases.clear();
                    header = scanner.nextHeader(bases::add);
                    int number = ids.size();
                    ids.add(id);
                    List<Future<List<Candidate>>> tasks = new ArrayList<>();
                    pending.add(tasks);
                    Integer circle = circles.get(id);
                    boolean circular = circle != null && circle > 0;
                    int length = circular && circle <= bases.length ? circle : bases.length;
                    circleLengths.add(circular ? length : 0);
                    if (length == 0) {
                        continue;
                    }
                    stopOn(failed.get());
                    byte[] sequence = bases.copy(length);
                    // The oligos looked for between the sites of others (probes) come once those are known: in the
                    // task of a sequence searched in one piece, in a task after the others for a longer one.
                    boolean whole = length <= CHUNK;
                    for (int from = 0; from < length; from += CHUNK) {
                        int start = from;
                        int end = Math.min(length, from + CHUNK);
                        acquire(inFlight, failed);
                        tasks.add(pool.submit(() -> {
                            SiteFinder.Scan scan = null;
                            try {
                                scan = idle.poll();
                                if (scan == null) {
                                    scan = newScan.apply(nearest);
                                    scans.add(scan);
                                }
                                List<Candidate> sites = new ArrayList<>();
                                scan.scan(sequence, length, circular, number, start, end, sites::add);
                                if (whole && finder.hasInner()) {
                                    List<Candidate> between = new ArrayList<>();
                                    scan.between(sequence, length, circular, number, sites, between::add);
                                    sites.addAll(between);
                                }
                                return sites;
                            } catch (Throwable failure) {
                                failed.compareAndSet(null, failure);
                                throw failure;
                            } finally {
                                // The permit first: giving the scan back allocates, and may fail too.
                                inFlight.release();
                                giveBack(idle, scan, failed);
                            }
                        }));
                    }
                    if (!whole && finder.hasInner()) {
                        // The pool takes its tasks in the order they were given: when this one starts, the pieces
                        // of its sequence are done or being searched by other threads, and it waits for no task
                        // still in the queue.
                        List<Future<List<Candidate>>> pieces = List.copyOf(tasks);
                        acquire(inFlight, failed);
                        tasks.add(pool.submit(() -> {
                            SiteFinder.Scan scan = null;
                            try {
                                List<Candidate> sites = new ArrayList<>();
                                for (Future<List<Candidate>> piece : pieces) {
                                    sites.addAll(result(piece));
                                }
                                scan = idle.poll();
                                if (scan == null) {
                                    scan = newScan.apply(nearest);
                                    scans.add(scan);
                                }
                                List<Candidate> between = new ArrayList<>();
                                scan.between(sequence, length, circular, number, sites, between::add);
                                return between;
                            } catch (Throwable failure) {
                                failed.compareAndSet(null, failure);
                                throw failure;
                            } finally {
                                inFlight.release();
                                giveBack(idle, scan, failed);
                            }
                        }));
                    }
                }
            }
            List<List<Candidate>> bySequence = new ArrayList<>();
            for (List<Future<List<Candidate>>> tasks : pending) {
                List<Candidate> sites = new ArrayList<>();
                for (Future<List<Candidate>> task : tasks) {
                    sites.addAll(result(task));
                }
                bySequence.add(sites);
            }
            // Each oligo's best sites below what the rules can accept, from every thread: the same ones, whatever
            // the threads met first.
            // (For an anchored oligo, the places where its last bases pair and the others are kept apart.)
            // Likewise the places most like each oligo. The place most like a probe in each stretch searched for
            // it is kept whatever their number: one stretch, one place.
            List<List<SiteFinder.NearMiss>> nearMisses = new ArrayList<>();
            for (int o = 0; o < 3 * finder.oligos().size(); o++) {
                nearMisses.add(new ArrayList<>());
            }
            List<SiteFinder.NearMiss> regions = new ArrayList<>();
            synchronized (scans) {
                for (SiteFinder.Scan scan : scans) {
                    for (SiteFinder.NearMiss miss : scan.nearMisses()) {
                        if (miss.kept() == SiteFinder.Kept.REGION) {
                            regions.add(miss);
                        } else {
                            nearMisses.get(3 * miss.site().oligo() + (miss.kept() == SiteFinder.Kept.ALIKE ? 2
                                    : miss.endPairs() ? 0 : 1)).add(miss);
                        }
                    }
                }
            }
            for (List<SiteFinder.NearMiss> ofOligo : nearMisses) {
                ofOligo.stream().distinct().sorted(SiteFinder.WORST_FIRST.reversed()).limit(SiteFinder.NEAR_MISSES)
                        .forEach(miss -> bySequence.get(miss.sequence()).add(miss.site()));
            }
            regions.stream().distinct().forEach(miss -> bySequence.get(miss.sequence()).add(miss.site()));
            List<Found> found = new ArrayList<>();
            int[] lengths = finder.oligos().stream().mapToInt(oligo -> oligo.sequence().length()).toArray();
            for (int number = 0; number < bySequence.size(); number++) {
                String id = ids.get(number);
                for (Candidate site : distinctRanked(bySequence.get(number), lengths, circleLengths.get(number),
                        finder::standing)) {
                    found.add(new Found(id, site));
                }
            }
            return found;
        } finally {
            pool.shutdownNow();
        }
    }

    private static List<Candidate> result(Future<List<Candidate>> task) throws IOException {
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while searching for primer sites", e);
        } catch (ExecutionException e) {
            stopOn(e.getCause());
            throw new IllegalStateException(e);
        }
    }

    /**
     * A permit to have one more piece in memory, waiting for one while no task has failed: a failed task's
     * failure is thrown instead.
     */
    private static void acquire(Semaphore inFlight, java.util.concurrent.atomic.AtomicReference<Throwable> failed)
            throws IOException {
        try {
            while (!inFlight.tryAcquire(100, java.util.concurrent.TimeUnit.MILLISECONDS)) {
                stopOn(failed.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while searching for primer sites", e);
        }
        stopOn(failed.get());
    }

    /**
     * Gives {@code scan} back for the next task, when there is one. Giving it back allocates: a failure here is the
     * task's, recorded for the reader as any other.
     */
    private static void giveBack(ConcurrentLinkedQueue<SiteFinder.Scan> idle, SiteFinder.Scan scan,
                                 java.util.concurrent.atomic.AtomicReference<Throwable> failed) {
        if (scan == null) {
            return;
        }
        try {
            idle.add(scan);
        } catch (Throwable failure) {
            failed.compareAndSet(null, failure);
            throw failure;
        }
    }

    /** Throws {@code failure} as it is, an exception or an {@link Error}; nothing when it is {@code null}. */
    private static void stopOn(Throwable failure) throws IOException {
        switch (failure) {
            case null -> { }
            case RuntimeException exception -> throw exception;
            case Error error -> throw error;
            case IOException exception -> throw exception;
            default -> throw new IllegalStateException(failure);
        }
    }

    /**
     * The sites in order, each once.
     *
     * <ul>
     *   <li>A site proposed by two of its words is one site; of two alignments of an oligo that end on the same
     *   base under its 3' end, the one with more matches is kept (then fewer indels).</li>
     *   <li>Of the alignments of one oligo, on one strand, that share half the oligo's length or more of the
     *   sequence, the best is the site, and any as good as it is a site too (a tandem repeat holds an oligo at
     *   every unit). One with more differences is the same site read in another register: where an oligo ends in
     *   {@code TATATA}, or its last bases come twice a few bases apart, the oligo shifted along its own site
     *   aligns again, and since the Tm is that of the bases under the alignment, most of them the site's own, it
     *   would be accepted as a second site, and give a second product a few bases longer or shorter.</li>
     *   <li>An alignment the rules accept is never given up for one they reject: the fewest differences do not
     *   always go with the highest Tm (a short GC-rich stretch of a long oligo melts above an alignment of the
     *   whole with more matches spread out), and the reading of a place that the rules accept is its site. So of
     *   two that end on the same base, or share half the oligo's length, an accepted one stays and a rejected one
     *   goes; the rules above choose between two accepted ones, and between two rejected ones.</li>
     *   <li>An alignment gives way only to one that stays: they are gone through from the fewest differences, so
     *   that every alignment the rules accept either stays or shares half the oligo's length with one that does,
     *   which the rules accept too.</li>
     * </ul>
     *
     * @param oligoLengths each oligo's length, by its number
     * @param circle       the sequence's length when it is a circle, 0 when it is not
     * @param accepted     whether the rules accept a site; asked only of sites that have another reading
     */
    static List<Candidate> distinct(List<Candidate> sites, int[] oligoLengths, int circle, Predicate<Candidate> accepted) {
        return distinctRanked(sites, oligoLengths, circle, site -> accepted.test(site) ? 2 : 0);
    }

    /**
     * As {@link #distinct(List, int[], int, Predicate)}, with what the rules say of a site as a rank
     * ({@link SiteFinder#standing}: 2 accepted, 1 accepted as a flagged site, 0 rejected): of two readings, one of a
     * higher rank is never given up for one of a lower rank. A reading that passes the 3' rule is a place's site
     * before a flagged reading of it with fewer differences (since 3.1; the flag line only adds products).
     */
    static List<Candidate> distinctRanked(List<Candidate> sites, int[] oligoLengths, int circle,
                                          java.util.function.ToIntFunction<Candidate> standing) {
        List<Candidate> sorted = new ArrayList<>(sites);
        sorted.sort(Comparator.comparingInt(Candidate::oligo).thenComparing(Candidate::plus)
                .thenComparingLong(FastaSearch::threePrime)
                .thenComparing(Comparator.comparingInt(Candidate::matches).reversed()).thenComparingInt(Candidate::gaps)
                .thenComparing(SiteFinder.ORDER));
        // What the rules say of a site, asked once.
        Map<Candidate, Integer> known = new HashMap<>();
        java.util.function.ToIntFunction<Candidate> rank = site -> known.computeIfAbsent(site, standing::applyAsInt);
        List<Candidate> once = new ArrayList<>();
        Candidate last = null;
        for (Candidate site : sorted) {
            if (last == null || last.oligo() != site.oligo() || last.plus() != site.plus()
                    || threePrime(last) != threePrime(site)) {
                once.add(site);
                last = site;
            } else if (!site.equals(last) && rank.applyAsInt(site) > rank.applyAsInt(last)) {
                // Another alignment that ends on the same base: the first is kept, unless the rules rank this one
                // higher (only this one is accepted, or only this one passes the 3' rule).
                once.set(once.size() - 1, site);
                last = site;
            }
        }
        // By oligo and strand, then by place: the alignments that share bases are near each other.
        once.sort(Comparator.comparingInt(Candidate::oligo).thenComparing(Candidate::plus).thenComparingLong(Candidate::start));
        // From the fewest differences: an alignment gives way only to one that stays. One the rules accept, coming
        // after a rejected one that stayed, takes its place.
        Integer[] order = new Integer[once.size()];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingInt((Integer i) -> differences(once.get(i), oligoLengths[once.get(i).oligo()]))
                .thenComparing(once::get, SiteFinder.ORDER));
        boolean[] stays = new boolean[once.size()];
        for (int i : order) {
            Candidate site = once.get(i);
            int length = oligoLengths[site.oligo()];
            // Its neighbours in the order of places, as far as they can share bases with it; on a circle, a site
            // near the origin also shares bases with those at the other end of that order.
            boolean atOrigin = circle > 0 && (site.start() <= 2L * length || site.end() > circle - 2L * length);
            int first = i;
            while (first > 0 && sameOligo(once.get(first - 1), site)
                    && (atOrigin || once.get(first - 1).start() + 2L * length >= site.start())) {
                first--;
            }
            int end = i;
            while (end + 1 < once.size() && sameOligo(once.get(end + 1), site)
                    && (atOrigin || once.get(end + 1).start() <= site.end())) {
                end++;
            }
            boolean best = true;
            for (int j = first; j <= end && best; j++) {
                best = !(stays[j] && better(once.get(j), site, length, circle, rank));
            }
            if (!best) {
                continue;
            }
            stays[i] = true;
            for (int j = first; j <= end; j++) {
                if (j != i && stays[j] && better(site, once.get(j), length, circle, rank)) {
                    stays[j] = false;
                }
            }
        }
        List<Candidate> kept = new ArrayList<>();
        for (int i = 0; i < stays.length; i++) {
            if (stays[i]) {
                kept.add(once.get(i));
            }
        }
        kept.sort(SiteFinder.ORDER);
        return kept;
    }

    /** {@link #distinct(List, int[], int, Predicate)} when what the rules say of a site is not known: by the alignments alone. */
    static List<Candidate> distinct(List<Candidate> sites, int[] oligoLengths, int circle) {
        return distinct(sites, oligoLengths, circle, site -> true);
    }

    private static boolean sameOligo(Candidate a, Candidate b) {
        return a.oligo() == b.oligo() && a.plus() == b.plus();
    }

    /** Whether {@code other} is the site that {@code site} is another register of. */
    private static boolean better(Candidate other, Candidate site, int length, int circle,
                                  java.util.function.ToIntFunction<Candidate> rank) {
        if (2 * shared(site, other, circle) < length) {
            return false;
        }
        boolean fewer = differences(other, length) < differences(site, length);
        // Only when the two differ by what the rules say is that asked: most sites have no other reading at all.
        if (fewer) {
            return rank.applyAsInt(other) >= rank.applyAsInt(site);
        }
        return rank.applyAsInt(other) > rank.applyAsInt(site);
    }

    /** How far an alignment is from the oligo on its perfect site: as the aligner counts, an unaligned base a mismatch. */
    private static int differences(Candidate site, int oligoLength) {
        int unaligned = oligoLength - (site.oligoTo() - site.oligoFrom() + 1);
        return SiteFinder.differences(site.mismatches() + unaligned, site.gaps());
    }

    /** The bases of the sequence two sites share; on a circle, a site across the origin shares bases at its start too. */
    private static long shared(Candidate a, Candidate b, int circle) {
        long shared = Math.max(0, Math.min(a.end(), b.end()) - Math.max(a.start(), b.start()) + 1);
        if (circle > 0) {
            shared = Math.max(shared, Math.min(a.end(), b.end() + circle) - Math.max(a.start(), b.start() + circle) + 1);
            shared = Math.max(shared, Math.min(a.end() + circle, b.end()) - Math.max(a.start() + circle, b.start()) + 1);
        }
        return shared;
    }

    /** The sequence's base under the last base of the oligo that is in the alignment. */
    private static long threePrime(Candidate site) {
        return site.plus() ? site.end() : site.start();
    }

    /** The bases of the sequence being read, as the finder codes them. */
    private static final class Bases {
        private byte[] codes = new byte[1 << 16];
        private int length;

        void clear() {
            length = 0;
        }

        void add(int base) {
            if (length == codes.length) {
                // Half as much again; a sequence of more than 2 billion bases cannot be held.
                long larger = Math.min(Integer.MAX_VALUE - 8L, codes.length + (codes.length >> 1) + 1L);
                if (larger <= codes.length) {
                    throw new IllegalStateException("A sequence of more than " + codes.length + " bases cannot be searched");
                }
                codes = Arrays.copyOf(codes, (int) larger);
            }
            codes[length++] = (byte) SiteFinder.code(base);
        }

        byte[] copy(int bases) {
            return Arrays.copyOf(codes, bases);
        }
    }
}
