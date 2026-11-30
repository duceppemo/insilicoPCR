package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.NoProduct;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The QA log's line on the assays without a product. */
class ReportGeneratorTest {

    private static NoProduct row(String sample, String assay, String reason) {
        return new NoProduct(sample, assay, "", reason, "", Double.NaN, 55);
    }

    @Test
    void anAssayWhoseProductIsReportedUnderAnotherIsNotCountedAsWithoutOne() {
        String merged = "its product is reported under a: the two assays share a reaction (mix=) and make it at the"
                + " same place";
        List<NoProduct> rows = List.of(row("s1", "b", merged), row("s1", "c", "no site: none was found"),
                row("s1", "c", "no site: none was found"), row("s2", "c", "no site: none was found"));
        assertEquals("No product for 2 assay-sample pair(s) (1 assay(s)); a product reported under another assay of the"
                + " reaction (mix=) for 1 assay-sample pair(s) (1 assay(s)): r_no_product.tsv says why",
                ReportGenerator.noProductLine(rows, List.of(), "r_no_product.tsv"));
        assertEquals("A product reported under another assay of the reaction (mix=) for 1 assay-sample pair(s)"
                + " (1 assay(s)): r_no_product.tsv says which", ReportGenerator.noProductLine(List.of(row("s1", "b",
                merged)), List.of(), "r_no_product.tsv"));
    }

    @Test
    void anAssayWithAProductItsProbeDoesNotDetectIsNotCountedAsWithoutAProduct() {
        // The report lists c's product in s1, not detected: "no product for" was untrue of it.
        List<NoProduct> rows = List.of(row("s1", "c", "no site: none was found"),
                row("s2", "c", "no site: none was found"));
        ca.canada.inspection.pcr.ReportRow product = ca.canada.inspection.pcr.TestRows.any();
        ca.canada.inspection.pcr.ReportRow withoutProbe = new ca.canada.inspection.pcr.ReportRow("s1", "c",
                product.site(), product.forward(), product.reverse(),
                ca.canada.inspection.pcr.ReportRow.Probe.notDetected("c-P"), product.source());
        assertEquals("No product for 1 assay-sample pair(s) (1 assay(s)); a product its probe does not detect for 1"
                + " assay-sample pair(s) (1 assay(s)): r_no_product.tsv says why",
                ReportGenerator.noProductLine(rows, List.of(withoutProbe), "r_no_product.tsv"));
    }

    @Test
    void theLogNamesTheProductsOfAMiniAssemblyThatAMinorityOfTheReadsHold() {
        ca.canada.inspection.pcr.ReportRow product = ca.canada.inspection.pcr.TestRows.any();
        ca.canada.inspection.pcr.ReportRow minority = product.withSource(
                new ca.canada.inspection.pcr.ReportRow.Source.Assembly(true,
                        new ca.canada.inspection.pcr.ReportRow.Source.Reads(1, 7, "14%", true)));
        assertEquals("", ReportGenerator.minorityOfMiniAssembly(List.of(product)));
        assertEquals("1 product(s) of a mini-assembly are held by a minority of the reads that could hold them, and"
                + " reported as minority products (rows with Minority 'yes' in the report; contamination or mixed"
                + " sample?): " + minority.sample() + " " + minority.assay() + " (" + minority.size()
                + " bp, 1 of 7 reads)", ReportGenerator.minorityOfMiniAssembly(List.of(product, minority, minority)));
    }
}
