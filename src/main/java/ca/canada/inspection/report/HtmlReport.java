package ca.canada.inspection.report;

import ca.canada.inspection.pcr.AssayVerdict;
import ca.canada.inspection.pcr.ExpectedSizes;
import ca.canada.inspection.pcr.FastqDiagnostics;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics.Status;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.Products;
import ca.canada.inspection.pcr.ReadLevelCaller;
import ca.canada.inspection.pcr.NoProduct;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.SplitAcrossContigs;
import ca.canada.inspection.util.InputCheck;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Writes the consolidated report as one self-contained HTML page (no network, no
 * external files), next to the TSV, from the same rows.
 *
 * <p>The page answers "which samples are positive for which assay" at a glance: a
 * sample by assay grid, a summary per assay, then every amplicon. It hides nothing
 * the TSV holds. When the primer file declares product sizes
 * ({@link ExpectedSizes}), a product of the target size is told apart from a product
 * of another size: both are positive PCRs, only the first is what the assay is
 * designed to give.</p>
 */
public final class HtmlReport {

    /** What one sample shows for one assay. */
    public enum State {
        /** A product of the size the assay declares as its target. */
        TARGET("Target size", "Product of the size the assay is designed to give", "✓"),
        /** A product of an assay that declares no size: amplified, size left to the reader. */
        AMPLIFIED("Amplified", "Product found; the primer file declares no size for this assay, so check the size", ""),
        /** Only a product the assay is known to give besides its target. */
        OTHER("Other known product", "Only a product declared as another known size (other=), not the target", "≈"),
        /** Only a product of a size the primer file does not declare. */
        UNEXPECTED("Unexpected size", "Only a product of a size the primer file does not declare", "!"),
        /** Only products that one of the assay's primers makes alone: listed, not the product of its pair. */
        ONE_PRIMER("One primer alone", "Only a product that the assay's forward primer makes without its reverse"
                + " primer, or the reverse without the forward: not the product of its primer pair, and not a"
                + " positive", "\u2460"),
        /**
         * Minority products, and none that counts (FASTQ input): listed, not a positive. Said by the share a call
         * needs, not as "a minority of the reads": with a share above a half, most reads can hold such a product,
         * and one of a mini-assembly is listed whatever the number of reads that hold it.
         */
        MINORITY("Minority product", "A product is listed, but fewer of the reads that could hold it do so than a"
                + " call needs (--read-min-fraction): neither positive nor negative (a mixed or contaminated sample,"
                + " or copies that differ)", "\u25d4"),
        /**
         * Products whose primer sites melt high enough but which the 3' rule alone refuses (a flagged site, since
         * 3.1), and none that counts: listed, not a positive.
         */
        THREE_PRIME("3' mismatch", "A product is listed whose primer sites melt high enough, but a primer has a"
                + " mismatch near its 3' end that the 3' rule refuses (kept up to --3p-flag-penalty): neither positive"
                + " nor negative; a reaction may make it late or weakly, or not at all", "3\u2032"),
        /** A complete amplicon in too few of the reads to be reported (FASTQ input). */
        INCONCLUSIVE("Seen in too few reads", "A complete amplicon is in one read only, too few to be reported", "?"),
        /** Extended reads join the primers, but read pairs do not confirm the product (FASTQ input). */
        UNCONFIRMED("Not confirmed by read pairs", "Extended reads hold a product, but the read"
                + " pairs do not confirm it; not reported", "\u21c4"),
        /** No product on any one contig, but the primers point off contig ends: one could span them (FASTA input). */
        ACROSS_ENDS("Primers at contig ends", "No product on any one contig, but the primers point off the ends of two"
                + " contigs, or both ends of one: a product could span the break, or the end of a circular sequence",
                "\u25c7"),
        /**
         * No product, and the reads could not have shown it (FASTQ input): one of the declared size is longer than
         * the reads could hold, or the extended reads loop in a tandem repeat on the way to it.
         */
        UNCHECKED("Not checkable from reads", "No product, but the reads could not have shown it: one of the"
                + " declared size is longer than they could hold, or the extended reads loop in a tandem repeat on"
                + " the way to it; its absence proves nothing", "\u25cb"),
        /** Products, none of which its probe detects: the primers make a product, the assay does not detect it. */
        NOT_DETECTED("Probe not detected", "A product was found, but its probe has no accepted site in it: the"
                + " assay does not detect it", "\u2298"),
        /** No product. */
        NONE("No product", "No product", "·");

        private final String label;
        private final String description;
        private final String glyph;

        /** How the page shows {@code kind}: the verdict is decided in {@link AssayVerdict}. */
        public static State of(AssayVerdict.Kind kind) {
            return valueOf(kind.name());
        }

        /** The verdict this state shows. */
        AssayVerdict.Kind kind() {
            return AssayVerdict.Kind.valueOf(name());
        }

        State(String label, String description, String glyph) {
            this.label = label;
            this.description = description;
            this.glyph = glyph;
        }

        public String label() {
            return label;
        }

        /** What the state means, as the legend's hover text gives it. */
        String description() {
            return description;
        }

        /** The mark in a grid cell and the legend; none for {@link #AMPLIFIED}, a plain coloured chip. */
        String glyph() {
            return glyph;
        }

        String css() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * One product of the consolidated report, with what the page adds to it.
     *
     * @param forwardLength length of the forward primer of the row, 0 when unknown
     * @param label         what its size is for the assay, or {@code null} when the assay declares none
     */
    record Product(ReportRow row, int forwardLength, int reverseLength, ExpectedSizes.Label label) {
        String sample() {
            return row.sample();
        }

        String assay() {
            return row.assay();
        }

        int size() {
            return row.size();
        }

        /** Called from the reads themselves, whole or extended, not from the mini-assembly. */
        boolean fromReads() {
            return !(row.source() instanceof ReportRow.Source.Assembly);
        }

        /** Called on reads extended through the reads baited in rounds: a product no single read holds. */
        boolean fromExtension() {
            return row.source() instanceof ReportRow.Source.Extension;
        }

        /** Bases at the 5' end of the forward or reverse primer that do not pair with the template. */
        int unaligned(boolean forward) {
            return forward ? row.forwardUnpaired() : row.reverseUnpaired();
        }

        /** Whether a primer is held by part of its length only: its 5' end does not pair with the template. */
        boolean partlyBound() {
            return unaligned(true) > 0 || unaligned(false) > 0;
        }

        /** How much of each primer pairs, e.g. {@code forward primer 9 of 17 bases, reverse primer 17 of 17}. */
        String binding() {
            return "forward primer " + binding(true) + ", reverse primer " + binding(false);
        }

        private String binding(boolean forward) {
            int length = forward ? forwardLength : reverseLength;
            int unaligned = unaligned(forward);
            return length > 0 ? (length - unaligned) + " of " + length + " bases"
                    : unaligned + " of its 5′ bases unpaired";
        }

        /** The strand as the report writes it; empty when the report has none. */
        String strand() {
            return row.strand() == ' ' ? "" : String.valueOf(row.strand());
        }

        /** The probe's mismatches; empty for a row without probe, and for a probe without a site in the product. */
        String probeMismatches() {
            return row.probe() == null || !row.probe().located() ? "" : String.valueOf(row.probe().mismatches());
        }

        /** The probe as the products table names it: with a tag when it does not detect the product. */
        String probeName() {
            return row.probeId() + (row.detected() ? "" : " (not detected)");
        }
    }

    /** Marks a product whose primer is held by part of its length only. */
    private static final String PARTLY_BOUND = "\u25d0";
    private static final String PARTLY_BOUND_LABEL = "A primer binds only partly (5′ bases unpaired)";

    /** One cell of the grid. */
    record Cell(State state, List<Product> products, String note) {
        private static boolean onePrimer(Product product) {
            return product.row().pairing() == ReportRow.Pairing.ONE_PRIMER;
        }

        /**
         * The sizes the cell shows, smallest first: those that decide the state; for a cell whose products all
         * lack their probe, those products' sizes (it read "+1" with no size shown, on the cell and to a screen
         * reader). {@code results.json} gives the same.
         */
        List<Integer> shownSizes() {
            if (state == State.ONE_PRIMER) {
                // Those that make the state (all are of one primer alone): the ones the assay's probe detects, or
                // all of an assay without a probe.
                return products.stream().filter(product -> product.row().detected())
                        .map(Product::size).distinct().sorted().toList();
            }
            if (state == State.NOT_DETECTED) {
                // Those of the assay's pair (in this state its probe detects none of them); of one primer alone
                // when there is none of the pair (beside one, such a product is an extra, whatever its probe does).
                boolean ofThePair = products.stream().anyMatch(product -> !onePrimer(product));
                return products.stream().filter(product -> !product.row().detected()
                        && (!ofThePair || !onePrimer(product))).map(Product::size).distinct().sorted().toList();
            }
            return sizes();
        }

