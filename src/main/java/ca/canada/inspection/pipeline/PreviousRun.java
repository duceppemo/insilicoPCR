package ca.canada.inspection.pipeline;

import ca.canada.inspection.report.RunFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A finished run, reopened from its output folder: the report it wrote and the samples it
 * analysed, as the record in its {@code log.txt} names them ({@link QaLogWriter#SAMPLE_PREFIX}).
 *
 * <p>A folder of 3.0 or later, which holds one run under fixed names. A folder of 2.x or earlier
 * ({@code QAlog.txt}, {@code consolidated_report/}) is not reopened: its report has other columns.</p>
 *
 * @param report  the run's consolidated report
 * @param samples the samples it analysed: one gel lane each, with or without a band
 */
public record PreviousRun(Path report, List<String> samples) {
    public PreviousRun {
        samples = List.copyOf(samples);
    }

    /** The finished run of {@code runDirectory}. */
    public static PreviousRun open(Path runDirectory) {
        Path log = runDirectory.resolve(RunFiles.LOG);
        Path report = runDirectory.resolve(RunFiles.REPORT);
        if (Files.exists(runDirectory.resolve("QAlog.txt")) || Files.isDirectory(runDirectory.resolve("consolidated_report"))) {
            throw new PipelineException(runDirectory + " holds a run of insilicoPCR 2.x or earlier, which this"
                    + " version does not reopen: open its report (consolidated_report/report.html) in a browser, or"
                    + " run it again");
        }
        List<String> record = Files.isRegularFile(log) ? record(log) : List.of();
        if (record.stream().noneMatch(line -> line.startsWith(QaLogWriter.REPORT_PREFIX))) {
            // No log, or the log of a run that did not finish: its messages, and no record.
            throw new PipelineException(RunFiles.LOG + " with the record of a run not found in " + runDirectory
                    + ": not the output folder of a finished run" + runsInside(runDirectory));
        }
        if (!Files.isRegularFile(report)) {
            throw new PipelineException("The report of the run in " + runDirectory + " is missing: " + report);
        }
        return new PreviousRun(report, valueOf(record, QaLogWriter.SAMPLE_PREFIX));
    }

    /**
     * What to open instead, when {@code folder} is the one chosen in the application, which holds each of its
     * runs in a folder of its own ({@code insilicoPCR_2026-11-30_141502}); nothing otherwise.
     */
    private static String runsInside(Path folder) {
        if (!Files.isDirectory(folder)) {
            return "";
        }
        try (java.util.stream.Stream<Path> entries = Files.list(folder)) {
            List<String> runs = entries.filter(entry -> Files.isRegularFile(entry.resolve(RunFiles.REPORT))
                    && Files.isRegularFile(entry.resolve(RunFiles.LOG))).map(entry -> entry.getFileName().toString())
                    .sorted(java.util.Comparator.reverseOrder()).toList();
            return runs.isEmpty() ? "" : ". It holds " + runs.size() + " run" + (runs.size() == 1 ? "" : "s")
                    + ", each in a folder of its own: open one of them, such as " + runs.getFirst();
        } catch (IOException | java.io.UncheckedIOException e) {
            return "";
        }
    }

    /** The lines of the record at the head of {@code log}: those before the run's messages. */
    private static List<String> record(Path log) {
        List<String> lines = new ArrayList<>();
        try (java.io.BufferedReader reader = Files.newBufferedReader(log, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null && !line.equals(RunLog.MESSAGES); ) {
                lines.add(line);
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            throw new PipelineException("Unable to read " + log, e);
        }
        return lines;
    }

    private static List<String> valueOf(List<String> lines, String prefix) {
        List<String> values = new ArrayList<>();
        for (String line : lines) {
            if (line.startsWith(prefix)) {
                // As written: a sample named "Sample 1 " (from Sample 1 _R1.fastq.gz) is not "Sample 1",
                // whose empty lane stood beside the one holding its bands.
                values.add(line.substring(prefix.length()));
            }
        }
        return values;
    }
}
