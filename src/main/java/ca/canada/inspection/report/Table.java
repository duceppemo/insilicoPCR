package ca.canada.inspection.report;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * One table of a run's results, as the run holds it: what a TSV file and a list of {@code results.json} are both
 * written from, so that the two cannot disagree. The values are the run's own, before a TSV cell is made of them
 * ({@link ReportColumn#cell}): text, or several texts where a column holds several values (a sample's files).
 *
 * <p>The rows may be worked out as they are asked for: a report of millions of products is written row by row,
 * never held whole as text.</p>
 *
 * @param columns the columns' names, in order: the header of the TSV file, the fields of a JSON row
 * @param rows    the rows, a value for each column: a {@link String} (empty where the column does not apply) or
 *                a {@link List} of them
 */
public record Table(List<String> columns, List<? extends List<?>> rows) {
    public Table {
        columns = List.copyOf(columns);
    }

    /** What joins the values of a cell that holds several, in the TSV file. */
    static final String JOINED = "; ";

    /** A row of the table, checked: a value for each column. */
    List<?> row(int index) {
        List<?> row = rows.get(index);
        if (row.size() != columns.size()) {
            throw new IllegalStateException("A row of " + row.size() + " values for " + columns.size()
                    + " columns: " + row);
        }
        return row;
    }

    /** A value as the text of its TSV cell, before {@link ReportColumn#cell}: several values joined. */
    static String text(Object value) {
        return value instanceof List<?> several
                ? String.join(JOINED, several.stream().map(String::valueOf).toList()) : (String) value;
    }

    /**
     * Writes the table as TSV into {@code file}, its lines ending in LF on every system: beside it first, then
     * moved over it, and whatever stops the writing (a full disk, a row that cannot be worked out), no file cut
     * short is left where a whole one is read.
     */
    void writeTsv(Path file) throws IOException {
        Path part = ca.canada.inspection.util.OutputFiles.partOf(file);
        boolean written = false;
        try {
            writeRows(part);
            ca.canada.inspection.util.OutputFiles.moveOver(part, file);
            written = true;
        } finally {
            if (!written) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            }
        }
    }

    private void writeRows(Path file) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write(String.join("\t", columns));
            writer.write('\n');
            for (int index = 0; index < rows.size(); index++) {
                boolean first = true;
                for (Object value : row(index)) {
                    if (!first) {
                        writer.write('\t');
                    }
                    writer.write(ReportColumn.cell(text(value)));
                    first = false;
                }
                writer.write('\n');
            }
        }
    }
}
