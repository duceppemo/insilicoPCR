package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Sample;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Calls amplicons directly on baited reads (FASTQ mode).
 *
 * <p>The mini-assembly can omit a target region or break inside an amplicon
 * (#7), yet single reads, or merged read pairs, are often long enough to hold
 * a complete qPCR amplicon. Each read is treated as a tiny contig and run through
 * the same hit filters and amplicon/probe rules as the assembly
 * ({@link Products#of}), so a read-level call means exactly what a
 * contig-level call means.</p>
 *
 * <p>An assay can give more than one product in a sample (the target, and another
 * place where both primers happen to land). Each product is called on its own
 * support, like bands on a gel: see {@link ProductSizes#GAP}.</p>
 */
public final class ReadLevelCaller {

    /**
     * Default minimum share of informative reads that must hold the amplicon for a
     * read-level call (command line: {@code --read-min-fraction}). A real target shows in most reads that carry a primer and are long enough,
     * though not all: a sequencing error in a primer or probe disqualifies a read under a
     * strict mismatch budget (68% on a 2x250 MiSeq run in #7). A few contaminating or
     * index-hopped reads show in few of them (18% in the same issue).
     */
    public static final double DEFAULT_MIN_SUPPORT_FRACTION = 0.3;

    /** Minimum reads holding the amplicon for a read-level call. */
    public static final int MIN_SUPPORTING_READS = 2;

    /** How the {@code Contig Description} of a read-level call starts. */
    public static final String ROW_PREFIX = "FASTQ read-level call";


    /**
     * The read-level products to report next to the assembly's own rows: those with
     * enough support that the assembly does not already report.
     *
     * @param products       an assay's products seen in reads
     * @param assembledSizes amplicon sizes the assembly reports for the assay; {@code null}
     *                       or empty when it reports none
     */
    public static List<ReadCall> missingFromAssembly(List<ReadCall> products, Set<Integer> assembledSizes) {
        return products.stream()
                .filter(ReadCall::isReportable)
                .filter(product -> assembledSizes == null || !product.matchesAny(assembledSizes))
                .toList();
    }

    /**
     * The read-level products to report next to the assembly's own rows: those with enough support that
     * the assembly does not report with primer sites that pair as well. A contig can hold a product with
     * primer bases past its ends, or a mismatch the reads do not show, at a site that still
     * passes the rules: the reads' product, whose primers pair better, is then reported
     * too, rather than hidden behind the contig's.
     *
     * @param products  an assay's products seen in reads
     * @param assembled the assay's products the assembly reports as designed; {@code null} or empty when
     *                  it reports none
     */
    public static List<ReadCall> missingFromAssembly(List<ReadCall> products, List<ReportRow> assembled) {
        return products.stream()
                .filter(ReadCall::isListed)
                .filter(product -> assembledAsWell(product, assembled).isEmpty())
                .toList();
    }

    /** The assembly's rows of {@code product}'s size whose primer sites pair at least as well as the reads'. */
    private static List<ReportRow> assembledAsWell(ReadCall product, List<ReportRow> assembled) {
        if (assembled == null) {
            return List.of();
        }
        int unpaired = unpairedPrimerBases(product.row());
        return assembled.stream()
                .filter(row -> product.matches(row.size()) && unpairedPrimerBases(row) <= unpaired)
                .toList();
    }

    /** Whether the assembly reports {@code product}'s size, whatever its primer sites. */
    static boolean assembledAtItsSize(ReadCall product, List<ReportRow> assembled) {
        return assembled != null && assembled.stream().anyMatch(row -> product.matches(row.size()));
    }

    /**
     * Primer bases of a product that do not pair with its template: the mismatches the report counts and the
     * 5' bases within {@link AmpliconOptions#FIVE_PRIME_FREE} that do not pair (those past a contig or read end included).
     */
    static int unpairedPrimerBases(ReportRow row) {
        return row.forwardMismatches() + row.forwardUnpaired() + row.reverseMismatches() + row.reverseUnpaired();
    }

    /**
     * The report rows of {@code sample}'s products that its reads hold and its mini-assembly
     * does not report, by assay. A product the assembly reports is not repeated, unless its primer sites
     * pair less well than the reads' ({@link #missingFromAssembly(List, List)}), and an assay
     * the assembly reports at another size only (both primers landing elsewhere) still gets
     * its read-level product.
     *
     * @param sample FASTQ sample with its accepted contig hits attached
     */
    public static List<ReportRow> reportRows(Sample sample, PrimerPanel primers, AmpliconOptions options,
                                             ReadEvidence reads) {
        Map<String, List<ReportRow>> assembled = Products.designed(sample, primers, options);
        List<ReportRow> rows = new ArrayList<>();
        new TreeMap<>(reads.calls()).forEach((assay, products) ->
                missingFromAssembly(products, assembled.get(assay)).stream()
                        .map(product -> reportRow(product, assembledAtItsSize(product, assembled.get(assay))))
                        .forEach(rows::add));
        // The products the reads hold without their probe (each in 2 reads or more, a minority or not), unless
        // the mini-assembly reports that version at that size already: its contig's row then has the reads' counts
        // of it (#withReadSupport). A contig with the probe does not stand for the version without it: the two are
        // listed each by its own reads, as two contigs list them (the reads listed one where the contigs listed
        // both, and a version most reads hold without the probe had no row beside a contig with it).
        Map<String, List<ReportRow>> assembledWithoutProbe = Products.undetected(sample, primers, options);
        new TreeMap<>(reads.undetected()).forEach((assay, products) -> {
            List<Integer> assembledSizes = assembledWithoutProbe.getOrDefault(assay, List.of()).stream()
                    .map(ReportRow::size).toList();
            products.stream().filter(product -> !product.matchesAny(assembledSizes))
                    .map(product -> reportRow(product, false)).forEach(rows::add);
        });
        return rows;
    }

    /**
     * {@code rows} of a FASTQ sample with, on each product of its mini-assembly that reads hold whole, the reads'
     * counts of that product: how many hold this version of it (this size, with an accepted site of its probe or
     * without, as the contig has it), and how many could. Under the share a call needs, the product is a minority
     * product, as one called from reads is ({@link ReadCall#isMinority}), whatever the number of reads: a contig's
     * product is listed in any case. A contig is built of the reads of every version of a locus; a sample where a
     * fifth of the copies keep the probe's site gave a contig with it and one without, and was detected with
     * nothing to say on how few reads (since 3.0).
     *
     * <p>A version no read holds, of a product that 2 reads or more hold in its other version (with the probe
     * where the contig lacks it, or the reverse: as many as list a product from reads, {@link ReadCall#isListed}),
     * is held by 0 of the reads that could hold that one: a minority product too (decided 2026-12; a contig with
     * the probe's site, built where a tenth of the copies keep it and no one read holds the product whole with
     * it, had no counts, and made the sample positive). A product of which the reads hold neither version (longer
     * than a read), or the other version in one read only, has no such count, and keeps its row as it is (one
     * read was enough: a sample of one version, whose contig no read held whole with the probe's site for a
     * sequencing error, was labelled "0 of 2, minority" on one read that lacked it).</p>
     */
    public static List<ReportRow> withReadSupport(List<ReportRow> rows, ReadEvidence reads) {
        List<ReportRow> labelled = new ArrayList<>(rows.size());
        for (ReportRow row : rows) {
            // A product the 3' rule alone refuses is not looked for in the reads (since 3.1, they keep the 3' rule
            // as it was): their counts would be those of another product.
            ReportRow.Source.Reads support = !(row.source() instanceof ReportRow.Source.Assembly assembly)
                    || !assembly.mini() || row.pairing() != ReportRow.Pairing.DESIGNED || row.threePrime() ? null
                    : supportOfVersion(row, reads);
            labelled.add(support == null ? row : row.withSource(new ReportRow.Source.Assembly(true, support)));
        }
        return labelled;
    }

    /**
     * The reads' counts of the version of a product that {@code row}, of a contig, holds (with an accepted site of
     * its probe, or without); {@code null} when the reads hold the product in neither version, or only the other
     * version in a single read, or only at sizes shorter than this contig's. A minority's share is written so that it does not read as reaching the threshold
     * ({@link #minorityShare}).
     */
    private static ReportRow.Source.Reads supportOfVersion(ReportRow row, ReadEvidence reads) {
        List<ReadCall> withProbe = reads.products(row.assay());
        List<ReadCall> without = reads.withoutProbe().getOrDefault(row.assay(), List.of());
        ReadCall call = ofSize(row.detected() ? withProbe : without, row.size());
        if (call != null) {
            boolean minority = call.supportFraction() < call.minSupportFraction();
            return new ReportRow.Source.Reads(call.supportingReads(), call.informativeReads(),
                    minority ? minorityShare(call.supportFraction())
                            : percentBelow(call.supportFraction(), call.minSupportFraction()), minority);
        }
        // No read holds this version; those that hold the other one could have, when there are enough of them to
        // list that one (its informative reads, among which they are, are then 2 or more). Under any share but 0,
        // where nothing is a minority.
        ReadCall other = ofSize(row.detected() ? without : withProbe, row.size());
        if (other == null || !other.isListed() || row.size() > other.sizes().stream().mapToInt(Integer::intValue)
                .max().orElseThrow()) {
            // Longer than any size the reads hold of the other version (the two within 10 bp, one product): the
            // reads counted are those with room for the other, shorter one, and not all of them have room for
            // this one. No count then (a 126 bp contig read "0 of 16" on 130-base reads, of which 5 had the room,
            // beside a 118 bp version).
            return null;
        }
        return new ReportRow.Source.Reads(0, other.informativeReads(), percent(0), other.minSupportFraction() > 0);
    }

    /** The first of {@code products} that an amplicon of {@code size} bp is, or {@code null}. */
    private static ReadCall ofSize(List<ReadCall> products, int size) {
        return products.stream().filter(product -> product.matches(size)).findFirst().orElse(null);
    }

    /**
     * Bases next to a primer's 3' end, inside the product, compared to tell whether a
     * read carrying the primer comes from the product's locus.
     */
    static final int LOCUS_WINDOW = 30;

    /** Below this many comparable bases a read's locus cannot be judged; it counts as informative. */
    static final int MIN_LOCUS_WINDOW = 10;

    /**
     * Share of the compared bases that may differ (edit distance) from a supporting read
     * for a read to count as coming from the same locus. Generous on purpose: the reads
     * of a related organism at the homologous locus must still count, since they are
     * what tells a minor contaminant from the sample itself; a primer matching an
     * unrelated place in the genome differs in about half of the bases.
     */
    static final double MAX_LOCUS_DIVERGENCE = 0.2;

    /** Most frequent distinct flanks of the supporting reads that a read is compared to. */
    private static final int MAX_REFERENCE_WINDOWS = 20;

    /** Looks up the sequences of baited reads by read ID. */
    @FunctionalInterface
    public interface ReadSequences {
        /** No sequences: every read carrying a primer counts as coming from the product's locus. */
        ReadSequences NONE = readIds -> Map.of();

        /** @return sequence per read ID; reads that cannot be found are left out */
        Map<String, String> fetch(Set<String> readIds);
    }

    /**
     * One product of an assay, as the reads show it.
     *
     * @param supportingReads  distinct reads (mates of one unmerged pair count once) holding a
     *                         complete, reportable amplicon
     * @param informativeReads distinct reads (likewise) that would have shown the product had
     *                         every one of them carried it: they carry the assay's forward or
     *                         reverse primer at the product's locus and extend far enough to
     *                         hold the amplicon. The supporting reads are among them.
     * @param elsewhereReads   distinct reads (likewise) long enough too, but carrying the primer
     *                         at another place in the genome; they say nothing about this product
     * @param row              report row on a representative read: one of the size most supporting reads hold (of
     *                         two sizes held alike, the smaller), and among those the best-matching
     * @param sizes            amplicon sizes observed across the supporting reads
     * @param minSupportFraction share of informative reads required to report the call
     * @param withErrors       of the supporting reads, those that hold the product but for sequencing errors
     *                         ({@link ReadVersions}, since 3.2): its far primer's or probe's site refused for a base
     *                         no other read shows
     */
    public record ReadCall(String assay, int supportingReads, int informativeReads, int elsewhereReads,
                           ReportRow row, Set<Integer> sizes, double minSupportFraction, int withErrors) {
        public ReadCall {
            sizes = Collections.unmodifiableSortedSet(new TreeSet<>(sizes));
            if (withErrors < 0 || withErrors > supportingReads) {
                throw new IllegalArgumentException("reads with errors out of range: " + withErrors + " of "
                        + supportingReads);
            }
        }

        /** A call none of whose reads holds the product with an error. */
        public ReadCall(String assay, int supportingReads, int informativeReads, int elsewhereReads,
                        ReportRow row, Set<Integer> sizes, double minSupportFraction) {
            this(assay, supportingReads, informativeReads, elsewhereReads, row, sizes, minSupportFraction, 0);
        }

        public double supportFraction() {
            return informativeReads == 0 ? 0.0 : (double) supportingReads / informativeReads;
        }

        /** Whether the support is strong enough to report the product from reads. */
        public boolean isReportable() {
            return supportingReads >= MIN_SUPPORTING_READS && supportFraction() >= minSupportFraction;
        }

        /**
         * Whether the product is listed in the report: enough reads hold it ({@link #MIN_SUPPORTING_READS}),
         * whatever their share. The share labels a product, and never hides one (since 3.0; before, a product
         * under the share was not reported).
         */
        public boolean isListed() {
            return supportingReads >= MIN_SUPPORTING_READS;
        }

        /** Whether the product is listed as a minority product: enough reads, under the share a call needs. */
        public boolean isMinority() {
            return isListed() && !isReportable();
        }

        /** Whether an amplicon of {@code size} bp is this product, give or take a length variant. */
        public boolean matches(int size) {
            return ProductSizes.sameProduct(sizes, size);
        }

        /** Whether any of {@code otherSizes} is this product. */
        public boolean matchesAny(Collection<Integer> otherSizes) {
            return otherSizes.stream().anyMatch(this::matches);
        }

        /** The reporting threshold, for messages. */
        public String thresholdSummary() {
            return "at least " + MIN_SUPPORTING_READS + " reads or read pairs and " + threshold(minSupportFraction)
                    + " of informative reads";
        }

        public String supportSummary() {
            return supportingReads + " of " + informativeReads + " informative read(s) (" + share() + ")"
                    + (withErrors == 0 ? "" : ", " + withErrors + " of them with a sequencing error in the product");
        }

        /**
         * The share of the informative reads that hold the product, as text: a minority's to a tenth, rounded down
         * ({@link #minorityShare}); any other as {@link #percentBelow} gives it. Under the threshold, it does not
         * read as reaching it.
         */
        public String share() {
            return isMinority() ? minorityShare(supportFraction()) : percentBelow(supportFraction(), minSupportFraction);
        }

        /** The observed sizes, e.g. {@code 131,132}. */
        public String sizeSummary() {
            return sizes.stream().map(String::valueOf).collect(Collectors.joining(","));
        }
    }

    /**
     * What the baited reads say about each assay.
     *
     * @param readsWithOligo   IDs of the reads holding the whole oligo with an accepted hit,
     *                         per expanded oligo ID (every oligo a read carries is counted)
     * @param calls            per assay with at least one read holding a complete amplicon,
     *                         its products by increasing size
     * @param checkableLength  per assay, the longest amplicon a read carrying one of
     *                         its primers could have held: from the primer's 5' end to
     *                         the read end in the primer's extension direction
     * @param undetected       per assay with a probe, the products of {@code withoutProbe} that are listed: held
     *                         without an accepted site of the probe by {@link #MIN_SUPPORTING_READS} reads or
     *                         more, and counted on those reads alone. A minority under the share like any product,
     *                         and listed whether or not the reads call the same product with its probe
     *                         ({@code calls}); none of them is a call of the assay
     * @param withoutProbe     per assay with a probe, each product by the reads that hold it without an accepted
     *                         site of the probe, and those alone, however few: the share of that version of the
     *                         product, for a contig of the mini-assembly that holds it
     */
    public record ReadEvidence(Map<String, Set<String>> readsWithOligo, Map<String, List<ReadCall>> calls,
                               Map<String, Integer> checkableLength, Map<String, List<ReadCall>> undetected,
                               Map<String, List<ReadCall>> withoutProbe) {
        /** Evidence without a product its probe does not detect. */
        public ReadEvidence(Map<String, Set<String>> readsWithOligo, Map<String, List<ReadCall>> calls,
                            Map<String, Integer> checkableLength) {
            this(readsWithOligo, calls, checkableLength, Map.of());
        }

        /** Evidence without the counts of the reads that hold each product without its probe. */
        public ReadEvidence(Map<String, Set<String>> readsWithOligo, Map<String, List<ReadCall>> calls,
                            Map<String, Integer> checkableLength, Map<String, List<ReadCall>> undetected) {
            this(readsWithOligo, calls, checkableLength, undetected, Map.of());
        }

        public ReadEvidence {
            Map<String, List<ReadCall>> withoutProbeCopy = new HashMap<>();
            withoutProbe.forEach((assay, products) -> withoutProbeCopy.put(assay, List.copyOf(products)));
            withoutProbe = Map.copyOf(withoutProbeCopy);
            Map<String, List<ReadCall>> undetectedCopy = new HashMap<>();
            undetected.forEach((assay, products) -> undetectedCopy.put(assay, List.copyOf(products)));
            undetected = Map.copyOf(undetectedCopy);
            Map<String, Set<String>> copy = new HashMap<>();
            // Kept the whole run, for every sample: as numbers when they can be (ReadIds, #184).
            readsWithOligo.forEach((oligo, ids) -> copy.put(oligo, ReadIds.of(ids)));
            readsWithOligo = Map.copyOf(copy);
            Map<String, List<ReadCall>> callsCopy = new HashMap<>();
            calls.forEach((assay, products) -> callsCopy.put(assay, List.copyOf(products)));
            calls = Map.copyOf(callsCopy);
            checkableLength = Map.copyOf(checkableLength);
        }

        /** The products of {@code assay} seen in reads; empty when no read holds a complete amplicon. */
        public List<ReadCall> products(String assay) {
            return calls.getOrDefault(assay, List.of());
        }

        /**
         * Distinct reads carrying any of {@code oligoIds}: a read holding two primers of one
         * role, or two sequences of a degenerate primer, is counted once.
         */
        public long readsCarrying(Collection<String> oligoIds) {
            if (oligoIds.size() == 1) {
                return readsWithOligo.getOrDefault(oligoIds.iterator().next(), Set.of()).size();
            }
            Set<String> reads = new HashSet<>();
            for (String oligo : oligoIds) {
                reads.addAll(readsWithOligo.getOrDefault(oligo, Set.of()));
            }
            return reads.size();
        }
    }

    private ReadLevelCaller() {
    }

    /**
     * @param fragments          read ID to fragment ID for unmerged mates of one pair, which
     *                           then count once as supporting or informative evidence; reads
     *                           not listed are their own fragment
     * @param minSupportFraction share of informative fragments (0 to 1) that must hold the
     *                           amplicon for the call to be reported
     * @param sequences          read sequences, used to tell reads at a product's locus from
     *                           reads carrying a primer elsewhere in the genome
     */
    public static ReadEvidence evaluate(String sampleName, Hits searched, Map<String, Integer> readLengths,
                                        Map<String, String> fragments, PrimerPanel primers,
                                        AmpliconOptions options, double minSupportFraction,
                                        ReadSequences sequences) {
        requireFraction(minSupportFraction);
        Hits reads = withContainedHits(searched, readLengths);
        Map<String, List<Site>> hits = reads.byOligo();

        Map<String, Set<String>> readsWithOligo = new HashMap<>();
        hits.forEach((oligo, list) -> {
            Set<String> ids = new HashSet<>();
            list.forEach(hit -> ids.add(hit.sequenceId()));
            readsWithOligo.put(oligo, ids);
        });

        // An assay's forward with its reverse primer only: a read folding back on one primer, or two
        // reads' worth of two assays, is no call (an A+B product had no primers to count support from). Each
        // assay of a reaction (mix=) is called on its own: the report gives a product the two make once
        // (Products#readRowsOncePerReaction), but each one made it.
        Map<String, List<ReportRow>> rowsByAssay = Products.designed(sampleName, reads, primers, options);
        // The products of an assay with a probe that the reads hold without an accepted site of the probe.
        Map<String, List<ReportRow>> withoutProbe = Products.undetected(sampleName, reads, primers, options);
        Map<String, PrimerId.Assay> groups = primers.assays();

        // Only reads carrying a primer of an assay with a product are compared by sequence.
        Set<String> wanted = new HashSet<>();
        Set<String> withProduct = new java.util.TreeSet<>(rowsByAssay.keySet());
        withProduct.addAll(withoutProbe.keySet());
        for (String assay : withProduct) {
            pcrPrimerHits(reads, groups.get(assay)).forEach(hit -> wanted.add(hit.sequenceId()));
        }
        Map<String, String> readSequences = wanted.isEmpty() ? Map.of() : sequences.fetch(wanted);

        Map<String, List<Counted>> designedCounts = count(rowsByAssay, reads, groups, readLengths, fragments,
                readSequences, minSupportFraction);
        // Each product by the reads that hold it without the probe, and those alone.
        Map<String, List<Counted>> lackingCounts = count(withoutProbe, reads, groups, readLengths, fragments,
                readSequences, minSupportFraction);
        // The reads at an assay's locus that hold none of its products, each assigned to the one it holds but for
        // sequencing errors (since 3.2).
        for (String assay : withProduct) {
            List<Counted> products = new ArrayList<>(designedCounts.getOrDefault(assay, List.of()));
            products.addAll(lackingCounts.getOrDefault(assay, List.of()));
            assignWithErrors(products, groups.get(assay), primers, readSequences);
        }
        Map<String, List<ReadCall>> calls = calls(designedCounts);
        Map<String, List<ReadCall>> lacking = calls(lackingCounts);
        // Those of them to list: in 2 reads or more, as any product called from reads, and whatever the reads say
        // of the same product with its probe. (Up to 3.0's review the row counted the reads with the probe too,
        // beside the row of that version: 6 reads with the probe and 1 without read "7 of 21, not detected"; and
        // it was left out where the version with the probe was called, which a contig of it never was.)
        Map<String, List<ReadCall>> undetected = new LinkedHashMap<>();
        lacking.forEach((assay, products) -> {
            List<ReadCall> listed = products.stream().filter(ReadCall::isListed).toList();
            if (!listed.isEmpty()) {
                undetected.put(assay, listed);
            }
        });

        Map<String, Integer> checkable = new HashMap<>();
        for (Map.Entry<String, PrimerId.Assay> entry : groups.entrySet()) {
            int longest = 0;
            for (Site hit : pcrPrimerHits(reads, entry.getValue())) {
                longest = Math.max(longest, containableLength(hit, readLengths.get(hit.sequenceId())));
            }
            if (longest > 0) {
                checkable.put(entry.getKey(), longest);
            }
        }
        return new ReadEvidence(readsWithOligo, calls, checkable, undetected, lacking);
    }

    /** Everything about one assay's reads that calling a product needs. */
    private record Evidence(List<Site> primerHits, Map<String, Integer> readLengths,
                            Map<String, String> fragments, Map<String, String> sequences,
                            double minSupportFraction) {
        String fragment(String read) {
            return fragments.getOrDefault(read, read);
        }
    }


    /**
     * Keeps only the sites whose full primer lies inside the read. The rules can accept a
     * primer with a few 5' bases beyond the end of the read; the amplicon would then be
     * clipped and undersized. A read-level call must hold the whole product.
     */
    static Hits withContainedHits(Hits reads, Map<String, Integer> readLengths) {
        return reads.filtered(hit -> {
            Integer length = readLengths.get(hit.sequenceId());
            return length != null && hit.fullStart() >= 1 && hit.fullEnd() <= length;
        });
    }

    /** The hits of an assay's forward and reverse primers (not its probe). */
    private static List<Site> pcrPrimerHits(Hits reads, PrimerId.Assay group) {
        if (group == null) {
            return List.of();
        }
        List<String> primers = new ArrayList<>(group.forward());
        primers.addAll(group.reverse());
        return reads.of(primers);
    }

    /** Whether {@code fraction} is a share: from 0 to 1. */
    public static boolean isFraction(double fraction) {
        return fraction >= 0.0 && fraction <= 1.0;
    }

    /** Rejects a support fraction outside 0 to 1. */
    public static double requireFraction(double fraction) {
        if (!isFraction(fraction)) {
            throw new IllegalArgumentException("read support fraction must be between 0 and 1, got: " + fraction);
        }
        return fraction;
    }

    /** {@code fraction} as a whole percent: the share of a product that is not a minority. */
    public static String percent(double fraction) {
        return Math.round(100 * fraction) + "%";
    }

    /**
     * A threshold ({@code --read-min-fraction}) as shown everywhere: to a tenth of a percent, rounded up, without a
     * trailing ".0" (0.3: {@code 30%}; 0.8914: {@code 89.2%}). A minority's share, rounded down to a tenth
     * ({@link #minorityShare}), is then always shown below it. (Rounded to a whole percent, a threshold of 0.8914
     * read "89%", and a share of 41 of 46 reads, 89.1%, under it, read as reaching it.)
     */
    public static String threshold(double fraction) {
        return tenths(fraction, java.math.RoundingMode.CEILING);
    }

    /**
     * The share of a minority product, under the threshold, as shown everywhere: to a tenth of a percent, rounded
     * down, without a trailing ".0" (6 of 44: {@code 13.6%}; 1 of 4: {@code 25%}; 0 of 39: {@code 0%}). Below the
     * threshold, it stays below it in print ({@link #threshold}). One rule, so that the report's rows, its HTML
     * page and a report read back show the same share (13.6% on one, 14% on the other).
     */
    public static String minorityShare(double fraction) {
        return tenths(fraction, java.math.RoundingMode.FLOOR);
    }

    /** {@code fraction} as a percent to a tenth, rounded by {@code mode}, without a trailing ".0". */
    private static String tenths(double fraction, java.math.RoundingMode mode) {
        return tenth(fraction, mode).stripTrailingZeros().toPlainString() + "%";
    }

    /** {@code fraction} as a percent to a tenth, rounded by {@code mode}. */
    private static java.math.BigDecimal tenth(double fraction, java.math.RoundingMode mode) {
        // From its shortest decimal text: in binary, 0.57 is 0.56999..., which rounded down read 56.9%.
        return new java.math.BigDecimal(Double.toString(fraction)).movePointRight(2).setScale(1, mode);
    }

    /**
     * {@code fraction} as a percentage that does not read as reaching {@code threshold} when it
     * does not: 89 of 300 reads (29.67%) against 30% is {@code 29.6%}, not {@code 30%}. Any other
     * share is rounded to a whole percent, as {@link #percent} does. For a share that is not a minority's (one at
     * or over the threshold, or one read's); a minority's is {@link #minorityShare}.
     *
     * <p>Nor does a share that reaches the threshold read as under it: the threshold is shown to a tenth, rounded
     * up ({@link #threshold}), and a whole percent can fall below that (3 of 9 reads against 0.333 read "33%"
     * beside "33.3%", and was no minority). Such a share is given to a tenth: the nearest, or the next one up when
     * the nearest is still under the threshold as shown. With a threshold of whole percents, as the default, every
     * share that reaches it is a whole percent.</p>
     */
    public static String percentBelow(double fraction, double threshold) {
        if (fraction >= threshold) {
            java.math.BigDecimal shown = tenth(threshold, java.math.RoundingMode.CEILING);
            if (java.math.BigDecimal.valueOf(Math.round(100 * fraction)).compareTo(shown) >= 0) {
                return percent(fraction);
            }
            java.math.BigDecimal nearest = tenth(fraction, java.math.RoundingMode.HALF_UP);
            return (nearest.compareTo(shown) >= 0 ? nearest : tenth(fraction, java.math.RoundingMode.CEILING))
                    .stripTrailingZeros().toPlainString() + "%";
        }
        if (Math.round(100 * fraction) < Math.round(100 * threshold)) {
            return percent(fraction);
        }
        // Rounded down to a tenth: below the threshold, it stays below it in print.
        return String.format(java.util.Locale.ROOT, "%.1f%%", Math.floor(1000 * fraction) / 10);
    }

    /** Each product of each assay of {@code rowsByAssay}, its reads counted. */
    private static Map<String, List<Counted>> count(Map<String, List<ReportRow>> rowsByAssay, Hits reads,
                                                    Map<String, PrimerId.Assay> groups,
                                                    Map<String, Integer> readLengths, Map<String, String> fragments,
                                                    Map<String, String> readSequences, double minSupportFraction) {
        Map<String, List<Counted>> counted = new LinkedHashMap<>();
        rowsByAssay.forEach((assay, rows) -> {
            Evidence evidence = new Evidence(pcrPrimerHits(reads, groups.get(assay)), readLengths, fragments,
                    readSequences, minSupportFraction);
            List<Counted> products = new ArrayList<>();
            for (List<ReportRow> productRows : ProductSizes.splitBySize(rows)) {
                products.add(call(assay, productRows, evidence));
            }
            counted.put(assay, products);
        });
        return counted;
    }

    /** The calls of {@code counted}, each with the reads assigned to it. */
    private static Map<String, List<ReadCall>> calls(Map<String, List<Counted>> counted) {
        Map<String, List<ReadCall>> calls = new LinkedHashMap<>();
        counted.forEach((assay, products) -> calls.put(assay, products.stream().map(Counted::call).toList()));
        return calls;
    }

    /**
     * A product of an assay, its reads counted, before the reads that hold it with errors are added
     * ({@link #assignWithErrors}).
     *
     * @param supporting the fragments that hold it whole
     * @param unheld     the informative fragments that do not, with the primer sites at its locus that make them
     *                   informative
     * @param amplicon   its sequence on the representative read, from the forward primer's 5' end to the reverse
     *                   primer's; {@code null} when the read's sequence is not known
     */
    private record Counted(String assay, Set<String> supporting, int informative, int elsewhere,
                           Map<String, List<Site>> unheld, ReportRow row, Set<Integer> sizes,
                           double minSupportFraction, String amplicon, Set<String> withErrors) {
        ReadCall call() {
            return new ReadCall(assay, supporting.size() + withErrors.size(), informative, elsewhere, row, sizes,
                    minSupportFraction, withErrors.size());
        }
    }

    /**
     * Adds to each of an assay's {@code products} the informative fragments that hold no product of the assay and
     * hold this one but for sequencing errors ({@link ReadVersions}).
     */
    private static void assignWithErrors(List<Counted> products, PrimerId.Assay group, PrimerPanel primers,
                                         Map<String, String> sequences) {
        if (products.isEmpty() || group == null) {
            return;
        }
        Set<String> holders = new HashSet<>();
        products.forEach(product -> holders.addAll(product.supporting()));
        List<ReadVersions.Version> versions = new ArrayList<>();
        for (Counted product : products) {
            Map<String, List<ReadVersions.Segment>> unheld = new HashMap<>();
            product.unheld().forEach((fragment, hits) -> {
                List<ReadVersions.Segment> segments = new ArrayList<>();
                for (Site hit : hits) {
                    String sequence = sequences.get(hit.sequenceId());
                    if (sequence != null) {
                        segments.add(segment(sequence, hit, role(hit) == PrimerId.Role.FORWARD));
                    }
                }
                if (!segments.isEmpty()) {
                    unheld.put(fragment, segments);
                }
            });
            ReportRow row = product.row();
            versions.add(new ReadVersions.Version(product.amplicon(), product.informative(), unheld,
                    primers.length(row.forward().primer()), primers.length(row.reverse().primer()), probeSpan(row)));
        }
        List<Set<String>> assigned = ReadVersions.assign(versions, holders);
        for (int i = 0; i < products.size(); i++) {
            products.get(i).withErrors().addAll(assigned.get(i));
        }
    }

    /** The probe's site in the product of {@code row}, as its forward primer reads it; {@code null} for none. */
    static ReadVersions.Span probeSpan(ReportRow row) {
        ReportRow.Probe probe = row.probe();
        if (probe == null || !probe.located()) {
            return null;
        }
        ReportRow.Site site = row.site();
        return site.strand() == '-' ? new ReadVersions.Span(site.end() - probe.end(), site.end() - probe.start() + 1)
                : new ReadVersions.Span(probe.start() - site.start(), probe.end() - site.start() + 1);
    }

    /** A read's bases from a primer site's 5' end, in the primer's direction, upper case. */
    private static ReadVersions.Segment segment(String sequence, Site hit, boolean forward) {
        String bases = hit.plus() ? sequence.substring(hit.fullStart() - 1)
                : Dna.reverseComplement(sequence.substring(0, hit.fullEnd()));
        return new ReadVersions.Segment(forward, bases.toUpperCase(Locale.ROOT));
    }

    /** The product on its representative read, from the forward primer's 5' end to the reverse one's. */
    private static String amplicon(ReportRow row, Map<String, String> sequences) {
        String sequence = sequences.get(row.contig());
        if (sequence == null || row.start() < 1 || row.end() > sequence.length()) {
            return null;
        }
        String bases = sequence.substring(row.start() - 1, row.end()).toUpperCase(Locale.ROOT);
        return row.strand() == '-' ? Dna.reverseComplement(bases) : bases;
    }

    private static Counted call(String assay, List<ReportRow> rows, Evidence evidence) {
        // Evidence is counted per fragment: two unmerged mates of one pair are one molecule.
        Set<String> supporting = new HashSet<>();
        Map<Integer, Set<String>> fragmentsBySize = new TreeMap<>();
        Map<String, int[]> spans = new HashMap<>();
        for (ReportRow row : rows) {
            String read = row.contig();
            supporting.add(evidence.fragment(read));
            fragmentsBySize.computeIfAbsent(row.size(), ignored -> new HashSet<>()).add(evidence.fragment(read));
            spans.putIfAbsent(read, new int[]{row.start(), row.end()});
        }
        Set<Integer> sizes = fragmentsBySize.keySet();
        int shortest = sizes.iterator().next();
        Map<PrimerId.Role, List<String>> flanks = productFlanks(spans, evidence, shortest);

        // Fragments that would have shown the product had they carried it: a read carries a
        // primer at the product's locus and reaches far enough from the primer's 5' end.
        // A read carrying the primer somewhere else in the genome says nothing about the
        // product, however many such places the primer matches. Supporting fragments are
        // informative by definition.
        Set<String> informative = new HashSet<>(supporting);
        Set<String> elsewhere = new HashSet<>();
        // The primer sites at the locus of each informative fragment that does not hold the product: both mates'
        // of a pair, for the reads assigned to it with errors (ReadVersions).
        Map<String, List<Site>> unheld = new HashMap<>();
        for (Site hit : evidence.primerHits()) {
            String fragment = evidence.fragment(hit.sequenceId());
            if (supporting.contains(fragment)
                    || containableLength(hit, evidence.readLengths().get(hit.sequenceId())) < shortest) {
                continue;
            }
            if (atProductLocus(hit, evidence.sequences().get(hit.sequenceId()), shortest, flanks.get(role(hit)))) {
                informative.add(fragment);
                unheld.computeIfAbsent(fragment, ignored -> new ArrayList<>()).add(hit);
            } else {
                elsewhere.add(fragment);
            }
        }
        elsewhere.removeAll(informative);

        // The size shown is the one most reads hold; of two held alike, the smaller. Sizes within GAP are one
        // product with one row, and the row is the size the sample mostly has (it was that of whichever read
        // sorted first: 118 bp for a sample with 10% of 118 and 90% of 125).
        int shown = shortest;
        for (Map.Entry<Integer, Set<String>> entry : fragmentsBySize.entrySet()) {
            if (entry.getValue().size() > fragmentsBySize.get(shown).size()) {
                shown = entry.getKey();
            }
        }
        int size = shown;
        // Representative, among the reads of that size: fewest primer mismatches, then fewest probe mismatches
        // (of the sequences of a degenerate probe found on a read, the one that matches best), then
        // a stable order of reads and of probes.
        ReportRow best = rows.stream()
                .filter(row -> row.size() == size)
                .min(ReportRow.BEST_BOUND
                        .thenComparing(ReportRow::contig)
                        .thenComparing(ReportRow.VARIANT_ORDER))
                .orElseThrow();
        return new Counted(assay, supporting, informative.size(), elsewhere.size(), unheld, best, sizes,
                evidence.minSupportFraction(), amplicon(best, evidence.sequences()), new HashSet<>());
    }

    /**
     * The sequence next to each primer inside the product, as the supporting reads show
     * it: per primer role, the most frequent distinct flanks.
     *
     * @param spans amplicon start and end per supporting read
     */
    private static Map<PrimerId.Role, List<String>> productFlanks(Map<String, int[]> spans, Evidence evidence,
                                                              int shortest) {
        Map<PrimerId.Role, Map<String, Integer>> counts = new HashMap<>();
        for (Site hit : evidence.primerHits()) {
            int[] span = spans.get(hit.sequenceId());
            String sequence = evidence.sequences().get(hit.sequenceId());
            if (span == null || sequence == null) {
                continue;
            }
            // The hit that bounds the amplicon, not another copy of the primer on the read.
            boolean bounds = hit.plus() ? hit.fullStart() == span[0] : hit.fullEnd() == span[1];
            String flank = bounds ? flank(sequence, hit, flankLength(hit, shortest)) : null;
            if (flank != null) {
                counts.computeIfAbsent(role(hit), ignored -> new HashMap<>()).merge(flank, 1, Integer::sum);
            }
        }
        Map<PrimerId.Role, List<String>> flanks = new HashMap<>();
        counts.forEach((role, byFlank) -> flanks.put(role, byFlank.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_REFERENCE_WINDOWS)
                .map(Map.Entry::getKey)
                .toList()));
        return flanks;
    }

    /**
     * Whether the read carries the primer at the product's locus: the bases following
     * the primer resemble those of a supporting read. A read that cannot be judged (no
     * sequence, nothing to compare with, too few bases between the primers) counts as
     * being at the locus, which is the cautious side: it can only lower the support.
     */
    private static boolean atProductLocus(Site hit, String sequence, int shortest, List<String> flanks) {
        if (sequence == null || flanks == null || flanks.isEmpty()) {
            return true;
        }
        String flank = flank(sequence, hit, flankLength(hit, shortest));
        if (flank == null) {
            return true;
        }
        for (String reference : flanks) {
            int length = Math.min(flank.length(), reference.length());
            if (editDistance(flank, reference, length) <= (int) (MAX_LOCUS_DIVERGENCE * length)) {
                return true;
            }
        }
        return false;
    }

    /** Bases compared after a primer: up to {@link #LOCUS_WINDOW}, within the shortest product. */
    private static int flankLength(Site hit, int shortest) {
        return Math.min(LOCUS_WINDOW, shortest - hit.oligoLength());
    }

    /**
     * The {@code length} bases following the primer's 3' end, read in the primer's
     * direction, or {@code null} when there are too few to judge by or the read ends first.
     */
    static String flank(String sequence, Site hit, int length) {
        if (length < MIN_LOCUS_WINDOW) {
            return null;
        }
        if (hit.plus()) {
            int from = hit.fullEnd();
            return from + length > sequence.length() ? null
                    : sequence.substring(from, from + length).toUpperCase(Locale.ROOT);
        }
        int to = hit.fullStart() - 1;
        return to - length < 0 || to > sequence.length() ? null
                : Dna.reverseComplement(sequence.substring(to - length, to).toUpperCase(Locale.ROOT));
    }


    /** Edit distance between the first {@code length} bases of two sequences. */
    static int editDistance(String a, String b, int length) {
        int[] previous = new int[length + 1];
        int[] current = new int[length + 1];
        for (int j = 0; j <= length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= length; i++) {
            current[0] = i;
            for (int j = 1; j <= length; j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[length];
    }

    /** The role of the primer a hit belongs to. */
    private static PrimerId.Role role(Site hit) {
        PrimerId.Role role = PrimerId.roleOf(hit.oligoId());
        if (role == null) {
            throw new IllegalArgumentException("Not a primer ID of the <assay>-F/-R/-P convention: " + hit.oligoId());
        }
        return role;
    }

    /**
     * Longest amplicon starting at this primer's 5' end that fits in the read. Hits are
     * already restricted to primers fully inside the read ({@link #withContainedHits}).
     */
    static int containableLength(Site hit, Integer readLength) {
        if (readLength == null) {
            return 0;
        }
        return hit.toSequenceEnd(readLength);
    }

    /**
     * The report row for a read-level call: the representative read's row, with the
     * description saying where the call comes from.
     */
    public static ReportRow reportRow(ReadCall call) {
        return reportRow(call, false);
    }

    /**
     * As {@link #reportRow(ReadCall)}.
     *
     * @param assembledLessWell whether the mini-assembly reports the product, with primer sites that pair
     *                          less well than the reads'
     */
    static ReportRow reportRow(ReadCall call, boolean assembledLessWell) {
        String original = call.row().contigDescription();
        return call.row().calledFrom(
                // The share as the description gives it: under the threshold, it does not read as reaching it.
                new ReportRow.Source.Reads(call.supportingReads(), call.informativeReads(), call.share(),
                        call.isMinority()),
                ROW_PREFIX + ": complete amplicon in " + call.supportSummary()
                        + (call.isMinority() ? ", a minority product (under " + threshold(call.minSupportFraction())
                        + " of the informative reads)" : "")
                        + (assembledLessWell ? ", in the mini-assembly only with primer sites that pair less well"
                                : ", not in the mini-assembly")
                        + (original.isEmpty() ? "" : "; representative read " + original));
    }
}
