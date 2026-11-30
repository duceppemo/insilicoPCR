package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The record at the head of log.txt names a run's samples, and a run is reopened from it. */
class PreviousRunTest {

    @TempDir
    Path dir;

    private Path reads;
    private Path output;

    /** A run of the samples zeta (a read pair) and alpha (an assembly) that wrote report.tsv. */
    private Path finishedRun() throws IOException {
        reads = Files.createDirectories(dir.resolve("reads"));
        output = Files.createDirectories(dir.resolve("results"));
        Map<String, Sample> samples = new LinkedHashMap<>();
        samples.put("zeta", sample("zeta", "zeta_R1.fastq.gz", "zeta_R2.fastq.gz"));
        samples.put("alpha", sample("alpha", "alpha.fasta"));
        // Not a sample of the run: added to the folder later, or never a sequence file.
        Files.writeString(reads.resolve("md5sums.txt"), "");
        Files.writeString(reads.resolve("late.fasta"), ">c\nACGT\n");
        Path report = output.resolve("report.tsv");
        Files.writeString(report, "Sample\tGene\n");

        QaLogWriter.write(TestContexts.writingTo(output, samples), "0.0.0", report,
                List.of("FASTQ mode Tadpole settings: k=31"));
        return report;
    }

    private Sample sample(String name, String... files) throws IOException {
        Sample sample = new Sample(name);
        for (String file : files) {
            sample.addFile(Files.writeString(reads.resolve(file), ""));
        }
        return sample;
    }

    @Test
    void theRecordNamesTheReportTheSamplesAndTheirFilesOnly() throws IOException {
        finishedRun();

        List<String> lines = Files.readAllLines(output.resolve("log.txt"));
        assertTrue(lines.contains("Consolidated report: report.tsv"), lines.toString());
        assertTrue(!Files.exists(output.resolve("log.txt.part")), "written beside, then moved over the log");
        int inputs = lines.indexOf("Input File(s) :");
        // In the run's order, each sample's files as the sample holds them (read 1 first).
        assertEquals(List.of(reads.resolve("zeta_R1.fastq.gz").toString(), reads.resolve("zeta_R2.fastq.gz").toString(),
                        reads.resolve("alpha.fasta").toString(), "", "Sample analysed: zeta",
                        "Sample analysed: alpha", "Settings:"),
                lines.subList(inputs + 1, inputs + 8));
        assertEquals("FASTQ mode Tadpole settings: k=31", lines.getLast());
    }

    @Test
    void theRunIsReopenedWithItsReportAndSamples() throws IOException {
        Path report = finishedRun();

        PreviousRun run = PreviousRun.open(output);

        assertEquals(report, run.report());
        assertEquals(List.of("zeta", "alpha"), run.samples());
    }

    @Test
    void theRunsMessagesAreNotReadForItsSamples() throws IOException {
        // The messages follow the record: a line of theirs that starts as a line of the record does is not one.
        finishedRun();
        RunLog log = new RunLog(new RunMonitor() {
            @Override
            public void info(String message) {
            }
        });
        log.info("Sample analysed: not a sample");
        log.addMessagesTo(output.resolve("log.txt"));

        assertEquals(List.of("zeta", "alpha"), PreviousRun.open(output).samples());
        List<String> lines = Files.readAllLines(output.resolve("log.txt"));
        assertEquals(List.of("", "Messages of the run:", "Sample analysed: not a sample"),
                lines.subList(lines.size() - 3, lines.size()));
    }

    @Test
    void aSampleNameWithSpacesAroundItIsReadBackAsWritten() throws IOException {
        // "Sample 1 " (from Sample 1 _R1.fastq.gz) read back as "Sample 1": an empty lane of that name stood
        // beside the one with its bands, which read as a negative sample.
        reads = Files.createDirectories(dir.resolve("reads"));
        output = Files.createDirectories(dir.resolve("results"));
        Map<String, Sample> samples = new LinkedHashMap<>();
        samples.put("Sample 1 ", sample("Sample 1 ", "Sample 1 _R1.fastq.gz", "Sample 1 _R2.fastq.gz"));
        Path report = output.resolve("report.tsv");
        Files.writeString(report, "Sample\tGene\n");
        QaLogWriter.write(TestContexts.writingTo(output, samples), "0.0.0", report, List.of());

        assertEquals(List.of("Sample 1 "), PreviousRun.open(output).samples());
    }

    @Test
    void aMovedRunFolderIsReopened() throws IOException {
        finishedRun();
        Path moved = Files.move(output, dir.resolve("archive"));

        PreviousRun run = PreviousRun.open(moved);

        assertEquals(moved.resolve("report.tsv"), run.report());
        assertEquals(List.of("zeta", "alpha"), run.samples());
    }

    @Test
    void aRunOfBefore3IsNotReopenedAndTheMessageSaysWhatToDo() throws IOException {
        // Its folder holds run after run under numbered names, and its report has other columns.
        Path run = Files.createDirectories(dir.resolve("old"));
        Files.writeString(run.resolve("QAlog.txt"), "In Silico PCR version: 2.1.1\nConsolidated report:"
                + " consolidated_report/report.tsv\nInput File(s) :\n/gone/T.fasta\n");
        Files.writeString(Files.createDirectories(run.resolve("consolidated_report")).resolve("report.tsv"), "Sample\n");

        PipelineException error = assertThrows(PipelineException.class, () -> PreviousRun.open(run));

        assertEquals(run + " holds a run of insilicoPCR 2.x or earlier, which this version does not reopen: open its"
                + " report (consolidated_report/report.html) in a browser, or run it again", error.getMessage());
    }

    @Test
    void aFolderWithoutARecordOrWithoutItsReportIsAMessage() throws IOException {
        PipelineException noLog = assertThrows(PipelineException.class, () -> PreviousRun.open(dir));
        assertEquals("log.txt with the record of a run not found in " + dir + ": not the output folder of a finished"
                + " run", noLog.getMessage());

        // A run that failed: its messages, and no record.
        Path failed = Files.createDirectories(dir.resolve("failed"));
        Files.writeString(failed.resolve("log.txt"), "In Silico PCR version: 3.0.0\nThe run did not finish: it wrote"
                + " no report (report.tsv).\n\nMessages of the run:\nConsolidated report: not a record's line\n");
        assertTrue(assertThrows(PipelineException.class, () -> PreviousRun.open(failed)).getMessage()
                .endsWith("not the output folder of a finished run"));

        // The folder chosen in the application, which holds each run in a folder of its own: what to open is said.
        Path chosen = Files.createDirectories(dir.resolve("chosen"));
        for (String run : List.of("insilicoPCR_2026-11-30_141502", "insilicoPCR_2026-12-01_090000")) {
            Path folder = Files.createDirectories(chosen.resolve(run));
            Files.writeString(folder.resolve("report.tsv"), "Sample\tGene\n");
            Files.writeString(folder.resolve("log.txt"), "In Silico PCR version: 3.0.0\n");
        }
        assertEquals("log.txt with the record of a run not found in " + chosen + ": not the output folder of a finished"
                + " run. It holds 2 runs, each in a folder of its own: open one of them, such as"
                + " insilicoPCR_2026-12-01_090000", assertThrows(PipelineException.class,
                () -> PreviousRun.open(chosen)).getMessage());

        Path report = finishedRun();
        Files.delete(report);
        PipelineException noReport = assertThrows(PipelineException.class, () -> PreviousRun.open(output));
        assertEquals("The report of the run in " + output + " is missing: " + report, noReport.getMessage());
    }
}
