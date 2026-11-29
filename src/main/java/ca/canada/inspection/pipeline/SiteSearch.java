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
 * The search for primer sites (3.0): the program's own finder ({@link SiteFinder}) in place of {@code blastn},
 * wherever a run searches a FASTA file (contigs, reads, extended reads). It writes the table {@code blastn} wrote
 * ({@link BlastField}), each site aligned from end to end, so that the steps after it judge its sites as they
 * judged BLAST's, but for the Tm: that of the oligo where the finder's alignment puts it ({@link #settings}).
 *
 * <p>It is the search of a run unless the system property {@code insilicopcr.finder}, or the environment variable
 * {@code INSILICOPCR_FINDER}, is {@code blast}: the run then searches with {@code blastn} and judges its sites as
 * 2.x did, for a comparison. The run's settings say which search it used, in its log, {@code QAlog.txt} and report.</p>
 */
final class SiteSearch {

    static final String PROPERTY = "insilicopcr.finder";
    static final String VARIABLE = "INSILICOPCR_FINDER";
    /** The program's own finder: the default, which the value also names. */
    static final String BUILTIN = "builtin";
    /** BLAST, as 2.x searched. */
    static final String BLAST = "blast";
    /** The run's setting that says which search found its sites, in its log, {@code QAlog.txt} and report. */
    static final String SETTING = "Search for primer sites";
    /** What the setting says of a run that uses the finder. */
    static final String OWN = "the program's own";
    /** What it says of a run that searches with BLAST. */
    static final String WITH_BLAST = "BLAST, its sites judged as in 2.x (" + VARIABLE + "=" + BLAST + ")";

    /**
     * The search of the run going on, or {@code null} for BLAST and when no run is: set when a run starts, as its
     * Tm threads are, and dropped when it ends ({@link #end}).
     */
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

    /**
     * Whether this run searches with the program's own finder: it does, unless BLAST is asked for.
     *
     * @throws PipelineException when the property or the variable names neither search: a mistyped {@code blast}
     *                           would otherwise run the other search without a word
     */
    static boolean wanted() {
        String asked = System.getProperty(PROPERTY, System.getenv(VARIABLE));
        if (asked == null || asked.isBlank() || BUILTIN.equalsIgnoreCase(asked.strip())) {
            return true;
        }
        if (BLAST.equalsIgnoreCase(asked.strip())) {
            return false;
        }
        throw new PipelineException("The search for primer sites is \"" + BUILTIN + "\" (the program's own, the"
                + " default) or \"" + BLAST + "\", not \"" + asked + "\" (" + VARIABLE + ", or -D" + PROPERTY + ")");
    }

    /** The {@link #SETTING} as a line of a log, for a run that uses the finder. */
    static String line() {
        return "  " + SETTING + ": " + OWN;
    }

    /**
     * The settings of a run as its search needs them: with the program's own finder, each site's Tm is that of the
     * oligo where the finder's alignment puts it ({@link AmpliconOptions#placedSites}); with BLAST, unchanged.
     */
    static PipelineConfig settings(PipelineConfig settings) {
        return wanted() ? settings.withAmpliconOptions(settings.ampliconOptions().withPlacedSites(true)) : settings;
    }

    /**
     * Starts a run's search: the program's own finder for {@code primers}, or BLAST when it is asked for.
     *
     * @return whether the run uses the finder
     */
    static boolean begin(PrimerPanel primers, AmpliconOptions options) {
        active = wanted() ? new SiteSearch(primers, options) : null;
        return active != null;
    }

    /** Ends the run's search: no finder is left for what is searched after it. */
    static void end() {
        active = null;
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
