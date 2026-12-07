package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.util.InputCheck;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Writes the record of a finished run at the head of its {@code log.txt} ({@code QAlog.txt} up to 2.x): how it
 * was run, on which files, which samples it analysed and which report it wrote. The run's messages follow it
 * ({@link RunLog}). {@link PreviousRun} reads the samples back to reopen the run.
 */
final class QaLogWriter {
    static final DateTimeFormatter QA_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm:ss");

    /** Starts the line naming the run's consolidated report, relative to the output folder. */
    static final String REPORT_PREFIX = "Consolidated report: ";
    /** Starts each line naming a sample the run analysed (one gel lane each). */
    static final String SAMPLE_PREFIX = "Sample analysed: ";
    /** Starts the list of the run's input files. */
    static final String INPUTS_MARKER = "Input File(s) :";
    /** Starts the line that names a sample left out for a faulty input file (since 0.13.0). */
    static final String NOT_ANALYSED_PREFIX = "Sample not analysed: ";

    private QaLogWriter() {
    }

    /**
     * Writes the record of the run that wrote {@code report}, as the run's {@code log.txt}.
     *
     * @param report     the consolidated report the run wrote
     * @param extraLines run-specific lines appended at the end (input issues, FASTQ-mode diagnostics)
     */
    static void write(PipelineContext context, String version, Path report, List<String> extraLines) {
        Path output = context.directories().output();
        Path qLog = context.directories().log();
        // Written beside it, then moved over it: a write that stops partway (a full disk, the
        // program ending) leaves the last finished run's log whole, not half of this one.
        Path written = ca.canada.inspection.util.OutputFiles.partOf(qLog);
        try (BufferedWriter writer = Files.newBufferedWriter(written, StandardCharsets.UTF_8)) {
            writeLine(writer, PipelineDirectories.LOG_START + version);
            writeLine(writer, "Date run: " + QA_DATE_FORMAT.format(LocalDateTime.now()));
            writeLine(writer, "Run by user: " + System.getProperty("user.name"));
            writeLine(writer, "BBTools Location: " + context.dependencies().bbmapDirectory());
            writeLine(writer, "Output Folder: " + output);
            writeLine(writer, "Primer File: " + context.config().primers());
            writeLine(writer, REPORT_PREFIX + relative(output, report));
            // The files of the samples analysed: a folder may hold other files, and files may be
            // added to it after the run.
            writeLine(writer, INPUTS_MARKER);
            for (Path file : context.samples().values().stream().flatMap(sample -> sample.files().stream())
                    .toList()) {
                writeLine(writer, file.toAbsolutePath().toString());
            }
            // A blank line ends the input-file list; readers before 0.15.1 stop there.
            writeLine(writer, "");
            for (Sample sample : context.samples().values()) {
                writeLine(writer, SAMPLE_PREFIX + sample.getName());
            }
            for (String line : RunSettings.lines(context.config(), context.hasFastqSamples())) {
                writeLine(writer, line);
            }
            writeLine(writer, "  Tools: " + context.dependencies().versions());
            for (String line : extraLines) {
                writeLine(writer, line);
            }
            writer.close();
            ca.canada.inspection.util.OutputFiles.moveOver(written, qLog);
        } catch (IOException e) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(written);
            throw new PipelineException("Could not write the run's log: " + qLog, e);
        }
    }


    private static String relative(Path output, Path report) {
        Path absoluteOutput = output.toAbsolutePath().normalize();
        Path absoluteReport = report.toAbsolutePath().normalize();
        return absoluteReport.startsWith(absoluteOutput)
                ? absoluteOutput.relativize(absoluteReport).toString().replace('\\', '/')
                : absoluteReport.toString();
    }

    private static void writeLine(BufferedWriter writer, String line) throws IOException {
        writer.write(line);
        writer.write('\n');
    }

    /** What the record says about the input that was left out; empty when nothing was. */
    static List<String> inputIssueLines(List<InputCheck.Issue> issues) {
        if (issues.isEmpty()) {
            return List.of();
        }
        Map<String, List<String>> bySample = new LinkedHashMap<>();
        issues.forEach(issue -> bySample.computeIfAbsent(issue.sample(), ignored -> new ArrayList<>())
                .add(issue.describe()));
        List<String> lines = new ArrayList<>();
        lines.add("Input not analysed: nothing was run on these samples (a faulty file, files whose names clash,"
                + " make no sample name or cannot be used as they are, or long reads), or the program failed on them"
                + " (an error of insilicoPCR, to report with this log): each line says which.");
        bySample.forEach((sample, problems) -> {
            // As the warnings write a name: one that holds a line break made a line of its own in the record.
            lines.add(NOT_ANALYSED_PREFIX + InputCheck.visible(sample));
            problems.forEach(problem -> lines.add("  " + problem));
        });
        lines.add("");
        return lines;
    }
}
