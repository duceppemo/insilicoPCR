package ca.canada.inspection.report;

import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.TestRows;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The columns of report.tsv are written and read from one list, so a row reads back as written. */
class ReportColumnTest {

    @TempDir
    Path dir;

    private static final ReportRow WITH_PROBE = TestRows.of("S", "stxQ", 7313, 7430, 118, "contig_1",
            "len=9000\tcov=12\nmore", "stxQ-F", "stxQ-R", 1, 2, 0, 1, '-',
            new ReportRow.Probe("stxQ-P", 7350, 7369, 1), 3, 0);
    private static final ReportRow WITHOUT = TestRows.of("T", "toxA", 4001, 4312, 312, "c2", "", "toxA-F", "toxA-R",
            0, 0, 0, 0, '+', null, 0, 2);

    @Test
    void theHeaderIsTheReportsColumnOrder() {
        // The 1.0 format: every column in every report, whatever the primer file holds.
        assertEquals(List.of("Sample", "Assay", "GenomeLocation", "AmpliconSize", "Contig", "ContigDescription",
                "ForwardPrimer", "ReversePrimer", "ForwardMismatches", "ReverseMismatches",
                "Forward3PrimeMismatches", "Reverse3PrimeMismatches", "Strand", "Probe", "ProbeLocation",
                "ProbeSize", "ProbeMismatches", "Forward5PrimeUnpaired", "Reverse5PrimeUnpaired", "Pairing", "Source"),
                ReportColumn.BEFORE_SIZE_CHECK.stream().map(ReportColumn::header).toList());
        // The Tm columns of 2.0 after the size check: the columns of 1.x keep their places.
        assertEquals(String.join("\t", ReportColumn.BEFORE_SIZE_CHECK.stream().map(ReportColumn::header).toList())
                + "\tSizeCheck\tForwardTm\tReverseTm\tProbeTm\tProbeDetected\tReadsSupporting\tReadsInformative\tMinority"
                + "\tThreePrimePenalty\tReadsCountedOn",
                ConsolidatedReport.HEADER);
        assertEquals(ReportColumn.ALL.size() + 1, ConsolidatedReport.COLUMNS.size());
    }

