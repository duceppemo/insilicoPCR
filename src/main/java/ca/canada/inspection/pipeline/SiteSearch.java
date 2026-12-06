package ca.canada.inspection.pipeline;

import ca.canada.inspection.finder.FastaSearch;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.SiteOligos;
import ca.canada.inspection.pcr.SiteTable;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The search of a run for primer and probe sites (since 3.0, in place of {@code blastn}): the program's own finder
 * ({@link SiteFinder}), wherever a run searches a FASTA file (contigs, reads, extended reads). It writes the places
 * it proposes as a table ({@link SiteTable}), each oligo aligned from end to end, and the steps after it judge each
 * site by that alignment: its Tm is that of the oligo where the alignment puts it
 * ({@link ca.canada.inspection.pcr.TmGate.Placement}).
 */
final class SiteSearch {

    /** The run's setting that says how its sites were found, in its log, {@code QAlog.txt} and report. */
    static final String SETTING = "Search for primer sites";
    /** What the setting says: there is one search. It names it for a reader used to 2.x's BLAST. */
    static final String OWN = "the program's own";

    /** The search of the run going on, or {@code null} when none is: set when a run starts, dropped when it ends. */
    private static volatile SiteSearch active;

    /** For contigs: a probe is looked for between its primers' sites, and nowhere else. */
    private final SiteFinder contigs;
    /** For reads, which can hold a probe without its primers: a probe is also looked up along each read. */
    private final SiteFinder reads;

    /** What searches in place of the finders, in a test of the steps around the search; {@code null} in a run. */
    private final StandIn standIn;

    /** A search stood in for: it writes to {@code out} the table of what it says {@code fasta} holds. */
    interface StandIn {
        void search(Path fasta, Path out) throws IOException;
    }

    private SiteSearch(StandIn standIn) {
        this.standIn = standIn;
        contigs = null;
        reads = null;
    }

    private SiteSearch(PrimerPanel primers, AmpliconOptions options) {
        standIn = null;
        List<SiteFinder.Oligo> oligos = SiteOligos.of(primers, options);
        contigs = new SiteFinder(oligos, SiteOligos.inner(oligos, primers, options, false));
        // Reads keep the 3' rule as up to 3.0 (no flag line, since 3.1): a read-level product the 3' rule alone
        // refuses is not reported yet, and its primers are looked up by their last bases, as before.
        AmpliconOptions ofReads = options.withoutThreePrimeFlag();
        List<SiteFinder.Oligo> readOligos = ofReads == options ? oligos : SiteOligos.of(primers, ofReads);
        reads = new SiteFinder(readOligos, SiteOligos.inner(readOligos, primers, ofReads, true));
    }

    /** The {@link #SETTING} as a line of a log. */
    static String line() {
        return "  " + SETTING + ": " + OWN;
    }

    /** Starts a run's search, for {@code primers}. */
    static void begin(PrimerPanel primers, AmpliconOptions options) {
        active = new SiteSearch(primers, options);
    }

    /**
     * For the tests of the steps around the search: {@code standIn} writes the table of each file searched, until
     * {@link #end}. No run uses it.
     */
    static void standIn(StandIn standIn) {
        active = new SiteSearch(java.util.Objects.requireNonNull(standIn));
    }

    /** Ends the run's search: no finder is left for what is searched after it. */
    static void end() {
        active = null;
    }

    /** The search of the run going on, or {@code null} when none is. */
    static SiteSearch active() {
        return active;
    }

    /** The search of the run going on. */
    static SiteSearch ofRun() {
        SiteSearch search = active;
        if (search == null) {
            throw new IllegalStateException("No run is going on: its search for primer sites has not begun");
        }
        return search;
    }

    /**
     * Searches {@code fasta} and writes its sites to {@code out} ({@link SiteTable}), in the file's order.
     *
     * @param circles the sequences searched as circles, by ID, each with its length as a circle
     * @param ofReads whether the sequences are reads (baited, merged or extended), not contigs: a read can hold a
     *                probe without its primers, and such reads count (they draw the reads of a product's middle,
     *                and the FASTQ diagnostics count them)
     */
    void search(Path fasta, Map<String, Integer> circles, int threads, Path out, boolean ofReads) {
        if (standIn != null) {
            try {
                standIn.search(fasta, out);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return;
        }
        SiteFinder finder = ofReads ? reads : contigs;
        List<SiteFinder.Oligo> oligos = finder.oligos();
        try {
            List<FastaSearch.Found> found = FastaSearch.search(fasta, circles, finder, threads);
            Path temp = ca.canada.inspection.util.OutputFiles.partOf(out);
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (FastaSearch.Found one : found) {
                    writer.write(SiteTable.line(one.sequence(), oligos.get(one.site().oligo()), one.site()));
                    writer.write('\n');
                }
            } catch (IOException | RuntimeException e) {
                Files.deleteIfExists(temp);
                throw e;
            }
            ca.canada.inspection.util.OutputFiles.moveOver(temp, out);
        } catch (IOException e) {
            throw new PipelineException("Could not search " + fasta + " for the primers, or write their sites to "
                    + out + ": " + OpenElsewhere.describe(e), e);
        }
    }
}
