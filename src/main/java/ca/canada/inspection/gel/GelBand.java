package ca.canada.inspection.gel;

import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.ReportRow;

/**
 * Metadata for one predicted PCR amplicon displayed as a synthetic gel band.
 *
 * @param sizeCheck what its size is for its assay, as the report's {@value ExpectedSizes#COLUMN}
 *                  column says; {@code null} when the assay declares no size, or the report has
 *                  no such column
 * @param row       the report's row of the amplicon: how its oligos bind and what it was called on;
 *                  {@code null} for a band made without one
 */
public record GelBand(
        String sampleName,
        String geneName,
        int ampliconSize,
        ExpectedSizes.Label sizeCheck,
        ReportRow.Pairing pairing,
        ReportRow row
) {
    public GelBand {
        sampleName = clean(sampleName, "Unknown sample");
        geneName = clean(geneName, "Unknown gene");
        if (ampliconSize < 0) {
            throw new IllegalArgumentException("ampliconSize must be >= 0");
        }
        pairing = pairing == null ? ReportRow.Pairing.DESIGNED : pairing;
    }

    /**
     * Whether the product is detected ({@link ReportRow#detected}): not, for a product of an assay with a probe
     * whose probe has no accepted site in it. Such a product is a band all the same, since the primers make it,
     * and is drawn in a colour of its own. A band without its report row is detected.
     */
    public boolean detected() {
        return row == null || row.detected();
    }

    /**
     * Whether the product is one a minority of the reads holds ({@link ReportRow#minority}): it has a band, drawn
     * in a colour of its own. A band without its report row is none.
     */
    public boolean minority() {
        return row != null && row.minority();
    }

    /**
     * Whether the product is one that a primer makes alone ({@link ReportRow.Pairing#ONE_PRIMER}): it has a band,
     * since a tube would give it, drawn in a colour of its own, since it is not its assay's product.
     */
    public boolean onePrimer() {
        return pairing == ReportRow.Pairing.ONE_PRIMER;
    }

    /**
     * Whether a primer site of the product is one the 3' rule alone refuses ({@link ReportRow#threePrime}, since
     * 3.1): it has a band, since the Tm allows it, drawn in a colour of its own. A band without its report row is
     * none.
     */
    public boolean threePrime() {
        return row != null && row.threePrime();
    }

    /**
     * Whether the band is drawn in its assay's or its size check's colour: detected, no minority product, not the
     * product of one primer alone, and none the 3' rule alone refuses (as the report counts a product for its
     * assay).
     */
    public boolean counted() {
        return detected() && !minority() && !onePrimer() && !threePrime();
    }

    /** The band of a report's row, its size checked as {@code sizeCheck} says. */
    public static GelBand of(ReportRow row, ExpectedSizes.Label sizeCheck) {
        return new GelBand(row.sample(), row.assay(), row.size(), sizeCheck, row.pairing(), row);
    }

    /** An amplicon of its assay's forward and reverse primer, without its report row. */
    public GelBand(String sampleName, String geneName, int ampliconSize, ExpectedSizes.Label sizeCheck) {
        this(sampleName, geneName, ampliconSize, sizeCheck, ReportRow.Pairing.DESIGNED, null);
    }

    /**
     * What made it, as the report tags it: "one primer" (one primer alone, at an inverted repeat), "two assays"
     * (primers of two assays sharing a reaction), or empty for an assay's own pair.
     */
    String pairingTag() {
        return switch (pairing) {
            case DESIGNED -> "";
            case ONE_PRIMER -> "one primer";
            case TWO_ASSAYS -> "two assays";
        };
    }

    /** An amplicon whose size is not checked against a declared one. */
    public GelBand(String sampleName, String geneName, int ampliconSize) {
        this(sampleName, geneName, ampliconSize, null);
    }

    private static String clean(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.strip();
    }
}
