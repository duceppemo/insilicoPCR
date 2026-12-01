package ca.canada.inspection.report;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.util.InputCheck;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Writes {@code samples.tsv} beside a report ({@link RunFiles#SAMPLES}; {@code report_samples.tsv} up to 2.x):
 * every sample of the run, analysed or left out and why, with its products counted. A sample with no product has
 * no row in the report, so this is where a script finds the negatives (since 1.0; before, only the lines of
 * {@code QAlog.txt} listed the samples).
 */
public final class SamplesReport {


    public static final String HEADER = String.join("\t", "Sample", "Status", "Input", "Files", "Products", "Detected",
            "Reason");

    /** A sample analysed. */
    public static final String ANALYSED = "analysed";
    /**
     * A sample left out (named in a warning and in log.txt): for a faulty input file, files that share its name
     * or whose names differ only in case, a file name that makes no sample name, or long reads.
     */
    public static final String NOT_ANALYSED = "not-analysed";

    private SamplesReport() {
    }

    /**
     * Writes the samples of the run that wrote {@code report}, sorted by name, and returns the file.
     *
     * @param samples the samples analysed
     * @param issues  the samples left out, one or more problems each
     * @param rows    the report's rows, counted per sample
     */
    public static Path write(Path report, Collection<Sample> samples, List<InputCheck.Issue> issues,
                             List<ReportRow> rows) {
        return write(report, table(samples, issues, rows));
    }

    /** The samples of a run as a table, sorted by name: see {@link #write}. */
    public static Table table(Collection<Sample> samples, List<InputCheck.Issue> issues, List<ReportRow> rows) {
        // Products, not rows: one product is one assay at one place, whatever rows show it.
        Map<String, Integer> products = new TreeMap<>();
        rows.stream().map(row -> List.of(row.sample(), row.assay(), row.contig(), String.valueOf(row.start()),
                String.valueOf(row.end()))).distinct().forEach(product -> products.merge(product.getFirst(), 1, Integer::sum));
        // Those of them that count for their assay: the probe detects them, or the assay has none, they are no
        // minority products, and not made by one primer alone (since 3.0, when a product without its probe, and one a minority of the reads holds,
        // are products too: a sample with only such products is positive for no assay).
        Map<String, Integer> detected = new TreeMap<>();
        rows.stream().filter(ReportRow::counted).map(row -> List.of(row.sample(), row.assay(), row.contig(),
                String.valueOf(row.start()), String.valueOf(row.end()))).distinct()
                .forEach(product -> detected.merge(product.getFirst(), 1, Integer::sum));
        // A sample's files as the list they are: joined for the TSV cell, where a name that holds "; " reads as
        // two, and kept apart in results.json.
        Map<String, List<Object>> lines = new TreeMap<>();
        for (Sample sample : samples) {
            lines.put(sample.getName(), List.of(sample.getName(), ANALYSED, input(sample.getFileType()),
                    sample.files().stream().map(file -> file.getFileName().toString()).toList(),
                    String.valueOf(products.getOrDefault(sample.getName(), 0)),
                    String.valueOf(detected.getOrDefault(sample.getName(), 0)), ""));
        }
        Map<String, List<InputCheck.Issue>> leftOut = new LinkedHashMap<>();
        issues.forEach(issue -> leftOut.computeIfAbsent(issue.sample(), name -> new ArrayList<>()).add(issue));
        leftOut.forEach((name, problems) -> lines.putIfAbsent(name, List.of(name, NOT_ANALYSED,
                problems.stream().flatMap(issue -> issue.files().stream()).anyMatch(SamplesReport::reads) ? "reads"
                        : "assembly",
                problems.stream().flatMap(issue -> issue.sampleFiles().stream()).distinct().toList(), "",
                "", String.join("; ", problems.stream().map(issue -> issue.problem()
                        + (issue.detail().isEmpty() ? "" : " (" + issue.detail() + ")")).toList()))));

        return new Table(List.of(HEADER.split("\t")), List.copyOf(lines.values()));
    }

    /** Writes {@code table}, the samples of a run ({@link #table}), beside {@code report}, and returns the file. */
    public static Path write(Path report, Table table) {
        Path file = RunFiles.beside(report, RunFiles.SAMPLES);
        try {
            table.writeTsv(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write the samples of the report: " + file, e);
        }
        return file;
    }

    /** Whether a file named {@code name} holds reads, as the run names its input files. */
    private static boolean reads(String name) {
        return ca.canada.inspection.util.SequenceFileUtils.hasExtension(name,
                ca.canada.inspection.util.SequenceFileUtils.FASTQ_EXTENSIONS);
    }

    private static String input(Sample.FileType type) {
        return type == Sample.FileType.FASTQ ? "reads" : "assembly";
    }
}
