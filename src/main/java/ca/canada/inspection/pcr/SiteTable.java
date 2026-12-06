package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.Candidate;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.NearMiss;
import ca.canada.inspection.model.Site;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.Future;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * The table of sites a search writes and a sample's folder keeps: one site a line, as text. The one class that
 * knows its columns: it writes a line ({@link #line}), reads one back ({@link #parse}), and reads a whole table
 * into a sample, judging each site by the rules ({@link #read}): the one loop for the contigs of a sample, the
 * baited reads and the extended reads.
 *
 * <p>The columns are those 2.x asked of {@code blastn}, under their BLAST names ({@link Column}): the sequence is
 * the query, the oligo the subject. The file is unchanged for whoever reads it; the program itself works on
 * {@link Site}.</p>
 */
public final class SiteTable {

    private SiteTable() {
    }

    /** The table's columns, in order, under the names its header gives them (lower case). */
    public enum Column {
        QSEQID, SSEQID, POSITIVE, MISMATCH, GAPS, EVALUE, BITSCORE, SLEN, LENGTH, QSTART, QEND, QSEQ, SSTART, SEND, SSEQ;

        /** This column's value on a line split at its tabs. */
        public String of(String[] fields) {
            return fields[ordinal()];
        }

        private int number(String[] fields) {
            return Integer.parseInt(of(fields));
        }
    }

    private static final int COLUMNS = Column.values().length;

    /** The header line written above the sites. */
    public static final String HEADER = Arrays.stream(Column.values())
            .map(column -> column.name().toLowerCase(Locale.ROOT)).collect(Collectors.joining("\t"));

    /** A place the finder proposes for {@code oligo} on {@code sequence}, as a line of the table. */
    public static String line(String sequence, SiteFinder.Oligo oligo, Candidate candidate) {
        String[] fields = new String[COLUMNS];
        fields[Column.QSEQID.ordinal()] = sequence;
        fields[Column.SSEQID.ordinal()] = oligo.id();
        fields[Column.POSITIVE.ordinal()] = String.valueOf(candidate.matches());
        fields[Column.MISMATCH.ordinal()] = String.valueOf(candidate.mismatches());
        fields[Column.GAPS.ordinal()] = String.valueOf(candidate.gaps());
        // BLAST's statistics have no meaning here: the score that proposed the site stands for BLAST's.
        fields[Column.EVALUE.ordinal()] = "0";
        fields[Column.BITSCORE.ordinal()] = String.valueOf(candidate.score());
        fields[Column.SLEN.ordinal()] = String.valueOf(oligo.sequence().length());
        fields[Column.LENGTH.ordinal()] = String.valueOf(candidate.templateAligned().length());
        fields[Column.QSTART.ordinal()] = String.valueOf(candidate.start());
        fields[Column.QEND.ordinal()] = String.valueOf(candidate.end());
        fields[Column.QSEQ.ordinal()] = candidate.templateAligned();
        // On the minus strand BLAST numbered the subject backwards: from the oligo's 3' end to its 5' end.
        fields[Column.SSTART.ordinal()] = String.valueOf(candidate.plus() ? candidate.oligoFrom() : candidate.oligoTo());
        fields[Column.SEND.ordinal()] = String.valueOf(candidate.plus() ? candidate.oligoTo() : candidate.oligoFrom());
        fields[Column.SSEQ.ordinal()] = candidate.oligoAligned();
        return String.join("\t", fields);
    }

    /**
     * A place the finder proposes for {@code oligo} on {@code sequence}, as the site the rules judge: a site of
     * the oligo of the primer file, read as the sequence that was searched ({@link PrimerPanel#searched}).
     */
    public static Site site(String sequence, SiteFinder.Oligo oligo, Candidate candidate, PrimerPanel primers) {
        PrimerPanel.Searched searched = primers.searched(oligo.id());
        return Site.of(sequence, searched.oligoId(), searched.sequence(), candidate.plus(),
                Math.toIntExact(candidate.start()), candidate.oligoFrom(), candidate.templateAligned(),
                candidate.oligoAligned());
    }

    /**
     * The site of a line of the table; empty for a line that is not one (too few columns, a position that is not
     * a number). The line names the sequence that was searched ({@link PrimerPanel#expanded}: of a degenerate
     * oligo, one of those it stands for); the site is its oligo's, read as that sequence.
     *
     * @throws IllegalStateException when the line names an oligo the primer file does not hold
     */
    public static Optional<Site> parse(String line, PrimerPanel primers) {
        String[] fields = line.split("\t", -1);
        if (fields.length < COLUMNS) {
            return Optional.empty();
        }
        String oligoId = Column.SSEQID.of(fields);
        PrimerPanel.Searched searched = primers.searched(oligoId);
        if (searched == null) {
            // Skipped, every site of the oligo would be lost without a word.
            throw new IllegalStateException("The table of sites names an oligo the primer file does not hold: "
                    + oligoId);
        }
        try {
            // The oligo's positions run backwards on the minus strand: from its 3' end to its 5' end.
            int first = Column.SSTART.number(fields);
            int last = Column.SEND.number(fields);
            return Optional.of(Site.of(Column.QSEQID.of(fields), searched.oligoId(), searched.sequence(),
                    first <= last,
                    Column.QSTART.number(fields), Math.min(first, last), Column.QSEQ.of(fields),
                    Column.SSEQ.of(fields)));
        } catch (IllegalArgumentException e) { // a number that is not one, or rows of two lengths
            return Optional.empty();
        }
    }

    /**
     * Adds the accepted sites of {@code tsv} to {@code into}.
     *
     * @throws UncheckedIOException when the table cannot be read
     */
    public static void read(Path tsv, Hits into, PrimerPanel primers, AmpliconOptions options) {
        // Decoded leniently, as the searched FASTA is (SequenceFileUtils.openMaybeGzip): a sequence ID with a
        // byte that is not UTF-8 reads the same way in both, instead of stopping the run here.
        try (BufferedReader reader = new BufferedReader(new java.io.InputStreamReader(Files.newInputStream(tsv),
                StandardCharsets.UTF_8))) {
            read(reader, into, primers, options, line -> {
            }, false);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to read the table of sites: " + tsv, e);
        }
    }

    /** Sites whose Tm is being computed, held back to be added in the order of the table. */
    private static final int TM_QUEUE = 8192;

    /** The pools that compute site Tms, by size: one per {@code -t}, shared by the samples read at once. */
    private static final Map<Integer, ForkJoinPool> TM_POOLS = new ConcurrentHashMap<>();

    /** Threads for site Tms, the run's {@code -t}; 0 for every core. */
    private static volatile int tmThreads;

    /**
     * Computes site Tms on {@code threads} threads (the run's {@code -t}) from now on, every sample read at once
     * sharing them; 0 for every core.
     */
    public static void tmThreads(int threads) {
        if (threads < 0) {
            throw new IllegalArgumentException("threads must be >= 0: " + threads);
        }
        tmThreads = threads;
    }

    private static ExecutorService tmPool() {
        int threads = tmThreads;
        return threads == 0 ? ForkJoinPool.commonPool() : TM_POOLS.computeIfAbsent(threads, ForkJoinPool::new);
    }

    private record Waiting(SiteRules.Judged site, String line, Future<Double> tm) {
    }

    /**
     * Adds the accepted sites of {@code lines}, a table, to {@code into}, and gives each one's line to
     * {@code accepted}: the one loop that judges sites, as a table is filtered and its sites taken in one pass.
     * The sites that pass the 3' rule have their Tm worked out in parallel, and are added in the order of the
     * table. A site the rules reject is offered as its oligo's best rejected site ({@link Hits#nearMiss}).
     *
     * @param keepCutByEnd whether to keep, apart, the primer sites rejected only because their 3' end runs off a
     *                     contig ({@link SiteRules#cutBySequenceEnd}): an assembly's, for the split warning (the
     *                     lengths and circles of its sequences are those {@code into} holds); not reads', every
     *                     one of which ends somewhere
     *
     * <p>The rejected sites of probes are kept ({@link Hits#addRejectedProbe}): a product without its probe is
     * reported with the probe's best site in it, on a contig, a read or an extended read alike. The search gives
     * one for each stretch between two primer sites that face each other, where a probe is looked for.</p>
     */
    public static void read(BufferedReader lines, Hits into, PrimerPanel primers, AmpliconOptions options,
                            Consumer<String> accepted, boolean keepCutByEnd) throws IOException {
        Map<String, Integer> lengths = keepCutByEnd ? into.lengths() : Map.of();
        Map<String, Integer> circles = keepCutByEnd ? into.circles() : Map.of();
        TmGate gate = options.tmGate();
        ArrayDeque<Waiting> waiting = new ArrayDeque<>();
        ExecutorService pool = tmPool();
        String line;
        while ((line = lines.readLine()) != null) {
            if (line.isBlank() || line.equals(HEADER)) {
                continue;
            }
            Optional<Site> found = parse(line, primers);
            if (found.isEmpty()) {
                continue;
            }
            SiteRules.Judged site = SiteRules.judge(found.get(), options);
            String oligo = site.site().oligoId();
            if (!site.needsTm()) {
                // No Tm: it would not decide, and many short stretches fail the 3' rule.
                into.nearMiss(oligo, NearMiss.failingThreePrimeRule(site.site(), site.threePrimePenalty(),
                        gate.minimumTm(oligo)));
            } else {
                waiting.add(new Waiting(site, line, pool.submit(() -> site.tm(gate))));
                if (waiting.size() >= TM_QUEUE) {
                    drain(waiting, TM_QUEUE / 2, into, accepted, gate);
                }
            }
            // Present only for a site the rules reject (see cutBySequenceEnd), and cheap for the others.
            if (keepCutByEnd) {
                String sequence = found.get().sequenceId();
                SiteRules.cutBySequenceEnd(found.get(), options, lengths.getOrDefault(sequence, 0),
                        circles.containsKey(sequence)).ifPresent(cut -> into.addCutByEnd(cut.oligoId(), cut));
            }
        }
        drain(waiting, waiting.size(), into, accepted, gate);
    }

    private static void drain(ArrayDeque<Waiting> waiting, int count, Hits into, Consumer<String> accepted,
                              TmGate gate) {
        for (int i = 0; i < count; i++) {
            Waiting next = waiting.remove(); // count is at most its size
            double tm;
            try {
                tm = next.tm().get();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while computing primer-site Tm", e);
            } catch (ExecutionException e) {
                throw new IllegalStateException("Could not compute a primer-site Tm: " + e.getCause(), e.getCause());
            }
            SiteRules.Judged site = next.site();
            String oligo = site.site().oligoId();
            Optional<Site> kept = site.acceptedSite(gate, tm);
            if (kept.isPresent()) {
                into.add(oligo, kept.get());
                accepted.accept(next.line());
            } else {
                // A flagged site whose Tm fails fails the 3' rule too (since 3.1): said so, as without a flag line.
                into.nearMiss(oligo, site.flagged()
                        ? NearMiss.failingBoth(site.site(), tm, site.threePrimePenalty(), gate.minimumTm(oligo))
                        : NearMiss.of(site.site(), tm, site.threePrimePenalty(), gate.minimumTm(oligo)));
                if (PrimerId.isProbe(oligo)) {
                    into.addRejectedProbe(oligo, site.site().withTm(tm));
                }
            }
        }
    }
}
