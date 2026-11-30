package ca.canada.inspection.report;

import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReportRow;

import java.io.IOException;
import java.io.UncheckedIOException;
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
        return write(report, table(rows, primers));
    }

    /**
     * The report's rows as a table: every column, every report (since 1.0: the probe columns and the size check
     * were left out when no assay had a probe or a size, which moved the columns after them).
     */
    public static Table table(List<ReportRow> rows, PrimerPanel primers) {
        ExpectedSizes expectedSizes = primers.expectedSizes();
        // A row's text is made when it is asked for: a run of millions of products held them all twice, as rows
        // and as text, until its last file was written.
        return new Table(COLUMNS, new java.util.AbstractList<List<String>>() {
            @Override
            public List<String> get(int index) {
                ReportRow row = rows.get(index);
                List<String> line = new ArrayList<>(COLUMNS.size());
                ReportColumn.BEFORE_SIZE_CHECK.forEach(column -> line.add(column.raw(row)));
                line.add(expectedSizes.labelText(row.assay(), row.size()));
                ReportColumn.AFTER_SIZE_CHECK.forEach(column -> line.add(column.raw(row)));
                return line;
            }

            @Override
            public int size() {
                return rows.size();
            }
        });
    }

    /** Writes {@code table}, the rows of a run ({@link #table}), as {@code report}, and returns it. */
    public static Path write(Path report, Table table) {
        try {
            table.writeTsv(report);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write consolidated report: " + report, e);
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
