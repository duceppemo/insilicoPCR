package ca.canada.inspection.gel;

import java.util.function.Function;

/** How the bands of a gel are coloured, and so which bands of one size are drawn apart. */
enum GelColorMode {
    /** Black bands, as on a stained gel: amplicons of one size are one band. */
    BLACK("Black", null, band -> ""),
    /**
     * Each band in its assay's colour, with a gene legend. A product that does not count for its assay
     * ({@link GelBand#counted}) is drawn apart, in the colour of its kind ({@link GelColors#apartName}): not
     * detected by its probe, made by one primer alone, or held by a minority of the reads.
     */
    GENE("By assay", "Assay legend", band -> band.counted() ? band.geneName()
            : band.geneName() + " " + GelColors.apartName(band)),
    /**
     * Each band by what its size is for its assay (the report's {@code SizeCheck}): target,
     * other known product, unexpected, or no size declared; with a legend of these. A product that does not count
     * for its assay ({@link GelBand#counted}) is none of them: it has the colour of its kind.
     */
    SIZE_CHECK("By size check", "Size check", band -> band.counted() ? GelColors.sizeCheckName(band.sizeCheck())
            : GelColors.apartName(band));

    private final String label;
    private final String legendTitle;
    private final Function<GelBand, String> group;

    GelColorMode(String label, String legendTitle, Function<GelBand, String> group) {
        this.label = label;
        this.legendTitle = legendTitle;
        this.group = group;
    }

    /** The legend's title; {@code null} for no legend. */
    String legendTitle() {
        return legendTitle;
    }

    /**
     * What sets a band's colour: amplicons of one size that differ in it are drawn as bands
     * apart, so that no colour hides another.
     */
    String group(GelBand band) {
        return group.apply(band);
    }

    @Override
    public String toString() {
        return label;
    }
}
