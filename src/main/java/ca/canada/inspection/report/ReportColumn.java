package ca.canada.inspection.report;

import ca.canada.inspection.pcr.ReportRow;

import java.util.List;
import java.util.function.Function;

/**
 * The columns of {@code report.tsv} that come from a {@link ReportRow}, in report order: the
 * name in the header and the text of a row. {@link ConsolidatedReport} writes the header and
 * the rows from this list, and {@link ReportTsv} finds the columns by these names, so the
 * three cannot disagree. The size check ({@code ExpectedSizes.COLUMN}), worked out from the
 * primer file rather than the row, follows them.
 *
 * <p>Since 1.0 every report has every column, in this order, empty where it does not apply (a
 * row without a probe; no size declared): the header is the format, and a column is never
 * inserted before another because of what the primer file holds. Columns renamed for 1.0 keep
 * their old names as {@link #aliases}, so that the program still reads earlier reports.</p>
 */
public enum ReportColumn {
    SAMPLE("Sample", ReportRow::sample),
    ASSAY("Assay", ReportRow::assay, "Gene"),
    LOCATION("GenomeLocation", ReportRow::location),
    SIZE("AmpliconSize", row -> String.valueOf(row.size())),
    CONTIG("Contig", ReportRow::contig),
    CONTIG_DESCRIPTION("ContigDescription", ReportRow::contigDescription, "Contig Description"),
    FORWARD_PRIMER("ForwardPrimer", ReportRow::forwardPrimer, "ForwardPrimers"),
    REVERSE_PRIMER("ReversePrimer", ReportRow::reversePrimer, "ReversePrimers"),
    FORWARD_MISMATCHES("ForwardMismatches", row -> String.valueOf(row.forwardMismatches())),
    REVERSE_MISMATCHES("ReverseMismatches", row -> String.valueOf(row.reverseMismatches())),
    FORWARD_THREE_PRIME("Forward3PrimeMismatches", row -> String.valueOf(row.forwardThreePrime())),
    REVERSE_THREE_PRIME("Reverse3PrimeMismatches", row -> String.valueOf(row.reverseThreePrime())),
    STRAND("Strand", row -> String.valueOf(row.strand())),
    /** The probe columns: empty for a row without a probe (before 1.0, left out when no assay had one). */
    PROBE("Probe", row -> row.probe() == null ? "" : row.probe().id()),
    PROBE_LOCATION("ProbeLocation", row -> located(row) ? row.probe().start() + "-" + row.probe().end() : ""),
    PROBE_SIZE("ProbeSize", row -> located(row) ? String.valueOf(row.probe().size()) : ""),
    PROBE_MISMATCHES("ProbeMismatches", row -> located(row) ? String.valueOf(row.probe().mismatches()) : ""),
    /**
     * Per primer, the bases at its 5' end that do not pair with the template: within its first
     * {@link ca.canada.inspection.pcr.AmpliconOptions#FIVE_PRIME_FREE} bases, the mismatches and indels of its
     * alignment; and every base beyond the template's end, however many. The mismatch columns
     * do not count them, so without these a primer
     * held by its last few bases reads as a perfect match. Named "Unaligned" before 1.0, when it
     * counted only the bases BLAST left out of its alignment.
     */
    FORWARD_UNPAIRED("Forward5PrimeUnpaired", row -> String.valueOf(row.forwardUnpaired()), "Forward5PrimeUnaligned"),
    REVERSE_UNPAIRED("Reverse5PrimeUnpaired", row -> String.valueOf(row.reverseUnpaired()), "Reverse5PrimeUnaligned"),
    /** How the primers came together: {@code designed}, {@code one-primer} or {@code two-assays}. */
    PAIRING("Pairing", row -> pairing(row.pairing())),
    /**
     * What the call was made on: {@code assembly} (an assembly given as input), {@code mini-assembly} (the contigs
     * Tadpole made of a FASTQ sample's baited reads, since 2.1), {@code reads} (read-level) or {@code extension}.
     */
    SOURCE("Source", row -> source(row.source())),
    /**
     * The Tm columns (since 2.0), after the size check: each oligo's Tm on its site, °C, as the Tm gate
     * ({@code --anneal-temp}) worked it out; empty without the gate, and the probe's for a row without a probe.
     */
    FORWARD_TM("ForwardTm", row -> tm(row.forwardTm())),
    REVERSE_TM("ReverseTm", row -> tm(row.reverseTm())),
    PROBE_TM("ProbeTm", row -> tm(row.probeTm())),
    /**
     * Whether the probe detects the product (since 3.0), last so that the columns before it stay where they were:
     * {@code yes} when the probe has an accepted site in the product, {@code no} when it has none (the probe
     * columns then give its best rejected site there, when one was found), empty for an assay without a probe. A
     * product with {@code no} does not make its assay positive: a script that counts rows must read this column.
     */
    PROBE_DETECTED("ProbeDetected", row -> row.probe() == null ? "" : row.probe().detected() ? "yes" : "no"),
    /**
     * For a product called from reads, the reads or read pairs that hold it (since 3.0; before, in the
     * description's text only); likewise for a product of the mini-assembly that reads hold whole: those that
     * hold this version of it. Empty for any other product.
     */
    READS_SUPPORTING("ReadsSupporting", row -> row.readSupport() == null ? ""
            : String.valueOf(row.readSupport().supporting())),
    /** For a product called from reads, the reads that could have held it; empty for any other product. */
    READS_INFORMATIVE("ReadsInformative", row -> row.readSupport() == null ? ""
            : String.valueOf(row.readSupport().informative())),
    /**
     * {@code yes} for a minority product: called from reads, by enough of them, or on a contig of the
     * mini-assembly, but held by under the share of the informative reads a call needs
     * ({@code --read-min-fraction}). Listed, it does not make its assay positive
     * (since 3.0; before, such a product was not reported). Empty otherwise.
     */
    MINORITY("Minority", row -> row.minority() ? "yes" : ""),
    /**
     * For a product whose primer site the 3' rule refuses and the flag line keeps ({@code --3p-flag-penalty},
     * since 3.1), the 3' penalty of that site (the higher of two): the Tm allows the product, the 3' rule alone
     * refuses it. Listed, it does not make its assay positive. Empty otherwise.
     */
    THREE_PRIME_PENALTY("ThreePrimePenalty", row -> row.threePrime() ? String.valueOf(row.threePrimePenalty()) : ""),
    /**
     * What {@code ReadsSupporting} and {@code ReadsInformative} were counted on (since 3.2): {@code product} when
     * they count the reads that hold the whole product, or could have (it is no longer than the reads). Empty for a
     * product without counts. Placed last, so that no column of 3.1 moves.
     */
    READS_COUNTED_ON("ReadsCountedOn", row -> row.readSupport() == null ? "" : ReportColumn.COUNTED_ON_PRODUCT);

