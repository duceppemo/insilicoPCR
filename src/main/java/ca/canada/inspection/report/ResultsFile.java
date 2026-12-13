package ca.canada.inspection.report;

import ca.canada.inspection.util.Json;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.AbstractList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Writes {@code results.json} (since 3.0): a run's results as one document, for a program to read. Its lists are
 * the tables the TSV files are written from ({@link Table}), their fields named as the TSV columns are and their
 * values typed (a number as a number, yes or no as true or false, nothing as null), plus one list that is in no
 * TSV file: {@code calls}, what each sample shows for each assay of the primer file, as the HTML report's grid
 * shows it.
 *
 * <p>{@link #SCHEMA} names the layout. A field, a list or a value added later keeps the number; a field renamed,
 * removed or given another meaning changes it.</p>
 */
public final class ResultsFile {
    /**
     * The layout of the document: its name and its number. 2 (3.2): {@code ReadsSupporting} also counts the reads
     * that hold the product but for sequencing errors, and {@code ReadsCountedOn} says what the counts were counted
     * on; 1 (3.0).
     */
    public static final String SCHEMA = "insilicoPCR/results/2";

    private ResultsFile() {
    }

    /** The columns that hold a whole number, or nothing. */
    static final Set<String> WHOLE = Set.of("AmpliconSize", "ForwardMismatches", "ReverseMismatches",
            "Forward3PrimeMismatches", "Reverse3PrimeMismatches", "ProbeSize", "ProbeMismatches",
            "Forward5PrimeUnpaired", "Reverse5PrimeUnpaired", "ReadsSupporting", "ReadsInformative", "Products",
            "Detected", "ReadsWithForward", "ReadsWithReverse", "ReadsWithProbe", "CheckableLength",
            "ThreePrimePenalty");
    /** The columns that hold a temperature, to a tenth of a degree, or nothing. */
    static final Set<String> DECIMAL = Set.of("ForwardTm", "ReverseTm", "ProbeTm", "BestSiteTm", "NeededTm");
    /** The columns that say yes or no, or nothing where the question does not arise (an assay without a probe). */
    static final Set<String> YES_OR_NO = Set.of("ProbeDetected");
    /** The columns that say yes, or nothing for no. */
    static final Set<String> YES_OR_NOTHING = Set.of("Minority");
    /** The columns that hold several values: a list in the document, joined in the TSV file. */
    static final Set<String> SEVERAL = Set.of("Files");

    /**
     * The rows of {@code table} as JSON objects, a field for each column in the table's order; each made when it
     * is asked for, so that a table of millions of rows is written without being held twice.
     */
    static List<Map<String, Object>> typed(Table table) {
        return new AbstractList<>() {
            @Override
            public Map<String, Object> get(int index) {
                List<?> row = table.row(index);
                Map<String, Object> typed = new LinkedHashMap<>();
                for (int column = 0; column < row.size(); column++) {
                    String name = table.columns().get(column);
                    typed.put(name, typed(name, row.get(column)));
                }
                return typed;
            }

            @Override
            public int size() {
                return table.rows().size();
            }
        };
    }

    /** The value of column {@code name} that {@code value}, a table's, stands for. */
    static Object typed(String name, Object value) {
        if (value instanceof List<?> several) {
            return List.copyOf(several);
        }
        String text = (String) value;
        if (SEVERAL.contains(name)) {
            return text.isEmpty() ? List.of() : List.of(text);
        }
        if (YES_OR_NOTHING.contains(name)) {
            return "yes".equals(text);
        }
        if (text.isEmpty()) {
            return null;
        }
        try {
            if (WHOLE.contains(name)) {
                return Long.parseLong(text);
            }
            if (DECIMAL.contains(name)) {
                return new BigDecimal(text);
            }
        } catch (NumberFormatException e) {
            return text; // as the table has it: nothing a run writes there, and no reason to lose it
        }
        if (YES_OR_NO.contains(name)) {
            return "yes".equals(text) ? Boolean.TRUE : "no".equals(text) ? Boolean.FALSE : text;
        }
        return text;
    }

    /** The call of a sample left out of the run: nothing was run on it, and it is positive or negative for nothing. */
    public static final String NOT_ANALYSED = "not-analysed";

    /**
     * A call as the document names it. Written out, not made from the state's own name: these words are the
     * contract, and a state renamed in the program must not rename one.
     */
    static String call(HtmlReport.State state) {
        return switch (state) {
            case TARGET -> "target";
            case AMPLIFIED -> "amplified";
            case OTHER -> "other";
            case UNEXPECTED -> "unexpected";
            case ONE_PRIMER -> "one-primer";
            case MINORITY -> "minority";
            case THREE_PRIME -> "three-prime";
            case INCONCLUSIVE -> "inconclusive";
            case UNCONFIRMED -> "unconfirmed";
            case ACROSS_ENDS -> "across-ends";
            case UNCHECKED -> "unchecked";
            case NOT_DETECTED -> "not-detected";
            case NONE -> "none";
        };
    }

    /** The group of the calls of a sample left out of the run. */
    static final String UNDETERMINED = "undetermined";

    /**
     * The group of a call, as the document names it: how the call counts. The program's own four groups, but
     * for two: a product that could span contig ends, and one the reads could not have shown, are no negatives
     * a reader can rely on (the page says so of each), and are {@link #UNDETERMINED} here.
     */
    static String group(HtmlReport.State state) {
        return switch (state) {
            case TARGET, AMPLIFIED -> "positive";
            case OTHER, UNEXPECTED, ONE_PRIMER -> "other-size";
            case MINORITY, THREE_PRIME, INCONCLUSIVE, UNCONFIRMED -> "withheld";
            case ACROSS_ENDS, UNCHECKED -> UNDETERMINED;
            case NOT_DETECTED, NONE -> "negative";
        };
    }

    /** The plain answer of a group, where it has one: yes for a positive, no for a negative, none otherwise. */
    static Boolean positive(String group) {
        return group.equals("positive") ? Boolean.TRUE : group.equals("negative") ? Boolean.FALSE : null;
    }

    /**
     * What each sample shows for each assay of the primer file: a row for each pair, sorted by sample then assay,
     * the samples left out of the run among them ({@link #NOT_ANALYSED}). For a sample analysed, the row is the
     * cell of the HTML report's grid ({@link ReportGrid}).
     *
     * <p>{@code Call} is the cell's state; {@code Group} how it counts (positive, other-size, withheld,
     * undetermined, negative; {@code not-analysed} for a sample left out); {@code Positive} the plain answer
     * where there is one: true for a positive, false for a negative, null for the others, which are neither;
     * {@code Products} how many products the sample has for the assay, whatever they count for; {@code Sizes}
     * the sizes behind the cell; {@code Note} what the cell adds, or null.</p>
     *
     * <p>A column of the grid for the products of two assays ({@code A+B}) is no assay of the primer file, and
     * has no row here: such a product is in {@code products}, with {@code Pairing} {@code two-assays}.</p>
     *
     * <p>A row is made when it is asked for: a run of ten thousand samples and a hundred assays has a million
     * of them, and held whole they took more memory than the rest of the run's last step.</p>
     */
    static List<Map<String, Object>> calls(HtmlReport.Input input) {
        List<HtmlReport.Product> products = HtmlReport.products(input.rows(), input.primers());
        List<String> assays = List.copyOf(new TreeSet<>(input.primers().assays().keySet()));
        ReportGrid grid = ReportGrid.of(products, input.sampleNames(), assays, input.primers().expectedSizes(),
                input.findings(), input.splits(), input.listedUnder(), input.primers()::length,
                input.readMinFraction());
        // Every sample, in one order: those of the grid, and those left out, which the grid does not have.
        Set<String> all = new TreeSet<>(grid.samples());
        input.inputIssues().forEach(issue -> all.add(issue.sample()));
        List<String> samples = List.copyOf(all);
        return new AbstractList<>() {
            @Override
            public Map<String, Object> get(int index) {
                String sample = samples.get(index / assays.size());
                String assay = assays.get(index % assays.size());
                Map<String, HtmlReport.Cell> cells = grid.cells().get(sample);
                return cells == null ? notAnalysed(sample, assay) : call(sample, assay, cells.get(assay));
            }

            @Override
            public int size() {
                return samples.size() * assays.size();
            }
        };
    }

    private static Map<String, Object> call(String sample, String assay, HtmlReport.Cell cell) {
        String group = group(cell.state());
        Map<String, Object> call = new LinkedHashMap<>();
        call.put("Sample", sample);
        call.put("Assay", assay);
        call.put("Call", call(cell.state()));
        call.put("Group", group);
        call.put("Positive", positive(group));
        // Products, not rows: one product is one place, whatever rows show it.
        call.put("Products", cell.products().stream().map(product -> List.of(product.row().contig(),
                product.row().start(), product.row().end())).distinct().count());
        call.put("Sizes", cell.shownSizes().stream().map(Integer::longValue).toList());
        call.put("Note", cell.note().isEmpty() ? null : cell.note());
        return call;
    }

    private static Map<String, Object> notAnalysed(String sample, String assay) {
        Map<String, Object> call = new LinkedHashMap<>();
        call.put("Sample", sample);
        call.put("Assay", assay);
        call.put("Call", NOT_ANALYSED);
        call.put("Group", NOT_ANALYSED);
        call.put("Positive", null);
        call.put("Products", null);
        call.put("Sizes", null);
        call.put("Note", null);
        return call;
    }

    /**
     * The document of a run.
     *
     * @param input       what the HTML report of the run is made from: the calls are its grid's
     * @param date        when the run finished, UTC to the second ({@code 2026-11-30T19:15:02Z})
     * @param samples     the table of {@code samples.tsv}
     * @param products    the table of {@code report.tsv}
     * @param noProduct   the table of {@code no_product.tsv}
     * @param diagnostics the table of {@code fastq_diagnostics.tsv}; one without a row for a run without reads
     */
    static Map<String, Object> document(HtmlReport.Input input, String date, Table samples, Table products,
                                        Table noProduct, Table diagnostics) {
        Map<String, Object> run = new LinkedHashMap<>();
        run.put("version", input.runDetails().version());
        run.put("date", date);
        Map<String, Object> settings = new LinkedHashMap<>();
        input.runDetails().settings().forEach(setting -> settings.put(setting.label(), setting.value()));
        run.put("settings", settings);
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema", SCHEMA);
        document.put("run", run);
        document.put("samples", typed(samples));
        document.put("calls", calls(input));
        document.put("products", typed(products));
        document.put("no_product", typed(noProduct));
        document.put("fastq_diagnostics", typed(diagnostics));
        return document;
    }

    /**
     * Writes the document of a run as {@link RunFiles#RESULTS}, beside its report, and returns the file. Written
     * row by row, beside its name, then moved over it: a document of millions of products is never held whole
     * (as one text it outgrew the largest Java holds, and the run failed at its last step), and one cut short is
     * not left where it is read.
     */
    public static Path write(HtmlReport.Input input, String date, Table samples, Table products, Table noProduct,
                             Table diagnostics) {
        Path file = RunFiles.beside(input.reportTsv(), RunFiles.RESULTS);
        Path part = ca.canada.inspection.util.OutputFiles.partOf(file);
        boolean written = false;
        try {
            try (Writer out = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
                Json.write(out, document(input, date, samples, products, noProduct, diagnostics));
            }
            ca.canada.inspection.util.OutputFiles.moveOver(part, file);
            written = true;
        } catch (IOException e) {
            throw new UncheckedIOException("Unable to write the results: " + file, e);
        } finally {
            if (!written) {
                ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            }
        }
        return file;
    }
}
