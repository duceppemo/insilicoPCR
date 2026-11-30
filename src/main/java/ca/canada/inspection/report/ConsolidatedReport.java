package ca.canada.inspection.report;

import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReportRow;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Writes the final consolidated PCR/qPCR report. Shared by the command-line
 * pipeline and the GUI pipeline so both report identical amplicons.
 */
public final class ConsolidatedReport {

    private ConsolidatedReport() {
    }

    /**
     * Writes {@code rows} as {@code report}, the run's {@link RunFiles#REPORT}, and returns it. The rows are the
     * run's, in order ({@link Products#ofRun}); this only writes them. When the
     * primer file declares product sizes, each row is labelled with what its size is for the
     * assay ({@link ExpectedSizes#COLUMN}, after the columns of 1.x); the label never removes a row.
     *
     * <p>One name, since 3.0: a folder holds one run ({@code report(1).tsv} and on are no more).</p>
     */
    public static Path write(Path report, List<ReportRow> rows, PrimerPanel primers) {
        ExpectedSizes expectedSizes = primers.expectedSizes();
        // Every column, every report (since 1.0): the probe columns and the size check were left out when no assay
        // had a probe or a size, which moved the columns after them.
        // Written beside it, then moved over it: a report cut short (a full disk) is not left under the name a
        // script reads. Its lines end in LF on every system, as the other files a run writes do.
        Path part = ca.canada.inspection.util.OutputFiles.partOf(report);
        boolean written = false;
        try {
            try (BufferedWriter writer = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
                writer.write(HEADER);
                writer.write('\n');
                for (ReportRow row : rows) {
                    writer.write(String.join("\t", ReportColumn.BEFORE_SIZE_CHECK.stream()
                            .map(column -> column.value(row)).toList()));
                    writer.write("\t" + expectedSizes.labelText(row.assay(), row.size()));
                    for (ReportColumn column : ReportColumn.AFTER_SIZE_CHECK) {
                        writer.write("\t" + column.value(row));
                    }
                    writer.write('\n');
                }
            }
            ca.canada.inspection.util.OutputFiles.moveOver(part, report);
            written = true;
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write consolidated report: " + report, e);
        } finally {
            // Whatever stopped it (a full disk, a row that could not be worked out): no half of a report is left.
            if (!written) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            }
        }
        return report;
    }

    /** The names of every report's columns, in order: those of {@link ReportColumn}, the size check among them. */
    public static final List<String> COLUMNS = java.util.stream.Stream.of(
            ReportColumn.BEFORE_SIZE_CHECK.stream().map(ReportColumn::header),
            java.util.stream.Stream.of(ExpectedSizes.COLUMN),
            ReportColumn.AFTER_SIZE_CHECK.stream().map(ReportColumn::header)).flatMap(names -> names).toList();

    /** The header line of every report ({@link #COLUMNS}). */
    public static final String HEADER = String.join("\t", COLUMNS);
}
