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
        Path file = RunFiles.beside(report, RunFiles.NO_PRODUCT);
        try (BufferedWriter writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            writer.write(HEADER);
            writer.write('\n');
            for (NoProduct row : noProducts) {
                writer.write(String.join("\t", List.of(row.sample(), row.assay(), row.oligo(), row.reason(),
                        row.site(), ReportColumn.tm(row.siteTm()), ReportColumn.tm(row.neededTm())).stream()
                        .map(ReportColumn::cell).toList()));
                writer.write('\n');
            }
        } catch (IOException e) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(file); // cut short, it would be read as whole
            throw new UncheckedIOException("Unable to write the assays without a product: " + file, e);
        }
        return file;
    }
}
