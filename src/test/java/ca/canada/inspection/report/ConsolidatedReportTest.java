package ca.canada.inspection.report;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.TestRows;
import ca.canada.inspection.pcr.TestHits;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConsolidatedReportTest {

    private static final AmpliconOptions DEFAULTS = AmpliconOptions.defaults();

    @TempDir
    Path tempDir;

    private static Sample sampleWithHits() {
        Sample sample = new Sample("sampleA");
        sample.setFileType(Sample.FileType.FASTA);
        sample.hits().describe("contig1", "chromosome");
        // Productive pair: 500 bp product.
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 581));
        // Decoy reverse hit on the same strand as the forward primer: must not be reported.
        sample.hits().add("assay-R", TestHits.plusHit("assay-R", "contig1", 5000));
        return sample;
    }

    @Test
    void writesOneRowPerProductivePair() throws IOException {
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sampleWithHits()));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        List<String> lines = Files.readAllLines(report);

        assertEquals(2, lines.size(), "header + one amplicon row expected, got: " + lines);
        // Every column, though no assay has a probe or a size (1.0): the header is the format.
        assertEquals(ConsolidatedReport.HEADER, lines.get(0));
        // The Tm columns after the size check, empty without the Tm gate.
        assertTrue(lines.get(1).endsWith("\t\t\t\t\t0\t0\tdesigned\tassembly\t\t\t\t\t\t\t\t"), lines.get(1));

        String[] row = lines.get(1).split("\t", -1);
        assertEquals("sampleA", row[0]);
        assertEquals("assay", row[1]);
        assertEquals("101-600", row[2]);
        assertEquals("500", row[3]);
        assertEquals("contig1", row[4]);
        assertEquals("chromosome", row[5]);
        assertEquals("+", row[12]);
    }

    @Test
    void qPcrModeRequiresProbeInsideAmplicon() throws IOException {
        Sample sample = sampleWithHits();
        // Probe inside the amplicon.
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig1", 300));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        List<String> lines = Files.readAllLines(report);

        assertEquals(2, lines.size());
        assertEquals(ConsolidatedReport.HEADER, lines.get(0));
        String[] row = lines.get(1).split("\t", -1);
        assertEquals("assay-P", row[13]);
        assertEquals("300-319", row[14]);
    }

    @Test
    void aProductWhoseProbeLiesOutsideItIsReportedAsNotDetected() throws IOException {
        Sample sample = sampleWithHits();
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig1", 900)); // outside 101-600
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));

        // Up to 2.x, only the header: the product had no row. It is reported since 3.0, not detected; the probe's
        // site outside it is not the product's.
        List<ReportRow> rows = Products.ofRun(samples, primers, DEFAULTS, Map.of());
        Path report = ConsolidatedReport.write(tempDir, rows, primers);
        List<String> lines = Files.readAllLines(report);
        assertEquals(2, lines.size(), lines.toString());
        String[] row = lines.get(1).split("\t", -1);
        assertEquals("assay-P", row[13]);
        assertEquals(List.of("", "", ""), List.of(row[14], row[15], row[16]), "no site of the probe in the product");
        assertEquals("no", row[25]);
        assertTrue(!rows.getFirst().detected() && !rows.getFirst().probe().located());
        // Read back as written.
        assertEquals(rows.getFirst().probe(), ca.canada.inspection.report.ReportTsv.read(report).getFirst().probe());
        // The assay has no product of its own: the steps that ask are told so.
        assertTrue(Products.sizes(samples.get("sampleA"), primers, DEFAULTS).isEmpty());
    }

    @Test
    void mixedPcrAndQPcrAssaysAreReportedInOneRun() throws IOException {
        // "assay" has no probe in the primer file; "taq" is a qPCR assay with one.
        Sample sample = sampleWithHits();
        sample.hits().add("taq-F", TestHits.plusHit("taq-F", "contig1", 2101));
        sample.hits().add("taq-R", TestHits.minusHit("taq-R", "contig1", 2581));
        sample.hits().add("taq-P", TestHits.plusHit("taq-P", "contig1", 2300));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20,
                "taq-F", PRIMER_20, "taq-R", PRIMER_20, "taq-P", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        List<String> lines = Files.readAllLines(report);

        assertEquals(3, lines.size(), "header + PCR row + qPCR row expected, got: " + lines);
        assertEquals(ConsolidatedReport.HEADER, lines.get(0));

        String[] pcrRow = lines.get(1).split("\t", -1);
        assertEquals("assay", pcrRow[1]);
        assertEquals(29, pcrRow.length, "every column, the probe ones empty for probe-less assays");
        assertEquals("", pcrRow[25], "ProbeDetected, empty for an assay without a probe");
        assertEquals("", pcrRow[13]);
        assertEquals("0", pcrRow[17], "the 5' columns follow the probe columns");

        String[] qpcrRow = lines.get(2).split("\t", -1);
        assertEquals("taq", qpcrRow[1]);
        assertEquals("taq-P", qpcrRow[13]);
        assertEquals("2300-2319", qpcrRow[14]);
        // LF on every system: on Windows, the report's lines ended in CRLF, the HTML report's and others' in LF.
        assertTrue(!Files.readString(report).contains("\r"), "LF line ends");
    }

    @Test
    void assayWithDefinedProbeStaysNegativeWhenProbeDoesNotHit() throws IOException {
        // The primer file defines assay-P, but no probe site was found: the primer pair's product is
        // reported, not detected (up to 2.x it had no row), and the assay stays negative.
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sampleWithHits()));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));

        List<ReportRow> rows = Products.ofRun(samples, primers, DEFAULTS, Map.of());
        Path report = ConsolidatedReport.write(tempDir, rows, primers);
        assertEquals(2, Files.readAllLines(report).size());
        assertTrue(Files.readAllLines(report).get(1).endsWith("\tno\t\t\t"));
        assertEquals(List.of("assay"), ca.canada.inspection.pcr.NoProduct.of(samples, primers, DEFAULTS, rows)
                .stream().map(ca.canada.inspection.pcr.NoProduct::assay).toList());
    }

    @Test
    void theBestRejectedSiteOfTheProbeInsideTheProductIsGiven() throws IOException {
        // Two rejected sites of the probe in the product (101-600) and one outside it: the row gives the one in
        // the product that melts highest, with its mismatches and Tm.
        Sample sample = sampleWithHits();
        String mismatched = "ACGTACGTACTTACGTACGT";
        sample.hits().addRejectedProbe("assay-P", TestHits.plusHit("assay-P", "contig1", 200, mismatched, PRIMER_20)
                .withTm(41.2));
        sample.hits().addRejectedProbe("assay-P", TestHits.plusHit("assay-P", "contig1", 300, mismatched, PRIMER_20)
                .withTm(48.7));
        sample.hits().addRejectedProbe("assay-P", TestHits.plusHit("assay-P", "contig1", 900).withTm(54.9));
        sample.hits().addRejectedProbe("assay-P", TestHits.plusHit("assay-P", "other", 300).withTm(54.9));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));

        List<ReportRow> rows = Products.ofRun(samples, primers, DEFAULTS, Map.of());
        String[] row = Files.readAllLines(ConsolidatedReport.write(tempDir, rows, primers)).get(1).split("\t", -1);

        assertEquals(List.of("assay-P", "300-319", "20", "1"), List.of(row[13], row[14], row[15], row[16]));
        assertEquals("48.7", row[24]);
        assertEquals("no", row[25]);
        assertEquals(rows.getFirst().probe(), ca.canada.inspection.report.ReportTsv.read(tempDir.resolve("report.tsv"))
                .getFirst().probe());
    }

    @Test
    void existingReportIsNotOverwritten() throws IOException {
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sampleWithHits()));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20));

        Path first = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        Path second = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);

        assertEquals("report.tsv", first.getFileName().toString());
        assertEquals("report(1).tsv", second.getFileName().toString());
        // Open Previous Run finds the reports by these names.
        assertTrue(ConsolidatedReport.isReportFile(first) && ConsolidatedReport.isReportFile(second));
        assertTrue(!ConsolidatedReport.isReportFile(tempDir.resolve("report_fastq_diagnostics.tsv")));
    }
    @Test
    void degeneratePrimerVariantsPairAcrossSuffixes() throws IOException {
        Sample sample = new Sample("sampleA");
        sample.setFileType(Sample.FileType.FASTA);
        sample.hits().add("assay-F_0", TestHits.plusHit("assay-F_0", "contig1", 101));
        sample.hits().add("assay-R_1", TestHits.minusHit("assay-R_1", "contig1", 581));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F_0", PRIMER_20, "assay-R_1", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        List<String> lines = Files.readAllLines(report);
        assertEquals(2, lines.size());
        String[] row = lines.get(1).split("\t", -1);
        assertEquals("assay", row[1]);
        assertEquals("assay-F_0", row[6]);
        assertEquals("assay-R_1", row[7]);
    }

    @Test
    void nonConformingHitIdsAreSkippedInsteadOfAborting() throws IOException {
        Sample sample = sampleWithHits();
        sample.hits().add("plainname", TestHits.plusHit("plainname", "contig1", 900));
        sample.hits().add("odd-X", TestHits.plusHit("odd-X", "contig1", 950));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        assertEquals(2, Files.readAllLines(report).size(), "only the valid assay row is expected");
    }

    @Test
    void samplesWithoutHitsProduceNoRows() throws IOException {
        Sample silent = new Sample("silent");
        silent.setFileType(Sample.FileType.FASTA);
        Map<String, Sample> samples = new HashMap<>(Map.of("silent", silent, "sampleA", sampleWithHits()));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20));

        Path report = ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers);
        List<String> lines = Files.readAllLines(report);
        assertEquals(2, lines.size());
        assertTrue(lines.get(1).startsWith("sampleA\t"));
    }

    @Test
    void declaredProductSizesLabelEveryRowAndRemoveNone() throws IOException {
        // "assay" gives its 500 bp target and a 60 bp product nobody declared; "plain"
        // declares nothing. All three rows stay; only the label tells them apart.
        Sample sample = sampleWithHits();
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 141));
        sample.hits().add("plain-F", TestHits.plusHit("plain-F", "contig1", 2001));
        sample.hits().add("plain-R", TestHits.minusHit("plain-R", "contig1", 2181));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of(
                "assay-F", PRIMER_20, "assay-R", PRIMER_20, "plain-F", PRIMER_20, "plain-R", PRIMER_20));
        ExpectedSizes sizes = ExpectedSizes.fromHeaders(Map.of("assay-F", "size=500"));

        List<String> lines = Files.readAllLines(
                ConsolidatedReport.write(tempDir, Products.ofRun(samples, PrimerPanel.of(primers.sequences(), sizes), DEFAULTS, Map.of()), PrimerPanel.of(primers.sequences(), sizes)));

        assertEquals(4, lines.size(), "header + three rows expected, got: " + lines);
        assertTrue(lines.get(0).endsWith("Pairing\tSource\tSizeCheck\tForwardTm\tReverseTm\tProbeTm\tProbeDetected"
                        + "\tReadsSupporting\tReadsInformative\tMinority"),
                lines.get(0));
        Map<String, String> labelBySize = new HashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] row = line.split("\t", -1);
            assertEquals(29, row.length, line);
            labelBySize.put(row[1] + ":" + row[3], row[ReportColumn.BEFORE_SIZE_CHECK.size()]);
        }
        assertEquals(Map.of("assay:500", "target", "assay:60", "unexpected", "plain:200", ""), labelBySize);

        // Without a declaration: the same rows and columns, the size check empty (before 1.0, no such column).
        List<String> plain = Files.readAllLines(ConsolidatedReport.write(tempDir, Products.ofRun(samples, primers, DEFAULTS, Map.of()), primers));
        assertEquals(4, plain.size());
        assertEquals(ConsolidatedReport.HEADER, plain.get(0));
        for (int i = 1; i < lines.size(); i++) {
            String[] labelled = lines.get(i).split("\t", -1);
            labelled[ReportColumn.BEFORE_SIZE_CHECK.size()] = "";
            assertEquals(plain.get(i), String.join("\t", labelled));
        }
    }

    @Test
    void basesLeftUnalignedAtAPrimers5PrimeEndAreReportedPerPrimer() throws IOException {
        // The forward primer is held by its last 12 bases only: BLAST left its first 8 out of the
        // alignment, which the mismatch columns do not count.
        Sample sample = new Sample("sampleA");
        sample.setFileType(Sample.FileType.FASTA);
        sample.hits().describe("contig1", "chromosome");
        sample.hits().add("assay-F", TestHits.truncatedPlusHit("assay-F", "contig1", 109, 9, 20, PRIMER_20));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 581));
        AmpliconOptions lenient = AmpliconOptions.defaults();

        List<String> lines = Files.readAllLines(ConsolidatedReport.write(tempDir, Products.ofRun(new HashMap<>(Map.of("sampleA", sample)), PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20)), lenient, Map.of()), PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20))));

        assertEquals(2, lines.size(), "the truncated primer still gives its product: " + lines);
        List<String> header = List.of(lines.get(0).split("\t", -1));
        String[] row = lines.get(1).split("\t", -1);
        assertEquals("0", row[header.indexOf("ForwardMismatches")], "unaligned 5' bases are not mismatches");
        assertEquals("8", row[header.indexOf("Forward5PrimeUnpaired")]);
        assertEquals("0", row[header.indexOf("Reverse5PrimeUnpaired")]);
        // The product still counts the whole primer.
        assertEquals("500", row[header.indexOf("AmpliconSize")]);
    }

    @Test
    void sizeLabelFollowsTheProbeColumnsAndCoversRowsAddedFromReads() throws IOException {
        Sample sample = sampleWithHits();
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig1", 300));
        Map<String, Sample> samples = new HashMap<>(Map.of("sampleA", sample));
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));
        ExpectedSizes sizes = ExpectedSizes.fromHeaders(Map.of("assay-F", "size=70 other=500"));
        // A read-level row, as FASTQ mode adds them.
        ReportRow readRow = TestRows.of("sampleA", "assay", 11, 80, 70, "read_1", "FASTQ read-level call: ...",
                "assay-F", "assay-R", 0, 0, 0, 0, '+', new ReportRow.Probe("assay-P", 35, 54, 0), 0, 0)
                .calledFrom(new ReportRow.Source.Reads(3, 4, "75%"), "FASTQ read-level call: ...");

        List<String> lines = Files.readAllLines(ConsolidatedReport.write(tempDir, Products.ofRun(samples, PrimerPanel.of(primers.sequences(), sizes), DEFAULTS, Map.of("sampleA", List.of(readRow))), PrimerPanel.of(primers.sequences(), sizes)));

        assertEquals(ConsolidatedReport.HEADER, lines.get(0));
        assertEquals(3, lines.size());
        assertTrue(lines.get(1).endsWith("\tassay-P\t300-319\t20\t0\t0\t0\tdesigned\tassembly\tother\t\t\t\tyes\t\t\t"),
                lines.get(1));
        // A row called from reads gives the reads that hold the product, and those that could; no minority here.
        assertTrue(lines.get(2).endsWith("\tassay-P\t35-54\t20\t0\t0\t0\tdesigned\treads\ttarget\t\t\t\tyes\t3\t4\t"),
                lines.get(2));
    }

    @org.junit.jupiter.api.Test
    void aReportNumberPastAMillionIsNotOneOfARunsAndIsIgnored(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // report(99999999999).tsv failed every run after its BLAST work; report(2147483647).tsv made the next
        // report report(-2147483648).tsv, and every later run failed.
        java.nio.file.Files.writeString(dir.resolve("report(99999999999).tsv"), "");
        java.nio.file.Files.writeString(dir.resolve("report(2147483647).tsv"), "");
        // The cap itself too: report(1000000).tsv counted made the next report(1000001).tsv, never counted, written
        // again by every run after.
        java.nio.file.Files.writeString(dir.resolve("report(1000000).tsv"), "");
        org.junit.jupiter.api.Assertions.assertEquals(dir.resolve("report.tsv"), ConsolidatedReport.nextAvailableReportFile(dir));
        java.nio.file.Files.writeString(dir.resolve("report(4).tsv"), "");
        org.junit.jupiter.api.Assertions.assertEquals(dir.resolve("report(5).tsv"), ConsolidatedReport.nextAvailableReportFile(dir));
        // The last number: the next would not be counted, and written again by every run after it. Refused, and
        // the run checks it before its work.
        java.nio.file.Files.writeString(dir.resolve("report(999999).tsv"), "");
        IllegalStateException full = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                () -> ConsolidatedReport.checkRoomFor(dir));
        org.junit.jupiter.api.Assertions.assertTrue(full.getMessage().contains("no report number is left"),
                full.getMessage());
        // A folder not made yet (a first run) has every number left.
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> ConsolidatedReport.checkRoomFor(dir.resolve("new")));
    }
}
