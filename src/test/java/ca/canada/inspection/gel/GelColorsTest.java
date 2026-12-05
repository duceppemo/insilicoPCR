package ca.canada.inspection.gel;

import ca.canada.inspection.pcr.ExpectedSizes;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GelColorsTest {

    @Test
    void genesGetStableColorsInFirstAppearanceOrder() {
        Map<String, List<GelBand>> lanes = new LinkedHashMap<>();
        lanes.put("s1", List.of(new GelBand("s1", "alpha", 100), new GelBand("s1", "beta", 200)));
        lanes.put("s2", List.of(new GelBand("s2", "alpha", 100)));

        Map<String, Color> colors = GelColors.assignGeneColors(lanes);
        assertEquals(2, colors.size());
        assertEquals(GelColors.PALETTE[0], colors.get("alpha"));
        assertEquals(GelColors.PALETTE[1], colors.get("beta"));
    }

    @Test
    void genesPastThePaletteGetColoursOfTheirOwn() {
        Map<String, List<GelBand>> lanes = new LinkedHashMap<>();
        for (int i = 0; i < GelColors.PALETTE.length + 2; i++) {
            lanes.put("s" + i, List.of(new GelBand("s" + i, "gene" + i, 100)));
        }
        Map<String, Color> colors = GelColors.assignGeneColors(lanes);
        // They shared the palette's colours, and so a legend entry, with earlier genes.
        assertEquals(colors.size(), new java.util.HashSet<>(colors.values()).size());
    }

    @Test
    void sizeChecksHaveTheHtmlReportsColoursAndALegendInAFixedOrder() {
        List<GelBand> bands = List.of(new GelBand("a", "its", 500, ca.canada.inspection.pcr.ExpectedSizes.Label.UNEXPECTED),
                new GelBand("a", "its", 434, ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET), new GelBand("b", "plain", 200));

        assertEquals(List.of("Target size", "Unexpected size", "Amplified"),
                List.copyOf(GelColors.sizeCheckLegend(bands).keySet()));
        assertEquals(Color.web("#008300"), GelColors.of(GelColorMode.SIZE_CHECK, bands.get(1), Map.of()));
        assertEquals(Color.web("#d03b3b"), GelColors.of(GelColorMode.SIZE_CHECK, bands.get(0), Map.of()));
        assertEquals(Color.web("#2a78d6"), GelColors.of(GelColorMode.SIZE_CHECK, bands.get(2), Map.of()));
        assertEquals(null, GelColors.of(GelColorMode.BLACK, bands.get(0), Map.of()));
        assertTrue(GelColors.legend(GelColorMode.BLACK, bands, Map.of()).isEmpty());
        assertEquals(List.of("its"), List.copyOf(GelColors.legend(GelColorMode.GENE, bands.subList(0, 2),
                Map.of("its", Color.RED, "plain", Color.BLUE)).keySet()), "only the genes shown");
    }

    @Test
    void theSizeCheckColoursAreTheHtmlReports() throws java.io.IOException {
        // Written twice, in Java and in report.css: kept in step here.
        String css;
        try (var in = ca.canada.inspection.report.HtmlReport.class.getResourceAsStream("report.css")) {
            css = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        Map<String, Color> expected = Map.of("target", GelColors.sizeCheck(ca.canada.inspection.pcr.ExpectedSizes.Label.TARGET),
                "other", GelColors.sizeCheck(ca.canada.inspection.pcr.ExpectedSizes.Label.OTHER),
                "unexpected", GelColors.sizeCheck(ca.canada.inspection.pcr.ExpectedSizes.Label.UNEXPECTED),
                "amplified", GelColors.sizeCheck(null));
        expected.forEach((name, color) -> {
            java.util.regex.Matcher css1 = java.util.regex.Pattern.compile("--" + name + ": (#[0-9a-fA-F]{6})").matcher(css);
            assertTrue(css1.find(), name);
            assertEquals(Color.web(css1.group(1)), color, name);
        });
    }

    @Test
    void aProductTheThreePrimeRuleAloneRefusesHasAColourOfItsOwn() {
        // Since 3.1: a flagged primer site (the 3' rule refuses it, the flag line keeps it).
        ca.canada.inspection.pcr.ReportRow row = ca.canada.inspection.pcr.TestRows.row("S", "q", 11, 210, "c1", "");
        ca.canada.inspection.pcr.ReportRow.Binding forward = row.forward();
        ca.canada.inspection.pcr.ReportRow three = new ca.canada.inspection.pcr.ReportRow(row.sample(), row.assay(),
                row.site(), new ca.canada.inspection.pcr.ReportRow.Binding(forward.primer(), 1, 1, 0, 58.0, "", 2),
                row.reverse(), row.probe(), row.source());
        GelBand counted = GelBand.of(row, ExpectedSizes.Label.TARGET);
        GelBand flagged = GelBand.of(three, ExpectedSizes.Label.TARGET);
        Map<String, Color> genes = GelColors.assignGeneColors(Map.of("S", List.of(counted, flagged)));
        assertTrue(flagged.threePrime() && flagged.detected() && !flagged.counted() && !counted.threePrime());
        assertEquals(GelColors.THREE_PRIME, GelColors.of(GelColorMode.GENE, flagged, genes));
        assertEquals(GelColors.THREE_PRIME, GelColors.of(GelColorMode.SIZE_CHECK, flagged, genes));
        assertEquals(null, GelColors.of(GelColorMode.BLACK, flagged, genes));
        for (Color other : List.of(GelColors.MINORITY, GelColors.NOT_DETECTED, GelColors.ONE_PRIMER)) {
            assertTrue(!GelColors.THREE_PRIME.equals(other));
        }
        for (int assay = 0; assay < 40; assay++) {
            assertTrue(!GelColors.color(assay).equals(GelColors.THREE_PRIME), "assay " + assay);
        }
        assertEquals(List.of("q", GelColors.THREE_PRIME_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(counted, flagged), genes).keySet()));
        assertTrue(!GelColorMode.GENE.group(counted).equals(GelColorMode.GENE.group(flagged)));
        // Said once, of the product: read back from a report, which primer's site it is is not known.
        String tooltip = GelText.tooltip(List.of(flagged));
        assertTrue(tooltip.contains("\n3' mismatch: a primer site fails the 3' rule, 3' penalty 2"), tooltip);
        assertTrue(!tooltip.contains("Tm 58.0 °C, 3' mismatch"), tooltip);
        assertTrue(GelText.tooltip(List.of(flagged, counted)).contains("3' mismatch (3' penalty 2)"));
        assertTrue(GelText.searchText(List.of(flagged)).contains("3' mismatch"));
        assertTrue(!GelText.searchText(List.of(counted)).contains("3' mismatch"));
    }

    @Test
    void aMinorityProductHasAColourOfItsOwnAndTheLegendSaysSoWhenThereIsOne() {
        ca.canada.inspection.pcr.ReportRow row = ca.canada.inspection.pcr.TestRows.row("S", "q", 11, 210, "c1", "");
        GelBand counted = GelBand.of(row, ExpectedSizes.Label.TARGET);
        GelBand minority = GelBand.of(row.calledFrom(new ca.canada.inspection.pcr.ReportRow.Source.Reads(3, 12, "25%",
                true), "reads"), ExpectedSizes.Label.TARGET);
        Map<String, Color> genes = GelColors.assignGeneColors(Map.of("S", List.of(counted, minority)));
        assertTrue(minority.minority() && minority.detected() && !minority.counted() && counted.counted());

        // A light grey by assay and by size check, apart from the same product where it counts; black on a black
        // gel. No assay's colour, and not that of a product its probe does not detect.
        assertEquals(GelColors.MINORITY, GelColors.of(GelColorMode.GENE, minority, genes));
        assertEquals(GelColors.MINORITY, GelColors.of(GelColorMode.SIZE_CHECK, minority, genes));
        assertEquals(null, GelColors.of(GelColorMode.BLACK, minority, genes));
        assertEquals(genes.get("q"), GelColors.of(GelColorMode.GENE, counted, genes));
        assertTrue(!GelColors.MINORITY.equals(GelColors.NOT_DETECTED));
        for (int assay = 0; assay < 40; assay++) {
            assertTrue(!GelColors.color(assay).equals(GelColors.MINORITY), "assay " + assay);
        }
        assertTrue(!GelColorMode.GENE.group(counted).equals(GelColorMode.GENE.group(minority)));

        // The legend names it last, and only when the gel has such a product.
        assertEquals(List.of("q", GelColors.MINORITY_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(counted, minority), genes).keySet()));
        assertEquals(List.of("q"), List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(counted), genes).keySet()));
        // Its tooltip says what it is, and the search finds it by the legend's words.
        // Not "a minority of the reads": with --read-min-fraction above a half, most of them can hold it.
        assertTrue(GelText.tooltip(List.of(minority)).contains("Called on: reads, the whole amplicon in 3 of 12"
                + " informative reads (25%), under the share a call needs (--read-min-fraction)"),
                GelText.tooltip(List.of(minority)));
        assertTrue(GelText.tooltip(List.of(counted, minority)).contains(", minority product"));
        assertTrue(GelText.searchText(List.of(minority)).contains("minority product"));
    }

    @Test
    void aProductItsProbeDoesNotDetectHasAColourOfItsOwnAndTheLegendSaysSoWhenThereIsOne() {
        ca.canada.inspection.pcr.ReportRow row = ca.canada.inspection.pcr.TestRows.row("S", "q", 11, 210, "c1", "");
        GelBand detected = GelBand.of(row.withProbe(new ca.canada.inspection.pcr.ReportRow.Probe("q-P", 50, 69, 0)),
                ExpectedSizes.Label.TARGET);
        GelBand not = GelBand.of(row.withProbe(ca.canada.inspection.pcr.ReportRow.Probe.notDetected("q-P")),
                ExpectedSizes.Label.TARGET);
        GelBand other = new GelBand("S", "its", 300, ExpectedSizes.Label.UNEXPECTED);
        Map<String, Color> genes = GelColors.assignGeneColors(Map.of("S", List.of(detected, not, other)));
        assertTrue(detected.detected() && other.detected() && !not.detected());

        // Its own colour by assay and by size check, which is neither an assay's nor a size check's; black on a
        // black gel, as every band.
        assertEquals(GelColors.NOT_DETECTED, GelColors.of(GelColorMode.GENE, not, genes));
        assertEquals(GelColors.NOT_DETECTED, GelColors.of(GelColorMode.SIZE_CHECK, not, genes));
        assertEquals(null, GelColors.of(GelColorMode.BLACK, not, genes));
        assertEquals(genes.get("q"), GelColors.of(GelColorMode.GENE, detected, genes));
        assertEquals(Color.web("#008300"), GelColors.of(GelColorMode.SIZE_CHECK, detected, genes));
        assertTrue(!genes.containsValue(GelColors.NOT_DETECTED));
        for (int assay = 0; assay < 40; assay++) {
            assertTrue(!GelColors.color(assay).equals(GelColors.NOT_DETECTED), "assay " + assay);
        }

        // The legend names it last, and only when the gel has such a product.
        assertEquals(List.of("q", "its", GelColors.NOT_DETECTED_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(detected, not, other), genes).keySet()));
        assertEquals(GelColors.NOT_DETECTED, GelColors.legend(GelColorMode.SIZE_CHECK, List.of(detected, not, other),
                genes).get(GelColors.NOT_DETECTED_NAME));
        assertTrue(!GelColors.legend(GelColorMode.GENE, List.of(detected, other), genes)
                .containsKey(GelColors.NOT_DETECTED_NAME));
        assertTrue(GelColors.legend(GelColorMode.BLACK, List.of(not), genes).isEmpty());
        // An assay, or a size check, with no other product on the gel is not in the legend.
        assertEquals(List.of("its", GelColors.NOT_DETECTED_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(not, other), genes).keySet()));
        assertEquals(List.of(GelColors.NOT_DETECTED_NAME),
                List.copyOf(GelColors.legend(GelColorMode.SIZE_CHECK, List.of(not), genes).keySet()));

        // Drawn apart from a detected product of the same size, in either colouring; one band on a black gel.
        assertTrue(!GelColorMode.GENE.group(not).equals(GelColorMode.GENE.group(detected)));
        assertTrue(!GelColorMode.SIZE_CHECK.group(not).equals(GelColorMode.SIZE_CHECK.group(detected)));
        assertEquals(GelColorMode.BLACK.group(not), GelColorMode.BLACK.group(detected));
    }

    @org.junit.jupiter.api.Test
    void aProductOfOnePrimerAloneHasAColourOfItsOwn() {
        // A tube would give the band, so it is drawn; it is not its assay's product, so not in its assay's colour,
        // nor in "Target size" green by size check, the report's name for a positive (it was, beside a report
        // whose grid says "One primer alone").
        ca.canada.inspection.pcr.ReportRow alone = ca.canada.inspection.pcr.TestRows.of("S", "q", 1, 300, 300, "c1", "",
                "q-F", "q-F", 0, 0, 0, 0, '+', null, 0, 0);
        GelBand onePrimer = GelBand.of(alone, ExpectedSizes.Label.TARGET);
        GelBand pair = GelBand.of(ca.canada.inspection.pcr.TestRows.row("S", "q", 1, 300, "c2", ""),
                ExpectedSizes.Label.TARGET);
        Map<String, Color> genes = GelColors.assignGeneColors(Map.of("S", List.of(onePrimer, pair)));
        assertTrue(onePrimer.onePrimer() && !onePrimer.counted() && pair.counted());

        assertEquals(GelColors.ONE_PRIMER, GelColors.of(GelColorMode.GENE, onePrimer, genes));
        assertEquals(GelColors.ONE_PRIMER, GelColors.of(GelColorMode.SIZE_CHECK, onePrimer, genes));
        assertEquals(null, GelColors.of(GelColorMode.BLACK, onePrimer, genes));
        assertEquals(genes.get("q"), GelColors.of(GelColorMode.GENE, pair, genes));
        assertEquals(GelColors.ONE_PRIMER_NAME, GelColors.apartName(onePrimer));
        assertEquals(null, GelColors.apartName(pair));
        // Found in the gel's search by what the legend calls it.
        assertTrue(GelText.searchText(List.of(onePrimer)).contains("one primer alone")
                && !GelText.searchText(List.of(pair)).contains("one primer alone"));
        // No assay's colour, and neither of the two other greys.
        assertTrue(!genes.containsValue(GelColors.ONE_PRIMER) && !GelColors.ONE_PRIMER.equals(GelColors.MINORITY)
                && !GelColors.ONE_PRIMER.equals(GelColors.NOT_DETECTED));
        for (int assay = 0; assay < 40; assay++) {
            assertTrue(!GelColors.color(assay).equals(GelColors.ONE_PRIMER), "assay " + assay);
        }
        // The legend names it, and only when the gel has such a product.
        assertEquals(List.of("q", GelColors.ONE_PRIMER_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(onePrimer, pair), genes).keySet()));
        assertTrue(!GelColors.legend(GelColorMode.GENE, List.of(pair), genes).containsKey(GelColors.ONE_PRIMER_NAME));
        assertTrue(GelColors.legend(GelColorMode.SIZE_CHECK, List.of(onePrimer), genes)
                .containsKey(GelColors.ONE_PRIMER_NAME));
        // One its probe does not detect is said so first, as any such product.
        GelBand silent = GelBand.of(alone.withProbe(ca.canada.inspection.pcr.ReportRow.Probe.notDetected("q-P")),
                ExpectedSizes.Label.TARGET);
        assertEquals(GelColors.NOT_DETECTED, GelColors.of(GelColorMode.GENE, silent, genes));
        assertEquals(List.of(GelColors.NOT_DETECTED_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(silent), genes).keySet()));
        // One that a minority of the reads holds is still, first, a product of one primer alone, as in the
        // report's grid (the gel said "Minority product" where the grid said "One primer alone"). A black gel
        // names no colour.
        GelBand few = GelBand.of(alone.calledFrom(new ca.canada.inspection.pcr.ReportRow.Source.Reads(3, 12, "25%",
                true), "reads"), ExpectedSizes.Label.TARGET);
        assertEquals(GelColors.ONE_PRIMER, GelColors.of(GelColorMode.GENE, few, genes));
        assertEquals(List.of(GelColors.ONE_PRIMER_NAME),
                List.copyOf(GelColors.legend(GelColorMode.GENE, List.of(few), genes).keySet()));
        // The three kinds together: dark, mid, light.
        GelBand fewPair = GelBand.of(ca.canada.inspection.pcr.TestRows.row("S", "q", 1, 300, "c2", "").calledFrom(
                new ca.canada.inspection.pcr.ReportRow.Source.Reads(3, 12, "25%", true), "reads"),
                ExpectedSizes.Label.TARGET);
        assertEquals(List.of(GelColors.NOT_DETECTED_NAME, GelColors.ONE_PRIMER_NAME, GelColors.MINORITY_NAME),
                List.copyOf(GelColors.legend(GelColorMode.SIZE_CHECK, List.of(fewPair, onePrimer, silent), genes)
                        .keySet()));
        assertTrue(!GelColors.legend(GelColorMode.BLACK, List.of(onePrimer), genes)
                .containsKey(GelColors.ONE_PRIMER_NAME));
    }
}
