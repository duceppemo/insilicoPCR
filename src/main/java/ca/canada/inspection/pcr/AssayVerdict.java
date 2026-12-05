package ca.canada.inspection.pcr;

import ca.canada.inspection.pcr.FastqDiagnostics.Finding;

import java.util.OptionalInt;
import java.util.Set;

/**
 * What a sample shows for an assay, all things considered: its products and their sizes, and
 * without any, what the reads or the assembly say. The one place this is decided; the HTML
 * report draws it.
 *
 * @param kind what the sample shows
 * @param note why, when that needs saying; empty otherwise
 */
public record AssayVerdict(Kind kind, String note) {

    /** What a sample shows for an assay. */
    public enum Kind {
        /** A product of the size the assay declares as its target. */
        TARGET,
        /** A product of an assay that declares no size: amplified, size left to the reader. */
        AMPLIFIED,
        /** Only a product the assay is known to give besides its target. */
        OTHER,
        /** Only a product of a size the primer file does not declare. */
        UNEXPECTED,
        /**
         * Only products that one of the assay's primers makes alone (since 3.0): listed, not the product of its
         * primer pair, and not a positive. Decided where the products are known ({@code HtmlReport.cell}).
         */
        ONE_PRIMER,
        /**
         * Products a minority of the reads holds, and none that counts (FASTQ input, since 3.0): listed, the assay
         * is neither positive nor negative. Decided where the products are known ({@code HtmlReport.cell}).
         */
        MINORITY,
        /**
         * Products whose primer sites the Tm allows and the 3' rule alone refuses (a flagged site, since 3.1,
         * {@code --3p-flag-penalty}), and none that counts: listed, the assay is neither positive nor negative. A
         * reaction may make them late or weakly, or not at all. Decided where the products are known
         * ({@code HtmlReport.cell}).
         */
        THREE_PRIME,
        /** A complete amplicon in too few of the reads to be reported (FASTQ input): in one read. */
        INCONCLUSIVE,
        /** Extended reads join the primers, but read pairs do not confirm the product (FASTQ input). */
        UNCONFIRMED,
        /** No product on any one contig, but the primers point off contig ends (FASTA input). */
        ACROSS_ENDS,
        /** No product, and the reads could not have shown one of the declared size (FASTQ input). */
        UNCHECKED,
        /**
         * Products, none of which its probe detects (since 3.0): the primers make a product, the assay does not
         * detect it. Decided where the products are known ({@code HtmlReport.cell}), not in {@link #of}.
         */
        NOT_DETECTED,
        /** No product. */
        NONE;

        /** How the kinds are grouped wherever they are counted or listed together. */
        public enum Group {
            /** A product that makes the sample positive for the assay. */
            POSITIVE,
            /** Products, none that is the assay's target: of another size, or made by one primer alone. */
            OTHER_SIZE,
            /**
             * A product the evidence shows that does not make the sample positive: not reported, a minority's, or
             * one the 3' rule alone refuses.
             */
            WITHHELD,
            /** No product reported or withheld. */
            NEGATIVE
        }

        public Group group() {
            return switch (this) {
                case TARGET, AMPLIFIED -> Group.POSITIVE;
                case OTHER, UNEXPECTED, ONE_PRIMER -> Group.OTHER_SIZE;
                case MINORITY, THREE_PRIME, INCONCLUSIVE, UNCONFIRMED -> Group.WITHHELD;
                case ACROSS_ENDS, UNCHECKED, NOT_DETECTED, NONE -> Group.NEGATIVE;
            };
        }

        /** Whether the sample counts as positive for the assay. */
        public boolean isPositive() {
            return group() == Group.POSITIVE;
        }

        /**
         * Whether a product of this size label decides this kind, so that its size is the one
         * shown: every product of an assay that declares no size ({@code label} is then
         * {@code null}), the products of the matching label otherwise.
         */
        public boolean decidedBy(ExpectedSizes.Label label) {
            return this == AMPLIFIED || (label != null && this == of(label));
        }

