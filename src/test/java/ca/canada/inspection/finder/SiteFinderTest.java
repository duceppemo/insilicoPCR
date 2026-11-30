package ca.canada.inspection.finder;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteFinderTest {

    /** A primer whose last five bases come once in it, and no base four times in a row. */
    private static final String PRIMER = "GATTCAGGCTTACCGTGACATC";
    private static final String LEFT = "TTGGAACCTTGGAACCAAGGTTCCAACC";
    private static final String RIGHT = "AACCGGTTAACCGGTTAAGGCCTTAAGG";

    @Test
    void aPerfectSiteIsFoundOnEitherStrandWithItsPlaceAndItsBases() {
        Candidate plus = only(sites(anchored(PRIMER), LEFT + PRIMER + RIGHT, false));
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
        Candidate minus = only(sites(anchored(PRIMER), LEFT + reverse + RIGHT, false));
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
        Candidate found = only(sites(anchored(PRIMER), LEFT + site + RIGHT, false));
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
        Candidate deletion = only(sites(anchored(PRIMER), LEFT + deleted + RIGHT, false));
        assertEquals(LEFT.length() + 1, deletion.start());
        assertEquals(LEFT.length() + PRIMER.length() - 1, deletion.end());
        assertEquals(PRIMER.substring(0, 9) + "-" + PRIMER.substring(10), deletion.templateAligned());
        assertEquals(PRIMER, deletion.oligoAligned());
        assertEquals(1, deletion.gaps());
        assertEquals(0, deletion.mismatches());

        // The template has a base more, after the primer's 8th.
        String inserted = PRIMER.substring(0, 8) + "A" + PRIMER.substring(8);
        Candidate insertion = only(sites(anchored(PRIMER), LEFT + inserted + RIGHT, false));
        assertEquals(LEFT.length() + 1, insertion.start());
        assertEquals(LEFT.length() + PRIMER.length() + 1, insertion.end());
        assertEquals(inserted, insertion.templateAligned());
        assertEquals(PRIMER.substring(0, 8) + "-" + PRIMER.substring(8), insertion.oligoAligned());

        // In a run of one base, at its 5' side: as far from the 3' end as the bases allow.
        String primer = "GATTCAGGAAAACCGTGACATC";
        String shorter = "GATTCAGGAAACCGTGACATC";
        Candidate run = only(sites(anchored(primer), LEFT + shorter + RIGHT, false));
        assertEquals("GATTCAGG-AAACCGTGACATC", run.templateAligned());
    }

    @Test
    void theTemplateUnderAnOligoDiffersInLengthByAtMostTwoBasesOrATenthOfIt() {
        assertEquals(2, SiteFinder.band(7));
        assertEquals(2, SiteFinder.band(29));
        assertEquals(3, SiteFinder.band(30));
        assertEquals(4, SiteFinder.band(43));
        assertEquals(10, SiteFinder.band(100));

        // Thirty bases, three of them missing from the template: a site, with its three gaps (it was missed when
        // found by its last bases, which allowed two, and found when found by a word, which allowed up to six).
        String thirty = PRIMER + "GGATACTG";
        String lacking = thirty.substring(0, 6) + thirty.substring(7, 13) + thirty.substring(14, 20)
                + thirty.substring(21);
        List<Candidate> found = sites(anchored(thirty), LEFT + lacking + RIGHT, false);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.gaps() == 3 && one.mismatches() == 0
                && one.templateAligned().replace("-", "").equals(lacking)), found.toString());

        // Twenty-two bases, three missing: more than its limit of two, whichever way the place is found. No site
        // proposed has a template more than two bases shorter or longer than the oligo.
        String short22 = PRIMER.substring(0, 5) + PRIMER.substring(6, 11) + PRIMER.substring(12, 16)
                + PRIMER.substring(17);
        for (SiteFinder.Oligo oligo : List.of(anchored(PRIMER), new SiteFinder.Oligo("p-P", PRIMER, false, 1))) {
            for (Candidate one : sites(oligo, LEFT + short22 + RIGHT, false)) {
                int template = one.templateAligned().replace("-", "").length();
                int bases = one.oligoAligned().replace("-", "").length();
                assertTrue(Math.abs(template - bases) <= 2, one.toString());
            }
        }
    }

    @Test
    void aPrimerUnderALenientThreePrimeRuleIsAlsoReadFromItsLastBases() {
        // Three bases (GGC) more in the template, 9 bases from the primer's 3' end, and one substitution at its
        // 5' end: a site the default 3' rule accepts. Under a rule that tolerates 3' mismatches the primer was
        // found by a word alone, and aligned with its 3' end off: the site was missed.
        String primer = "GGCTGGCCCTCGGGTGGCACCGGCCGCGGG";
        String sequence = "GCATCTTGCACTGCCAACTTTACTATAACTATACTCGTTGATAGCTCGATAGAAGCTCTTGCGAGTTCGTCATTCTCTTTTTCTGTTAGA"
                + "AAAGACTTAAGGAGGGAACTATGGAAAATGGTGCACTCGGCGCTACTTTCCATGCAAAGAACTGTTTGCGAACTTTGGGTACCCGAATGT"
                + "AAGTAGGCTGGGGGCACCTCCGTCGCTATCCCTTGGATTGATGGATTCGCTGGCCTTTCGGTATTGGAAATCCGTTAATTGGATGATCAC"
                + "CATCACCGTTGGGGGGGTCCAGAGCCAAAGTTCGCTCAGAGGGATTAATAATCACGGTGTGACAAAAAGGGCGGCTAAAACAGTGAGTCG"
                + "AAACGAAATTAGTCACGACTGGCCCTCGGGTGGCACCGGCGGCCGCGGGG";
        assertEquals("GACTGGCCCTCGGGTGGCACCGGCGGCCGCGGG", sequence.substring(376, 409));
        // As the scan proposes them: of two readings of one place, the rules then keep the one they accept.
        List<Candidate> found = new ArrayList<>();
        byte[] codes = codes(sequence);
        new SiteFinder(List.of(new SiteFinder.Oligo("p-F", primer, false, SiteFinder.STACK * 6))).scan()
                .scan(codes, codes.length, false, 0, 0, codes.length, found::add);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.start() == 377 && one.end() == 409
                && one.gaps() == 3 && one.templateAligned().endsWith("GCGGG")), found.toString());
    }

    @Test
    void aSiteCutByALinearSequencesEndKeepsToTheLengthLimitToo() {
        // The sequence ends within the place: a column past the end counted as a template base, and what was
        // left on the sequence had three bases deleted, one more than a 29-mer's site may.
        String primer = "TCGCCTGGTAGCGCCTTGGAGCAGCATAC";
        String sequence = "GATTCCAGATTAGTGTAGTCCATCTGGCAGGGTATCGGGAAATCGACTTCCTCGCAACATACTTTTGGTTATGTACTCCGCATCATAGAT"
                + "ACCTCGCGACGCGTAACAACGCCCCCCGATAGGCAATACATCTCTACTGCCATCGTGCGAGGCCCTGGTAACCAGCAAGGTCACGCCCTA"
                + "ATAAATTATAAGAATTCCGGGACTAGAATTATGCTCGGGGTCTACTGCGGCTATCCGAAGCGTTTTTAGCATGACGTAAGCAATTTAGTC"
                + "CGATTCACGGAGTTAAAATTATATGTGTCTCCCTTCCATAGCGTAGCGTATGGTAGTATACATCGTTTGAGCGGCAAGATGGAAGTACGT"
                + "CGGTATCCTCAAGTAATATGTAACTTGGATACGCGTCGCCTGGGCTCCTTGAGGAGCATAC";
        for (Candidate one : sites(new SiteFinder.Oligo("p-F", primer, false, SiteFinder.STACK * 6), sequence, false)) {
            int template = one.templateAligned().replace("-", "").length();
            int bases = one.oligoAligned().replace("-", "").length();
            assertTrue(Math.abs(template - bases) <= SiteFinder.band(primer.length()), one.toString());
        }
    }

    @Test
    void anAnchoredOligoIsFoundByItsLastBasesWhateverItsOtherMismatches() {
        // No five bases in a row left but the last five: nothing a word search of 7 bases, as BLAST's, can find.
        StringBuilder site = new StringBuilder(PRIMER);
        for (int at = 0; at < PRIMER.length() - SiteFinder.ANCHOR; at += 4) {
            site.setCharAt(at, PRIMER.charAt(at) == 'A' ? 'C' : 'A');
        }
        List<Candidate> found = sites(new SiteFinder.Oligo("p-F", PRIMER, true, 1), LEFT + site + RIGHT, false);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.end() == LEFT.length() + PRIMER.length()
                && one.templateAligned().equals(site.toString())), found.toString());
    }

    @Test
    void aSiteWhoseLastBasesDoNotPairIsStillProposedForTheReasonItFails() {
        // The 3' base differs: the anchor does not find it, a word of the rest does.
        String site = PRIMER.substring(0, PRIMER.length() - 1) + "A";
        Candidate found = only(sites(anchored(PRIMER), LEFT + site + RIGHT, false));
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
        List<Candidate> found = sites(new SiteFinder.Oligo("p-P", PRIMER, false, 1), LEFT + site + RIGHT, false);
        assertTrue(found.stream().anyMatch(one -> one.plus() && one.templateAligned().equals(site.toString())),
                found.toString());
    }

    @Test
    void aSiteCutByTheEndOfALinearSequenceKeepsTheBasesThatAreOnIt() {
        // The primer's first 4 bases lie before the sequence's start.
        Candidate five = only(sites(anchored(PRIMER), PRIMER.substring(4) + RIGHT, false));
        assertEquals(1, five.start());
        assertEquals(PRIMER.length() - 4, five.end());
        assertEquals(5, five.oligoFrom());
        assertEquals(PRIMER.length(), five.oligoTo());
        assertEquals(PRIMER.substring(4), five.templateAligned());

        // Its last 6 bases lie past the sequence's end: no anchor there, a word of the rest finds it.
        String sequence = LEFT + PRIMER.substring(0, PRIMER.length() - 6);
        Candidate three = only(sites(anchored(PRIMER), sequence, false));
        assertEquals(sequence.length(), three.end());
        assertEquals(1, three.oligoFrom());
        assertEquals(PRIMER.length() - 6, three.oligoTo());
    }

    @Test
    void aSiteAcrossTheOriginOfACircleIsOneSiteThatRunsPastItsEnd() {
        // The circle starts 8 bases into the primer.
        String circle = PRIMER.substring(8) + RIGHT + LEFT + PRIMER.substring(0, 8);
        Candidate found = only(sites(anchored(PRIMER), circle, true));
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
        Candidate found = only(sites(anchored(PRIMER), (LEFT + site + RIGHT).toLowerCase(java.util.Locale.ROOT), false));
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
        List<Candidate> proposed = new ArrayList<>();
        byte[] codes = codes(sequence.toString());
        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed::add);

        assertEquals(List.of(), proposed, "no site scores 1000");
        List<SiteFinder.NearMiss> near = scan.nearMisses().stream()
                .filter(miss -> miss.kept() == SiteFinder.Kept.NEAREST).toList();
        assertEquals(SiteFinder.NEAR_MISSES, near.stream().filter(SiteFinder.NearMiss::endPairs).count());
        assertTrue(near.stream().anyMatch(miss -> miss.site().templateAligned().equals(PRIMER)));
        // As many again are kept as the places most like the primer: its own place is the first of them.
        List<SiteFinder.NearMiss> alike = scan.nearMisses().stream()
                .filter(miss -> miss.kept() == SiteFinder.Kept.ALIKE).sorted(SiteFinder.WORST_FIRST.reversed()).toList();
        assertEquals(SiteFinder.NEAR_MISSES, alike.size());
        assertEquals(PRIMER, alike.getFirst().site().templateAligned());
    }

    @Test
    void thePlaceMostLikeAPrimerIsKeptThoughOthersAreNearerToASite() {
        // A floor that puts the primer's own place, with four substitutions, further from a site than three
        // chance places: by the nearest alone it was not kept, and the run named a chance place as the best.
        String own = change(PRIMER, 6, 9, 12, 15);
        SiteFinder.Floor far = (facing, low, high, score, beyond) -> {
            int other = 0;
            for (int position = 1; position <= PRIMER.length(); position++) {
                other += facing.applyAsInt(position, low) == SiteFinder.code(PRIMER.charAt(position - 1)) ? 0 : 1;
            }
            return other == 4 ? 100 : 1 + other; // the place with four substitutions, far; the others by theirs
        };
        SiteFinder.Scan scan = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, far, -1, false))).scan();
        String six = change(PRIMER, 0, 2, 4, 6, 8, 10);
        String seven = change(PRIMER, 0, 2, 4, 6, 8, 10, 12);
        String eight = change(PRIMER, 0, 2, 4, 6, 8, 10, 12, 14);
        byte[] codes = codes(String.join(LEFT, LEFT, six, own, seven, eight, RIGHT));
        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed -> { });
        List<SiteFinder.NearMiss> all = scan.nearMisses();
        assertTrue(all.stream().filter(miss -> miss.kept() == SiteFinder.Kept.NEAREST)
                .noneMatch(miss -> miss.site().templateAligned().equals(own)), all.toString());
        assertEquals(own, all.stream().filter(miss -> miss.kept() == SiteFinder.Kept.ALIKE)
                .sorted(SiteFinder.WORST_FIRST.reversed()).findFirst().orElseThrow().site().templateAligned());
    }

    @Test
    void thePlacesKeptAreTheNearestToASiteNotTheBestScoring() {
        // How far a place is from a site: here, by the bases of the oligo that face another. Never a site.
        SiteFinder.Floor differences = (facing, low, high, score, beyond) -> {
            int other = 0;
            for (int position = 1; position <= PRIMER.length(); position++) {
                other += facing.applyAsInt(position, low) == SiteFinder.code(PRIMER.charAt(position - 1)) ? 0 : 1;
            }
            return 1 + other;
        };
        SiteFinder.Scan scan = new SiteFinder(List.of(new SiteFinder.Oligo("p-F", PRIMER, true, differences, -1,
                false))).scan();
        // Five places that hold the primer's last bases. Three substitutions spread along it score less than
        // four at its 5' end, and are nearer to a site.
        String one = change(PRIMER, 10);
        String two = change(PRIMER, 5, 12);
        String spread = change(PRIMER, 3, 8, 13);
        String atTheEnd = change(PRIMER, 0, 1, 2, 3);
        String five = change(PRIMER, 0, 4, 8, 12, 14);
        // Two more where its last bases do not pair, found by a word of 8 bases: kept beside the others.
        String endOff = change(PRIMER, 21);
        String endAndMore = change(PRIMER, 2, 20);
        byte[] codes = codes(String.join(LEFT, LEFT, five, atTheEnd, spread, two, one, endAndMore, endOff, RIGHT));
        List<Candidate> proposed = new ArrayList<>();
        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed::add);

        assertEquals(List.of(), proposed);
        List<SiteFinder.NearMiss> near = scan.nearMisses().stream()
                .filter(miss -> miss.kept() == SiteFinder.Kept.NEAREST).toList();
        // The places most like the primer are kept too, whatever the floor says of them: by their differences
        // (2 a substitution), the fewest first. Here the same three, which need not be.
        assertEquals(List.of(2.0, 4.0, 6.0), scan.nearMisses().stream()
                .filter(miss -> miss.kept() == SiteFinder.Kept.ALIKE).sorted(SiteFinder.WORST_FIRST.reversed())
                .map(SiteFinder.NearMiss::shortOf).toList());
        assertEquals(List.of(one, two, spread), near.stream().filter(SiteFinder.NearMiss::endPairs)
                .sorted(SiteFinder.WORST_FIRST.reversed()).map(miss -> miss.site().templateAligned()).toList());
        assertEquals(List.of(2.0, 3.0, 4.0), near.stream().filter(SiteFinder.NearMiss::endPairs)
                .sorted(SiteFinder.WORST_FIRST.reversed()).map(SiteFinder.NearMiss::shortOf).toList());
        Candidate atEnd = only(sites(anchored(PRIMER), LEFT + atTheEnd + RIGHT, false));
        Candidate spreadOut = only(sites(new SiteFinder.Oligo("p-F", PRIMER, true, 1), LEFT + spread + RIGHT, false));
        assertTrue(atEnd.score() > spreadOut.score(), atEnd.score() + " and " + spreadOut.score());
        assertEquals(List.of(endOff, endAndMore), near.stream().filter(miss -> !miss.endPairs())
                .sorted(SiteFinder.WORST_FIRST.reversed()).map(miss -> miss.site().templateAligned()).toList());
    }

    /** {@code sequence} with another base at each of {@code positions} (from 0). */
    private static String change(String sequence, int... positions) {
        StringBuilder changed = new StringBuilder(sequence);
        for (int position : positions) {
            changed.setCharAt(position, "CGTA".charAt("ACGT".indexOf(sequence.charAt(position))));
        }
        return changed.toString();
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
        List<Candidate> whole = new ArrayList<>();
        finder.scan().scan(codes, codes.length, false, 0, 0, codes.length, whole::add);
        List<Candidate> chunks = new ArrayList<>();
        SiteFinder.Scan scan = finder.scan();
        for (int from = 0; from < codes.length; from += 10_000) {
            scan.scan(codes, codes.length, false, 0, from, Math.min(codes.length, from + 10_000), chunks::add);
        }
        whole.sort(SiteFinder.ORDER);
        chunks.sort(SiteFinder.ORDER);
        assertEquals(whole, chunks);
        assertTrue(whole.stream().anyMatch(site -> site.templateAligned().equals(PRIMER)));
    }

    /** The other primer of an assay, and its probe: neither has a word of 4 bases of the flanks or of each other's site. */
    private static final String REVERSE = "CTGAAGTCGGACTACCTGGTGA";
    private static final String PROBE = "ACGGTTCAGGTCAAGTCCATCGTA";
    private static final String BETWEEN = "TGTGCATGCAACACGTTGTGCACA";

    /** An assay: forward and reverse primers anchored, and a probe looked for between their sites. */
    private static List<SiteFinder.Oligo> assay(int group) {
        return List.of(new SiteFinder.Oligo("a-F", PRIMER, true, SiteFinder.STACK * 6, group, false),
                new SiteFinder.Oligo("a-R", REVERSE, true, SiteFinder.STACK * 6, group, false),
                // A score no chance alignment reaches, at every base of a product.
                new SiteFinder.Oligo("a-P", PROBE, false, 28, group, true));
    }

    /** The probe's sites: the whole sequence scanned, then the probes between the sites that hold them. */
    private static List<Candidate> probeSites(SiteFinder finder, String sequence, boolean circular) {
        SiteFinder.Scan scan = finder.scan();
        List<Candidate> found = new ArrayList<>();
        byte[] codes = codes(sequence);
        scan.scan(codes, codes.length, circular, 0, 0, codes.length, found::add);
        List<Candidate> between = new ArrayList<>();
        scan.between(codes, codes.length, circular, 0, found, between::add);
        found.addAll(between);
        int[] lengths = finder.oligos().stream().mapToInt(oligo -> oligo.sequence().length()).toArray();
        // Whole ones: the end of a sequence can hold a few bases of a probe, as of any oligo.
        return FastaSearch.distinct(found, lengths, circular ? codes.length : 0).stream()
                .filter(site -> finder.oligos().get(site.oligo()).inner() && site.oligoFrom() == 1
                        && site.oligoTo() == PROBE.length()).toList();
    }

    private static SiteFinder.Inner held(int reach, boolean everywhere) {
        return new SiteFinder.Inner(site -> true, reach, everywhere);
    }

    @Test
    void aProbeIsLookedForBetweenTheSitesOfItsPrimersAndNowhereElse() {
        // A product with the probe in it, read from the other strand; and the probe again after the product.
        String product = PRIMER + BETWEEN + reverseComplement(PROBE) + BETWEEN + reverseComplement(REVERSE);
        String sequence = LEFT + product + RIGHT + PROBE + LEFT;
        Candidate inside = only(probeSites(new SiteFinder(assay(0), held(0, false)), sequence, false));
        assertEquals(false, inside.plus());
        assertEquals(LEFT.length() + PRIMER.length() + BETWEEN.length() + 1, inside.start());
        assertEquals(reverseComplement(PROBE), inside.templateAligned());
        assertEquals(PROBE.length(), inside.matches());

        // For reads, a probe is also looked up along the whole sequence: the one outside the product too.
        List<Candidate> everywhere = probeSites(new SiteFinder(assay(0), held(0, true)), sequence, false);
        assertEquals(2, everywhere.size(), everywhere.toString());
        assertEquals(LEFT.length() + product.length() + RIGHT.length() + 1, everywhere.get(1).start());

        // A finder told nothing of inner oligos looks for the probe as for any other.
        assertEquals(everywhere, probeSites(new SiteFinder(assay(0)), sequence, false));
        assertFalse(new SiteFinder(assay(0)).hasInner());
        assertTrue(new SiteFinder(assay(0), held(0, false)).hasInner());
    }

    @Test
    void theProbesBestPlaceIsKeptForEachStretchBetweenItsPrimersSites() {
        // Two products on one sequence, each with the probe changed too much to be a site (the score asked is
        // out of its reach): each stretch keeps the place most like the probe, so that each product's row can
        // show it. Kept by the oligo alone, one of the two had none, and on reads all but three reads had none.
        String firstProbe = change(PROBE, 3, 9, 15);
        String secondProbe = change(PROBE, 2, 7, 12, 17, 21);
        String first = PRIMER + BETWEEN + reverseComplement(firstProbe) + BETWEEN + reverseComplement(REVERSE);
        String second = PRIMER + BETWEEN + reverseComplement(secondProbe) + BETWEEN + reverseComplement(REVERSE);
        String sequence = LEFT + first + RIGHT + LEFT + RIGHT + second + LEFT;
        List<SiteFinder.Oligo> oligos = List.of(new SiteFinder.Oligo("a-F", PRIMER, true, SiteFinder.STACK * 6, 0, false),
                new SiteFinder.Oligo("a-R", REVERSE, true, SiteFinder.STACK * 6, 0, false),
                new SiteFinder.Oligo("a-P", PROBE, false, 1000, 0, true));
        SiteFinder.Scan scan = new SiteFinder(oligos, held(first.length() + 10, false)).scan();
        List<Candidate> found = new ArrayList<>();
        byte[] codes = codes(sequence);
        scan.scan(codes, codes.length, false, 0, 0, codes.length, found::add);
        scan.between(codes, codes.length, false, 0, found, site -> { });
        List<String> kept = scan.nearMisses().stream().filter(miss -> miss.kept() == SiteFinder.Kept.REGION)
                .map(miss -> miss.site().templateAligned()).toList();
        assertEquals(List.of(reverseComplement(firstProbe), reverseComplement(secondProbe)), kept);
    }

    @Test
    void aProbeBetweenItsPrimersNeedsNoWordOfItsOwn() {
        // Every fourth base of the site differs: no four bases in a row are the probe's.
        StringBuilder site = new StringBuilder(PROBE);
        for (int at = 3; at < PROBE.length(); at += 4) {
            site.setCharAt(at, PROBE.charAt(at) == 'A' ? 'C' : 'A');
        }
        String sequence = LEFT + PRIMER + BETWEEN + site + BETWEEN + reverseComplement(REVERSE) + RIGHT;
        Candidate found = only(probeSites(new SiteFinder(assay(0), held(0, false)), sequence, false));
        assertEquals(site.toString(), found.templateAligned());
        assertEquals(6, found.mismatches());
        // By its words it is not found: along a read, such a site is missed.
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0)), sequence, false));
    }

    @Test
    void whatHoldsAProbeIsTwoSitesOfItsOwnAssayThatFaceEachOtherWithinReach() {
        String product = PRIMER + BETWEEN + PROBE + BETWEEN + reverseComplement(REVERSE);
        String sequence = LEFT + product + RIGHT;
        assertEquals(1, probeSites(new SiteFinder(assay(0), held(product.length(), false)), sequence, false).size());
        // One base short of the product, from the first base of one primer's site to the last of the other's.
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), held(product.length() - 1, false)), sequence,
                false));
        // Sites the rules do not accept hold nothing.
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), new SiteFinder.Inner(site -> false, 0, false)),
                sequence, false));
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), new SiteFinder.Inner(
                site -> site.oligo() == 0, 0, false)), sequence, false));
        // The primers of another assay hold nothing of this one's.
        List<SiteFinder.Oligo> twoAssays = new ArrayList<>(assay(0).subList(0, 2));
        twoAssays.add(new SiteFinder.Oligo("b-P", PROBE, false, 28, 1, true));
        assertEquals(List.of(), probeSites(new SiteFinder(twoAssays, held(0, false)), sequence, false));
        // Primers that point away from each other make no product: the probe between them is not looked for.
        String apart = LEFT + reverseComplement(REVERSE) + BETWEEN + PROBE + BETWEEN + PRIMER + RIGHT;
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), held(0, false)), apart, false));
        // One primer on both strands makes a product too.
        String onePrimer = LEFT + PRIMER + BETWEEN + PROBE + BETWEEN + reverseComplement(PRIMER) + RIGHT;
        assertEquals(1, probeSites(new SiteFinder(assay(0), held(0, false)), onePrimer, false).size());
    }

    @Test
    void aProbeIsFoundInAProductRoundTheOriginOfACircle() {
        // The primers point away from each other along the sequence as written, and towards each other round
        // the origin, which the probe lies across.
        String circle = PROBE.substring(10) + BETWEEN + reverseComplement(REVERSE) + LEFT + RIGHT + PRIMER + BETWEEN
                + PROBE.substring(0, 10);
        Candidate across = only(probeSites(new SiteFinder(assay(0), held(0, false)), circle, true));
        assertEquals(circle.length() - 9, across.start());
        assertEquals(circle.length() + PROBE.length() - 10, across.end());
        assertEquals(PROBE, across.templateAligned());
        // Read as a linear sequence, it holds no product, and no probe.
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), held(0, false)), circle, false));
        // The other way round the circle is longer than the reach: only the product's own bases are searched.
        int product = PRIMER.length() + 2 * BETWEEN.length() + PROBE.length() + REVERSE.length();
        assertEquals(1, probeSites(new SiteFinder(assay(0), held(product, false)), circle, true).size());
        assertEquals(List.of(), probeSites(new SiteFinder(assay(0), held(product - 1, false)), circle, true));
    }

    @Test
    void aPrimerFoundByItsLastBasesKeepsThemPaired() {
        // The template has one A fewer than the run the primer ends with. The oligo's last base left hanging and
        // the rest a base over costs no more than an indel further in, and is no site of the primer here: found
        // by its last five bases, it has them paired, and the indel before them.
        String start = "GATTCAGGCTTACCGTG";
        String primer = start + "AAAAAA";
        byte[] codes = codes(LEFT + start + "AAAAA" + RIGHT.substring(2));
        List<Candidate> proposed = new ArrayList<>();
        new SiteFinder(List.of(anchored(primer))).scan().scan(codes, codes.length, false, 0, 0, codes.length,
                proposed::add);
        Candidate paired = only(proposed.stream().filter(site -> site.templateAligned().endsWith("AAAAA")).distinct()
                .toList());
        assertEquals(1, paired.oligoFrom());
        assertEquals(primer.length(), paired.oligoTo());
        assertEquals(1, paired.gaps());
        assertEquals(0, paired.mismatches());
        assertEquals(primer, paired.oligoAligned());
        assertEquals(LEFT.length() + 1, paired.start());
        assertEquals(LEFT.length() + primer.length() - 1, paired.end());
        // The same place could be read with the primer's start on the template's and its last base on the base
        // after the run: one mismatch, fewer differences than an indel, and a site that fails the 3' rule. Where
        // the primer's last bases are, within the bases an alignment may shift them, the place is read from them
        // and from no other word.
        assertEquals(List.of(paired), proposed.stream().distinct().toList());
        assertTrue(proposed.stream().allMatch(site -> site.oligoTo() == primer.length()), proposed.toString());
    }

    @Test
    void anOligoThatDoesNotFitFromEndToEndWhereAWordPointsIsNoSiteCutThere() {
        // Three bases more in the template than in the oligo, near its 3' end: more than an alignment may hold.
        // From the words of its 5' part, the oligo's 3' end falls outside what the alignment may use; that is not
        // an oligo cut by the end of the sequence, and no part of it is reported as one.
        String inserted = PRIMER.substring(0, 16) + "TTT" + PRIMER.substring(16);
        List<Candidate> found = sites(new SiteFinder.Oligo("p-F", PRIMER, false, 1), LEFT + LEFT + inserted + RIGHT + RIGHT,
                false);
        assertFalse(found.isEmpty());
        long length = 2L * LEFT.length() + inserted.length() + 2L * RIGHT.length();
        for (Candidate site : found) {
            boolean atAnEnd = site.start() == 1 || site.end() == length;
            assertTrue(atAnEnd || site.oligoFrom() == 1 && site.oligoTo() == PRIMER.length(), site.toString());
        }
        // At the sequence's end it is one.
        assertEquals(7, only(sites(anchored(PRIMER), PRIMER.substring(6) + RIGHT, false)).oligoFrom());
    }

    @Test
    void aPlaceWithinThreeSubstitutionsOfAPrimerIsFoundWhereverTheyFall() {
        // One substitution among the primer's last bases, so that its anchor does not find the place, and two
        // more that leave no 8 bases in a row: one of three words apart before the last bases is whole.
        SiteFinder.Oligo primer = new SiteFinder.Oligo("p-F", PRIMER, true, 1000);
        int n = PRIMER.length();
        int found = 0;
        for (int first = 0; first < n - 5; first++) {
            for (int second = first + 1; second < n - 5; second++) {
                for (int last = n - 5; last < n; last++) {
                    String site = change(PRIMER, first, second, last);
                    for (String strand : List.of(site, reverseComplement(site))) {
                        SiteFinder.Scan scan = new SiteFinder(List.of(primer)).scan();
                        byte[] codes = codes(LEFT + strand + RIGHT);
                        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed -> { });
                        assertTrue(scan.nearMisses().stream().anyMatch(miss -> !miss.endPairs()
                                && miss.site().templateAligned().equals(strand) && miss.shortOf() == 6),
                                () -> strand + ": " + scan.nearMisses());
                        found++;
                    }
                }
            }
        }
        assertEquals(2 * 5 * (17 * 16 / 2), found);
        // With its last bases paired, the place is its anchor's, and is read once.
        String paired = change(PRIMER, 3, 9, 14);
        SiteFinder.Scan scan = new SiteFinder(List.of(primer)).scan();
        byte[] codes = codes(LEFT + paired + RIGHT);
        scan.scan(codes, codes.length, false, 0, 0, codes.length, proposed -> { });
        assertEquals(List.of(true), scan.nearMisses().stream().filter(miss -> miss.kept() == SiteFinder.Kept.NEAREST
                && miss.site().templateAligned().equals(paired)).map(SiteFinder.NearMiss::endPairs).toList());
    }

    /** The places a floor was asked about: what faces each base of the oligo on each line, and the lines. */
    private record Asked(String facing, int low, int high, int score) {
    }

    /** An oligo whose floor keeps what it is asked, and puts a site at a score. */
    private static SiteFinder.Oligo asking(String primer, List<Asked> asked, int minScore) {
        return new SiteFinder.Oligo("p-F", primer, true, (facing, low, high, score, beyond) -> {
            StringBuilder lines = new StringBuilder();
            for (int line = low; line <= high; line++) {
                for (int position = 1; position <= primer.length(); position++) {
                    lines.append("ACGT.".charAt(facing.applyAsInt(position, line)));
                }
                lines.append(line < high ? "/" : "");
            }
            asked.add(new Asked(lines.toString(), low, high, score));
            return minScore - score;
        }, -1, false);
    }

    @Test
    void aFloorIsShownWhatFacesTheOligoOnTheLinesOfItsAlignment() {
        // A perfect site, on either strand: one line, each base facing its own.
        List<Asked> asked = new ArrayList<>();
        only(sites(asking(PRIMER, asked, SiteFinder.STACK * 6), LEFT + PRIMER + RIGHT, false));
        Asked whole = asked.stream().filter(one -> one.score() == SiteFinder.STACK * (PRIMER.length() - 1)).findFirst()
                .orElseThrow();
        assertEquals(PRIMER, whole.facing());
        assertEquals(whole.low(), whole.high());
        asked.clear();
        only(sites(asking(PRIMER, asked, SiteFinder.STACK * 6), LEFT + reverseComplement(PRIMER) + RIGHT, false));
        assertTrue(asked.stream().anyMatch(one -> one.facing().equals(PRIMER)), asked.toString());

        // A mismatch faces the base that would pair with the sequence's: the sequence's own, read as the oligo.
        asked.clear();
        String changed = PRIMER.substring(0, 3) + "A" + PRIMER.substring(4);
        only(sites(asking(PRIMER, asked, SiteFinder.STACK * 6), LEFT + changed + RIGHT, false));
        assertTrue(asked.stream().anyMatch(one -> one.facing().equals(changed)), asked.toString());

        // The template has a base more, after the primer's 8th: two lines. On the line of the 3' end the bases
        // before the insertion face those one further on; on the other, those after it do. Past the site, nothing.
        asked.clear();
        String inserted = PRIMER.substring(0, 8) + "A" + PRIMER.substring(8);
        only(sites(asking(PRIMER, asked, SiteFinder.STACK * 6), LEFT + inserted + RIGHT, false));
        Asked two = asked.stream().filter(one -> one.high() == one.low() + 1).findFirst().orElseThrow();
        assertEquals(inserted.substring(1) + "/" + inserted.substring(0, PRIMER.length()), two.facing());

        // The template lacks the primer's 10th base: two lines again, the site a base shorter than the oligo.
        asked.clear();
        String deleted = PRIMER.substring(0, 9) + PRIMER.substring(10);
        only(sites(asking(PRIMER, asked, SiteFinder.STACK * 6), LEFT + deleted + RIGHT, false));
        Asked shorter = asked.stream().filter(one -> one.high() == one.low() + 1).findFirst().orElseThrow();
        assertEquals(deleted + "./." + deleted, shorter.facing());
    }

    @Test
    void aSiteCutByTheSequencesEndIsAskedAboutAsIfTheBasesPastTheEndPaired() {
        // The primer's first 6 bases lie before the sequence's start.
        List<Asked> asked = new ArrayList<>();
        int floor = SiteFinder.STACK * (PRIMER.length() - 3);
        Candidate cut = only(sites(asking(PRIMER, asked, floor), PRIMER.substring(6) + RIGHT, false));
        assertEquals(7, cut.oligoFrom());
        // First as it is, the bases past the end facing nothing; then as it could be, with its score were they paired.
        assertEquals(List.of(new Asked("......" + PRIMER.substring(6), asked.getFirst().low(), asked.getFirst().low(),
                        SiteFinder.STACK * (PRIMER.length() - 7)),
                new Asked(PRIMER, asked.getFirst().low(), asked.getFirst().low(), SiteFinder.STACK * (PRIMER.length() - 1))),
                asked.stream().filter(one -> one.facing().endsWith(PRIMER.substring(6))).toList());
    }

    private static SiteFinder.Oligo anchored(String primer) {
        // A score no chance alignment of these short sequences reaches, and every site of the tests does.
        return new SiteFinder.Oligo("p-F", primer, true, SiteFinder.STACK * 6);
    }

    /** The sites proposed and the near misses, each once. */
    static List<Candidate> sites(SiteFinder.Oligo oligo, String sequence, boolean circular) {
        SiteFinder finder = new SiteFinder(List.of(oligo));
        SiteFinder.Scan scan = finder.scan();
        List<Candidate> found = new ArrayList<>();
        byte[] codes = codes(sequence);
        scan.scan(codes, codes.length, circular, 0, 0, codes.length, found::add);
        return FastaSearch.distinct(found, new int[]{oligo.sequence().length()}, circular ? codes.length : 0);
    }

    private static Candidate only(List<Candidate> sites) {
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
