package ca.canada.inspection.report;

import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Writes the findings of {@link FastqDiagnostics} as {@code fastq_diagnostics.tsv} ({@link RunFiles#FASTQ_DIAGNOSTICS}). */
public final class FastqDiagnosticsReport {

    public static final String HEADER = String.join("\t",
            "Sample", "Assay", "Status", "Assembly", "ReadsWithForward", "ReadsWithReverse", "ReadsWithProbe",
            "CheckableLength", "ReadDetail", "AssemblyDetail");

    private FastqDiagnosticsReport() {
    }

    /** Writes the findings as TSV; the header is written even when there are none. */
    public static void write(Path file, List<Finding> findings) {
        try {
            table(findings).writeTsv(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write FASTQ diagnostics: " + file, e);
        }
    }

    /** The findings as a table. */
    public static Table table(List<Finding> findings) {
        return new Table(List.of(HEADER.split("\t")), findings.stream().map(finding -> List.of(finding.sample(),
                finding.assay(), finding.status().name(), finding.assembly().name(),
                String.valueOf(finding.readsWithOligo().forward()), String.valueOf(finding.readsWithOligo().reverse()),
                String.valueOf(finding.readsWithOligo().probe()), String.valueOf(finding.checkableLength()),
                finding.readDetail(), finding.assemblyDetail())).toList());
    }
}
