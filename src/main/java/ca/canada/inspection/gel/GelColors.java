package ca.canada.inspection.gel;

import ca.canada.inspection.pcr.AssayVerdict;
import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.report.HtmlReport;
import javafx.scene.paint.Color;

import java.util.Collection;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Shared gene color palette for the interactive gel viewer and the PNG export. */
public final class GelColors {

    /**
     * Colorblind-aware categorical palette (matplotlib "tab10", but for its tenth colour: a dark indigo in place
     * of the grey, which read like the dark grey of a product its probe does not detect, {@link #NOT_DETECTED}).
     */
    public static final Color[] PALETTE = {
            Color.rgb(31, 119, 180), Color.rgb(214, 39, 40), Color.rgb(44, 160, 44),
            Color.rgb(255, 127, 14), Color.rgb(148, 103, 189), Color.rgb(23, 190, 207),
            Color.rgb(140, 86, 75), Color.rgb(227, 119, 194), Color.rgb(188, 189, 34),
            Color.rgb(57, 59, 121)
    };

    private GelColors() {
    }

    /**
     * The colour of the {@code index}-th gene: the palette's, then further hues spread by the golden
     * angle, so that genes past the tenth do not share a colour (and a legend entry) with another.
     */
    static Color color(int index) {
        if (index < PALETTE.length) {
            return PALETTE[index];
        }
        return Color.hsb((index * 137.508) % 360, 0.65, 0.80);
    }

    /**
     * The colours of the size check, as the HTML report shows it: target green, another known
     * product amber, unexpected red, and blue for an assay that declares no size.
     */
    private static final Map<ExpectedSizes.Label, Color> SIZE_CHECK = new EnumMap<>(Map.of(
            ExpectedSizes.Label.TARGET, Color.web("#008300"),
            ExpectedSizes.Label.OTHER, Color.web("#fab219"),
            ExpectedSizes.Label.UNEXPECTED, Color.web("#d03b3b")));
    private static final Color NO_SIZE_DECLARED = Color.web("#2a78d6");

    /**
     * The colour of a product its probe does not detect ({@link GelBand#detected}), whichever way the bands are
     * coloured: a dark grey, which is no assay's colour and no size check's. The band is there, since the primers
     * make the product; the colour says the assay is not detected.
     */
    static final Color NOT_DETECTED = Color.web("#4d4d4d");
    /** What the legend calls such products; listed only when the gel has one. */
    static final String NOT_DETECTED_NAME = "Probe not detected";
    /**
     * The colour of a minority product ({@link GelBand#minority}): a light grey, a faint band, which is no assay's
     * colour and no size check's. The band is there, since some reads hold the product; the colour says they are
     * a minority, and the assay neither positive nor negative.
     */
    static final Color MINORITY = Color.web("#a6a6a6");
    /** What the legend calls such products; listed only when the gel has one. */
    static final String MINORITY_NAME = "Minority product";

    /**
     * The colour of a product that one primer makes alone ({@link GelBand#onePrimer}), since 3.0: a grey, which is
     * no assay's colour and no size check's, and the band is drawn hollow ({@link #hollow}). The band is there,
     * since a tube would give it; its look says it is not the product of its assay's primer pair (in the size
     * check's colours it was "Target size" green, the report's name for a positive, beside a report that calls
     * it none).
     */
    static final Color ONE_PRIMER = Color.web("#5c5c5c");

    /**
     * Whether a band, or a legend's swatch, of {@code color} is drawn hollow: its outline, and no fill. The
     * products of one primer alone are, as their cell in the report's grid has a dashed outline. A third grey
     * could not be told from the other two once drawn: a band is a shade of its colour, lighter or darker with
     * its size, and the shades of three greys run into each other (a product its probe does not detect at 15 kb
     * and one of one primer alone at 100 bp came out the same grey).
     */
    static boolean hollow(Color color) {
        return ONE_PRIMER.equals(color);
    }

    /** What the legend calls such products, as the HTML report names their cell; listed only when the gel has one. */
    static final String ONE_PRIMER_NAME = "One primer alone";

    /**
     * The colour of a product the 3' rule alone refuses ({@link GelBand#threePrime}, since 3.1): a greyish tan, of
     * low saturation, which is no assay's colour (the palette's and the hues past it are saturated) and no size
     * check's, and no grey: a fourth grey could not be told from the others. The band is there, since the Tm allows
     * it; its colour says a reaction may make it late or weakly, or not at all.
     */
    static final Color THREE_PRIME = Color.web("#a08c64");
    /** What the legend calls such products, as the HTML report names their cell; listed only when the gel has one. */
    static final String THREE_PRIME_NAME = "3' mismatch";

    /** The name of the colour a band has for what it is, not for its assay or its size; {@code null} for none. */
    static String apartName(GelBand band) {
        // What the product is before how many reads hold it, as the report's grid has it.
        return !band.detected() ? NOT_DETECTED_NAME : band.onePrimer() ? ONE_PRIMER_NAME
                : band.minority() ? MINORITY_NAME : band.threePrime() ? THREE_PRIME_NAME : null;
    }