    @Test
    void theTmColumnsHoldTheGatesTmsToADecimalAndAreEmptyWithoutIt(@org.junit.jupiter.api.io.TempDir Path tmp)
            throws IOException {
        ReportRow gated = new ReportRow("s", "a", new ReportRow.Site(1, 100, 100, "c", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 5, 51.4567), new ReportRow.Binding("a-R", 0, 0, 0, 59.36),
                new ReportRow.Probe("a-P", 40, 59, 1, 20, 61.04), ReportRow.Source.ASSEMBLY);
        assertEquals("51.5", ReportColumn.FORWARD_TM.value(gated));
        assertEquals("59.4", ReportColumn.REVERSE_TM.value(gated));
        assertEquals("61.0", ReportColumn.PROBE_TM.value(gated));
        assertEquals("", ReportColumn.FORWARD_TM.value(WITH_PROBE));
        assertEquals("", ReportColumn.PROBE_TM.value(WITHOUT));

        Path report = ConsolidatedReport.write(tmp.resolve("report.tsv"), List.of(gated), ca.canada.inspection.pcr.PrimerPanel.of(
                java.util.Map.of("a-F", "ACGT", "a-R", "ACGT", "a-P", "ACGT")));
        String line = Files.readAllLines(report).get(1);
        assertTrue(line.endsWith("\tdesigned\tassembly\t\t51.5\t59.4\t61.0\tyes\t\t\t\t\t"), line);
        // A minority product called from reads keeps its counts and its label when the report is read back.
        ReportRow minority = WITH_PROBE.calledFrom(new ReportRow.Source.Reads(3, 12, "25%", true),
                ca.canada.inspection.pcr.ReadLevelCaller.ROW_PREFIX + ": complete amplicon in 3 of 12 informative"
                        + " read(s) (25%), a minority product (under 30% of the informative reads), not in the mini-assembly");
        Path minorityReport = ConsolidatedReport.write(Files.createDirectories(tmp.resolve("minority")).resolve("report.tsv"),
                List.of(minority),
                ca.canada.inspection.pcr.PrimerPanel.of(java.util.Map.of("a-F", "ACGT", "a-R", "ACGT", "a-P", "ACGT")));
        assertTrue(Files.readAllLines(minorityReport).get(1).endsWith("\t3\t12\tyes\t\tproduct"));
        ReportRow read = ReportTsv.read(minorityReport).getFirst();
        assertTrue(read.minority() && !read.counted());
        assertEquals(new ReportRow.Source.Reads(3, 12, "25%", true), read.source());
        // So does a product of the mini-assembly that carries the reads' counts of its version, its share as the
        // run shows it: a minority's to a tenth, rounded down.
        ReportRow contig = WITH_PROBE.withSource(new ReportRow.Source.Assembly(true,
                new ReportRow.Source.Reads(1, 7, "14.2%", true)));
        Path contigReport = ConsolidatedReport.write(Files.createDirectories(tmp.resolve("contig")).resolve("report.tsv"), List.of(contig),
                ca.canada.inspection.pcr.PrimerPanel.of(java.util.Map.of("a-F", "ACGT", "a-R", "ACGT", "a-P", "ACGT")));
        assertTrue(Files.readAllLines(contigReport).get(1).contains("\tmini-assembly\t"));
        assertTrue(Files.readAllLines(contigReport).get(1).endsWith("\t1\t7\tyes\t\tproduct"));
        assertEquals(contig.source(), ReportTsv.read(contigReport).getFirst().source());
        ReportRow back = ReportTsv.read(report).getFirst();
        assertEquals(51.5, back.forwardTm());
        assertFalse(back.threePrime());
        // A product the 3' rule alone refuses (since 3.1) gives its flagged site's 3' penalty, and keeps it when
        // the report is read back: listed, not counted.
        ReportRow flagged = new ReportRow("s", "a", new ReportRow.Site(1, 100, 100, "c", "", '+'),
                new ReportRow.Binding("a-F", 1, 1, 0, 58.2, "", 2), new ReportRow.Binding("a-R", 0, 0, 0, 59.36),
                new ReportRow.Probe("a-P", 40, 59, 1, 20, 61.04), ReportRow.Source.ASSEMBLY);
        assertEquals("2", ReportColumn.THREE_PRIME_PENALTY.value(flagged));
        assertEquals("", ReportColumn.THREE_PRIME_PENALTY.value(gated));
        Path flaggedReport = ConsolidatedReport.write(Files.createDirectories(tmp.resolve("flagged")).resolve("report.tsv"),
                List.of(flagged), ca.canada.inspection.pcr.PrimerPanel.of(java.util.Map.of("a-F", "ACGT", "a-R", "ACGT",
                        "a-P", "ACGT")));
        assertTrue(Files.readAllLines(flaggedReport).get(1).endsWith("\tyes\t\t\t\t2\t"));
        ReportRow flaggedBack = ReportTsv.read(flaggedReport).getFirst();
        assertTrue(flaggedBack.threePrime() && !flaggedBack.counted());
        assertEquals(2, flaggedBack.threePrimePenalty());
        assertEquals(59.4, back.reverseTm());
        assertEquals(61.0, back.probeTm());
    }

    @Test
    void aRowSaysHowItsPrimersCameTogetherAndWhatItWasCalledOn() {
        assertEquals("designed", ReportColumn.PAIRING.value(WITH_PROBE));
        assertEquals("one-primer", ReportColumn.pairing(ReportRow.Pairing.ONE_PRIMER));
        assertEquals("two-assays", ReportColumn.pairing(ReportRow.Pairing.TWO_ASSAYS));
        assertEquals("assembly", ReportColumn.SOURCE.value(WITH_PROBE));
        assertEquals("mini-assembly", ReportColumn.source(ReportRow.Source.MINI_ASSEMBLY));
        assertEquals("reads", ReportColumn.source(new ReportRow.Source.Reads(3, 4, "75%")));
        assertEquals("extension", ReportColumn.source(new ReportRow.Source.Extension(2, 3, 2, 3)));
    }

    @Test
    void aCellHoldsNoTabOrLineBreakAndAMissingProbeIsEmpty() {
        assertEquals("len=9000 cov=12 more", ReportColumn.CONTIG_DESCRIPTION.value(WITH_PROBE));
        assertEquals("7350-7369", ReportColumn.PROBE_LOCATION.value(WITH_PROBE));
        assertEquals("20", ReportColumn.PROBE_SIZE.value(WITH_PROBE));
        assertEquals("", ReportColumn.PROBE_MISMATCHES.value(WITHOUT));
    }

