package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Calls products too long for a read or merged pair (FASTQ mode).
 *
 * <p>The mini-assembly breaks inside a high-copy, variable locus such as rDNA, and a
 * read-level call needs one read or merged pair to hold the whole product. For an
 * assay that neither reported, although reads carry both of its primers, the reads
 * carrying a primer are used as seeds and extended through the k-mers of all the
 * baited reads (the pipeline runs Tadpole for this, told to go on at a branch along
 * the k-mers more reads hold there). The extended reads are then searched like contigs,
 * with the same hit filters and amplicon/probe rules.</p>
 *
 * <p>A product is closed by {@link #MIN_CLOSING_READS_PER_SIDE} extended reads seeded by the
 * same primer, either one. Before 0.15.3 it needed that many from each primer: at a locus of two
 * products (two alleles, a mixture of strains, paralogs), the reads of one primer follow one
 * branch and those of the other the other, and neither product was called. An extension that
 * picks the wrong branch can give a product too, from one side or both (two loci sharing a
 * repeat): a closed product is reported only when the sample's read pairs support it over its
 * whole length ({@link PairSupport}).</p>
 *
 * <p>An extended read is one path through a locus that can exist in many slightly different
 * copies, the one the reads extended from a primer agree on: its size is what is reported, and
 * its sequence is not an assembled consensus.</p>
 *
 * <p>No minority label is given to a product found this way (decided 2026-11, with the label for read-level
 * calls): the share of extended reads that hold a product is no share of the sample. Of two versions of a
 * product longer than a read, one is usually reported, sometimes both, and not necessarily the commoner one
 * (it was said here that the reads follow the better-supported branch: with 80% of a 3,514 bp version and 20%
 * of a 3,214 bp one, two of three simulated read sets gave the 20% version alone and one gave both; at 90%,
 * and at 100x, the commoner one was reported). And a single product whose two primers each have 5 other sites
 * in the genome is held by 15 % of the reads seeded from either.</p>
 */
public final class ReadExtensionCaller {

    /** Reads used as seeds per primer of an assay (several primers of one role together). */
    public static final int MAX_SEEDS_PER_PRIMER = 150;

    /** Extended reads seeded by one primer, either one, that must hold a product for it to be called. */
    public static final int MIN_CLOSING_READS_PER_SIDE = 2;

    /** k-mer length of the extension. */
    public static final int K = 31;

    /** How far a seed is extended each way when the run sets no maximum amplicon length. */
    public static final int DEFAULT_REACH = AmpliconOptions.DEFAULT_MAX_AMPLICON_LENGTH;

    /** Start of the {@code Contig Description} of a row called this way. */
    public static final String ROW_PREFIX = "FASTQ read-extension call";

    /**
     * What an extended read is, for the report's rows, the log and the file of candidates: one wording. It said
     * "the best-supported path", which the reads do not bear out for a sample of two versions of a product; then
     * "a path the reads ... agree on", beside a row held by 2 of 51 seeded reads.
     */
    public static final String PATH_NOT_CONSENSUS = "one path through the reads, extended from a primer, not an"
            + " assembled consensus";

    /** Which assays reads are extended for (command line: {@code --read-extension}). */
    public enum Mode {
        /** No read is extended. */
        OFF("off", "off"),
        /** Assays that nothing reports in the sample: no contig and no read holds a product. */
        UNREPORTED("unreported", "assays in no contig and in no read"),
        /**
         * As {@link #UNREPORTED}, and assays that declare a target size ({@code size=}) of
         * which the sample shows no product yet, whatever other products it shows.
         */
        TARGET("target", "assays in no contig and in no read, and assays without a product of their declared"
                + " target size");

        /** The mode used when none is asked for. */
        public static final Mode DEFAULT = UNREPORTED;

        private final String text;
        private final String description;

        Mode(String text, String description) {
            this.text = text;
            this.description = description;
        }

        /** The value on the command line. */
        public String text() {
            return text;
        }

        /** Which assays are extended, for logs and reports. */
        public String description() {
            return description;
        }

        /** @throws IllegalArgumentException naming the accepted values */
        public static Mode parse(String value) {
            for (Mode mode : values()) {
                if (mode.text.equalsIgnoreCase(value == null ? "" : value.trim())) {
                    return mode;
                }
            }
            throw new IllegalArgumentException("read extension must be off, unreported or target, got: " + value);
        }

        @Override
        public String toString() {
            return text;
        }
    }

    /**
     * A read used as a seed.
     *
     * @param id    ID of the seed and of the extended read made from it
     * @param read  ID of the baited read
     * @param assay assay whose primer the read carries
     * @param role  which of the assay's primers: forward or reverse
     */
    public record Seed(String id, String read, String assay, PrimerId.Role role) {
        public Seed {
            if (role == PrimerId.Role.PROBE) {
                throw new IllegalArgumentException("A seed carries a primer, not a probe: " + id);
            }
        }
    }

    /**
     * One product of an assay on the extended reads.
     *
     * @param size           the most frequent size among the extended reads holding the product
     * @param sizes          every size observed
     * @param forwardClosing extended reads seeded by the forward primer that hold the product
     * @param reverseClosing extended reads seeded by the reverse primer that hold the product
     * @param row            report row on a representative extended read of the reported size
     * @param support        what the sample's read pairs say about the product ({@link PairSupport})
     */
    public record Product(String assay, int size, Set<Integer> sizes, int forwardClosing, int forwardSeeds,
                          int reverseClosing, int reverseSeeds, ReportRow row, PairSupport.Verdict support) {
        public Product {
            sizes = Collections.unmodifiableSortedSet(new TreeSet<>(sizes));
        }

        /** A product not yet checked against the read pairs. */
        public Product(String assay, int size, Set<Integer> sizes, int forwardClosing, int forwardSeeds,
                       int reverseClosing, int reverseSeeds, ReportRow row) {
            this(assay, size, sizes, forwardClosing, forwardSeeds, reverseClosing, reverseSeeds, row,
                    PairSupport.Verdict.NOT_CHECKED);
        }

        /**
         * Whether the product is detected: always for an assay without a probe; for one with a probe, when the
         * extended reads that hold it with an accepted probe site are enough to close it. A product enough extended
         * reads hold without the probe is a product too, reported as not detected (since 3.0).
         */
        public boolean detected() {
            return row.detected();
        }

        /** Whether enough reads seeded from one primer, either one, hold the product. */
        public boolean isClosed() {
            return forwardClosing >= MIN_CLOSING_READS_PER_SIDE || reverseClosing >= MIN_CLOSING_READS_PER_SIDE;
        }

        /**
         * Whether the product is reported: enough reads seeded from one primer hold it, and the
         * sample's read pairs support it over its whole length.
         */
        public boolean isReportable() {
            return isClosed() && support.passes();
        }

        /** This product with the verdict of the read pairs. */
        public Product withSupport(PairSupport.Verdict verdict) {
            return new Product(assay, size, sizes, forwardClosing, forwardSeeds, reverseClosing, reverseSeeds, row,
                    verdict);
        }

        /** E.g. {@code 142 of 150 forward-seeded and 145 of 150 reverse-seeded reads}. */
        public String supportSummary() {
            return forwardClosing + " of " + forwardSeeds + " forward-seeded and " + reverseClosing + " of "
                    + reverseSeeds + " reverse-seeded reads";
        }

        /** The observed sizes, e.g. {@code 1072,1074}. */
        public String sizeSummary() {
            return sizes.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
    }

    /**
     * What extending the reads showed for one assay.
     *
     * @param forwardSeeds reads carrying the forward primer that were extended
     * @param reverseSeeds reads carrying the reverse primer that were extended
     * @param reach        bases each seed was extended by at most, each way
     * @param products     products found on the extended reads, reportable or not, by increasing size
     * @param reported     sizes the sample already shows for the assay, on contigs or in reads
     *                     ({@link #knownSizes})
     * @param reportedWithoutProbe sizes of the products of the assay the sample already reports that their probe
     *                     does not detect ({@link #knownWithoutProbe}): such a product found again by extension is
     *                     not added a second time
     */
    public record Outcome(String assay, int forwardSeeds, int reverseSeeds, int reach, List<Product> products,
                          Set<Integer> reported, String tandemRepeat, Set<Integer> reportedWithoutProbe) {
        public Outcome {
            products = List.copyOf(products);
            reported = Set.copyOf(reported);
            reportedWithoutProbe = Set.copyOf(reportedWithoutProbe);
        }

        public Outcome(String assay, int forwardSeeds, int reverseSeeds, int reach, List<Product> products,
                       Set<Integer> reported, String tandemRepeat) {
            this(assay, forwardSeeds, reverseSeeds, reach, products, reported, tandemRepeat, Set.of());
        }

        public Outcome(String assay, int forwardSeeds, int reverseSeeds, int reach, List<Product> products,
                       Set<Integer> reported) {
            this(assay, forwardSeeds, reverseSeeds, reach, products, reported, null);
        }

        /** An outcome for an assay the sample does not report yet. */
        public Outcome(String assay, int forwardSeeds, int reverseSeeds, int reach, List<Product> products) {
            this(assay, forwardSeeds, reverseSeeds, reach, products, Set.of());
        }

        /**
         * This outcome with what its extended reads ran into: a tandem repeat they loop in ({@link #tandemRepeat(Map)}),
         * described, or {@code null}.
         */
        public Outcome withTandemRepeat(String description) {
            return new Outcome(assay, forwardSeeds, reverseSeeds, reach, products, reported, description,
                    reportedWithoutProbe);
        }

        /** The products that enough reads extended from one primer, either one, hold. */
        public List<Product> closed() {
            return products.stream().filter(Product::isClosed).toList();
        }

        /** The closed products that the sample's read pairs support. */
        public List<Product> called() {
            return products.stream().filter(Product::isReportable).toList();
        }

        /** The closed products that are not reported, for want of read-pair support. */
        public List<Product> withheld() {
            return products.stream().filter(product -> product.isClosed() && !product.isReportable()).toList();
        }

        /** This outcome with each closed product checked against the read pairs. */
        public Outcome withSupport(java.util.function.Function<Product, PairSupport.Verdict> check) {
            return new Outcome(assay, forwardSeeds, reverseSeeds, reach, products.stream()
                    .map(product -> product.isClosed() ? product.withSupport(check.apply(product)) : product)
                    .toList(), reported, tandemRepeat, reportedWithoutProbe);
        }

        /**
         * The products to add to the report: those called that the sample does not report
         * already, give or take a length variant ({@link ProductSizes#GAP}).
         */
        public List<Product> added() {
            return called().stream().filter(product -> !isReported(product)).toList();
        }

        /**
         * Whether the sample already shows the product, give or take a length variant. A product its probe does not
         * detect is shown already by one reported without its probe too.
         */
        public boolean isReported(Product product) {
            return reported.stream().anyMatch(known -> ProductSizes.sameProduct(product.sizes(), known))
                    || !product.detected() && reportedWithoutProbe.stream()
                    .anyMatch(known -> ProductSizes.sameProduct(product.sizes(), known));
        }

        /**
         * The products to add to the report that make the assay positive: those of {@link #added} their probe
         * detects (all of them, for an assay without a probe).
         */
        public List<Product> addedDetected() {
            return added().stream().filter(Product::detected).toList();
        }

        /** The products to add to the report that their probe does not detect: reported, the assay not detected. */
        public List<Product> addedWithoutProbe() {
            return added().stream().filter(product -> !product.detected()).toList();
        }
    }

    private ReadExtensionCaller() {
    }

    /** Bases at the end of an extended read that must repeat a unit for it to end in a tandem repeat. */
    public static final int TANDEM_STRETCH = 150;
    /** The longest unit looked for: microsatellites and short VNTRs. */
    static final int MAX_TANDEM_UNIT = 60;

    /**
     * What the extended reads of an assay with no closed product ran into, or {@code null}, from {@code reads},
     * their ends facing the product, by seed (the last {@link #TANDEM_STRETCH} bases of each are looked at): most
     * of them end in a tandem repeat ({@link #TANDEM_STRETCH} bases repeating one unit
     * of up to {@link #MAX_TANDEM_UNIT}). The extension follows the better-supported branch, and in a tandem
     * repeat longer than a k-mer the repeat's own k-mers outnumber the way out: it loops to the end of its
     * reach, and the assay looked like a plain negative.
     */
    public static String tandemRepeat(Map<String, String> reads) {
        int inRepeat = 0;
        Map<Integer, Integer> units = new java.util.TreeMap<>();
        for (String read : reads.values()) {
            int unit = tandemUnit(read.substring(Math.max(0, read.length() - TANDEM_STRETCH)));
            if (unit > 0) {
                inRepeat++;
                units.merge(unit, 1, Integer::sum);
            }
        }
        if (inRepeat < MIN_CLOSING_READS_PER_SIDE || inRepeat * 2 < reads.size()) {
            return null;
        }
        int unit = units.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
        return inRepeat + " of " + reads.size() + " extended reads end in a tandem repeat of a " + unit + "-base unit,"
                + " which the extension cannot cross";
    }

    /** The unit {@code stretch} repeats over at least 90% of it, or 0: the shortest, of 1 to {@link #MAX_TANDEM_UNIT}. */
    static int tandemUnit(String stretch) {
        if (stretch.length() < TANDEM_STRETCH) {
            return 0;
        }
        for (int unit = 1; unit <= MAX_TANDEM_UNIT; unit++) {
            int same = 0;
            int compared = stretch.length() - unit;
            for (int i = 0; i < compared; i++) {
                same += stretch.charAt(i) == stretch.charAt(i + unit) ? 1 : 0;
            }
            if (same * 10 >= compared * 9) {
                return unit;
            }
        }
        return 0;
    }

    /**
     * The assays to extend reads for. Whatever the mode, an assay needs a forward and a
     * reverse primer, each carried by a read.
     *
     * <p>{@link Mode#UNREPORTED}: the assays that the mini-assembly does not report and of
     * which no read holds a complete amplicon. An assay with a complete amplicon in some
     * reads is left to the read-level rules, including when too few reads hold it to
     * report it.</p>
     *
     * <p>{@link Mode#TARGET}: those, and the assays that declare a target size of which the
     * sample shows no product, on a contig or in a read, whatever other products it shows.
     * A product of the target size seen in too few reads to be reported also keeps the
     * assay out: that call stays with the read-level rules.</p>
     *
     * @param known what the sample already shows ({@link #knownSizes})
     * @param reads read-level evidence for the sample
     */
    public static List<String> candidates(Map<String, Set<Integer>> known, PrimerPanel primers, ReadEvidence reads,
                                          Mode mode) {
        ExpectedSizes sizes = primers.expectedSizes();
        if (mode == Mode.OFF) {
            return List.of();
        }
        List<String> assays = new ArrayList<>();
        primers.assays().forEach((assay, group) -> {
            if (reads.readsCarrying(group.forward()) == 0 || reads.readsCarrying(group.reverse()) == 0) {
                return;
            }
            Set<Integer> seen = known.getOrDefault(assay, Set.of());
            boolean unreported = seen.isEmpty();
            boolean targetMissing = mode == Mode.TARGET && sizes.smallestTarget(assay).isPresent()
                    && seen.stream().noneMatch(size -> sizes.label(assay, size) == ExpectedSizes.Label.TARGET);
            if (unreported || targetMissing) {
                assays.add(assay);
            }
        });
        return assays;
    }

    /**
     * Per assay, the amplicon sizes the sample already shows: on contigs, and in reads,
     * including a product in too few reads to be reported. An assay showing none is absent.
     * A product called by extension at one of these sizes is not added: it is reported
     * already, or its fate was decided by the read-level rules.
     */
    public static Map<String, Set<Integer>> knownSizes(Sample sample, PrimerPanel primers,
                                                       AmpliconOptions options, ReadEvidence reads) {
        Map<String, Set<Integer>> known = new TreeMap<>();
        Products.sizes(sample, primers, options).forEach((assay, sizes) ->
                known.computeIfAbsent(assay, ignored -> new TreeSet<>()).addAll(sizes));
        reads.calls().forEach((assay, products) -> products.forEach(product ->
                known.computeIfAbsent(assay, ignored -> new TreeSet<>()).addAll(product.sizes())));
        return known;
    }

    /**
     * Per assay, the sizes of the products the sample already reports that their probe does not detect: on the
     * contigs of the mini-assembly, and in reads ({@link ReadEvidence#undetected}). A product without its probe
     * that extension finds at one of these sizes is not added again.
     */
    public static Map<String, Set<Integer>> knownWithoutProbe(Sample sample, PrimerPanel primers,
                                                             AmpliconOptions options, ReadEvidence reads) {
        Map<String, Set<Integer>> known = new TreeMap<>();
        Products.undetected(sample, primers, options).forEach((assay, rows) -> rows.forEach(row ->
                known.computeIfAbsent(assay, ignored -> new TreeSet<>()).add(row.size())));
        reads.undetected().forEach((assay, products) -> products.forEach(product ->
                known.computeIfAbsent(assay, ignored -> new TreeSet<>()).addAll(product.sizes())));
        return known;
    }

    /**
     * Picks the seeds: for each assay and each of its two primers, up to
     * {@link #MAX_SEEDS_PER_PRIMER} of the reads carrying it, spread evenly over the
     * reads in their order in the input rather than taken from its start.
     *
     * @param assays  assays to seed, as given by {@link #candidates}
     * @param primers expanded primer IDs of the run
     */
    public static List<Seed> seeds(Collection<String> assays, PrimerPanel primers, ReadEvidence reads) {
        Map<String, PrimerId.Assay> groups = primers.assays();
        List<Seed> seeds = new ArrayList<>();
        for (String assay : new TreeSet<>(assays)) {
            PrimerId.Assay group = groups.get(assay);
            if (group == null) {
                continue;
            }
            for (PrimerId.Role role : List.of(PrimerId.Role.FORWARD, PrimerId.Role.REVERSE)) {
                for (String read : spread(carrying(reads, group.of(role)),
                        MAX_SEEDS_PER_PRIMER)) {
                    seeds.add(new Seed("extended_read_" + seeds.size(), read, assay, role));
                }
            }
        }
        return seeds;
    }

    private static Set<String> carrying(ReadEvidence reads, List<String> oligoIds) {
        Set<String> ids = new HashSet<>();
        for (String oligo : oligoIds) {
            ids.addAll(reads.readsWithOligo().getOrDefault(oligo, Set.of()));
        }
        return ids;
    }

    /** At most {@code max} of {@code ids}, evenly spaced in read order. */
    static List<String> spread(Collection<String> ids, int max) {
        List<String> sorted = new ArrayList<>(ids);
        sorted.sort(Comparator.comparingLong(ReadExtensionCaller::readNumber).thenComparing(Comparator.naturalOrder()));
        if (sorted.size() <= max) {
            return sorted;
        }
        List<String> chosen = new ArrayList<>(max);
        for (int i = 0; i < max; i++) {
            chosen.add(sorted.get((int) ((long) i * sorted.size() / max)));
        }
        return chosen;
    }

    /** The number ending a read ID such as {@code read_1203}; IDs without one sort last. */
    private static long readNumber(String id) {
        int underscore = id.lastIndexOf('_');
        try {
            return Long.parseLong(id.substring(underscore + 1));
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    /**
     * Calls products on the extended reads.
     *
     * @param extended pseudo-sample whose "contigs" are the extended reads, named by
     *                 {@link Seed#id}, with their accepted primer hits attached
     * @param lengths  extended read lengths by ID
     * @param seeds    the seeds the reads were extended from
     * @param reach    bases each seed was extended by at most, each way
     * @return one outcome per seeded assay, in assay order
     */
    public static Map<String, Outcome> evaluate(String sampleName, Hits extended, Map<String, Integer> lengths,
                                                List<Seed> seeds, PrimerPanel primers, AmpliconOptions options,
                                                int reach) {
        return evaluate(sampleName, extended, lengths, seeds, primers, options, reach, Map.of());
    }

    /**
     * As {@link #evaluate(String, Hits, Map, List, PrimerPanel, AmpliconOptions, int)}, knowing what the
     * sample already reports.
     *
     * @param reported per assay, the amplicon sizes the sample already shows
     *                 ({@link #knownSizes}); a product called at one of them is not added
     */
    public static Map<String, Outcome> evaluate(String sampleName, Hits extended, Map<String, Integer> lengths,
                                                List<Seed> seeds, PrimerPanel primers, AmpliconOptions options,
                                                int reach, Map<String, Set<Integer>> reported) {
        return evaluate(sampleName, extended, lengths, seeds, primers, options, reach, reported, Map.of());
    }

    /**
     * As {@link #evaluate(String, Hits, Map, List, PrimerPanel, AmpliconOptions, int, Map)}, knowing also the
     * products the sample already reports without their probe.
     *
     * <p>A product of an assay with a probe is detected when the extended reads that hold it with an accepted
     * probe site are enough to close it, as before. When they are not, but those that hold it, with the probe or
     * without, are, it is a product all the same, not detected: closed, checked against the read pairs and
     * reported as any other, with a row of an extended read without the probe.</p>
     *
     * @param reportedWithoutProbe per assay, the sizes of the products it reports that their probe does not
     *                             detect ({@link #knownWithoutProbe})
     */
    public static Map<String, Outcome> evaluate(String sampleName, Hits extended, Map<String, Integer> lengths,
                                                List<Seed> seeds, PrimerPanel primers, AmpliconOptions options,
                                                int reach, Map<String, Set<Integer>> reported,
                                                Map<String, Set<Integer>> reportedWithoutProbe) {
        Map<String, Seed> seedById = new HashMap<>();
        Map<String, int[]> seedCounts = new TreeMap<>();
        for (Seed seed : seeds) {
            seedById.put(seed.id(), seed);
            seedCounts.computeIfAbsent(seed.assay(), ignored -> new int[2])[seed.role() == PrimerId.Role.FORWARD ? 0 : 1]++;
        }

        // A product must lie wholly on the extended read, primers included, as on a read.
        Hits contained = ReadLevelCaller.withContainedHits(extended, lengths);
        Map<String, List<ReportRow>> rowsByAssay = new HashMap<>();
        // As for a read: an assay's forward with its reverse primer only, each assay of a reaction on its own.
        for (ReportRow row : Products.designed(sampleName, contained, primers, options).values().stream()
                .flatMap(List::stream).toList()) {
            Seed seed = seedById.get(row.contig());
            String assay = row.assay();
            // Only the assay the read was seeded for: a seed can wander through another assay's locus.
            if (seed != null && seed.assay().equals(assay)) {
                rowsByAssay.computeIfAbsent(assay, ignored -> new ArrayList<>()).add(row);
            }
        }

        // The products the extended reads hold without an accepted site of their probe, likewise.
        Map<String, List<ReportRow>> withoutProbe = new HashMap<>();
        for (ReportRow row : Products.undetected(sampleName, contained, primers, options).values().stream()
                .flatMap(List::stream).toList()) {
            Seed seed = seedById.get(row.contig());
            if (seed != null && seed.assay().equals(row.assay())) {
                withoutProbe.computeIfAbsent(row.assay(), ignored -> new ArrayList<>()).add(row);
            }
        }

        Map<String, Outcome> outcomes = new LinkedHashMap<>();
        seedCounts.forEach((assay, counts) -> {
            List<Product> products = new ArrayList<>();
            for (List<ReportRow> rows : ProductSizes.splitBySize(rowsByAssay.getOrDefault(assay, List.of()))) {
                products.add(product(assay, rows, seedById, counts[0], counts[1]));
            }
            // Of a size no product above closes: closed by the reads that hold it whatever the probe, it is the
            // product, not detected.
            List<ReportRow> all = new ArrayList<>(rowsByAssay.getOrDefault(assay, List.of()));
            all.addAll(withoutProbe.getOrDefault(assay, List.of()));
            List<Product> undetected = new ArrayList<>();
            for (List<ReportRow> rows : withoutProbe.containsKey(assay) ? ProductSizes.splitBySize(all)
                    : List.<List<ReportRow>>of()) {
                List<ReportRow> without = rows.stream().filter(row -> !row.detected()).toList();
                Set<Integer> sizes = new TreeSet<>();
                rows.forEach(row -> sizes.add(row.size()));
                if (without.isEmpty() || products.stream().anyMatch(product -> product.isClosed()
                        && sizes.stream().anyMatch(size -> ProductSizes.sameProduct(product.sizes(), size)))) {
                    continue;
                }
                Product whatever = product(assay, rows, seedById, counts[0], counts[1]);
                if (whatever.isClosed()) {
                    Product shown = product(assay, without, seedById, counts[0], counts[1]);
                    // The size is that of its row: the most frequent among the reads without the probe.
                    undetected.add(new Product(assay, shown.size(), whatever.sizes(), whatever.forwardClosing(),
                            counts[0], whatever.reverseClosing(), counts[1], shown.row()));
                }
            }
            products.addAll(undetected);
            products.sort(Comparator.comparingInt(Product::size));
            outcomes.put(assay, new Outcome(assay, counts[0], counts[1], reach, products,
                    reported.getOrDefault(assay, Set.of()), null,
                    reportedWithoutProbe.getOrDefault(assay, Set.of())));
        });
        return outcomes;
    }

    private static Product product(String assay, List<ReportRow> rows, Map<String, Seed> seedById,
                                   int forwardSeeds, int reverseSeeds) {
        Set<String> forward = new HashSet<>();
        Set<String> reverse = new HashSet<>();
        // Each extended read counts once per size it holds the product at.
        Map<Integer, Set<String>> readsBySize = new TreeMap<>();
        for (ReportRow row : rows) {
            String read = row.contig();
            (seedById.get(read).role() == PrimerId.Role.FORWARD ? forward : reverse).add(read);
            readsBySize.computeIfAbsent(row.size(), ignored -> new HashSet<>()).add(read);
        }
        int size = readsBySize.entrySet().stream()
                .max(Comparator.<Map.Entry<Integer, Set<String>>>comparingInt(entry -> entry.getValue().size())
                        .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder())))
                .orElseThrow().getKey();
        // Representative: of the reported size, fewest primer mismatches, then fewest probe
        // mismatches, then a stable order of reads, places and probe variants.
        ReportRow best = rows.stream()
                .filter(row -> row.size() == size)
                .min(ReportRow.BEST_BOUND
                        .thenComparingLong(row -> readNumber(row.contig()))
                        .thenComparing(ReportRow::location) // as text, as the report shows it
                        .thenComparing(ReportRow.VARIANT_ORDER))
                .orElseThrow();
        return new Product(assay, size, readsBySize.keySet(), forward.size(), forwardSeeds, reverse.size(),
                reverseSeeds, best);
    }

    /**
     * The report row for a product called by extension: the representative extended
     * read's row, with the description saying where the call comes from.
     *
     * @param seedDescription original header of the read the representative was extended from; may be empty
     */
    public static ReportRow reportRow(Product product, String seedDescription) {
        StringBuilder description = new StringBuilder(ROW_PREFIX).append(": no read holds the product; ")
                .append(product.supportSummary()).append(", extended through the reads baited in rounds (k=").append(K)
                .append("), hold it");
        if (product.sizes().size() > 1) {
            description.append(" at ").append(product.sizeSummary()).append(" bp");
        }
        if (product.support().kind() != PairSupport.Kind.NOT_CHECKED) {
            description.append("; ").append(product.support().summary());
        }
        // Not "the best-supported path": of two versions of a product, the one reported is not always the
        // commoner (see the class comment).
        description.append("; the extended read is ").append(PATH_NOT_CONSENSUS);
        if (seedDescription != null && !seedDescription.isEmpty()) {
            description.append("; representative extended from read ").append(seedDescription);
        }
        return product.row().calledFrom(new ReportRow.Source.Extension(product.forwardClosing(), product.forwardSeeds(),
                product.reverseClosing(), product.reverseSeeds()), description.toString());
    }
}
