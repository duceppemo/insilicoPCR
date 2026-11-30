package ca.canada.inspection.report;

import ca.canada.inspection.pcr.NoProduct;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Writes {@code no_product.tsv} beside a report ({@link RunFiles#NO_PRODUCT}; {@code report_no_product.tsv} in 2.x,
 * since 2.0): each assay without a product in a sample, and why ({@link NoProduct}). The report lists what the
 * reactions make; this, what they do not, and the rule that decided it.
 */
public final class NoProductReport {

    public static final String HEADER = String.join("\t", "Sample", "Assay", "Oligo", "Reason", "BestSite",
            "BestSiteTm", "NeededTm");

    private NoProductReport() {
    }

    /** Writes {@code noProducts} beside {@code report} and returns the file. */
    public static Path write(Path report, List<NoProduct> noProducts) {
        return write(report, table(noProducts));
    }

    /** The assays without a product as a table. */
    public static Table table(List<NoProduct> noProducts) {
        // A row's text is made when it is asked for, as the report's: a run of thousands of samples has a row for
        // each assay without a product in each.
        return new Table(List.of(HEADER.split("\t")), new java.util.AbstractList<List<String>>() {
            @Override
            public List<String> get(int index) {
                NoProduct row = noProducts.get(index);
                return List.of(row.sample(), row.assay(), row.oligo(), row.reason(), row.site(),
                        ReportColumn.tm(row.siteTm()), ReportColumn.tm(row.neededTm()));
            }

            @Override
            public int size() {
                return noProducts.size();
            }
        });
    }

    /** Writes {@code table}, the assays without a product ({@link #table}), beside {@code report}; returns the file. */
    public static Path write(Path report, Table table) {
        Path file = RunFiles.beside(report, RunFiles.NO_PRODUCT);
        try {
            table.writeTsv(file);
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write the assays without a product: " + file, e);
        }
        return file;
    }
}