    @Test
    void rowsReadBackAsWritten() throws IOException {
        List<ReportColumn> columns = ReportColumn.ALL;
        StringBuilder text = new StringBuilder(String.join("\t", columns.stream().map(ReportColumn::header).toList()));
        for (ReportRow row : List.of(WITH_PROBE, WITHOUT)) {
            text.append('\n').append(String.join("\t", columns.stream().map(column -> column.value(row)).toList()));
        }
        Path report = Files.writeString(dir.resolve("report.tsv"), text + "\n");

        assertEquals(List.of(WITH_PROBE.calledFrom(ReportRow.Source.ASSEMBLY, "len=9000 cov=12 more"), WITHOUT),
                ReportTsv.read(report));
    }

    @Test
    void aReportOfAnEarlierReleaseReadsByItsOldColumnNames() throws IOException {
        // 0.15: Gene, Contig Description, ForwardPrimers, ..., no probe columns when no assay had a probe.
        String header = String.join("\t", "Sample", "Gene", "GenomeLocation", "AmpliconSize", "Contig",
                "Contig Description", "ForwardPrimers", "ReversePrimers", "ForwardMismatches", "ReverseMismatches",
                "Forward3PrimeMismatches", "Reverse3PrimeMismatches", "Strand", "Forward5PrimeUnaligned",
                "Reverse5PrimeUnaligned");
        String row = String.join("\t", "S", "stxQ", "7313-7430", "118", "contig_1", "len=9000", "stxQ-F", "stxQ-R",
                "1", "2", "0", "1", "-", "3", "0");
        Path report = Files.writeString(dir.resolve("old.tsv"), header + "\n" + row + "\n");

        assertEquals(List.of(TestRows.of("S", "stxQ", 7313, 7430, 118, "contig_1", "len=9000", "stxQ-F", "stxQ-R",
                1, 2, 0, 1, '-', null, 3, 0)), ReportTsv.read(report));
    }

    @Test
    void textBetweenQuotesReadsBackAsItIs() throws IOException {
        // A file named "isolate 7".fasta: the reader takes a spreadsheet's quotes off, which split its lane.
        for (String name : List.of("\"isolate 7\"", "\"a \"\"b\"\" c\"", "say \"hi\"", "\"", "plain\ttab")) {
            Path report = Files.writeString(dir.resolve("quoted.tsv"), String.join("\t",
                    ReportColumn.ALL.stream().map(ReportColumn::header).toList()) + "\n"
                    + String.join("\t", ReportColumn.ALL.stream().map(column -> column == ReportColumn.SAMPLE
                    ? ReportColumn.cell(name) : column.value(WITHOUT)).toList()) + "\n");

            assertEquals(ReportColumn.readBack(name), ReportTsv.read(report).getFirst().sample(), name);
        }
    }

    @Test
    void aCellASpreadsheetTakesForAFormulaIsWrittenAsTextAndReadBackAsItWas() throws IOException {
        // A contig description =HYPERLINK(...) became a link in Excel, a sample file -ctrl.fasta showed #NAME?.
        assertEquals("'=HYPERLINK(\"http://x\",\"c\")", ReportColumn.cell("=HYPERLINK(\"http://x\",\"c\")"));
        assertEquals("'-ctrl", ReportColumn.cell("-ctrl"));
        assertEquals("'@SUM(1)", ReportColumn.cell("@SUM(1)"));
        assertEquals("'+cmd", ReportColumn.cell("+cmd"));
        // A strand, a number: as they are.
        assertEquals("-", ReportColumn.cell("-"));
        assertEquals("-5", ReportColumn.cell("-5"));
        assertEquals("+1.5e3", ReportColumn.cell("+1.5e3"));
        for (String name : List.of("-ctrl", "=1+2", "'quoted", "'-already")) {
            Path report = Files.writeString(dir.resolve("formula.tsv"), String.join("\t",
                    ReportColumn.ALL.stream().map(ReportColumn::header).toList()) + "\n"
                    + String.join("\t", ReportColumn.ALL.stream().map(column -> column == ReportColumn.SAMPLE
                    ? ReportColumn.cell(name) : column.value(WITHOUT)).toList()) + "\n");

            assertEquals(name, ReportTsv.read(report).getFirst().sample(), name);
        }
    }
}
