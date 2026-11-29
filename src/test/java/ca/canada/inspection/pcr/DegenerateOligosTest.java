package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.FastaSearch;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.model.Site;
import ca.canada.inspection.util.Iupac;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A degenerate oligo is one oligo of the primer file: each sequence it stands for is searched and judged as an
 * oligo of its own, and the sites found are the oligo's, each read as the sequence found there.
 */
class DegenerateOligosTest {

    private static final String CODES = "RYSWKMBDHVN";

    @TempDir
    Path directory;

    private static String random(Random random, int length) {
        StringBuilder bases = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            bases.append("ACGT".charAt(random.nextInt(4)));
        }
        return bases.toString();
    }

    /** {@code sequence} with a few degenerate bases, any of them standing for the base it replaces. */
    private static String degenerate(Random random, String sequence, int most) {
        char[] written = sequence.toCharArray();
        for (int changes = 1 + random.nextInt(4); changes > 0; changes--) {
            int at = random.nextInt(written.length);
            char code = CODES.charAt(random.nextInt(CODES.length()));
            char before = written[at];
            if (Iupac.bases(code).indexOf(before) < 0) {
                continue;
            }
            written[at] = code;
            if (Iupac.sequences(new String(written)) > most) {
                written[at] = before;
            }
        }
        return new String(written);
    }

    /** A site of {@code sequence}: itself, or changed by substitutions or a base more or less. */
    private static String changed(Random random, String sequence) {
        StringBuilder site = new StringBuilder(sequence);
        int changes = random.nextInt(4);
        for (int c = 0; c < changes; c++) {
            int at = random.nextInt(site.length());
            switch (random.nextInt(8)) {
                case 0 -> site.deleteCharAt(at);
                case 1 -> site.insert(at, "ACGT".charAt(random.nextInt(4)));
                default -> site.setCharAt(at, "ACGT".charAt(random.nextInt(4)));
            }
        }
        return site.toString();
    }

    /** The accepted sites of {@code panel} in {@code fasta}, as a run finds and judges them. */
    private static List<Site> accepted(Path fasta, PrimerPanel panel, AmpliconOptions options, boolean reads)
            throws IOException {
        List<SiteFinder.Oligo> oligos = SiteOligos.of(panel, options);
        SiteFinder finder = new SiteFinder(oligos, SiteOligos.inner(oligos, panel, options, reads));
        List<Site> sites = new ArrayList<>();
        for (FastaSearch.Found found : FastaSearch.search(fasta, Map.of(), finder, 4)) {
            SiteFinder.Oligo oligo = oligos.get(found.site().oligo());
            // By the line of the table, as a run reads it back.
            Site site = SiteTable.parse(SiteTable.line(found.sequence(), oligo, found.site()), panel).orElseThrow();
            assertEquals(SiteTable.site(found.sequence(), oligo, found.site(), panel), site);
            SiteRules.accepted(site, options).ifPresent(sites::add);
        }
        return sites;
    }

    private void sameSitesAsItsSequences(long seed, AmpliconOptions options, boolean reads) throws IOException {
        Random random = new Random(seed);
        Map<String, String> writtenOligos = new LinkedHashMap<>();
        StringBuilder fasta = new StringBuilder();
        int sequences = 0;
        for (int assay = 0; assay < 30; assay++) {
            String forwardWritten = degenerate(random, random(random, 18 + random.nextInt(8)), 64);
            String reverseWritten = degenerate(random, random(random, 18 + random.nextInt(8)), 64);
            String probeWritten = degenerate(random, random(random, 20 + random.nextInt(8)), 64);
            writtenOligos.put("a" + assay + "-F", forwardWritten);
            writtenOligos.put("a" + assay + "-R", reverseWritten);
            writtenOligos.put("a" + assay + "-P", probeWritten);
            // Products of sequences the oligos stand for, their sites changed or not.
            for (int copy = 0; copy < 6; copy++) {
                List<String> ofForward = Iupac.expand(forwardWritten);
                List<String> ofReverse = Iupac.expand(reverseWritten);
                List<String> ofProbe = Iupac.expand(probeWritten);
                String product = changed(random, ofForward.get(random.nextInt(ofForward.size())))
                        + random(random, 30)
                        + changed(random, ofProbe.get(random.nextInt(ofProbe.size())))
                        + random(random, 30)
                        + Dna.reverseComplement(changed(random, ofReverse.get(random.nextInt(ofReverse.size()))));
                String contig = random(random, 60) + (copy % 2 == 0 ? product : Dna.reverseComplement(product))
                        + random(random, 60);
                fasta.append(">c").append(sequences++).append('\n').append(contig).append('\n');
            }
        }
        Path file = Files.writeString(directory.resolve("contigs_" + seed + ".fasta"), fasta);

        // The file's oligos as written; and each sequence they stand for as a primer of its own, as a user could
        // write them (toxA-F_0, toxA-F_1: several primers of one role), which is how 2.x searched them.
        PrimerPanel written = PrimerPanel.of(writtenOligos);
        PrimerPanel each = PrimerPanel.of(written.expanded());
        assertTrue(written.degenerate().size() > 30, "degenerate oligos: " + written.degenerate().size());
        List<Site> asWritten = accepted(file, written, options, reads);
        List<Site> asEach = accepted(file, each, options, reads);

        // The same sites, each that of its oligo as the file names it, read as the sequence found there.
        assertTrue(asEach.size() > 200, "sites: " + asEach.size());
        assertEquals(asEach.size(), asWritten.size());
        for (int i = 0; i < asEach.size(); i++) {
            Site one = asWritten.get(i);
            Site own = asEach.get(i);
            String id = each.sequence(own.oligoId()).equals(writtenOligos.get(own.oligoId())) ? own.oligoId()
                    : own.oligoId().substring(0, own.oligoId().lastIndexOf('_'));
            assertEquals(id, one.oligoId());
            assertTrue(writtenOligos.containsKey(one.oligoId()));
            assertEquals(own.oligo(), one.oligo());
            assertTrue(Iupac.expand(writtenOligos.get(one.oligoId())).contains(one.oligo()));
            assertEquals(own.tm(), one.tm(), 0);
            assertEquals(own.sequenceId() + " " + own.start() + " " + own.end() + " " + own.plus()
                            + " " + own.templateAligned() + " " + own.oligoAligned(),
                    one.sequenceId() + " " + one.start() + " " + one.end() + " " + one.plus()
                            + " " + one.templateAligned() + " " + one.oligoAligned());
        }
    }

    @Test
    void aDegenerateOligoHasTheSitesOfTheSequencesItStandsForUnderItsOwnName() throws IOException {
        sameSitesAsItsSequences(1, AmpliconOptions.defaults(), false);
    }

    @Test
    void soItHasAlongReadsWhereAProbeIsLookedForWithoutItsPrimers() throws IOException {
        sameSitesAsItsSequences(2, AmpliconOptions.defaults(), true);
    }

    @Test
    void aSequenceOfADegenerateOligoIsSearchedUnderANameOfItsOwn() {
        Map<String, String> oligos = new LinkedHashMap<>();
        oligos.put("toxA-F", "ACGTTGCARGGATCCTAYGA"); // R: A or G; Y: T or C
        oligos.put("toxA-R", "TTGACCGGTAACGTTCAGGA");
        PrimerPanel panel = PrimerPanel.of(oligos);

        assertEquals(Map.of("toxA-F", 4L), panel.degenerate());
        assertEquals(List.of("toxA-F_0", "toxA-F_1", "toxA-F_2", "toxA-F_3", "toxA-R"),
                List.copyOf(panel.expanded().keySet()));
        assertEquals(new PrimerPanel.Searched("toxA-F", "ACGTTGCAGGGATCCTATGA"), panel.searched("toxA-F_2"));
        assertEquals(new PrimerPanel.Searched("toxA-R", "TTGACCGGTAACGTTCAGGA"), panel.searched("toxA-R"));
        // The oligo itself is not searched for: its sequences are.
        assertEquals(null, panel.searched("toxA-F"));
        assertEquals(List.of("toxA-F"), panel.assays().get("toxA").forward());

        // The finder looks for each sequence, as an oligo of the assay with the Tm its oligo needs.
        List<SiteFinder.Oligo> searched = SiteOligos.of(panel, AmpliconOptions.defaults());
        assertEquals(List.of("toxA-F_0", "toxA-F_1", "toxA-F_2", "toxA-F_3", "toxA-R"),
                searched.stream().map(SiteFinder.Oligo::id).toList());
        assertEquals(1, searched.stream().map(SiteFinder.Oligo::group).distinct().count());

        // A line of the table names the sequence found; its site is the oligo's, read as that sequence.
        String site = "ACGTTGCAGGGATCCTATGA";
        Site found = SiteTable.parse(String.join("\t", "c1", "toxA-F_2", "20", "0", "0", "0", "57", "20", "20", "101",
                "120", site, "1", "20", site), panel).orElseThrow();
        assertEquals("toxA-F", found.oligoId());
        assertEquals(site, found.oligo());
        assertEquals(TmGate.DEFAULT.perfectTm(site), SiteRules.accepted(found, AmpliconOptions.defaults())
                .orElseThrow().tm(), 1e-9);
    }

    @Test
    void aDegenerateOligosTmOnAPerfectMatchIsARange() {
        TmGate gate = TmGate.DEFAULT;
        String written = "ACGTTGCARGGATCCTAYGA";
        double[] range = gate.perfectRange(written);
        double lowest = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        for (String sequence : Iupac.expand(written)) {
            lowest = Math.min(lowest, gate.perfectTm(sequence));
            highest = Math.max(highest, gate.perfectTm(sequence));
        }
        assertEquals(lowest, range[0], 0);
        assertEquals(highest, range[1], 0);
        assertTrue(range[1] > range[0] + 1, range[0] + " to " + range[1]);
        // What "unlikely to anneal anywhere" goes by: the best of its sequences.
        assertEquals(highest, gate.perfectTm(written), 0);
        // Kept: the same range again, and that of an oligo of A, C, G and T is its Tm twice.
        assertEquals(range[0], gate.perfectRange(written)[0], 0);
        assertEquals(gate.perfectTm("ACGTTGCAGGGATCCTATGA"), gate.perfectRange("ACGTTGCAGGGATCCTATGA")[0], 0);
    }
}