    /** {@link #READS_COUNTED_ON} for counts of reads that hold the whole product. */
    public static final String COUNTED_ON_PRODUCT = "product";

    /** Whether the row's probe has a site in the product, accepted or not. */
    private static boolean located(ReportRow row) {
        return row.probe() != null && row.probe().located();
    }

    /** The columns before the size check ({@code ExpectedSizes.COLUMN}), in report order: the columns of 1.x. */
    public static final List<ReportColumn> BEFORE_SIZE_CHECK = List.of(values()).subList(0, SOURCE.ordinal() + 1);

    /** The columns after the size check, in report order. */
    public static final List<ReportColumn> AFTER_SIZE_CHECK = List.of(values()).subList(SOURCE.ordinal() + 1,
            values().length);

    /** Every column, in report order (the size check between {@link #BEFORE_SIZE_CHECK} and the others). */
    public static final List<ReportColumn> ALL = List.of(values());

    /** A Tm as the report writes it: {@code 58.7}; empty for none ({@code NaN}). */
    public static String tm(double tm) {
        // None, and one that is no temperature at all: the column holds a number or nothing.
        return Double.isFinite(tm) ? ca.canada.inspection.util.Numbers.tenth(tm) : "";
    }

    private final String header;
    private final Function<ReportRow, String> value;
    private final List<String> aliases;