    /**
     * The name of a size check in the legend, as the HTML report names its outcome: "Amplified"
     * for an assay that declares no size.
     */
    static String sizeCheckName(ExpectedSizes.Label label) {
        AssayVerdict.Kind kind = label == null ? AssayVerdict.Kind.AMPLIFIED : AssayVerdict.Kind.of(label);
        return HtmlReport.State.of(kind).label();
    }

    /** The colour of a band of this size check. */
    static Color sizeCheck(ExpectedSizes.Label label) {
        return label == null ? NO_SIZE_DECLARED : SIZE_CHECK.get(label);
    }

    /** The size checks of {@code bands} by name, with their colours: the legend, in a fixed order. */
    static Map<String, Color> sizeCheckLegend(Collection<GelBand> bands) {
        Map<String, Color> legend = new LinkedHashMap<>();
        // Of the detected products: one its probe does not detect has its own colour, whatever its size.
        for (ExpectedSizes.Label label : ExpectedSizes.Label.values()) {
            if (bands.stream().anyMatch(band -> band.counted() && band.sizeCheck() == label)) {
                legend.put(sizeCheckName(label), sizeCheck(label));
            }
        }
        if (bands.stream().anyMatch(band -> band.counted() && band.sizeCheck() == null)) {
            legend.put(sizeCheckName(null), NO_SIZE_DECLARED);
        }
        return legend;
    }

    /**
     * The colour of a band drawn in {@code mode}, or {@code null} for black.
     *
     * @param band       one of the band's amplicons: they all share what colours it
     * @param geneColors the run's colour of each gene
     */
    static Color of(GelColorMode mode, GelBand band, Map<String, Color> geneColors) {
        return switch (mode) {
            case BLACK -> null;
            case GENE -> band.counted() ? geneColors.getOrDefault(band.geneName(), Color.BLACK) : apart(band);
            case SIZE_CHECK -> band.counted() ? sizeCheck(band.sizeCheck()) : apart(band);
        };
    }

    /** The colour of each band drawn in {@code mode}: black, or its gene's, or its size check's. */
    static java.util.function.Function<LaneBand, Color> band(GelColorMode mode, Map<String, Color> geneColors) {
        return band -> {
            Color color = of(mode, band.bands().getFirst(), geneColors);
            return color == null ? BandPaint.BAND : color;
        };
    }

    /**
     * The legend of {@code bands} drawn in {@code mode}; empty for black bands. Last, the colours of the products
     * drawn apart, each when the gel has one: not detected by its probe, made by one primer alone, held by a
     * minority of the reads.
     */
    static Map<String, Color> legend(GelColorMode mode, Collection<GelBand> bands, Map<String, Color> geneColors) {
        Map<String, Color> legend = new LinkedHashMap<>();
        switch (mode) {
            case BLACK -> {
            }
            case GENE -> geneColors.forEach((gene, color) -> {
                if (bands.stream().anyMatch(band -> band.counted() && band.geneName().equals(gene))) {
                    legend.put(gene, color);
                }
            });
            case SIZE_CHECK -> legend.putAll(sizeCheckLegend(bands));
        }
        if (mode != GelColorMode.BLACK && bands.stream().anyMatch(band -> !band.detected())) {
            legend.put(NOT_DETECTED_NAME, NOT_DETECTED);
        }
        if (mode != GelColorMode.BLACK && bands.stream().anyMatch(band -> band.detected() && band.onePrimer())) {
            legend.put(ONE_PRIMER_NAME, ONE_PRIMER);
        }
        if (mode != GelColorMode.BLACK && bands.stream().anyMatch(band -> band.detected() && !band.onePrimer()
                && band.minority())) {
            legend.put(MINORITY_NAME, MINORITY);
        }
        if (mode != GelColorMode.BLACK && bands.stream().anyMatch(band -> band.detected() && !band.onePrimer()
                && !band.minority() && band.threePrime())) {
            legend.put(THREE_PRIME_NAME, THREE_PRIME);
        }
        return legend;
    }

    /** The colour of a band that is not drawn in its assay's or its size check's. */
    private static Color apart(GelBand band) {
        return !band.detected() ? NOT_DETECTED : band.onePrimer() ? ONE_PRIMER : band.minority() ? MINORITY
                : THREE_PRIME;
    }

    /** Assigns a stable palette color to each gene, in first-appearance order across lanes. */
    public static Map<String, Color> assignGeneColors(Map<String, List<GelBand>> lanes) {
        Map<String, Color> colors = new LinkedHashMap<>();
        for (List<GelBand> bands : lanes.values()) {
            for (GelBand band : bands) {
                colors.computeIfAbsent(band.geneName(), gene -> color(colors.size()));
            }
        }
        return colors;
    }
}
