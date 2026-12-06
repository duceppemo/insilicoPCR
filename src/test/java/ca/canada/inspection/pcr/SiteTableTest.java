package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.Candidate;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Site;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The table of sites: its columns, a line written and read back, and the loop that judges a table's sites. */
class SiteTableTest {

    /** Options with the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static AmpliconOptions.Builder flagging() {
        return AmpliconOptions.builder().threePrimeFlagPenalty(3);
    }

    private static final String PRIMER = "TTTCCTCATGCAATTCAAAACC";
    private static final PrimerPanel PRIMERS = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "toxA-F", PRIMER));
    /** The 3' rule as up to 3.0 (no flag line): a site whose 3' end does not pair is refused. */
    private static final AmpliconOptions OPTIONS = AmpliconOptions.builder().threePrimeFlagPenalty(0).build();

    @TempDir
    Path directory;

    private static String line(String sequence, String template) {
        return String.join("\t", sequence, "assay-F", "20", "0", "0", "0", "57", "20", "20", "101", "120", template,
                "1", "20", PRIMER_20);
    }

    @Test
    void theColumnsAreTheOnesBlastnWasAskedForUpTo2x() {
        // What a script written for 2.x reads: the header is unchanged.
        assertEquals("qseqid\tsseqid\tpositive\tmismatch\tgaps\tevalue\tbitscore\tslen\tlength\tqstart\tqend\tqseq"
                + "\tsstart\tsend\tsseq", SiteTable.HEADER);
    }

    @Test
    void aPlaceTheFinderProposesIsWrittenAsALineAndReadBackAsItsSite() {
        SiteFinder.Oligo oligo = new SiteFinder.Oligo("toxA-F", PRIMER, true, 1);
        String reverse = "GGTTTTGAATTGCATGAGGAAA";

        Candidate onPlus = new Candidate(0, true, 101, 122, 1, 22, PRIMER, PRIMER, 22, 0, 0, 63);
        Site plus = SiteTable.parse(SiteTable.line("contig_1", oligo, onPlus), PRIMERS).orElseThrow();
        assertEquals(SiteTable.site("contig_1", oligo, onPlus, PRIMERS), plus);
        assertEquals("contig_1", plus.sequenceId());
        assertEquals("toxA-F", plus.oligoId());
        assertEquals(PRIMER, plus.oligo());
        assertTrue(plus.plus());
        assertEquals(101, plus.start());
        assertEquals(122, plus.end());
        assertEquals(0, plus.fivePrimeUncovered() + plus.threePrimeUncovered());
        assertEquals(0, plus.threePrimePenalty(5));
        assertEquals(101, plus.fivePrimeTerminus());

        // The minus strand: the oligo numbered backwards in the table, the alignment as the sequence reads.
        Candidate onMinus = new Candidate(0, false, 101, 122, 1, 22, reverse, reverse, 22, 0, 0, 63);
        String written = SiteTable.line("contig_1", oligo, onMinus);
        assertEquals("contig_1\ttoxA-F\t22\t0\t0\t0\t63\t22\t22\t101\t122\t" + reverse + "\t22\t1\t" + reverse, written);
        Site minus = SiteTable.parse(written, PRIMERS).orElseThrow();
        assertEquals(SiteTable.site("contig_1", oligo, onMinus, PRIMERS), minus);
        assertFalse(minus.plus());
        assertEquals(1, minus.oligoFrom());
        assertEquals(22, minus.oligoTo());
        assertEquals(122, minus.fivePrimeTerminus());
        assertEquals(0, minus.threePrimePenalty(5));

        // A mismatch on the 3' base is in the alignment, and the 3' rule counts it there: 3, and 1 for a C.
        String ended = PRIMER.substring(0, 21) + "A";
        Site mismatched = SiteTable.parse(SiteTable.line("contig_1", oligo, new Candidate(0, true, 101, 122, 1, 22,
                ended, PRIMER, 21, 1, 0, 60)), PRIMERS).orElseThrow();
        assertEquals(1, mismatched.mismatches());
        assertEquals(4, mismatched.threePrimePenalty(5));

        // A site cut by the sequence's start: its first 4 bases are not in the alignment.
        Site cut = SiteTable.parse(SiteTable.line("contig_1", oligo, new Candidate(0, true, 1, 18, 5, 22,
                PRIMER.substring(4), PRIMER.substring(4), 18, 0, 0, 51)), PRIMERS).orElseThrow();
        assertEquals(4, cut.fivePrimeUncovered());
        assertEquals(-3, cut.fivePrimeTerminus());
    }

