package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.NoProduct;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    void theLogNamesEachMinorityProductOfAMiniAssemblyAndTheShareItIsUnder() {
        ca.canada.inspection.pcr.ReportRow product = ca.canada.inspection.pcr.TestRows.row("S", "assay", 1, 100,
                "contig_3,len=900,cov=12.0", "");
        ca.canada.inspection.pcr.ReportRow minority = product.withSource(
                new ca.canada.inspection.pcr.ReportRow.Source.Assembly(true,
                        new ca.canada.inspection.pcr.ReportRow.Source.Reads(1, 7, "14%", true)));
        assertEquals("", ReportGenerator.minorityOfMiniAssembly(List.of(product), 0.3));
        // One product: said of one, with the share of the run and the contig (it read "1 product(s) ... are held
        // by a minority of the reads that could hold them").
        assertEquals("1 product of a mini-assembly is held by under 30% (--read-min-fraction) of the reads that"
                + " could hold it, and reported as a minority product (the row with Minority 'yes' in the report;"
                + " contamination or mixed sample?): S assay (100 bp on contig_3, 1 of 7 reads)",
                ReportGenerator.minorityOfMiniAssembly(List.of(product, minority), 0.3));
        // Two contigs with one size and the same counts are two rows of the report, and two products here (named
        // without their contig, they were counted as one). The one without its probe is said to be that version.
        // Under a share above a half, a product most reads hold is one of them: no "minority of the reads".
        ca.canada.inspection.pcr.ReportRow other = ca.canada.inspection.pcr.TestRows.row("S", "assay", 1, 100,
                "contig_8", "").withProbe(ca.canada.inspection.pcr.ReportRow.Probe.notDetected("assay-P"))
                .withSource(minority.source());
        String two = ReportGenerator.minorityOfMiniAssembly(List.of(minority, other), 0.9);
        assertEquals("2 products of a mini-assembly are each held by under 90% (--read-min-fraction) of the reads"
                + " that could hold it, and reported as minority products (rows with Minority 'yes' in the report;"
                + " contamination or mixed sample?): S assay (100 bp on contig_3, 1 of 7 reads), S assay (100 bp on"
                + " contig_8, without its probe, 1 of 7 reads)", two);
        assertEquals(two.replace("2 products", "3 products") + ", S assay (100 bp on contig_3, 1 of 7 reads)",
                ReportGenerator.minorityOfMiniAssembly(List.of(minority, other, minority), 0.9),
                "each row of the report is counted");
        // A product no read holds, of a mini-assembly: 0 of those that could.
        assertTrue(ReportGenerator.minorityOfMiniAssembly(List.of(product.withSource(
                new ca.canada.inspection.pcr.ReportRow.Source.Assembly(true,
                        new ca.canada.inspection.pcr.ReportRow.Source.Reads(0, 39, "0%", true)))), 0.3)
                .endsWith("S assay (100 bp on contig_3, 0 of 39 reads)"));
    }
}
