package ca.canada.inspection.pipeline;

import ca.canada.inspection.finder.FastaSearch;
import ca.canada.inspection.finder.Site;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.BlastField;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.SiteOligos;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * The search for primer sites without BLAST (towards 3.0): the program's own finder ({@link SiteFinder}) in place
 * of {@code blastn}, wherever a run searches a FASTA file (contigs, reads, extended reads). It writes the table
 * {@code blastn} wrote ({@link BlastField}), each site aligned from end to end, so that the steps after it judge
 * its sites as they judged BLAST's, but for the Tm: that of the oligo where the finder's alignment puts it
 * ({@link #settings}).
 *
 * <p>Not the default yet: a run uses it when the system property {@code insilicopcr.finder}, or the environment
 * variable {@code INSILICOPCR_FINDER}, is {@code builtin}. The run's log says which search it used.</p>
 */
final class SiteSearch {

    static final String PROPERTY = "insilicopcr.finder";
    static final String VARIABLE = "INSILICOPCR_FINDER";
    static final String BUILTIN = "builtin";
    /** What the run's log and {@code QAlog.txt} say of a run that uses it. */
    static final String LINE = "  Primer sites: the program's own finder, not BLAST (" + PROPERTY + "=" + BUILTIN + ")";

    /** The search of the run going on, or {@code null} for BLAST: set when a run starts, as its Tm threads are. */
    private static volatile SiteSearch active;

    /** For contigs: a probe is looked for between its primers' sites, and nowhere else. */
    private final SiteFinder contigs;
    /** For reads, which can hold a probe without its primers: a probe is also looked up along each read. */
    private final SiteFinder reads;

    private SiteSearch(PrimerPanel primers, AmpliconOptions options) {
        // The sites are judged as the run judges them: placed (settings).
        AmpliconOptions placed = options.withPlacedSites(true);
        List<SiteFinder.Oligo> oligos = SiteOligos.of(primers, placed);
        contigs = new SiteFinder(oligos, SiteOligos.inner(oligos, primers, placed, false));
        reads = new SiteFinder(oligos, SiteOligos.inner(oligos, primers, placed, true));
    }

    /** Whether this run searches with the program's own finder. */
    static boolean wanted() {
        String asked = System.getProperty(PROPERTY, System.getenv(VARIABLE));
        return BUILTIN.equalsIgnoreCase(asked);
    }

    /**
     * The settings of a run as its search needs them: with the program's own finder, each site's Tm is that of the
     * oligo where the finder's alignment puts it ({@link AmpliconOptions#placedSites}); with BLAST, unchanged.
     */
    static PipelineConfig settings(PipelineConfig settings) {
        return wanted() ? settings.withAmpliconOptions(settings.ampliconOptions().withPlacedSites(true)) : settings;
    }

    /**
     * Starts a run's search: the program's own finder for {@code primers} when it is asked for, BLAST otherwise.
     *
     * @return whether the run uses the finder
     */
    static boolean begin(PrimerPanel primers, AmpliconOptions options) {
        active = wanted() ? new SiteSearch(primers, options) : null;
        return active != null;
    }

    /** The finder of the run going on, or {@code null} when it searches with BLAST. */
    static SiteSearch active() {
        return active;
    }

    /**
     * Searches {@code fasta} and writes its sites to {@code out}, as {@code blastn} wrote its hits.
     *
     * @param circles the sequences searched as circles, by ID, each with its length as a circle
     * @param ofReads whether the sequences are reads (baited, merged or extended), not contigs: a read can hold a
     *                probe without its primers, and such reads count (they draw the reads of a product's middle,
     *                and the FASTQ diagnostics count them)
     */
    void search(Path fasta, Map<String, Integer> circles, int threads, Path out, boolean ofReads) {
        SiteFinder finder = ofReads ? reads : contigs;
        List<SiteFinder.Oligo> oligos = finder.oligos();
        try {
            List<FastaSearch.Found> found = FastaSearch.search(fasta, circles, finder, threads);
            Path temp = ca.canada.inspection.util.OutputFiles.partOf(out);
            try (BufferedWriter writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                for (FastaSearch.Found one : found) {
                    writer.write(line(one.sequence(), oligos.get(one.site().oligo()), one.site()));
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

    /** A site as a line of blastn's table ({@link SiteOligos#line}). */
    static String line(String sequence, SiteFinder.Oligo oligo, Site site) {
        return SiteOligos.line(sequence, oligo, site);
    }
}