    @Test
    void aLineThatIsNotASiteIsPassedOver() {
        assertTrue(SiteTable.parse("contig1\tassay-F\t20", PRIMERS).isEmpty(), "too few columns");
        assertTrue(SiteTable.parse(line("contig1", PRIMER_20).replace("\t101\t", "\tx\t"), PRIMERS).isEmpty(),
                "a position that is not a number");
        assertTrue(SiteTable.parse(line("contig1", PRIMER_20.substring(1)), PRIMERS).isEmpty(),
                "rows of two lengths");
    }

    @Test
    void anOligoThePrimerFileDoesNotHoldIsAnError() {
        // Skipped, every site of the oligo would be lost without a word.
        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> SiteTable.parse(line("contig1", PRIMER_20).replace("assay-F", "Caf##-F"), PRIMERS));
        assertTrue(error.getMessage().contains("Caf##-F"), error.getMessage());
    }

    @Test
    void theSitesTheRulesAcceptAreTakenAndTheirLinesGivenInTheTablesOrder() throws IOException {
        String ended = PRIMER_20.substring(0, 19) + "A"; // its 3' end mismatched: rejected
        String table = SiteTable.HEADER + "\n" + line("contig1", PRIMER_20) + "\n" + line("contig2", ended) + "\n\n"
                + line("contig3", PRIMER_20) + "\n";
        Hits hits = new Hits();
        List<String> kept = new ArrayList<>();

        SiteTable.read(new BufferedReader(new StringReader(table)), hits, PRIMERS, OPTIONS, kept::add, false);

        assertEquals(List.of(line("contig1", PRIMER_20), line("contig3", PRIMER_20)), kept);
        List<Site> accepted = hits.byOligo().get("assay-F");
        assertEquals(List.of("contig1", "contig3"), accepted.stream().map(Site::sequenceId).toList());

        // A flagged site whose Tm fails fails the 3' rule too: its near miss says so, with its Tm (since 3.1).
        Hits low = new Hits();
        SiteTable.read(new BufferedReader(new StringReader(SiteTable.HEADER + "\n" + line("contig2", ended) + "\n")),
                low, PRIMERS, flagging().tmGate(TmGate.at(99)).build(), line -> { }, false);
        ca.canada.inspection.model.NearMiss miss = low.nearMisses().get("assay-F");
        org.junit.jupiter.api.Assertions.assertTrue(miss.failsThreePrimeRule() && Double.isFinite(miss.tm()),
                miss.toString());
        assertEquals(java.util.Map.of(), low.nearestToAccepted(), "no site passing the 3' rule");

        // The flag line (3, the default of 3.1.0) keeps the site whose last base alone does not pair (an A/T
        // mismatch on the terminal base, 3), in the table's order.
        Hits flagged = new Hits();
        List<String> keptFlagged = new ArrayList<>();
        SiteTable.read(new BufferedReader(new StringReader(table)), flagged, PRIMERS, flagging().build(),
                keptFlagged::add, false);
        assertEquals(List.of(line("contig1", PRIMER_20), line("contig2", ended), line("contig3", PRIMER_20)),
                keptFlagged);
        assertEquals(OPTIONS.tmGate().perfectTm(PRIMER_20), accepted.getFirst().tm(), 1e-9);
        // The rejected one is what the run says of the oligo, had it no accepted site.
        assertEquals("contig2", hits.nearMisses().get("assay-F").site().sequenceId());
        assertTrue(hits.nearMisses().get("assay-F").failsThreePrimeRule());
    }

    @Test
    void aPrimerCutByAContigsEndIsKeptApartForAnAssemblyOnly() throws IOException {
        // The primer's first 14 bases are the last 14 of a contig of 114: its 3' end runs off the end.
        String onContig = PRIMER_20.substring(0, 14);
        String table = String.join("\t", "contig1", "assay-F", "14", "0", "0", "0", "39", "20", "14", "101", "114",
                onContig, "1", "14", onContig) + "\n";
        Hits contigs = new Hits();
        contigs.describeAll(Map.of("contig1", ""), Map.of("contig1", 114));
        SiteTable.read(new BufferedReader(new StringReader(table)), contigs, PRIMERS, OPTIONS, line -> {
        }, true);
        assertTrue(contigs.byOligo().isEmpty());
        assertEquals(1, contigs.cutByEnd(List.of("assay-F")).size());

        // Not on a circle, which has no end; and not for reads, each of which ends somewhere.
        Hits circle = new Hits();
        circle.describeAll(Map.of("contig1", ""), Map.of("contig1", 114));
        circle.circular("contig1", 114);
        SiteTable.read(new BufferedReader(new StringReader(table)), circle, PRIMERS, OPTIONS, line -> {
        }, true);
        assertTrue(circle.cutByEnd(List.of("assay-F")).isEmpty());
        Hits reads = new Hits();
        reads.describeAll(Map.of("contig1", ""), Map.of("contig1", 114));
        SiteTable.read(new BufferedReader(new StringReader(table)), reads, PRIMERS, OPTIONS, line -> {
        }, false);
        assertTrue(reads.cutByEnd(List.of("assay-F")).isEmpty());
    }

    @Test
    void theRejectedSitesOfAProbeAreKeptForAProductWithoutIt() throws IOException {
        // A probe's site with four mismatches melts too low: rejected. It is kept, for a product without an
        // accepted site of its probe: of a contig, and of a read or an extended read too (their rows gave no site
        // of the probe).
        PrimerPanel panel = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-P", PRIMER_20));
        String low = "ACGTTCGTAGGTACCTACTT";
        String table = line("contig1", low).replace("assay-F", "assay-P") + "\n" + line("contig1", low) + "\n";
        Hits contigs = new Hits();
        SiteTable.read(new BufferedReader(new StringReader(table)), contigs, panel, OPTIONS, line -> {
        }, true);
        assertTrue(contigs.byOligo().isEmpty());
        // The probe's, with its Tm; not a primer's.
        assertEquals(java.util.Set.of("assay-P"), contigs.rejectedProbes().keySet());
        Site kept = contigs.rejectedProbes().get("assay-P").getFirst();
        assertEquals(contigs.nearMisses().get("assay-P").tm(), kept.tm(), 0);
        assertTrue(kept.tm() < OPTIONS.tmGate().minimumTm("assay-P"), String.valueOf(kept.tm()));
        assertEquals(contigs.rejectedProbes(), contigs.filtered(site -> true).rejectedProbes());
        Hits reads = new Hits();
        SiteTable.read(new BufferedReader(new StringReader(table)), reads, panel, OPTIONS, line -> {
        }, false);
        assertEquals(contigs.rejectedProbes(), reads.rejectedProbes());
    }

    @Test
    void aTableIsReadFromItsFile() throws IOException {
        Path file = Files.writeString(directory.resolve("sampleA.tsv"), SiteTable.HEADER + "\n"
                + line("contig1", PRIMER_20) + "\n");
        Hits hits = new Hits();
        SiteTable.read(file, hits, PRIMERS, OPTIONS);
        assertEquals(1, hits.byOligo().get("assay-F").size());
    }

    @Test
    void anIdWithAByteThatIsNotUtf8IsReadAsTheFastaIs() throws IOException {
        // The ID's Latin-1 é is copied to the table; read strictly as UTF-8, the run stopped for every sample.
        Path file = directory.resolve("sampleA.tsv");
        Files.write(file, (SiteTable.HEADER + "\n" + line("Québec_c1", PRIMER_20) + "\n")
                .getBytes(java.nio.charset.StandardCharsets.ISO_8859_1));
        Hits hits = new Hits();
        SiteTable.read(file, hits, PRIMERS, OPTIONS);
        // As SequenceFileUtils.openMaybeGzip reads the same header in the FASTA.
        assertEquals("Qu�bec_c1", hits.byOligo().get("assay-F").getFirst().sequenceId());
    }

    @Test
    void aMissingTableFailsLoudly() {
        assertThrows(java.io.UncheckedIOException.class,
                () -> SiteTable.read(directory.resolve("ghost.tsv"), new Hits(), PRIMERS, OPTIONS));
    }

    @Test
    void theThreadsForSiteTmsAreNotNegative() {
        assertThrows(IllegalArgumentException.class, () -> SiteTable.tmThreads(-1));
    }
}
