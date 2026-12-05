package ca.canada.inspection.pcr;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * One product as {@code report.tsv} lists it: an amplicon of one primer pair on one
 * contig (or read), with the probe that confirms it when the assay has one, and where the
 * call comes from. Products are passed between the steps of a run as these, and turned into
 * text only when the report is written (by {@code report.ReportColumn}).
 *
 * @param assay   the {@code Gene} column
 * @param site    where the amplicon lies
 * @param forward how the forward primer binds
 * @param reverse how the reverse primer binds
 * @param probe   the probe within the amplicon ({@link Probe#detected} or not), or {@code null} for an assay
 *                without one
 * @param source  what the call was made on: a contig of the assembly, reads, or extended reads
 */
public record ReportRow(String sample, String assay, Site site, Binding forward, Binding reverse, Probe probe,
                        Source source) {

    public ReportRow {
        Objects.requireNonNull(site, "site");
        Objects.requireNonNull(forward, "forward");
        Objects.requireNonNull(reverse, "reverse");
        Objects.requireNonNull(source, "source");
    }

    /**
     * Where an amplicon lies.
     *
     * @param start       first base of the amplicon on the contig ({@code GenomeLocation})
     * @param end         last base of the amplicon on the contig
     * @param contig      the contig (or read) it lies on
     * @param description the {@code Contig Description} column: the contig's FASTA description,
     *                    or for a call from reads what it rests on
     * @param strand      {@code +} when the forward primer matches the plus strand
     */
    public record Site(int start, int end, int size, String contig, String description, char strand) {
    }

    /**
     * How one primer binds.
     *
     * @param mismatches mismatches and indels, as the report gives them ({@link ca.canada.inspection.model.Site#primerMismatches})
     * @param threePrime mismatches in the primer's 3' window
     * @param unpaired   bases at the primer's 5' end that do not pair with the template
     * @param tm         the Tm of the primer on its site, °C, as the Tm gate worked it out (since 2.0); {@code NaN}
     *                   without the gate
     * @param sequence   the primer's bases as it is read on its site, upper case: of a degenerate primer, the
     *                   sequence found there; empty when not known (a row read back from a report, which does
     *                   not hold it)
     * @param flagged    the 3' penalty of a flagged site (since 3.1: the 3' rule refuses it, the flag line
     *                   {@code --3p-flag-penalty} keeps it); 0 for a site the 3' rule accepts
     */
    public record Binding(String primer, int mismatches, int threePrime, int unpaired, double tm, String sequence,
                          int flagged) {
        /** A binding on a site the 3' rule accepts. */
        public Binding(String primer, int mismatches, int threePrime, int unpaired, double tm, String sequence) {
            this(primer, mismatches, threePrime, unpaired, tm, sequence, 0);
        }

        /** A binding whose sequence is not known. */
        public Binding(String primer, int mismatches, int threePrime, int unpaired, double tm) {
            this(primer, mismatches, threePrime, unpaired, tm, "");
        }

        /** A binding whose Tm was not worked out. */
        public Binding(String primer, int mismatches, int threePrime, int unpaired) {
            this(primer, mismatches, threePrime, unpaired, Double.NaN);
        }
    }

    /**
     * A probe hit within the amplicon.
     *
     * @param start first base of the probe on the contig
     * @param end   last base
     */
    /**
     * A probe's site in a product: from {@code start} to {@code end}, {@code size} bases. On a circle a site
     * across the origin ends on the circle's start ({@code end < start}), as a product does.
     */
    /**
     * @param detected whether the rules accept the site: the probe detects the product. A product of an assay
     *                 with a probe whose probe has no accepted site in it is reported too (since 3.0), with the
     *                 probe's best rejected site there, or without a site when none was found
     *                 ({@link #notDetected}); the assay is then not detected in the sample
     */
    public record Probe(String id, int start, int end, int mismatches, int size, double tm, boolean detected) {
        /** A site the rules accept. */
        public Probe(String id, int start, int end, int mismatches, int size, double tm) {
            this(id, start, end, mismatches, size, tm, true);
        }

        /** The probe {@code id} without a site in the product: not detected, and no site of it was found there. */
        public static Probe notDetected(String id) {
            return new Probe(id, 0, 0, 0, 0, Double.NaN, false);
        }

        /** Whether the probe has a site in the product, accepted or not: its place, mismatches and Tm are known. */
        public boolean located() {
            return size > 0;
        }

        /** A site whose Tm was not worked out. */
        public Probe(String id, int start, int end, int mismatches, int size) {
            this(id, start, end, mismatches, size, Double.NaN);
        }

        /** A site of {@code end - start + 1} bases. */
        public Probe(String id, int start, int end, int mismatches) {
            this(id, start, end, mismatches, end - start + 1);
        }
    }

    /** What a call was made on. */
    public sealed interface Source {
        /** A contig of the sample's assembly: a FASTA input. */
        Source ASSEMBLY = new Assembly(false);

        /** A contig of the mini-assembly of a FASTQ sample's baited reads (since 2.1; before, {@link #ASSEMBLY}). */
        Source MINI_ASSEMBLY = new Assembly(true);

        /**
         * A contig of the sample's assembly, or of the mini-assembly of its baited reads.
         *
         * @param mini    whether the contig is of the mini-assembly Tadpole made of a FASTQ sample's baited reads
         * @param support for a product of the mini-assembly that reads hold whole, how many hold this version of
         *                it and how many could (since 3.0): a contig is built of the reads of every version of a
         *                locus, and says nothing of each one's share; {@code null} for any other contig's product
         */
        record Assembly(boolean mini, Reads support) implements Source {
            /** A contig's product without the reads' counts of it. */
            public Assembly(boolean mini) {
                this(mini, null);
            }
        }

        /**
         * Reads that each hold the whole amplicon (a FASTQ read-level call).
         *
         * @param supporting  reads or read pairs holding the amplicon
         * @param informative reads that could have held it
         * @param percent     their share, as the report writes it (e.g. {@code 63%})
         * @param minority    whether that share is under the one a call needs ({@code --read-min-fraction}): the
         *                    product is listed, labelled a minority product, and does not make its assay positive
         *                    (since 3.0; before, it was not reported)
         */
        record Reads(int supporting, int informative, String percent, boolean minority) implements Source {
            /** A call the reads holding it are enough for: not a minority. */
            public Reads(int supporting, int informative, String percent) {
                this(supporting, informative, percent, false);
            }
        }

        /**
         * Reads extended through the reads baited in rounds (a FASTQ read-extension call).
         *
         * @param forwardClosing extended reads seeded from the forward primer that reach the reverse one
         * @param forwardSeeds   reads seeded from the forward primer
         */
        record Extension(int forwardClosing, int forwardSeeds, int reverseClosing, int reverseSeeds)
                implements Source {
        }
    }

    /**
     * Which of several rows of one product best shows how the oligos bind: fewest primer
     * mismatches, then fewest probe mismatches, then fewest primer bases unpaired at the 5' end.
     * A degenerate oligo is searched as several variants, and more than one can hit the same
     * place with a site the rules accept; the variant that matches best is the one to show. A
     * mismatch at a primer's first bases counts as an unpaired base, not a mismatch
     * ({@code AmpliconOptions.FIVE_PRIME_FREE}): without the last rule, such a variant tied with one that
     * pairs over its whole length. Rows that compare equal still differ (another read, another
     * variant): callers add their own order after this one, and end it with {@link #VARIANT_ORDER}.
     */
    public static final Comparator<ReportRow> BEST_BOUND = Comparator
            .comparingInt((ReportRow row) -> row.forwardMismatches() + row.reverseMismatches())
            .thenComparingInt(ReportRow::probeMismatches)
            .thenComparingInt(row -> row.forwardUnpaired() + row.reverseUnpaired());

    /**
     * A last, arbitrary but fixed order among rows that differ only by which variant of a
     * degenerate primer or probe they name, so that the same run always shows the same one.
     */
    public static final Comparator<ReportRow> VARIANT_ORDER = Comparator
            .comparing(ReportRow::forwardPrimer)
            .thenComparing(ReportRow::reversePrimer)
            .thenComparing(ReportRow::probeId);

    /**
     * Among rows of one product, the one whose probe site comes first from the product's start (on a circle,
     * past its origin after the sites before it): two sites of the probe in one product, equally bound, showed
     * the one the search listed first.
     */
    public static final Comparator<ReportRow> PROBE_FIRST = Comparator.comparingLong(row -> row.probe() == null ? 0
            : row.probe().start() >= row.start() ? row.probe().start() - (long) row.start()
            : Integer.MAX_VALUE + (long) row.probe().start());

    /**
     * How an oligo's site differs from it, in words, the differences it has only: {@code 2 mismatches and
     * indels}, {@code 1 unpaired 5' base}; none for a perfect site. The one wording of the no-product report and
     * the gel.
     */
    public static List<String> differences(int mismatches, int unpaired) {
        List<String> parts = new ArrayList<>();
        if (mismatches > 0) {
            parts.add(mismatches + (mismatches == 1 ? " mismatch or indel" : " mismatches and indels"));
        }
        if (unpaired > 0) {
            parts.add(unpaired + " unpaired 5' base" + (unpaired == 1 ? "" : "s"));
        }
        return parts;
    }

    public int start() {
        return site.start();
    }

    public int end() {
        return site.end();
    }

    public int size() {
        return site.size();
    }

    public String contig() {
        return site.contig();
    }

    public String contigDescription() {
        return site.description();
    }

    public char strand() {
        return site.strand();
    }

    public String forwardPrimer() {
        return forward.primer();
    }

    /** How the primers of a product came together. */
    public enum Pairing {
        /** An assay's forward and reverse primer, as designed. */
        DESIGNED,
        /** One primer role alone (forward with forward, reverse with reverse): an inverted repeat. */
        ONE_PRIMER,
        /** Primers of two assays that share a reaction ({@code mix=}). */
        TWO_ASSAYS
    }

    /**
     * How this product's primers came together, from their IDs: in {@code forwardPrimer} the one on the
     * plus strand for a product that is not {@link Pairing#DESIGNED}.
     */
    public Pairing pairing() {
        PrimerId first = PrimerId.parse(forward.primer());
        PrimerId second = PrimerId.parse(reverse.primer());
        if (first == null || second == null) {
            return Pairing.DESIGNED;
        }
        if (!first.assay().equals(second.assay())) {
            return Pairing.TWO_ASSAYS;
        }
        return first.role() == second.role() ? Pairing.ONE_PRIMER : Pairing.DESIGNED;
    }

    public String reversePrimer() {
        return reverse.primer();
    }

    public int forwardMismatches() {
        return forward.mismatches();
    }

    public int reverseMismatches() {
        return reverse.mismatches();
    }

    public int forwardThreePrime() {
        return forward.threePrime();
    }

    public int reverseThreePrime() {
        return reverse.threePrime();
    }

    public int forwardUnpaired() {
        return forward.unpaired();
    }

    public int reverseUnpaired() {
        return reverse.unpaired();
    }

    /** The {@code GenomeLocation} column: {@code start-end}. */
    public String location() {
        return site.start() + "-" + site.end();
    }

    /** The probe ID, or the empty string when the row has none. */
    public String probeId() {
        return probe == null ? "" : probe.id();
    }

    /** The Tm of the forward primer on its site, °C; {@code NaN} without the Tm gate. */
    public double forwardTm() {
        return forward.tm();
    }

    /** The Tm of the reverse primer on its site, °C; {@code NaN} without the Tm gate. */
    public double reverseTm() {
        return reverse.tm();
    }

    /** The Tm of the probe on its site, °C; {@code NaN} without the Tm gate or a probe. */
    public double probeTm() {
        return probe == null ? Double.NaN : probe.tm();
    }

    /**
     * Whether the product is detected: always, for an assay without a probe; for an assay with one, when the
     * probe has an accepted site in the product. A product that is not detected is reported, but does not make its
     * assay positive.
     */
    public boolean detected() {
        return probe == null || probe.detected();
    }

    /** The probe mismatches; 0 when the row has no probe. */
    public int probeMismatches() {
        return probe == null ? 0 : probe.mismatches();
    }

    /** The same amplicon, called on {@code called}. */
    public ReportRow withSource(Source called) {
        return new ReportRow(sample, assay, site, forward, reverse, probe, called);
    }

    /**
     * Whether the product is one a minority of the reads holds ({@link Source.Reads#minority}; called from reads,
     * or on a contig of the mini-assembly): listed with its support, it is neither a positive nor a negative of its
     * assay.
     */
    public boolean minority() {
        Source.Reads support = readSupport();
        return support != null && support.minority();
    }

    /**
     * The reads that hold the product and those that could: of a product called from reads, and of one of the
     * mini-assembly that reads hold whole; {@code null} for any other product.
     */
    public Source.Reads readSupport() {
        return switch (source) {
            case Source.Reads reads -> reads;
            case Source.Assembly assembly -> assembly.support();
            case Source.Extension extension -> null;
        };
    }

    /**
     * Whether the product counts for its assay: its probe detects it (or the assay has none), it is not a
     * minority product, it is not the product of one primer alone (since 3.0: one primer binding in both
     * directions makes a product, listed, that is not the one its assay was designed to give; counted, it made
     * the sample positive for the assay, beside a row saying the assay's own pair gave none), and no primer site of
     * it is a flagged one ({@link #threePrime}, since 3.1).
     */
    public boolean counted() {
        return detected() && !minority() && pairing() != Pairing.ONE_PRIMER && !threePrime();
    }

    /**
     * The 3' penalty of the product's flagged primer site, the higher of two (since 3.1, {@code --3p-flag-penalty}):
     * the 3' rule refuses it, the flag line keeps it; 0 for a product whose primer sites the 3' rule accepts.
     */
    public int threePrimePenalty() {
        return Math.max(forward.flagged(), reverse.flagged());
    }

    /**
     * Whether a primer site of the product is a flagged one ({@link #threePrimePenalty}, since 3.1): the Tm allows
     * the product and the 3' rule alone refuses it. Listed, it does not count for its assay: a reaction may make it
     * late or weakly, or not at all.
     */
    public boolean threePrime() {
        return threePrimePenalty() > 0;
    }

    /** The same amplicon, confirmed by this probe. */
    public ReportRow withProbe(Probe confirming) {
        return new ReportRow(sample, assay, site, forward, reverse, confirming, source);
    }

    /**
     * The same amplicon as a call from reads reports it: made on {@code callSource}, with
     * {@code description} (what the call rests on) as its {@code Contig Description}.
     */
    public ReportRow calledFrom(Source callSource, String description) {
        Site described = new Site(site.start(), site.end(), site.size(), site.contig(), description, site.strand());
        return new ReportRow(sample, assay, described, forward, reverse, probe, callSource);
    }
}