        /** Whether a product's primer site is a flagged one, and nothing else keeps it from counting. */
        private static boolean threePrimeOnly(Product product) {
            return product.row().detected() && product.row().threePrime() && !product.row().minority()
                    && !onePrimer(product);
        }

        /** Sizes of the products that decide the state, smallest first. */
        List<Integer> sizes() {
            if (state == State.THREE_PRIME) {
                // The products the 3' rule alone refuses are what the state says of the sample.
                return new ArrayList<>(products.stream().filter(Cell::threePrimeOnly)
                        .map(Product::size).collect(Collectors.toCollection(TreeSet::new)));
            }
            if (state == State.MINORITY) {
                // The minority products are what the state says of the sample: their sizes are the ones shown.
                return new ArrayList<>(products.stream()
                        .filter(product -> product.row().detected() && product.row().minority() && !onePrimer(product))
                        .map(Product::size).collect(Collectors.toCollection(TreeSet::new)));
            }
            return new ArrayList<>(products.stream()
                    .filter(product -> product.row().counted() && state.kind().decidedBy(product.label()))
                    .map(Product::size)
                    .collect(Collectors.toCollection(TreeSet::new)));
        }

        /**
         * Whether every product that decides the state has a primer held by part of its
         * length only: the state then rests on primers that may not anneal in a reaction.
         */
        boolean partlyBound() {
            List<Integer> deciding = sizes();
            return !deciding.isEmpty() && products.stream()
                    .filter(product -> product.row().detected() && deciding.contains(product.size())
                            && (product.row().counted() || state == State.MINORITY
                            || state == State.THREE_PRIME && Cell.threePrimeOnly(product)))
                    .allMatch(Product::partlyBound);
        }
    }

    private HtmlReport() {
    }

    /**
     * What the page is made of.
     *
     * @param reportTsv    consolidated report just written; names the page
     * @param rows         its rows, as the run made them: the page shows exactly these
     * @param sampleNames  every sample of the run, so that samples without a product show too
     * @param fastqSamples samples given as reads (marked in the page)
     * @param primers      the run's primers: they give the assays, the primer lengths (so the page
     *                     says how many bases of each primer pair) and the declared product sizes
     * @param findings     FASTQ-mode diagnostics; may be empty
     * @param runDetails   when and by which version the run was made, and its settings
     * @param inputIssues  files that could not be analysed; their samples are listed apart, as
     *                     neither positive nor negative
     * @param splits       assays without a product whose product could span a break in the assembly
     * @param noProducts   the assays without a product in a sample, and why ({@link NoProduct})
     * @param maxListed    the most rows "All amplicons" lists ({@link #MAX_LISTED})
     * @param listedUnder  by sample, then by assay: the products of the assay that {@code rows} lists under
     *                     another assay of its reaction ({@link Products#listedUnderAnother})
     * @param readMinFraction the share of the informative reads a call from reads needs
     *                     ({@code --read-min-fraction}), which a minority product is under: a cell of minority
     *                     products names it; {@code NaN} for a page made without the run's setting
     */
    public record Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                        PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                        List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                        List<NoProduct> noProducts, int maxListed,
                        Map<String, Map<String, List<Products.Shared>>> listedUnder, double readMinFraction) {

        /** A run's page whose cells of minority products do not name the share a call needs. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                     List<NoProduct> noProducts, int maxListed,
                     Map<String, Map<String, List<Products.Shared>>> listedUnder) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    noProducts, maxListed, listedUnder, Double.NaN);
        }

        /** A run's page, listing at most {@link #MAX_LISTED} amplicons, with the share a call from reads needs. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                     List<NoProduct> noProducts, Map<String, Map<String, List<Products.Shared>>> listedUnder,
                     double readMinFraction) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    noProducts, MAX_LISTED, listedUnder, readMinFraction);
        }

        /** A run's page without a product that an assay shares with another of its reaction. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                     List<NoProduct> noProducts, int maxListed) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    noProducts, maxListed, Map.of());
        }

        /** A run's page, listing at most {@link #MAX_LISTED} amplicons. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                     List<NoProduct> noProducts, Map<String, Map<String, List<Products.Shared>>> listedUnder) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    noProducts, MAX_LISTED, listedUnder);
        }

        /** A run's page, listing at most {@code maxListed} amplicons, without the reasons for no product. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits, int maxListed) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    List.of(), maxListed);
        }

        /** A run's page, listing at most {@link #MAX_LISTED} amplicons. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits,
                     List<NoProduct> noProducts) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    noProducts, MAX_LISTED);
        }

        /** A run's page, listing at most {@link #MAX_LISTED} amplicons, without the reasons for no product. */
        public Input(Path reportTsv, List<ReportRow> rows, Collection<String> sampleNames, Set<String> fastqSamples,
                     PrimerPanel primers, List<Finding> findings, RunDetails runDetails,
                     List<InputCheck.Issue> inputIssues, List<SplitAcrossContigs.Split> splits) {
            this(reportTsv, rows, sampleNames, fastqSamples, primers, findings, runDetails, inputIssues, splits,
                    List.of(), MAX_LISTED);
        }
    }

