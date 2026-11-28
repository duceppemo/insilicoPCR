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

    private final SiteFinder finder;

    private SiteSearch(SiteFinder finder) {
        this.finder = finder;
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
        active = wanted() ? new SiteSearch(new SiteFinder(SiteOligos.of(primers, options))) : null;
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
     */
    void search(Path fasta, Map<String, Integer> circles, int threads, Path out) {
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

    /** A site as a line of blastn's table: the sequence is the query, the oligo the subject. */
    static String line(String sequence, SiteFinder.Oligo oligo, Site site) {
        String[] fields = new String[BlastField.values().length];
        fields[BlastField.QSEQID.ordinal()] = sequence;
        fields[BlastField.SSEQID.ordinal()] = oligo.id();
        fields[BlastField.POSITIVE.ordinal()] = String.valueOf(site.matches());
        fields[BlastField.MISMATCH.ordinal()] = String.valueOf(site.mismatches());
        fields[BlastField.GAPS.ordinal()] = String.valueOf(site.gaps());
        // BLAST's statistics have no meaning here: the score that proposed the site stands for BLAST's.
        fields[BlastField.EVALUE.ordinal()] = "0";
        fields[BlastField.BITSCORE.ordinal()] = String.valueOf(site.score());
        fields[BlastField.SLEN.ordinal()] = String.valueOf(oligo.sequence().length());
        fields[BlastField.LENGTH.ordinal()] = String.valueOf(site.templateAligned().length());
        fields[BlastField.QSTART.ordinal()] = String.valueOf(site.start());
        fields[BlastField.QEND.ordinal()] = String.valueOf(site.end());
        fields[BlastField.QSEQ.ordinal()] = site.templateAligned();
        // On the minus strand BLAST numbers the subject backwards: from the oligo's 3' end to its 5' end.
        fields[BlastField.SSTART.ordinal()] = String.valueOf(site.plus() ? site.oligoFrom() : site.oligoTo());
        fields[BlastField.SEND.ordinal()] = String.valueOf(site.plus() ? site.oligoTo() : site.oligoFrom());
        fields[BlastField.SSEQ.ordinal()] = site.oligoAligned();
        return String.join("\t", fields);
    }
}
