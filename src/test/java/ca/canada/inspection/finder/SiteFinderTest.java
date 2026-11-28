package ca.canada.inspection.finder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteFinderTest {

    /** A primer whose last five bases come once in it, and no base four times in a row. */
    private static final String PRIMER = "GATTCAGGCTTACCGTGACATC";
    private static final String LEFT = "TTGGAACCTTGGAACCAAGGTTCCAACC";
    private static final String RIGHT = "AACCGGTTAACCGGTTAAGGCCTTAAGG";

    @Test
    void aPerfectSiteIsFoundOnEitherStrandWithItsPlaceAndItsBases() {
        Site plus = only(sites(anchored(PRIMER), LEFT + PRIMER + RIGHT, false));
        assertTrue(plus.plus());
        assertEquals(LEFT.length() + 1, plus.start());
        assertEquals(LEFT.length() + PRIMER.length(), plus.end());
        assertEquals(1, plus.oligoFrom());
        assertEquals(PRIMER.length(), plus.oligoTo());
        assertEquals(PRIMER, plus.templateAligned());
        assertEquals(PRIMER, plus.oligoAligned());
        assertEquals(PRIMER.length(), plus.matches());
        assertEquals(0, plus.mismatches() + plus.gaps());
        assertEquals(SiteFinder.STACK * (PRIMER.length() - 1), plus.score());

        // On the minus strand the sequence holds the primer's reverse complement, and the alignment reads as the
        // sequence does.
        String reverse = reverseComplement(PRIMER);
        Site minus = only(sites(anchored(PRIMER), LEFT + reverse + RIGHT, false));
        assertEquals(false, minus.plus());
        assertEquals(LEFT.length() + 1, minus.start());
        assertEquals(LEFT.length() + PRIMER.length(), minus.end());
        assertEquals(reverse, minus.templateAligned());
        assertEquals(reverse, minus.oligoAligned());
    }

    @Test
    void mismatchesStayMismatchesWhereverTheyAre() {
        // At the 5' end, where a local alignment would stop short of them: the site is the oligo's whole length.
        String site = "CCGTCAGGCTTACCGAGACATC"; // bases 1, 2, 3 and 16
        Site found = only(sites(anchored(PRIMER), LEFT + site + RIGHT, false));
        assertEquals(LEFT.length() + 1, found.start());
        assertEquals(site, found.templateAligned());
        assertEquals(PRIMER, found.oligoAligned());
        assertEquals(4, found.mismatches());
        assertEquals(0, found.gaps());
    }

    @Test
    void anIndelIsPlacedAndTheSiteIsAsLongAsTheTemplateUnderTheOligo() {
        // The template lacks the primer's 10th base.
        String deleted = PRIMER.substring(0, 9) + PRIMER.substring(10);
        Site deletion = only(sites(anchored(PRIMER), LEFT + deleted + RIGHT, false));
        assertEquals(LEFT.length() + 1, deletion.start());
        assertEquals(LEFT.length() + PRIMER.length() - 1, deletion.end());
        assertEquals(PRIMER.substring(0, 9) + "-" + PRIMER.substring(10), deletion.templateAligned());
        assertEquals(PRIMER, deletion.oligoAligned());
        assertEquals(1, deletion.gaps());
        assertEquals(0, deletion.mismatches());

        // The template has a base more, after the primer's 8th.
        String inserted = PRIMER.substring(0, 8) + "A" + PRIMER.substring(8);
        Site insertion = only(sites(anchored(PRIMER), LEFT + inserted + RIGHT, false));
        assertEquals(LEFT.length() + 1, insertion.start());
        assertEquals(LEFT.length() + PRIMER.length() + 1, insertion.end());
        assertEquals(inserted, insertion.templateAligned());
        assertEquals(PRIMER.substring(0, 8) + "-" + PRIMER.substring(8), insertion.oligoAligned());

        // In a run of one base, at its 5' side: as far from the 3' end as the bases allow.
        String primer = "GATTCAGGAAAACCGTGACATC";
        String shorter = "GATTCAGGAAACCGTGACATC";
        Site run = only(sites(anchored(primer), LEFT + shorter + RIGHT, false));
        assertEquals("GATTCAGG-AAACCGTGACATC", run.templateAligned());
    }

    @Test
    void anAnchoredOligoIsFoundByItsLastBasesWhateverItsOtherMismatches() {
        // No five bases in a row left but the last five: nothing a word search of 7 bases, as BLAST's, can find.
        StringBuilder site = new StringBuilder(PRIMER);
        for (int at = 0; at < PRIMER.length() - SiteFinder.ANCHOR; at += 4) {
            site.setCharAt(at, PRIMER.charAt(at) == 'A' ? 'C' : 'A');
        }
        List<Site> found = sites(new SiteFinder.Oligo("p-F", PRIMER, true, 1), LEFT + site + RIGHT, false);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.end() == LEFT.length() + PRIMER.length()
                && one.templateAligned().equals(site.toString())), found.toString());
    }

    @Test
    void aSiteWhoseLastBasesDoNotPairIsStillProposedForTheReasonItFails() {
        // The 3' base differs: the anchor does not find it, a word of the rest does.
        String site = PRIMER.substring(0, PRIMER.length() - 1) + "A";
        Site found = only(sites(anchored(PRIMER), LEFT + site + RIGHT, false));
        assertEquals(site, found.templateAligned());
        assertEquals(1, found.mismatches());
        assertEquals(PRIMER.length(), found.oligoTo());
    }

    @Test
    void anOligoThatIsNotAnchoredIsFoundByAnyFourBasesOfIt() {
        // A probe: every fifth base differs, the last one too.
        StringBuilder site = new StringBuilder(PRIMER);
        for (int at = 1; at < PRIMER.length(); at += 5) {
            site.setCharAt(at, PRIMER.charAt(at) == 'A' ? 'C' : 'A');
        }
        List<Site> found = sites(new SiteFinder.Oligo("p-P", PRIMER, false, 1), LEFT + site + RIGHT, false);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.templateAligned().equals(site.toString())),
                found.toString());
    }

    @Test
    void aSiteCutByTheEndOfALinearSequenceKeepsTheBasesThatAreOnIt() {
        // The primer's first 4 bases lie before the sequence's start.
        Site five = only(sites(anchored(PRIMER), PRIMER.substring(4) + RIGHT, false));
        assertEquals(1, five.start());
        assertEquals(PRIMER.length() - 4, five.end());
        assertEquals(5, five.oligoFrom());
        assertEquals(PRIMER.length(), five.oligoTo());
        assertEquals(PRIMER.substring(4), five.templateAligned());

        // Its last 6 bases lie past the sequence's end: no anchor there, a word of the rest finds it.
        String sequence = LEFT + PRIMER.substring(0, PRIMER.length() - 6);
        Site three = only(sites(anchored(PRIMER), sequence, false));
        assertEquals(sequence.length(), three.end());
        assertEquals(1, three.oligoFrom());
        assertEquals(PRIMER.length() - 6, three.oligoTo());
    }

    @Test
    void aSiteAcrossTheOriginOfACircleIsOneSiteThatRunsPastItsEnd() {
        // The circle starts 8 bases into the primer.
        String circle = PRIMER.substring(8) + RIGHT + LEFT + PRIMER.substring(0, 8);
        Site found = only(sites(anchored(PRIMER), circle, true));
        assertEquals(circle.length() - 7, found.start());
        assertEquals(circle.length() + PRIMER.length() - 8, found.end());
        assertEquals(PRIMER, found.templateAligned());
        // As a linear sequence it is two sites cut by the ends, each too short to be proposed but as a near miss.
        assertEquals(List.of(), sites(anchored(PRIMER), circle, false).stream()
                .filter(one -> one.templateAligned().equals(PRIMER)).toList());
    }

    @Test
    void aBaseThatIsNotOneOfTheFourPairsWithNothing() {
        String site = PRIMER.substring(0, 6) + "N" + PRIMER.substring(7);
        Site found = only(sites(anchored(PRIMER), (LEFT + site + RIGHT).toLowerCase(java.util.Locale.ROOT), false));
        assertEquals(site, found.templateAligned());
        assertEquals(1, found.mismatches());
    }

    @Test
    void theBestSitesBelowTheScoreAreKeptAsNearMisses() {
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, 1000)));
        SiteFinder.Scan scan = finder.scan();
        Random random = new Random(3);
        StringBuilder sequence = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            sequence.append("ACGT".charAt(random.nextInt(4)));
        }
        sequence.replace(5_000, 5_000 + PRIMER.length(), PRIMER);
        List<Site> proposed = new ArrayList<>();
        byte[] codes = codes(sequence.toString());
        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed::add);

        assertEquals(List.of(), proposed, "no site scores 1000");
        List<SiteFinder.NearMiss> near = scan.nearMisses();
        assertEquals(SiteFinder.NEAR_MISSES, near.size());
        assertTrue(near.stream().anyMatch(miss -> miss.site().templateAligned().equals(PRIMER)));
    }

    @Test
    void aSequenceSearchedInChunksGivesTheSitesOfTheWholeOnce() {
        Random random = new Random(11);
        StringBuilder sequence = new StringBuilder();
        for (int i = 0; i < 30_000; i++) {
            sequence.append("ACGT".charAt(random.nextInt(4)));
        }
        // A site across a chunk's edge.
        sequence.replace(9_990, 9_990 + PRIMER.length(), PRIMER);
        SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, 1),
                new SiteFinder.Oligo("p-P", "ACGGTTCAGGTCAAGTCCAT", false, 1)));
        byte[] codes = codes(sequence.toString());
        List<Site> whole = new ArrayList<>();
        finder.scan().scan(codes, codes.length, false, 0, 0, codes.length, whole::add);
        List<Site> chunks = new ArrayList<>();
        SiteFinder.Scan scan = finder.scan();
        for (int from = 0; from < codes.length; from += 10_000) {
            scan.scan(codes, codes.length, false, 0, from, Math.min(codes.length, from + 10_000), chunks::add);
        }
        whole.sort(SiteFinder.ORDER);
        chunks.sort(SiteFinder.ORDER);
        assertEquals(whole, chunks);
        assertTrue(whole.stream().anyMatch(site -> site.templateAligned().equals(PRIMER)));
    }

    private static SiteFinder.Oligo anchored(String primer) {
        // A score no chance alignment of these short sequences reaches, and every site of the tests does.
        return new SiteFinder.Oligo("p-F", primer, true, SiteFinder.STACK * 6);
    }

    /** The sites proposed and the near misses, each once. */
    static List<Site> sites(SiteFinder.Oligo oligo, String sequence, boolean circular) {
        SiteFinder finder = new SiteFinder(List.of(oligo));
        SiteFinder.Scan scan = finder.scan();
        List<Site> found = new ArrayList<>();
        byte[] codes = codes(sequence);
        scan.scan(codes, codes.length, circular, 0, 0, codes.length, found::add);
        return FastaSearch.distinct(found, new int[]{oligo.sequence().length()}, circular ? codes.length : 0);
    }

    private static Site only(List<Site> sites) {
        assertEquals(1, sites.size(), sites.toString());
        return sites.getFirst();
    }

    static byte[] codes(String sequence) {
        byte[] codes = new byte[sequence.length()];
        for (int i = 0; i < codes.length; i++) {
            codes[i] = (byte) SiteFinder.code(sequence.charAt(i));
        }
        return codes;
    }

    static String reverseComplement(String sequence) {
        StringBuilder reverse = new StringBuilder();
        for (int i = sequence.length() - 1; i >= 0; i--) {
            reverse.append("TGCA".charAt("ACGT".indexOf(sequence.charAt(i))));
        }
        return reverse.toString();
    }
}
