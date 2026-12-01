package ca.canada.inspection.report;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.TestRows;
import ca.canada.inspection.util.InputCheck;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SamplesReportTest {

    @TempDir
    Path dir;

    @Test
    void aProductOfOnePrimerAloneIsAProductAndNoDetection() throws IOException {
        // One primer binding in both directions: listed, counted among the products, and not among those that
        // count for their assay (it was, and the sample read as positive for an assay whose pair made nothing).
        Sample sample = sample("inv", Sample.FileType.FASTA, "inv.fasta");
        Table table = SamplesReport.table(List.of(sample), List.of(), List.of(
                TestRows.of("inv", "toxA", 1, 300, 300, "c1", "", "toxA-F", "toxA-F", 0, 0, 0, 0, '+', null, 0, 0),
                TestRows.row("inv", "stxQ", 1, 118, "c1", "")));

        assertEquals(List.of("inv", "analysed", "assembly", List.of("inv.fasta"), "2", "1", ""), table.rows().getFirst());
    }

    @Test
    void everySampleIsListedAnalysedOrNotWithItsProductsCounted() throws IOException {
        // A sample with no product has no row in report.tsv: only the log's lines named the negatives.
        Sample positive = sample("iso1", Sample.FileType.FASTA, "iso1.fasta");
        Sample negative = sample("iso2", Sample.FileType.FASTA, "iso2.fasta");
        Sample reads = sample("lib", Sample.FileType.FASTQ, "lib_R1.fastq.gz", "lib_R2.fastq.gz");
        List<InputCheck.Issue> issues = List.of(
                new InputCheck.Issue("cut", List.of("cut_R1.fq.gz"), "the file is cut short", "gzip ends early",
                        List.of("cut_R1.fq.gz", "cut_R2.fq.gz")),
                new InputCheck.Issue("cut", List.of("cut_R2.fq.gz"), "the pair holds fewer reads", ""),
                new InputCheck.Issue("=bad", List.of("=bad.fasta"), "the file holds no sequence", ""),
                // One mate cut short: both the sample's files are listed, not only the faulty one.
                new InputCheck.Issue("half", List.of("half_R1.fq.gz"), "the file is cut short", "",
                        List.of("half_R1.fq.gz", "half_R2.fq.gz")));
        Path report = dir.resolve("report.tsv");

        Path written = SamplesReport.write(report, List.of(reads, negative, positive), issues, List.of(
                TestRows.row("iso1", "toxA", 1, 312, "c1", ""), TestRows.row("iso1", "stxQ", 1, 118, "c1", ""),
                TestRows.row("iso1", "stxQ", 1, 118, "c1", "the same product, shown again"),
                TestRows.row("lib", "toxA", 1, 312, "contig_1", ""),
                // A minority product of the reads: a product too, and no detection.
                TestRows.row("lib", "its", 1, 400, "read_3", "").calledFrom(
                        new ca.canada.inspection.pcr.ReportRow.Source.Reads(2, 10, "20%", true), "minority"),
                // A product its probe does not detect: a product, not a detection.
                TestRows.row("lib", "stxQ", 1, 118, "contig_2", "").withProbe(
                        ca.canada.inspection.pcr.ReportRow.Probe.notDetected("stxQ-P"))));

        assertEquals(dir.resolve("samples.tsv"), written);
        assertEquals(List.of(
                "Sample\tStatus\tInput\tFiles\tProducts\tDetected\tReason",
                "'=bad\tnot-analysed\tassembly\t'=bad.fasta\t\t\tthe file holds no sequence",
                "cut\tnot-analysed\treads\tcut_R1.fq.gz; cut_R2.fq.gz\t\t\tthe file is cut short (gzip ends early);"
                        + " the pair holds fewer reads",
                "half\tnot-analysed\treads\thalf_R1.fq.gz; half_R2.fq.gz\t\t\tthe file is cut short",
                "iso1\tanalysed\tassembly\tiso1.fasta\t2\t2\t",
                "iso2\tanalysed\tassembly\tiso2.fasta\t0\t0\t",
                "lib\tanalysed\treads\tlib_R1.fastq.gz; lib_R2.fastq.gz\t3\t1\t"), Files.readAllLines(written));
    }

    private Sample sample(String name, Sample.FileType type, String... files) {
        Sample sample = new Sample(name);
        sample.setFileType(type);
        for (String file : files) {
            sample.addFile(dir.resolve(file));
        }
        return sample;
    }
}