    /**
     * Writes {@code <report>.html} next to {@code input.reportTsv()}.
     *
     * @return the HTML file written
     */
    public static Path write(Input input) {
        Path html = pathFor(input.reportTsv());
        PrimerPanel primers = input.primers();
        // Written as it is made: built whole in memory, the page of a large run (millions of amplicon rows)
        // outgrew the largest string Java holds, after all the BLAST work, and the run failed. Written beside
        // it, then moved over it: a failure part way left a page cut short where the page is looked for.
        Path part = ca.canada.inspection.util.OutputFiles.partOf(html);
        try {
            try (java.io.Writer out = Files.newBufferedWriter(part, StandardCharsets.UTF_8)) {
                Page page = new Page(out);
                List<Product> products = products(input.rows(), primers);
                ReportGrid grid = ReportGrid.of(products, input.sampleNames(), List.copyOf(primers.assays().keySet()),
                        primers.expectedSizes(), input.findings(), input.splits(), input.listedUnder(), primers::length,
                        input.readMinFraction());
                render(page, input, products, grid);
                page.flush();
            }
            ca.canada.inspection.util.OutputFiles.moveOver(part, html);
        } catch (IOException e) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            throw new UncheckedIOException("Unable to write HTML report: " + html, e);
        } catch (UncheckedIOException e) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            throw new UncheckedIOException("Unable to write HTML report: " + html, e.getCause());
        } catch (RuntimeException e) {
            ca.canada.inspection.util.OutputFiles.deleteQuietly(part);
            throw e;
        }
        return html;
    }

    /** The HTML page of a consolidated report: {@link RunFiles#HTML}, beside it. */
    public static Path pathFor(Path reportTsv) {
        return RunFiles.beside(reportTsv, RunFiles.HTML);
    }

    static List<Product> products(List<ReportRow> rows, PrimerPanel primers) {
        return rows.stream()
                .map(row -> new Product(row, primers.length(row.forwardPrimer()),
                        primers.length(row.reversePrimer()), primers.expectedSizes().label(row.assay(), row.size())))
                .toList();
    }

    /** What a cell says of a sample whose only products of an assay lack their probe. */
    static final String NOT_DETECTED = "Not detected: a product was found, but its probe has no accepted site in it.";

    /** What a cell says of a sample whose only products of an assay are those of one of its primers alone. */
    static final String ONE_PRIMER = "One primer alone: a product was found that the assay's forward primer makes"
            + " without its reverse primer, or the reverse without the forward. It is not the product of the assay's"
            + " primer pair, and the sample is not positive for the assay.";

    /** What the amplicon table says of the size check of a product that one primer makes alone. */
    static final String SIZE_ONLY = "What its size is for the assay, and no more: a product of one primer alone is not"
            + " the assay's product";
    /** The size check of a product the 3' rule alone refuses, as the amplicon table shows it (since 3.1). */
    static final String THREE_PRIME_SIZE_ONLY = "What its size is for the assay, and no more: the 3' rule alone"
            + " refuses a site of this product, which is neither positive nor negative";

    /** How such a cell goes on when the reads, or the contig ends, say more of the product of the assay's pair. */
    static final String OF_THE_PAIR = " Of its primer pair: ";

    /** What a cell adds when the product its probe does not detect is one that a primer makes alone. */
    static final String NOT_DETECTED_ONE_PRIMER = " It is made by the assay's forward primer without its reverse"
            + " primer, or the reverse without the forward.";

    /** How a cell starts whose assay's product the report gives under another assay of its reaction. */
    static final String REPORTED_UNDER = "Reported under ";

    /** What the page says once, above its grid, of the cells whose products are listed under another assay. */
    static final String LISTED_ONCE = "\"Reported under\": assays of one reaction (mix=) whose primers make the same"
            + " product have it listed once, under one of them; the cell of each other assay is decided from it too,"
            + " and a click on the cell lists it.";

    /**
     * What a cell says of an assay with products that the report lists under {@code assays}, others of its
     * reaction. Short: a run of many samples has such a cell in each, and the reason is given once
     * ({@link #LISTED_ONCE}; said in every cell, it made the page of a large run several times as large). The
     * names are joined by a word, which no name holds a blank to be taken for.
     *
     * @param shared how many of the cell's products are listed there
     * @param only   whether the cell has no product listed under its own assay
     */
    static String reportedUnder(List<String> assays, int shared, boolean only) {
        String names = String.join(" and ", assays);
        return only ? REPORTED_UNDER + names + "."
                : shared + (shared == 1 ? " more product is" : " more products are") + " reported under " + names + ".";
    }

    /**
     * What a cell says of a sample whose products of an assay are minority products: {@code products} of them,
     * each held by under {@code readMinFraction} of the reads that could hold it ({@code NaN}: a share not
     * known, and not named). It said "enough reads hold it to list it, but a minority of those that could": with
     * {@code --read-min-fraction} above a half, most reads can hold such a product; a product of a mini-assembly
     * is listed whatever the number of reads that hold it; and a cell can have several.
     */
    static String minorityNote(long products, double readMinFraction) {
        String share = Double.isNaN(readMinFraction) ? "the share a call needs"
                : ReadLevelCaller.threshold(readMinFraction);
        return (products > 1 ? "Minority products: each is held by under " : "Minority product: held by under ")
                + share + " (--read-min-fraction) of the reads that could hold it. Neither positive nor negative.";
    }

    /**
     * What a cell says of a sample whose products of an assay the 3' rule alone refuses (since 3.1): {@code products}
     * of them, the highest 3' penalty among their flagged primer sites {@code penalty}.
     */
    static String threePrimeNote(long products, int penalty) {
        return threePrimeNote(products, penalty, penalty);
    }

    /** As {@link #threePrimeNote(long, int)}, the products' 3' penalties from {@code lowest} to {@code highest}. */
    static String threePrimeNote(long products, int lowest, int highest) {
        return (products > 1 ? "3' mismatch: products whose primer sites melt high enough, but" : "3' mismatch: a"
                + " product whose primer sites melt high enough, but") + " the 3' rule refuses a primer's site for a"
                + " mismatch near its 3' end (3' penalty " + (lowest == highest ? lowest + "" : lowest + " to "
                + highest) + ", kept up to --3p-flag-penalty). Neither positive nor negative: a reaction may make "
                + (products > 1 ? "them" : "it") + " late or weakly, or not at all.";
    }

    /** {@code first}, then {@code then}, as sentences: a full stop between them where {@code first} has none. */
    static String join(String first, String then) {
        String later = then.strip();
        if (later.isEmpty()) {
            return first;
        }
        if (first.isEmpty()) {
            return later;
        }
        return first + (first.endsWith(".") ? " " : ". ") + later;
    }

    /**
     * What a cell of a counted product adds of the sample's products the 3' rule alone refuses (since 3.1):
     * {@code products} of them, of {@code sizes}.
     */
    static String threePrimeBeside(long products, List<Integer> sizes) {
        String listed = sizes.stream().map(String::valueOf).collect(Collectors.joining(", ")) + " bp";
        return (products > 1 ? products + " more products (" + listed + ") are" : "1 more product (" + listed + ") is")
                + " refused by the 3' rule alone (3' mismatch), and not counted.";
    }

    /**
     * Decides what a sample shows for an assay from its products and, without any, from the reads
     * ({@code finding}, its FASTQ diagnostics) or from {@code split}, where a product could span
     * contigs; either may be {@code null}.
     */
    static Cell cell(String assay, List<Product> products, ExpectedSizes sizes, Finding finding,
                     SplitAcrossContigs.Split split) {
        return cell(assay, products, sizes, finding, split, Double.NaN);
    }

    /**
     * As {@link #cell(String, List, ExpectedSizes, Finding, SplitAcrossContigs.Split)}, naming the share of the
     * reads a minority product is under ({@code --read-min-fraction}; {@code NaN} when it is not known).
     */
    static Cell cell(String assay, List<Product> products, ExpectedSizes sizes, Finding finding,
                     SplitAcrossContigs.Split split, double readMinFraction) {
        // A product without its probe is listed, but does not make the assay positive; nor does one a minority of
        // the reads holds, nor one that a primer makes alone: the products of the assay's pair decide.
        List<Product> detected = products.stream().filter(product -> product.row().counted()).toList();
        boolean onlyOnePrimer = !products.isEmpty() && products.stream().allMatch(Cell::onePrimer);
        // One the assay's probe detects, or of an assay without a probe: a reaction would show it. One its probe
        // does not detect gives no signal: the assay is not detected, as with a product of its pair.
        boolean onePrimerShown = onlyOnePrimer && products.stream().anyMatch(product -> product.row().detected());
        long minorities = products.stream().filter(product -> product.row().detected() && product.row().minority()
                && !Cell.onePrimer(product)).count();
        boolean minority = minorities > 0;
        Set<ExpectedSizes.Label> labels = detected.stream().map(Product::label).filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        AssayVerdict verdict = AssayVerdict.of(assay, detected.size(), labels, sizes, finding, split);
        // Products the 3' rule alone refuses (since 3.1): those of the assay's pair decide a cell of their own; any
        // (of one primer alone too) are named beside the products that decide another.
        List<Product> threePrimes = products.stream().filter(Cell::threePrimeOnly).toList();
        List<Product> flagged = products.stream().filter(product -> product.row().detected()
                && product.row().threePrime() && !product.row().minority()).toList();
        if (onePrimerShown) {
            // A state of its own: counted as a product of its size it read "Target size", a positive, beside the
            // reason why the assay's own pair gave no product.
            int penalty = products.stream().filter(product -> product.row().detected())
                    .mapToInt(product -> product.row().threePrimePenalty()).max().orElse(0);
            return new Cell(verdict.kind() == AssayVerdict.Kind.NONE ? State.ONE_PRIMER : State.of(verdict.kind()),
                    products, ONE_PRIMER + (penalty > 0 ? String.format(ONE_PRIMER_THREE_PRIME, penalty) : "")
                    + (verdict.note().isEmpty() ? "" : OF_THE_PAIR + verdict.note()));
        }
        if (detected.isEmpty() && minority) {
            // Its probe detects it (or it needs none), in a minority of the reads: said before a product of the
            // same sample that its probe does not detect.
            return new Cell(verdict.kind() == AssayVerdict.Kind.NONE ? State.MINORITY : State.of(verdict.kind()),
                    products, join(minorityNote(minorities, readMinFraction)
                    + (verdict.note().isEmpty() ? "" : " " + verdict.note()), beside(flagged)));
        }
        if (detected.isEmpty() && !threePrimes.isEmpty()) {
            // Its probe detects it (or it needs none), the Tm allows it, the 3' rule alone refuses it: said before a
            // product of the same sample that its probe does not detect. A product is in hand: its state, whatever
            // the reads or the contig ends say of a product the 3' rule would accept, which the note adds.
            java.util.IntSummaryStatistics penalties = threePrimes.stream()
                    .mapToInt(product -> product.row().threePrimePenalty()).summaryStatistics();
            return new Cell(State.THREE_PRIME, products, threePrimeNote(threePrimes.size(), penalties.getMin(),
                    penalties.getMax()) + (verdict.note().isEmpty() ? "" : AS_ACCEPTED + verdict.note()));
        }
        if (detected.isEmpty() && !products.isEmpty()) {
            String note = NOT_DETECTED + (onlyOnePrimer ? NOT_DETECTED_ONE_PRIMER : "")
                    + (verdict.note().isEmpty() ? "" : " " + verdict.note());
            // A state of its own, not "No product" beside a product; one the reads say more of keeps its own.
            return new Cell(verdict.kind() == AssayVerdict.Kind.NONE ? State.NOT_DETECTED : State.of(verdict.kind()),
                    products, note);
        }
        if (!detected.isEmpty() && !flagged.isEmpty()) {
            return new Cell(State.of(verdict.kind()), products, join(verdict.note(), beside(flagged)));
        }
        return new Cell(State.of(verdict.kind()), products, verdict.note());
    }

    /**
     * What a cell decided by other products says of {@code flagged}, products with a flagged primer site; empty for
     * none. Those of the assay's pair the 3' rule alone refuses; one of a primer alone would not count either way,
     * and is said apart.
     */
    private static String beside(List<Product> flagged) {
        List<Product> ofPair = flagged.stream().filter(product -> !Cell.onePrimer(product)).toList();
        List<Product> alone = flagged.stream().filter(Cell::onePrimer).toList();
        String said = ofPair.isEmpty() ? ""
                : threePrimeBeside(ofPair.size(), ofPair.stream().map(Product::size).distinct().sorted().toList());
        if (!alone.isEmpty()) {
            List<Integer> sizes = alone.stream().map(Product::size).distinct().sorted().toList();
            said = join(said, (alone.size() > 1 ? alone.size() + " products" : "1 product") + " of one primer alone ("
                    + sizes.stream().map(String::valueOf).collect(Collectors.joining(", ")) + " bp), with a site the 3'"
                    + " rule refuses (3' mismatch), not counted.");
        }
        return said;
    }

    /** Before what the reads or the contig ends say, in a cell of products the 3' rule alone refuses. */
    static final String AS_ACCEPTED = " For a product the 3' rule would accept: ";
    /** What a cell of one primer alone adds when a site of its product is one the 3' rule alone refuses. */
    static final String ONE_PRIMER_THREE_PRIME = " A site of it fails the 3' rule for a mismatch near the primer's 3'"
            + " end (3' penalty %d, kept up to --3p-flag-penalty).";

    static void render(Page html, Input input, List<Product> products, ReportGrid grid) {
        String reportName = input.reportTsv().getFileName().toString();
        ExpectedSizes sizes = input.primers().expectedSizes();
        html.append("<!DOCTYPE html>\n<html lang=\"en\">\n<head>\n<meta charset=\"utf-8\">\n")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
                .append("<title>insilicoPCR report</title>\n<style>\n").append(page("report.css")).append("</style>\n</head>\n<body>\n")
                .append("<main>\n<header>\n<h1>insilicoPCR report</h1>\n<p class=\"sub\">")
                .append(escape(String.join(" · ", headline(input.runDetails(), reportName)))).append("</p>\n</header>\n");

        long notAnalysed = input.inputIssues().stream().map(InputCheck.Issue::sample).distinct().count();
        tiles(html, grid.samples().size(), grid.assayCount(), products.size(), grid.totals(), grid.anyDeclared(),
                grid.anyUndeclared(), (int) notAnalysed);
        inputSection(html, input.inputIssues());
        gridSection(html, grid.cells(), grid.assays(), sizes, input.fastqSamples(), grid.totals(), grid.anyDeclared(),
                !grid.alsoOf().isEmpty());
        assaySection(html, grid.cells(), grid.assays(), sizes);
        productSection(html, products, sizes, reportName, input.maxListed(), grid.alsoOf());
        readSection(html, input.findings());
        splitSection(html, input.splits());
        noProductSection(html, input.noProducts(), reportName, input.maxListed());
        detailSection(html, input.runDetails(), reportName, grid.anyDeclared());

        html.append("</main>\n<script>\n").append(page("report.js")).append("</script>\n</body>\n</html>\n");
    }

    /** The page as it is written: appended to as a StringBuilder is, and passed on to the file as it grows. */
    static final class Page {
        private static final int FLUSH_AT = 1 << 20;
        private final java.io.Writer out;
        private final StringBuilder buffer = new StringBuilder(FLUSH_AT + (1 << 16));

        Page(java.io.Writer out) {
            this.out = out;
        }

        Page append(Object value) {
            return append(String.valueOf(value));
        }

        Page append(String text) {
            buffer.append(text);
            if (buffer.length() >= FLUSH_AT) {
                flush();
            }
            return this;
        }

        void flush() {
            try {
                out.write(buffer.toString());
                buffer.setLength(0);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    private static List<String> headline(RunDetails runDetails, String reportName) {
        return List.of(runDetails.date(), "version " + runDetails.version(), reportName);
    }

    private static void tiles(Page html, int samples, int assays, int products, Map<State, Integer> totals,
                              boolean anyDeclared, boolean anyUndeclared, int notAnalysed) {
        html.append("<section class=\"tiles\" aria-label=\"Summary\">\n");
        tile(html, samples, samples == 1 ? "sample" : "samples", "");
        if (notAnalysed > 0) {
            // No reason on the tile: it said "faulty input file" of a sample of long reads, and of two samples
            // with one name. The section "Input not analysed" gives each sample's reason.
            tile(html, notAnalysed, notAnalysed == 1 ? "sample not analysed" : "samples not analysed", "unexpected");
        }
        tile(html, assays, assays == 1 ? "assay" : "assays", "");
        if (anyDeclared) {
            tile(html, totals.getOrDefault(State.TARGET, 0), "positive at target size", "target");
        }
        if (anyUndeclared) {
            tile(html, totals.getOrDefault(State.AMPLIFIED, 0), "amplified, size not declared", "amplified");
        }
        int otherSize = totals.getOrDefault(State.OTHER, 0) + totals.getOrDefault(State.UNEXPECTED, 0);
        if (anyDeclared) {
            tile(html, otherSize, "product of another size only", otherSize > 0 ? "unexpected" : "");
        }
        if (totals.getOrDefault(State.ONE_PRIMER, 0) > 0) {
            tile(html, totals.get(State.ONE_PRIMER), "only a product of one primer alone", "inconclusive");
        }
        if (totals.getOrDefault(State.MINORITY, 0) > 0) {
            tile(html, totals.get(State.MINORITY), "minority product, neither positive nor negative", "inconclusive");
        }
        if (totals.getOrDefault(State.THREE_PRIME, 0) > 0) {
            tile(html, totals.get(State.THREE_PRIME), "3' mismatch, neither positive nor negative", "inconclusive");
        }
        if (totals.getOrDefault(State.INCONCLUSIVE, 0) > 0) {
            tile(html, totals.get(State.INCONCLUSIVE), "seen in too few reads, not reported", "inconclusive");
        }
        if (totals.getOrDefault(State.UNCONFIRMED, 0) > 0) {
            tile(html, totals.get(State.UNCONFIRMED), "not confirmed by read pairs, not reported", "inconclusive");
        }
        if (totals.getOrDefault(State.ACROSS_ENDS, 0) > 0) {
            tile(html, totals.get(State.ACROSS_ENDS), "no product, primers at contig ends", "inconclusive");
        }
        if (totals.getOrDefault(State.UNCHECKED, 0) > 0) {
            tile(html, totals.get(State.UNCHECKED), "no product, not checkable from reads", "inconclusive");
        }
        if (totals.getOrDefault(State.NOT_DETECTED, 0) > 0) {
            tile(html, totals.get(State.NOT_DETECTED), "product found, probe not detected", "inconclusive");
        }
        tile(html, products, products == 1 ? "amplicon in the report" : "amplicons in the report", "");
        html.append("</section>\n");
    }

    /** The samples left out of the run, and why; nothing when every input file was analysed. */
    private static void inputSection(Page html, List<InputCheck.Issue> issues) {
        if (issues.isEmpty()) {
            return;
        }
        // Each kind of issue with its own advice: "faulty" was said of every sample left out, also of one whose
        // files are sound but share its name with others.
        html.append("<section>\n<h2>Input not analysed</h2>\n<p class=\"hint\">Nothing was run on these samples")
                .append(" and they are not in the tables below: they are neither positive nor negative. A sample is")
                .append(" left out when a file given for it is faulty (replace the file), when its files share a")
                .append(" sample name with others or their names differ only in case, or when a file's name makes")
                .append(" no sample name or cannot be used as it is (rename the files), or when it holds long")
                .append(" reads (assemble them, or give sequences already assembled as FASTA), or when insilicoPCR")
                .append(" itself failed on it (since 3.1.2: an error of the program, after the steps before it had")
                .append(" run; please report it, with log.txt). Each row says which, and its detail what to do. Then")
                .append(" run the samples again.</p>\n")
                .append("<div class=\"scroll\"><table class=\"rows\">\n<thead><tr><th>Sample</th><th>File</th>")
                .append("<th>Problem</th><th>Detail</th></tr></thead>\n<tbody>\n");
        for (InputCheck.Issue issue : issues) {
            html.append("<tr><td>").append(escape(issue.sample())).append("</td><td>")
                    .append(escape(String.join(", ", issue.files()))).append("</td><td class=\"wrap\">")
                    .append(escape(issue.problem())).append("</td><td class=\"wrap\">")
                    .append(escape(issue.detail())).append("</td></tr>\n");
        }
        html.append("</tbody></table></div>\n</section>\n");
    }

    private static void tile(Page html, int value, String label, String state) {
        html.append("<div class=\"tile").append(state.isEmpty() ? "" : " t-" + state).append("\"><span class=\"n\">")
                .append(value).append("</span><span class=\"l\">").append(escape(label)).append("</span></div>\n");
    }

    private static void gridSection(Page html, Map<String, Map<String, Cell>> grid, Set<String> assays,
                                    ExpectedSizes sizes, Set<String> fastqSamples, Map<State, Integer> totals,
                                    boolean anyDeclared, boolean anyShared) {
        html.append("<section>\n<h2>Samples by assay</h2>\n");
        html.append("<p class=\"hint\">Each cell is one sample tested with one assay; the number is the product size")
                .append(" in bp. Every product is listed, whatever its size. Click a cell to see its amplicons.")
                .append(anyShared ? " " + escape(LISTED_ONCE) : "").append("</p>\n");
        html.append("<div class=\"legend\" aria-label=\"Legend\">");
        for (State state : State.values()) {
            if (totals.getOrDefault(state, 0) > 0 || state == State.NONE
                    || (state == State.TARGET && anyDeclared)) {
                html.append("<span class=\"key\" title=\"").append(escape(state.description))
                        .append("\"><span class=\"chip ").append(state.css()).append("\">")
                        .append(state.glyph.isEmpty() ? "bp" : state.glyph).append("</span>")
                        .append(escape(state.label)).append("</span>");
            }
        }
        html.append("<span class=\"key\"><span class=\"tag\">reads</span>FASTQ input, or a product called from reads")
                .append("</span>");
        if (grid.values().stream().flatMap(row -> row.values().stream())
                .flatMap(cell -> cell.products().stream()).anyMatch(Product::partlyBound)) {
            html.append("<span class=\"key\" title=\"The product is reported, but a primer pairs with the template")
                    .append(" over part of its length only; see the 5′ unpaired column of the amplicons\">")
                    .append("<span class=\"part\">").append(PARTLY_BOUND).append("</span>")
                    .append(escape(PARTLY_BOUND_LABEL)).append("</span>");
        }
        html.append("</div>\n");
        if (grid.size() > 12) {
            html.append("<div class=\"tools\"><input type=\"search\" id=\"sampleFilter\" placeholder=\"Filter samples…\"")
                    .append(" aria-label=\"Filter samples\"><label><input type=\"checkbox\" id=\"onlyProducts\">")
                    .append(" only samples with a product</label></div>\n");
        }
        html.append("<div class=\"scroll\"><table class=\"grid").append(assays.size() > 8 ? " many" : "")
                .append("\" id=\"grid\">\n<thead><tr><th class=\"corner\">Sample</th>");
        for (String assay : assays) {
            int positive = 0;
            for (Map<String, Cell> row : grid.values()) {
                State state = row.get(assay).state();
                positive += state.kind().isPositive() ? 1 : 0;
            }
            String declared = sizes.describe(assay);
            html.append("<th scope=\"col\" title=\"").append(escape(assay + (declared.isEmpty()
                            ? ": no product size declared" : ": " + declared))).append("\"><span class=\"an\">")
                    .append(escape(assay)).append("</span><span class=\"as\">").append(positive).append('/')
                    .append(grid.size()).append("</span></th>");
        }
        html.append("</tr></thead>\n<tbody>\n");
        grid.forEach((sample, row) -> {
            boolean any = row.values().stream().anyMatch(cell -> !cell.products().isEmpty());
            html.append("<tr data-sample=\"").append(escape(sample)).append("\" data-any=\"").append(any ? 1 : 0)
                    .append("\"><th scope=\"row\">").append(escape(sample));
            if (fastqSamples.contains(sample)) {
                html.append(" <span class=\"tag\">reads</span>");
            }
            html.append("</th>");
            row.forEach((assay, cell) -> html.append("<td>").append(chip(sample, assay, cell)).append("</td>"));
            html.append("</tr>\n");
        });
        html.append("</tbody></table></div>\n</section>\n");
    }

    /** The coloured mark for one sample and assay: glyph and size, with the detail as tooltip. */
    /** The most products a cell's hover text lists. */
    static final int MAX_TIP_PRODUCTS = 20;

    static String chip(String sample, String assay, Cell cell) {
        State state = cell.state();
        // The sizes that decide the state; for a cell whose products all lack their probe, those products' sizes
        // (it read "+1" with no size shown, on the cell and to a screen reader).
        List<Integer> sizes = cell.shownSizes();
        StringBuilder text = new StringBuilder(state.glyph);
        if (!sizes.isEmpty()) {
            text.append(text.isEmpty() ? "" : " ").append(sizes.getFirst());
            if (sizes.size() > 1) {
                text.append(sizes.size() == 2 ? "/" + sizes.get(1) : "…");
            }
        }
        // Products that do not decide the state (e.g. an unexpected size next to the target) stay visible.
        long others = cell.products().stream().map(Product::size).distinct().count() - sizes.size();
        boolean reads = cell.products().stream().anyMatch(Product::fromReads);
        StringBuilder tip = new StringBuilder(sample + " · " + assay + ": " + state.label);
        // The first products, and how many more: the amplicon table has them all (a cell of thousands of
        // products, a contig of repeats, had a megabyte of hover text, in each cell that shares them).
        for (Product product : cell.products().subList(0, Math.min(cell.products().size(), MAX_TIP_PRODUCTS))) {
            tip.append("\n").append(product.size()).append(" bp");
            if (product.label() != null) {
                tip.append(" (").append(product.label().text()).append(")");
            }
            tip.append(product.fromExtension() ? ", from extended reads" : product.fromReads() ? ", from reads"
                    : product.row().source() instanceof ReportRow.Source.Assembly assembly && assembly.mini()
                    ? ", from the mini-assembly" : "");
            if (product.row().pairing() != ReportRow.Pairing.DESIGNED) {
                tip.append("; ").append(pairingText(product.row()));
            }
            if (!product.row().detected()) {
                tip.append("; probe not detected");
            }
            if (product.row().threePrime()) {
                tip.append("; 3' mismatch, 3' penalty ").append(product.row().threePrimePenalty());
            }
            ReportRow.Source.Reads held = product.row().readSupport();
            if (held != null && held.minority()) {
                tip.append("; minority product, in ").append(held.supporting()).append(" of ")
                        .append(held.informative()).append(" informative reads (").append(held.percent()).append(")");
            }
            if (product.partlyBound()) {
                tip.append("; ").append(product.binding());
            }
        }
        if (cell.products().size() > MAX_TIP_PRODUCTS) {
            tip.append("\nand ").append(cell.products().size() - MAX_TIP_PRODUCTS)
                    .append(" more: click the cell to list them");
        }
        if (!cell.note().isEmpty()) {
            tip.append("\n").append(cell.note());
        }
        String element = cell.products().isEmpty() ? "span" : "button";
        // A plain "no product" says nothing its row and column do not: no title, which was a third
        // of the page on a large run (5,000 samples by 40 assays), and no label either.
        boolean plain = state == State.NONE && cell.note().isEmpty();
        // Read out by a screen reader as which cell it is and its outcome: a cell with products as
        // the button it is, one without (seen in too few reads, primers at contig ends...) as an
        // image, its outcome otherwise only in a title that neither keyboard nor screen reader reaches.
        String label = sample + " · " + assay + ": " + state.label + (text.isEmpty() ? "" : " " + text)
                + (reads ? ", from reads" : "") + (cell.note().isEmpty() ? "" : ". " + cell.note());
        String attributes = cell.products().isEmpty()
                ? (plain ? "" : " role=\"img\" aria-label=\"" + escape(label) + "\"")
                : " data-s=\"" + escape(sample) + "\" data-a=\"" + escape(assay) + "\" aria-label=\"" + escape(label) + "\"";
        return "<" + element + (element.equals("button") ? " type=\"button\"" : "") + " class=\"chip " + state.css()
                + "\"" + (plain ? "" : " title=\"" + escape(tip.toString()) + "\"")
                + attributes
                + ">" + escape(text.toString())
                + (others > 0 ? "<sup>+" + others + "</sup>" : "")
                + (cell.partlyBound() ? "<span class=\"part\" role=\"img\" aria-label=\"" + escape(PARTLY_BOUND_LABEL) + "\">"
                + PARTLY_BOUND + "</span>" : "")
                + (reads ? "<span class=\"dot\" role=\"img\" aria-label=\"from reads\"></span>" : "")
                + "</" + element + ">";
    }

    /** A tag for a product not made by its assay's forward and reverse primer; nothing for one that is. */
    /**
     * The tag of a row that other assays of its reaction make too: their names, three at most. A click on their
     * cell lists the row, under this assay's name and with its size check, which may not be theirs: the tag says
     * why the row is there.
     */
    static String alsoTag(List<String> also) {
        if (also == null || also.isEmpty()) {
            return "";
        }
        String names = String.join(", ", also.subList(0, Math.min(also.size(), 3)))
                + (also.size() > 3 ? " +" + (also.size() - 3) : "");
        return " <span class=\"tag\" title=\"" + escape("The same product, which the primers of "
                + String.join(", ", also) + " make too: listed once, under this assay") + "\">also " + escape(names)
                + "</span>";
    }

    /**
     * The tag of a product the 3' rule alone refuses (since 3.1), with its penalty: {@code 3' mismatch (2)}; the
     * filter box finds it by these words. Empty for any other product.
     */
    private static String threePrimeTag(ReportRow row) {
        return !row.threePrime() ? "" : " <span class=\"tag\" title=\"" + escape("A primer site of it fails the 3'"
                + " rule for a mismatch near the primer's 3' end, 3' penalty " + row.threePrimePenalty() + " (kept up to"
                + " --3p-flag-penalty): neither positive nor negative") + "\">" + escape("3' mismatch ("
                + row.threePrimePenalty() + ")") + "</span>";
    }

    private static String pairingTag(ReportRow row) {
        return switch (row.pairing()) {
            case DESIGNED -> "";
            case ONE_PRIMER -> " <span class=\"tag\" title=\"" + escape(pairingText(row)) + "\">one primer</span>";
            case TWO_ASSAYS -> " <span class=\"tag\" title=\"" + escape(pairingText(row)) + "\">two assays</span>";
        };
    }

    /** What made a product not made by its assay's forward and reverse primer, in words; empty for one that is. */
    static String pairingText(ReportRow row) {
        return switch (row.pairing()) {
            case DESIGNED -> "";
            case ONE_PRIMER -> row.forwardPrimer().equals(row.reversePrimer())
                    ? "made by one primer alone: " + row.forwardPrimer() + " on both strands, where its site repeats inverted"
                    : "made by one primer role alone: " + row.forwardPrimer() + " and " + row.reversePrimer()
                    + " on opposite strands";
            case TWO_ASSAYS -> "made by primers of two assays that share a reaction (mix=): " + row.forwardPrimer()
                    + " and " + row.reversePrimer();
        };
    }

    private static void assaySection(Page html, Map<String, Map<String, Cell>> grid, Set<String> assays,
                                     ExpectedSizes sizes) {
        html.append("<section>\n<h2>By assay</h2>\n<div class=\"cards\">\n");
        for (String assay : assays) {
            Map<State, List<String>> byState = new EnumMap<>(State.class);
            grid.forEach((sample, row) ->
                    byState.computeIfAbsent(row.get(assay).state(), ignored -> new ArrayList<>()).add(sample));
            boolean declares = sizes.assays().contains(assay);
            State positiveState = declares ? State.TARGET : State.AMPLIFIED;
            int positive = (int) grid.values().stream().filter(row -> row.get(assay).state().kind().isPositive()).count();
            html.append("<article class=\"card\">\n<h3>").append(escape(assay)).append("</h3>\n<p class=\"decl\">")
                    .append(declares ? escape(sizes.describe(assay)) : "no product size declared").append("</p>\n")
                    .append("<p class=\"count\"><span class=\"n\">").append(positive).append("</span> of ")
                    .append(grid.size()).append(grid.size() == 1 ? " sample " : " samples ")
                    .append(declares ? "positive at the target size" : "amplified").append("</p>\n")
                    .append("<div class=\"meter\" role=\"img\" aria-label=\"").append(positive).append(" of ")
                    .append(grid.size()).append("\"><span class=\"").append(positiveState.css()).append("\" style=\"width:")
                    .append(grid.isEmpty() ? 0 : Math.round(1000.0 * positive / grid.size()) / 10.0)
                    .append("%\"></span></div>\n");
            for (State state : State.values()) {
                List<String> names = byState.getOrDefault(state, List.of());
                if (names.isEmpty() || state.kind().group() == AssayVerdict.Kind.Group.NEGATIVE) {
                    continue;
                }
                html.append("<p class=\"group\"><span class=\"chip ").append(state.css()).append("\">")
                        .append(state.glyph.isEmpty() ? "bp" : state.glyph).append("</span> ")
                        .append(escape(state.label)).append(" (").append(names.size()).append(")</p>\n<ul class=\"names\">");
                for (String sample : names) {
                    Cell cell = grid.get(sample).get(assay);
                    List<Integer> found = cell.shownSizes();
                    html.append("<li title=\"").append(escape(cell.note())).append("\">").append(escape(sample));
                    if (!found.isEmpty()) {
                        html.append(" <span class=\"bp\">").append(found.stream().map(String::valueOf)
                                .collect(Collectors.joining(", "))).append(" bp</span>");
                    }
                    if (cell.partlyBound()) {
                        html.append(" <span class=\"part\" title=\"").append(escape(PARTLY_BOUND_LABEL))
                                .append("\">").append(PARTLY_BOUND).append("</span>");
                    }
                    html.append("</li>");
                }
                html.append("</ul>\n");
            }
            for (State state : State.values()) {
                List<String> names = byState.getOrDefault(state, List.of());
                if (!names.isEmpty() && state.kind().group() == AssayVerdict.Kind.Group.NEGATIVE) {
                    html.append("<details><summary>").append(names.size())
                            .append(switch (state) {
                                case NONE -> " with no product";
                                case ACROSS_ENDS -> " with the primers at contig ends";
                                case UNCHECKED -> " not checkable from reads";
                                default -> ": " + state.label.toLowerCase(java.util.Locale.ROOT);
                            })
                            .append("</summary><ul class=\"names muted\">");
                    names.forEach(sample -> html.append("<li>").append(escape(sample)).append("</li>"));
                    html.append("</ul></details>\n");
                }
            }
            html.append("</article>\n");
        }
        html.append("</div>\n</section>\n");
    }

    private static void productSection(Page html, List<Product> products, ExpectedSizes sizes, String reportName,
                                       int maxListed, Map<Product, List<String>> alsoOf) {
        boolean probes = products.stream().anyMatch(product -> product.row().probe() != null);
        boolean labels = !sizes.isEmpty();
        // A run with the Tm gate (--anneal-temp) has each site's Tm; one without, none.
        boolean tms = products.stream().anyMatch(product -> !Double.isNaN(product.row().forwardTm()));
        html.append("<section id=\"amplicons\">\n<h2>All amplicons</h2>\n");
        if (products.isEmpty()) {
            html.append("<p class=\"hint\">No amplicon was reported.</p>\n</section>\n");
            return;
        }
        html.append("<div class=\"tools\"><input type=\"search\" id=\"rowFilter\" placeholder=\"Filter by sample, assay,")
                .append(" size…\" aria-label=\"Filter amplicons\"><button type=\"button\" id=\"showAll\" hidden>")
                .append("Show all</button><span id=\"rowCount\" class=\"hint\" aria-live=\"polite\"></span></div>\n")
                // Past the rows listed, a click on a grid cell finds none: the page says where they are.
                .append("<div class=\"scroll\"><table class=\"rows\" id=\"rows\"")
                .append(products.size() > maxListed ? " data-capped=\"" + escape(reportName) + "\"" : "")
                .append(">\n<thead><tr><th>Sample</th><th>Assay</th>")
                .append("<th class=\"num\">Size (bp)</th>").append(labels ? "<th>Size check</th>" : "")
                .append("<th>Found on</th><th>Location</th><th class=\"num\" title=\"Forward / reverse primer mismatches\">")
                .append("Mismatches F/R</th><th class=\"num\" title=\"Imperfections in the 3' window, forward / reverse\">")
                .append("3′ F/R</th><th class=\"num\" title=\"Bases at the 5' end of each primer that do not pair with the template,")
                .append(" forward / reverse; the mismatch columns do not count them\">5′ unpaired F/R</th>")
                .append(tms ? "<th class=\"num\" title=\"Tm of each primer on its site, forward / reverse, as the Tm gate"
                        + " (--anneal-temp) worked it out\">Tm F/R (°C)</th>" : "")
                .append("<th>Strand</th>")
                .append(probes ? "<th>Probe</th><th class=\"num\">Probe mismatches</th>" : "")
                .append(probes && tms ? "<th class=\"num\" title=\"Tm of the probe on its site\">Probe Tm (°C)</th>" : "")
                .append("</tr></thead>\n<tbody>\n");
        for (Product product : products.subList(0, Math.min(products.size(), maxListed))) {
            String contig = product.row().contig();
            String source = FastqDiagnostics.shortName(contig);
            String description = product.row().contigDescription();
            String sourceTitle = contig + (description.isEmpty() ? "" : " — " + description);
            // A call from reads is tagged "reads", followed by the support that made it.
            switch (product.row().source()) {
                case ReportRow.Source.Extension extension -> source = "extended ("
                        + extension.forwardClosing() + " of " + extension.forwardSeeds() + " forward-seeded, "
                        + extension.reverseClosing() + " of " + extension.reverseSeeds() + " reverse-seeded)";
                case ReportRow.Source.Reads reads -> source = "(" + reads.supporting() + " of "
                        + reads.informative() + ", " + reads.percent() + ")";
                case ReportRow.Source.Assembly assembly -> {
                    // A product of the mini-assembly that reads hold whole: the reads' counts of this version.
                    if (assembly.support() != null) {
                        source += " (" + assembly.support().supporting() + " of " + assembly.support().informative()
                                + " reads, " + assembly.support().percent() + ")";
                    }
                }
            }
            // A contig of the reads' mini-assembly, not of an assembly given as input.
            String tag = product.fromReads() ? "reads"
                    : product.row().source() instanceof ReportRow.Source.Assembly assembly && assembly.mini()
                    ? ReportColumn.MINI_ASSEMBLY : null;
            // The other assays of its reaction that make it too: a click on their cell lists it.
            List<String> also = alsoOf.get(product);
            html.append("<tr data-s=\"").append(escape(product.sample())).append("\" data-a=\"")
                    .append(escape(product.assay())).append(also == null ? "" : "\" data-also=\""
                    + escape(ca.canada.inspection.util.Json.write(also).strip())).append("\"><td>").append(escape(product.sample())).append("</td><td>")
                    .append(escape(product.assay())).append(pairingTag(product.row())).append(threePrimeTag(product.row()))
                    .append(alsoTag(also))
                    .append("</td><td class=\"num\">").append(product.size()).append("</td>");
            if (labels) {
                html.append("<td>");
                if (product.label() != null && product.row().threePrime()
                        && product.row().pairing() != ReportRow.Pairing.ONE_PRIMER) {
                    // Likewise a product the 3' rule alone refuses (since 3.1): its size, and what refuses it.
                    html.append("<span class=\"chip size_only\" title=\"").append(escape(THREE_PRIME_SIZE_ONLY))
                            .append("\">").append(product.label().text()).append("</span>");
                } else if (product.label() != null && product.row().pairing() == ReportRow.Pairing.ONE_PRIMER) {
                    // What its size is, as the report's SizeCheck says, and no more: not the tick and the green
                    // of a product at its target, which is the look of a positive (since 3.0, as on the gel).
                    html.append("<span class=\"chip size_only\" title=\"").append(SIZE_ONLY).append("\">")
                            .append(product.label().text()).append("</span>");
                } else if (product.label() != null) {
                    State state = State.of(AssayVerdict.Kind.of(product.label()));
                    html.append("<span class=\"chip ").append(state.css()).append("\">").append(state.glyph)
                            .append(' ').append(product.label().text()).append("</span>");
                }
                html.append("</td>");
            }
            html.append("<td title=\"").append(escape(sourceTitle)).append("\">")
                    .append(tag == null ? "" : "<span class=\"tag\">" + tag + "</span> ").append(escape(source))
                    .append("</td><td>").append(escape(product.row().location())).append("</td><td class=\"num\">")
                    .append(escape(product.row().forwardMismatches() + " / " + product.row().reverseMismatches()))
                    .append("</td><td class=\"num\">").append(escape(product.row().forwardThreePrime() + " / "
                            + product.row().reverseThreePrime()))
                    .append("</td><td class=\"num\" title=\"").append(escape(product.binding())).append("\">")
                    .append(product.partlyBound() ? "<span class=\"part\">" + PARTLY_BOUND + "</span> " : "")
                    .append(product.unaligned(true)).append(" / ").append(product.unaligned(false)).append("</td>");
            if (tms) {
                html.append("<td class=\"num\">").append(escape(ReportColumn.tm(product.row().forwardTm()) + " / "
                        + ReportColumn.tm(product.row().reverseTm()))).append("</td>");
            }
            html.append("<td>").append(escape(product.strand())).append("</td>");
            if (probes) {
                html.append("<td>").append(escape(product.probeName())).append("</td><td class=\"num\">")
                        .append(escape(product.probeMismatches())).append("</td>");
                if (tms) {
                    html.append("<td class=\"num\">").append(escape(ReportColumn.tm(product.row().probeTm())))
                            .append("</td>");
                }
            }
            html.append("</tr>\n");
        }
        html.append("</tbody></table></div>\n");
        if (products.size() > maxListed) {
            html.append("<p class=\"hint\">The first ").append(String.format(java.util.Locale.ROOT, "%,d", maxListed))
                    .append(" of ").append(String.format(java.util.Locale.ROOT, "%,d", products.size()))
                    .append(" amplicons are listed here, and the filter searches those: ")
                    .append(escape(reportName)).append(" has every one. The grid and the counts above cover them all.</p>\n");
        }
        html.append("</section>\n");
    }

    /**
     * The most rows "All amplicons" lists: a run of thousands of samples has millions, a page no browser
     * opens; report.tsv has them all, and the grid and counts cover every product. 10,000, not 50,000 (0.15.3): a
     * page of 50,000 rows was 36 MB and took some 40 seconds to open, one of 10,000 a few seconds.
     */
    static final int MAX_LISTED = 10_000;

    private static void readSection(Page html, List<Finding> findings) {
        List<Finding> shown = findings.stream()
                .filter(finding -> finding.status().isCalled() || finding.status().isWithheld()
                        || finding.status() == Status.MINORITY_PRODUCT)
                .toList();
        long notInReads = findings.stream().filter(finding -> finding.status() == Status.NOT_IN_READS).count();
        long notClosed = findings.stream()
                .filter(finding -> finding.status() == Status.NOT_CLOSED_BY_EXTENSION).count();
        long inRepeat = findings.stream()
                .filter(finding -> finding.status() == Status.EXTENSION_IN_TANDEM_REPEAT).count();
        if (shown.isEmpty() && notInReads == 0 && notClosed == 0 && inRepeat == 0) {
            return;
        }
        html.append("<section>\n<h2>Read-level evidence (FASTQ input)</h2>\n<p class=\"hint\">Reads are baited and")
                .append(" mini-assembled; a product the mini-assembly misses is called from the reads when enough of them")
                .append(" hold it, or, when no read is long enough to hold it, when reads extended from both of its")
                .append(" primers hold it and the read pairs span it throughout. A negative from reads is weaker")
                .append(" evidence than a negative on a genome assembly.</p>\n");
        if (!shown.isEmpty()) {
            html.append("<div class=\"scroll\"><table class=\"rows\">\n<thead><tr><th>Sample</th><th>Assay</th><th>Outcome")
                    .append("</th><th>What the reads show</th></tr></thead>\n<tbody>\n");
            for (Finding finding : shown) {
                boolean called = finding.status().isCalled();
                boolean listed = finding.status() == Status.MINORITY_PRODUCT;
                // Marked as its grid cell is: "seen in too few reads" and "not confirmed by read pairs" differ.
                State withheld = called ? null : listed ? State.MINORITY : State.of(AssayVerdict.of(finding.assay(), 0,
                        Set.of(), ExpectedSizes.NONE, finding, null).kind());
                html.append("<tr><td>").append(escape(finding.sample())).append("</td><td>")
                        .append(escape(finding.assay())).append("</td><td>")
                        .append(called ? "<span class=\"tag\">reads</span> reported"
                                : "<span class=\"chip " + withheld.css() + "\" role=\"img\" aria-label=\""
                                + escape(withheld.label) + "\">" + withheld.glyph + "</span>"
                                + (listed ? " reported as a minority product" : " not reported"))
                        .append("</td><td class=\"wrap\">").append(escape(finding.readDetail())).append("</td></tr>\n");
            }
            html.append("</tbody></table></div>\n");
        }
        if (notInReads > 0) {
            html.append("<p class=\"hint\">").append(notInReads).append(notInReads == 1 ? " negative has" : " negatives have")
                    .append(" both primers in the reads but no complete amplicon in any read. That only rules out")
                    .append(" products short enough to fit in a read or merged pair; see the diagnostics TSV.</p>\n");
        }
        if (notClosed > 0) {
            html.append("<p class=\"hint\">").append(notClosed).append(notClosed == 1 ? " negative has" : " negatives have")
                    .append(" both primers in the reads, but no read holds a complete amplicon and extending the reads")
                    .append(" through the reads baited in rounds did not join the primers; see the diagnostics TSV.</p>\n");
        }
        if (inRepeat > 0) {
            html.append("<p class=\"hint\">").append(inRepeat).append(inRepeat == 1 ? " assay is" : " assays are")
                    .append(" neither positive nor negative: the reads extended from the primers loop in a tandem")
                    .append(" repeat they cannot cross, on the way to the product. Confirm on an assembly of long reads,")
                    .append(" or by PCR; see the diagnostics TSV.</p>\n");
        }
        html.append("</section>\n");
    }

    /** Assembly samples whose product could span a break in the assembly; nothing when there are none. */
    private static void splitSection(Page html, List<SplitAcrossContigs.Split> splits) {
        if (splits.isEmpty()) {
            return;
        }
        html.append("<section>\n<h2>Primers at contig ends (FASTA input)</h2>\n<p class=\"hint\">A product is")
                .append(" called on one contig only. For these assays no contig holds one, but the primers point off")
                .append(" the ends of two contigs, or off both ends of one: a product could span a break in the")
                .append(" assembly, or the end of a circular sequence. Neither positive nor negative: check with a more")
                .append(" complete assembly, or with the reads.</p>\n<div class=\"scroll\"><table class=\"rows\">\n")
                .append("<thead><tr><th>Sample</th><th>Assay</th><th>At least</th><th>Where</th></tr></thead>\n<tbody>\n");
        for (SplitAcrossContigs.Split split : splits) {
            html.append("<tr><td>").append(escape(split.sample())).append("</td><td>").append(escape(split.assay()))
                    .append("</td><td class=\"num\">").append(split.minimumSize()).append(" bp</td><td class=\"wrap\">")
                    .append(escape(split.note())).append("</td></tr>\n");
        }
        html.append("</tbody></table></div>\n</section>\n");
    }

    /**
     * {@code contig_0:664-677(+)} for {@code contig_0,len=2492,cov=18.8,...:664-677(+)}: the contig's name without the
     * words an assembler adds to it after a comma, as the amplicon table shows it.
     */
    static String shortSite(String site) {
        int colon = site.lastIndexOf(':');
        return colon < 0 ? site : FastqDiagnostics.shortName(site.substring(0, colon)) + site.substring(colon);
    }

    /** Why assays gave no product, sample by sample; nothing when every assay gave one everywhere. */
    private static void noProductSection(Page html, List<NoProduct> noProducts, String reportName, int maxListed) {
        if (noProducts.isEmpty()) {
            return;
        }
        html.append("<section id=\"no-product\">\n<h2>Why no product</h2>\n<p class=\"hint\">Each assay whose primer")
                .append(" pair gave no product in a sample, or only products its probe does not detect, and the rule")
                .append(" that decided it: an oligo with no site whose Tm reaches the")
                .append(" annealing temperature less the margin, or whose 3' end pairs; or sites that pair into no")
                .append(" product. Lower the annealing temperature (--anneal-temp, or an assay's ta=) or raise")
                .append(" --tm-margin to accept weaker sites. Also listed, to say where it is: an assay whose")
                .append(" product is reported under another assay of its reaction. ")
                .append(RunFiles.NO_PRODUCT)
                .append(" has every row.</p>\n")
                .append("<div class=\"scroll\"><table class=\"rows\">\n<thead><tr><th>Sample</th><th>Assay</th>")
                .append("<th>Oligo</th><th>Reason</th><th>Best site</th><th class=\"num\">Tm (°C)</th><th class=\"num\">Needed (°C)</th></tr></thead>\n")
                .append("<tbody>\n");
        for (NoProduct row : noProducts.subList(0, Math.min(noProducts.size(), maxListed))) {
            html.append("<tr><td>").append(escape(row.sample())).append("</td><td>").append(escape(row.assay()))
                    .append("</td><td>").append(escape(row.oligo())).append("</td><td class=\"wrap\">")
                    .append(escape(row.reason())).append("</td><td title=\"").append(escape(row.site())).append("\">")
                    .append(escape(shortSite(row.site()))).append("</td><td class=\"num\">").append(escape(ReportColumn.tm(row.siteTm())))
                    .append("</td><td class=\"num\">").append(escape(ReportColumn.tm(row.neededTm())))
                    .append("</td></tr>\n");
        }
        html.append("</tbody></table></div>\n");
        if (noProducts.size() > maxListed) {
            html.append("<p class=\"hint\">The first ").append(String.format(java.util.Locale.ROOT, "%,d", maxListed))
                    .append(" of ").append(String.format(java.util.Locale.ROOT, "%,d", noProducts.size()))
                    .append(" are listed here.</p>\n");
        }
        html.append("</section>\n");
    }

    private static void detailSection(Page html, RunDetails runDetails, String reportName,
                                      boolean anyDeclared) {
        html.append("<section>\n<h2>Run details</h2>\n<dl class=\"details\">\n");
        List<RunDetails.Setting> entries = new ArrayList<>();
        entries.add(new RunDetails.Setting("Date", runDetails.date()));
        entries.add(new RunDetails.Setting("insilicoPCR version", runDetails.version()));
        entries.addAll(runDetails.settings());
        entries.forEach(entry -> html.append("<dt>").append(escape(entry.label())).append("</dt><dd>")
                .append(escape(entry.value())).append("</dd>\n"));
        html.append("</dl>\n<p class=\"hint\">This page shows the rows of <code>").append(escape(reportName))
                .append("</code>, in the same folder. insilicoPCR reports every product a PCR would amplify, whatever")
                .append(" its size; ").append(anyDeclared
                        ? "the size check compares each product with the sizes declared in the primer file and removes nothing."
                        : "declare the product size an assay is designed to give in the primer file"
                        + " (e.g. <code>&gt;assay-F size=434</code>) to have products of that size marked.")
                .append("</p>\n</section>\n");
    }

    static String escape(String text) {
        StringBuilder escaped = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '&' -> escaped.append("&amp;");
                case '<' -> escaped.append("&lt;");
                case '>' -> escaped.append("&gt;");
                case '"' -> escaped.append("&quot;");
                case '\'' -> escaped.append("&#39;");
                case '\n' -> escaped.append("&#10;");
                default -> escaped.append(c);
            }
        }
        return escaped.toString();
    }

    /**
     * The page's style and script, kept as resources next to this class, read the first time a
     * page needs them. A build missing one fails each write with an exception, which the command
     * line and the application report like any other failure; a later write tries again.
     */
    private static final Map<String, String> RESOURCES = new ConcurrentHashMap<>();

    private static String page(String name) {
        return RESOURCES.computeIfAbsent(name, HtmlReport::resource);
    }

    private static String resource(String name) {
        try (InputStream in = HtmlReport.class.getResourceAsStream(name)) {
            if (in == null) {
                throw new UncheckedIOException(new FileNotFoundException(name + " is missing from the build"));
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