    ReportColumn(String header, Function<ReportRow, String> value, String... aliases) {
        this.header = header;
        this.value = value;
        this.aliases = List.of(aliases);
    }

    /** The column's name in the header line. */
    public String header() {
        return header;
    }

    /** Names the column had in earlier releases, which {@link ReportTsv} still reads. */
    public List<String> aliases() {
        return aliases;
    }

    /** A pairing as the report writes it. */
    public static String pairing(ReportRow.Pairing pairing) {
        return switch (pairing) {
            case DESIGNED -> "designed";
            case ONE_PRIMER -> "one-primer";
            case TWO_ASSAYS -> "two-assays";
        };
    }

    /** The {@link #SOURCE} of a product called on the mini-assembly of a FASTQ sample's reads (since 2.1). */
    public static final String MINI_ASSEMBLY = "mini-assembly";

    /** The {@link #SOURCE} of a product called from reads that each hold it whole. */
    public static final String READS = "reads";

    /** A source as the report writes it. */
    public static String source(ReportRow.Source source) {
        return switch (source) {
            case ReportRow.Source.Assembly assembly -> assembly.mini() ? MINI_ASSEMBLY : "assembly";
            case ReportRow.Source.Reads reads -> READS;
            case ReportRow.Source.Extension extension -> "extension";
        };
    }

    /** The row's value in this column, as the run has it: before a TSV cell is made of it ({@link #cell}). */
    public String raw(ReportRow row) {
        return value.apply(row);
    }

    /** The row's value in this column, as one TSV cell. */
    public String value(ReportRow row) {
        return cell(value.apply(row));
    }


    /**
     * Text as one TSV cell: a tab or a line break (a FASTA header's description may hold one)
     * would start another column or row, so each becomes a space. Text between quotes (a file
     * named {@code "isolate 7".fasta}) is quoted as a spreadsheet quotes it, since the reader takes
     * such quotes off (they are a spreadsheet's): read back, it is {@link #readBack} of the text.
     */
    public static String cell(String text) {
        String cell = readBack(text);
        if (needsApostrophe(cell)) {
            // A contig description =HYPERLINK(...), a sample file named -ctrl.fasta: a spreadsheet opening the
            // report took them for formulas (#NAME?, or a link to follow). A leading apostrophe makes one show
            // the text as it is; the program's own reader (ReportTsv) takes it off.
            return "'" + cell;
        }
        return cell.length() >= 2 && cell.startsWith("\"") && cell.endsWith("\"")
                ? "\"" + cell.replace("\"", "\"\"") + "\"" : cell;
    }

    /**
     * Whether {@code cell} is written after an apostrophe: a spreadsheet takes it for a formula, or it starts with
     * an apostrophe the reader would take off (a name {@code '-a} is written {@code ''-a}, read back {@code '-a}).
     */
    public static boolean needsApostrophe(String cell) {
        return formulaLike(cell) || cell.startsWith("'") && needsApostrophe(cell.substring(1));
    }

    /**
     * Whether a spreadsheet takes {@code cell} for a formula: it starts with {@code =} or {@code @}, or with
     * {@code +} or {@code -} and is not a number (a strand, {@code -}, and {@code -5} are left as they are).
     */
    public static boolean formulaLike(String cell) {
        if (cell.isEmpty()) {
            return false;
        }
        char first = cell.charAt(0);
        if (first == '=' || first == '@') {
            return true;
        }
        return (first == '+' || first == '-') && cell.length() > 1
                && !cell.matches("[+-]\\d+(\\.\\d+)?([eE][+-]?\\d+)?");
    }

    /** What a cell written from {@code text} reads back as: its tabs and line breaks are spaces. */
    public static String readBack(String text) {
        return text.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
