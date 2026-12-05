package ca.canada.inspection.benchmark;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * What a run reported, read from its files by column name: the products of {@code report.tsv}, and for a sample and
 * assay without one, what the run said of it ({@link #said}). This class is the whole of what the benchmark needs
 * of the program's output; a version that writes its results otherwise changes this class and nothing else.
 */
final class Observed {

    /** A sample and an assay. */
    record Key(String sample, String assay) implements Comparable<Key> {
        @Override
        public int compareTo(Key other) {
            int bySample = sample.compareTo(other.sample);
            return bySample != 0 ? bySample : assay.compareTo(other.assay);
        }
    }

    /** One product of the report. */
    record Product(int size, String source, String pairing) {
    }

    private final Map<Key, List<Product>> products = new TreeMap<>();
    private final Map<Key, String> said = new TreeMap<>();
    /** The samples the run left out (a faulty file, long reads): {@code not-analysed} in its table of samples. */
    private final Set<String> notAnalysed = new java.util.TreeSet<>();

    /** What {@link #said} gives for every assay of a sample the run left out. */
    static final String NOT_ANALYSED = "sample not analysed";

    private Observed() {
    }

    private static final java.util.regex.Pattern CONTIG_ENDS = java.util.regex.Pattern
            .compile("Primers at contig ends: sample (.+?), assay (.+?): no product");

    /** Reads the reports of the run written into {@code output}. */
    static Observed of(Path output) throws IOException {
        Path before3 = output.resolve("consolidated_report");
        if (Files.isDirectory(before3)) {
            // A release of 2.x, compared with this version (--app): its files, under its names.
            return ofText(text(before3.resolve("report.tsv")), text(before3.resolve("report_no_product.tsv")),
                    text(output.resolve("QAlog.txt")), text(before3.resolve("report_fastq_diagnostics.tsv")),
                    text(before3.resolve("report_samples.tsv")));
        }
        return ofText(text(output.resolve("report.tsv")), text(output.resolve("no_product.tsv")),
                text(output.resolve("log.txt")), text(output.resolve("fastq_diagnostics.tsv")),
                text(output.resolve("samples.tsv")));
    }

    /** As {@link #ofText(String, String, String, String, String)}, of a run that left no sample out. */
    static Observed ofText(String report, String noProduct, String qaLog, String diagnostics) {
        return ofText(report, noProduct, qaLog, diagnostics, "");
    }

    /**
     * What a run reported, from the text of its files (empty for a file it did not write): the products, the reasons
     * of the assays without one, the run's log of settings and notes, the reads' diagnostics, and the table of
     * samples, which names those left out.
     */
    static Observed ofText(String report, String noProduct, String qaLog, String diagnostics, String samples) {
        Observed observed = new Observed();
        Set<Key> threePrime = new LinkedHashSet<>();
        for (Map<String, String> row : rows(samples)) {
            if ("not-analysed".equals(row.get("Status"))) {
                observed.notAnalysed.add(row.get("Sample"));
            }
        }
        for (Map<String, String> row : rows(report)) {
            // A product without its probe is reported since 3.0, marked: its assay is not detected, which is what
            // a case expects of it.
            if ("no".equals(row.get("ProbeDetected"))) {
                continue;
            }
            // Likewise a minority product: listed since 3.0, labelled, it makes no assay positive.
            if ("yes".equals(row.get("Minority"))) {
                continue;
            }
            // And a product the 3' rule alone refuses (since 3.1, a flagged site): listed, labelled, no positive.
            // An assay whose designed product it is has no row of no_product.tsv: the 3' rule is what refuses it,
            // as the reason says there of a site above the flag line.
            String flagged = row.get("ThreePrimePenalty");
            if (flagged != null && !flagged.isEmpty()) {
                threePrime.add(new Key(row.get("Sample"), row.get("Assay")));
                continue;
            }
            observed.products.computeIfAbsent(new Key(row.get("Sample"), row.get("Assay")), key -> new ArrayList<>())
                    .add(new Product(Integer.parseInt(row.get("AmpliconSize")), row.getOrDefault("Source", ""),
                            row.getOrDefault("Pairing", "")));
        }
        // Later files win: the reads' status says more than "no site in the mini-assembly".
        Map<Key, Set<String>> reasons = new LinkedHashMap<>();
        for (Map<String, String> row : rows(noProduct)) {
            reasons.computeIfAbsent(new Key(row.get("Sample"), row.get("Assay")), key -> new LinkedHashSet<>())
                    .add(reason(row.get("Reason")));
        }
        threePrime.forEach(key -> reasons.computeIfAbsent(key, ignored -> new LinkedHashSet<>()).add(THREE_PRIME));
        reasons.forEach((key, texts) -> observed.said.put(key, String.join(" + ", texts)));
        qaLog.lines().forEach(line -> {
            java.util.regex.Matcher split = CONTIG_ENDS.matcher(line);
            if (split.find()) {
                observed.said.put(new Key(split.group(1), split.group(2)), "PRIMERS_AT_CONTIG_ENDS");
            }
        });
        for (Map<String, String> row : rows(diagnostics)) {
            observed.said.put(new Key(row.get("Sample"), row.get("Assay")), row.get("Status"));
        }
        return observed;
    }

    private static String text(Path file) throws IOException {
        return Files.isRegularFile(file) ? Files.readString(file, StandardCharsets.UTF_8) : "";
    }

    /** The products of a sample and assay; empty for none. */
    List<Product> products(Key key) {
        return products.getOrDefault(key, List.of());
    }

    /** Every sample and assay with a product. */
    Set<Key> withProducts() {
        return products.keySet();
    }

    /** What the run said of a sample and assay beside its products: a status, a reason, or empty. */
    String said(Key key) {
        return notAnalysed(key.sample()) ? NOT_ANALYSED : said.getOrDefault(key, "");
    }

    /**
     * Whether the run left {@code sample} out. Such a sample has no product in the report, as a negative has:
     * read without this, its cases that expect no product counted as right.
     */
    boolean notAnalysed(String sample) {
        return notAnalysed.contains(sample);
    }

    /** The reason of a site the 3' rule refuses, and of an assay whose only products it alone refuses (since 3.1). */
    static final String THREE_PRIME = "3' rule";

    /**
     * A reason of {@code no_product.tsv} as a few words: the sentence up to its first number or detail, which
     * change from site to site.
     */
    static String reason(String text) {
        if (text == null) {
            return "";
        }
        if (text.startsWith("no site: ")) {
            return "no site found";
        }
        // A primer whose only sites are flagged ones (since 3.1) says "its only sites ... fail the 3' rule".
        if (text.contains("fails the 3' rule") || text.startsWith("its only sites")) {
            return THREE_PRIME;
        }
        // A probe's reason says where it was looked for (since 3.0): "no site between its primers' sites reaches".
        if (text.startsWith("no site reaches") || text.startsWith("no site between its primers' sites reaches")) {
            return text.contains("on a perfect match") ? "oligo Tm too low" : "site Tm too low";
        }
        if (text.startsWith("every oligo has a site")) {
            return "sites do not pair";
        }
        if (text.startsWith("its product is reported under")) {
            return "reported under another assay";
        }
        return text.length() > 40 ? text.substring(0, 40) : text;
    }

    /**
     * The rows of a TSV text with a header line, each by column name. A cell's leading apostrophe, which the program
     * writes before text a spreadsheet would take for a formula, is taken off.
     */
    static List<Map<String, String>> rows(String text) {
        List<Map<String, String>> rows = new ArrayList<>();
        List<String> lines = text.lines().toList();
        if (lines.isEmpty()) {
            return rows;
        }
        String[] header = lines.getFirst().split("\t", -1);
        for (String line : lines.subList(1, lines.size())) {
            if (line.isEmpty()) {
                continue;
            }
            String[] cells = line.split("\t", -1);
            Map<String, String> row = new LinkedHashMap<>();
            for (int i = 0; i < header.length; i++) {
                String cell = i < cells.length ? cells[i] : "";
                row.put(header[i], cell.startsWith("'") ? cell.substring(1) : cell);
            }
            rows.add(row);
        }
        return rows;
    }
}