        /** The kind a product of this size label gives on its own. */
        public static Kind of(ExpectedSizes.Label label) {
            return switch (label) {
                case TARGET -> TARGET;
                case OTHER -> OTHER;
                case UNEXPECTED -> UNEXPECTED;
            };
        }
    }

    /**
     * @param products how many products the sample has for the assay
     * @param labels   what their sizes are for the assay ({@link ExpectedSizes#label}), those that
     *                 have one; empty when the assay declares no size
     * @param finding  what the reads say (FASTQ input), or {@code null}
     * @param split    where a product could span contigs (FASTA input), or {@code null}
     */
    public static AssayVerdict of(String assay, int products, Set<ExpectedSizes.Label> labels, ExpectedSizes sizes,
                                  Finding finding, SplitAcrossContigs.Split split) {
        if (products > 0) {
            if (labels.isEmpty()) {
                return new AssayVerdict(Kind.AMPLIFIED, "");
            }
            if (labels.contains(ExpectedSizes.Label.TARGET)) {
                return new AssayVerdict(Kind.TARGET, "");
            }
            return new AssayVerdict(labels.contains(ExpectedSizes.Label.OTHER) ? Kind.OTHER : Kind.UNEXPECTED, "");
        }
        if (split != null) {
            return new AssayVerdict(Kind.ACROSS_ENDS, split.note() + " Check with a more complete assembly.");
        }
        if (finding == null) {
            return new AssayVerdict(Kind.NONE, "");
        }
        // Every status named: a new one must be placed here, not fall through to "no product".
        return switch (finding.status()) {
            case WEAK_READ_SUPPORT -> new AssayVerdict(Kind.INCONCLUSIVE, "Not reported: " + finding.readDetail());
            case EXTENSION_NOT_SUPPORTED_BY_PAIRS, EXTENSION_THROUGH_UNRESOLVED_REPEAT ->
                    new AssayVerdict(Kind.UNCONFIRMED, "Not reported: " + finding.readDetail());
            // The reads were extended, so the product's length is no longer what hides it.
            case NOT_CLOSED_BY_EXTENSION ->
                    new AssayVerdict(Kind.NONE, "Both primers are in the reads: " + finding.readDetail());
            // A product through a tandem repeat is neither shown nor ruled out by the reads.
            case EXTENSION_IN_TANDEM_REPEAT -> new AssayVerdict(Kind.UNCHECKED, "Both primers are in the reads, but "
                    + finding.readDetail() + ". Confirm on an assembly of long reads, or by PCR.");
            case NOT_IN_READS -> notInReads(assay, sizes, finding);
            // A called assay has a product row, decided above; only some primers in the reads is no product.
            case CALLED_FROM_READS, CALLED_BY_EXTENSION, PARTIAL_BAIT -> new AssayVerdict(Kind.NONE, "");
            // The product is in the report, marked: the cell says it is not detected (HtmlReport.NOT_DETECTED).
            case PRODUCT_NOT_DETECTED -> new AssayVerdict(Kind.NONE, "");
            // Likewise a minority product: the cell is decided by the product, which the report lists.
            case MINORITY_PRODUCT -> new AssayVerdict(Kind.NONE, "");
        };
    }

    /** The declared product may be longer than a read can hold: its absence from reads then proves nothing. */
    private static AssayVerdict notInReads(String assay, ExpectedSizes sizes, Finding finding) {
        OptionalInt target = sizes.smallestTarget(assay);
        if (target.isPresent() && target.getAsInt() > finding.checkableLength()) {
            return new AssayVerdict(Kind.UNCHECKED, "Both primers are in the reads, but the mini-assembly"
                    + " did not join them, and a product of the declared size (" + sizes.describe(assay)
                    + ") is longer than any read could hold (" + finding.checkableLength()
                    + " bp). Confirm on an assembly of the reads.");
        }
        return new AssayVerdict(Kind.NONE, "");
    }
}
