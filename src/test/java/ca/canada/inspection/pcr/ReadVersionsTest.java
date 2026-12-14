package ca.canada.inspection.pcr;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadVersionsTest {

    /** A 70-base product: forward primer (20 bases), 30 bases, a run of 8 C, the reverse primer's site (12). */
    private static final String PRODUCT = "ACGTACGTACGTACGTACGT" + "GATTACAGGCTTAACCGGTTAAGCCATGCA" + "CCCCCCCC"
            + "TGACTGACTGAC";

    /** The product's bases as a read from its forward primer shows them, then 15 more. */
    private static ReadVersions.Segment fromForward(String product) {
        return new ReadVersions.Segment(true, product + "TTGATTGATTGATTG");
    }

    /** The product's bases as a read from its reverse primer shows them, then 15 more. */
    private static ReadVersions.Segment fromReverse(String product) {
        return new ReadVersions.Segment(false, Dna.reverseComplement(product) + "TTGATTGATTGATTG");
    }

    private static String substituted(String product, int at, char base) {
        return product.substring(0, at) + base + product.substring(at + 1);
    }

    @Test
    void aReadThatHoldsTheProductDiffersInNothing() {
        ReadVersions.Aligned aligned = ReadVersions.align(PRODUCT, fromForward(PRODUCT));
        assertEquals(0, aligned.cost());
        assertEquals(Set.of(), aligned.differences());
        assertEquals(Set.of(), ReadVersions.align(PRODUCT, fromReverse(PRODUCT)).differences());
    }

    @Test
    void aDifferenceIsAtOnePlaceWhicheverEndTheReadIsFrom() {
        String changed = substituted(PRODUCT, 61, 'A');
        Set<ReadVersions.Difference> forward = ReadVersions.align(PRODUCT, fromForward(changed)).differences();
        Set<ReadVersions.Difference> reverse = ReadVersions.align(PRODUCT, fromReverse(changed)).differences();
        assertEquals(Set.of(new ReadVersions.Difference(61, "A")), forward);
        assertEquals(forward, reverse);
    }

    @Test
    void aBaseLostInARunIsAtTheRunsStartWhicheverEndTheReadIsFrom() {
        // One C of the eight at 50-57 lost: from either end, the same difference.
        String shorter = PRODUCT.substring(0, 53) + PRODUCT.substring(54);
        Set<ReadVersions.Difference> forward = ReadVersions.align(PRODUCT, fromForward(shorter)).differences();
        assertEquals(Set.of(new ReadVersions.Difference(50, "-1")), forward);
        assertEquals(forward, ReadVersions.align(PRODUCT, fromReverse(shorter)).differences());
        // One C more: likewise.
        String longer = PRODUCT.substring(0, 53) + "C" + PRODUCT.substring(53);
        Set<ReadVersions.Difference> gained = ReadVersions.align(PRODUCT, fromForward(longer)).differences();
        assertEquals(Set.of(new ReadVersions.Difference(50, "+C")), gained);
        assertEquals(gained, ReadVersions.align(PRODUCT, fromReverse(longer)).differences());
    }

    @Test
    void aReadThatEndsBeforeTheProductDoesHoldsNoneOfIt() {
        assertNull(ReadVersions.align(PRODUCT, new ReadVersions.Segment(true, PRODUCT.substring(0, 50))));
        // 3 bases short: it does not show the reverse primer's site whole, whatever it shows of it.
        assertNull(ReadVersions.align(PRODUCT, new ReadVersions.Segment(true, PRODUCT.substring(0, 67))));
        assertNull(ReadVersions.align(PRODUCT, new ReadVersions.Segment(false,
                Dna.reverseComplement(PRODUCT).substring(0, 67))));
    }

    @Test
    void aWrongLastBaseIsASubstitutionNotADeletion() {
        assertEquals(Set.of(new ReadVersions.Difference(69, "A")),
                ReadVersions.align(PRODUCT, fromForward(substituted(PRODUCT, 69, 'A'))).differences());
        assertEquals(Set.of(new ReadVersions.Difference(0, "G")),
                ReadVersions.align(PRODUCT, fromReverse(substituted(PRODUCT, 0, 'G'))).differences());
    }

    @Test
    void aSiteHoldsTheDifferencesThatChangeItsBases() {
        ReadVersions.Span site = new ReadVersions.Span(58, 70);
        assertTrue(site.holds(new ReadVersions.Difference(58, "A")));
        assertFalse(site.holds(new ReadVersions.Difference(57, "A")));
        // A deletion from before the site that takes its first base changes it; one that ends before it does not.
        assertTrue(site.holds(new ReadVersions.Difference(57, "-2")));
        assertFalse(site.holds(new ReadVersions.Difference(56, "-2")));
        // Bases inserted between two of its bases change it; before its first base, they do not.
        assertTrue(site.holds(new ReadVersions.Difference(59, "+A")));
        assertFalse(site.holds(new ReadVersions.Difference(58, "+A")));
    }

    private static ReadVersions.Version version(int informative, Map<String, String> unheld) {
        Map<String, List<ReadVersions.Segment>> segments = new HashMap<>();
        unheld.forEach((fragment, bases) -> segments.put(fragment, List.of(fromForward(bases))));
        return version(informative, segments, null);
    }

    private static ReadVersions.Version version(int informative, Map<String, List<ReadVersions.Segment>> segments,
                                                ReadVersions.Span probe) {
        return new ReadVersions.Version(PRODUCT, informative, segments, 20, 12, probe);
    }

    @Test
    void aDifferenceOneReadPairShowsIsASequencingError() {
        // Its far primer's site refused for one base: the read holds the product.
        ReadVersions.Version product = version(10, Map.of("r1", substituted(PRODUCT, 65, 'A')));
        assertEquals(List.of(Set.of("r1")), ReadVersions.assign(List.of(product), Set.of()));
    }

    @Test
    void aDifferenceTwoReadPairsShowIsAVersion() {
        // Another strain's site, refused: the reads stay against the product.
        String other = substituted(PRODUCT, 65, 'A');
        ReadVersions.Version product = version(10, Map.of("r1", other, "r2", other,
                "r3", substituted(PRODUCT, 40, 'C')));
        assertEquals(List.of(Set.of("r3")), ReadVersions.assign(List.of(product), Set.of()));
    }

    @Test
    void atDepthAVersionNeedsOnePercentOfTheReadPairs() {
        // 2 of 300 read pairs: under 1% (3), a sequencing error twice; 3 of 300: a version.
        String other = substituted(PRODUCT, 65, 'A');
        ReadVersions.Version twice = version(300, Map.of("r1", other, "r2", other));
        assertEquals(List.of(Set.of("r1", "r2")), ReadVersions.assign(List.of(twice), Set.of()));
        ReadVersions.Version thrice = version(300, Map.of("r1", other, "r2", other, "r3", other));
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(thrice), Set.of()));
    }

    @Test
    void theOnePercentIsRoundedUp() {
        // 2 of 250 read pairs: 1% is 2.5, so 3 are needed; 2 are sequencing errors.
        String other = substituted(PRODUCT, 65, 'A');
        assertEquals(List.of(Set.of("r1", "r2")),
                ReadVersions.assign(List.of(version(250, Map.of("r1", other, "r2", other))), Set.of()));
    }

    @Test
    void aHolderShowsNoVersion() {
        // Two read pairs that hold a product show 65A too: they are not counted, and the third read's base is its own.
        String other = substituted(PRODUCT, 65, 'A');
        ReadVersions.Version product = version(10, Map.of("r1", other, "r2", other, "r3", other));
        assertEquals(List.of(Set.of("r3")), ReadVersions.assign(List.of(product), Set.of("r1", "r2")));
    }

    @Test
    void aReadPairIsJudgedByItsReadThatMatchesBest() {
        // A version at the reverse primer's site; r3's forward read shows it, its reverse read holds the product.
        String other = substituted(PRODUCT, 65, 'A');
        Map<String, List<ReadVersions.Segment>> segments = new HashMap<>();
        segments.put("r1", List.of(fromForward(other)));
        segments.put("r2", List.of(fromForward(other)));
        segments.put("r3", List.of(fromForward(substituted(other, 40, 'C')), fromReverse(PRODUCT)));
        assertEquals(List.of(Set.of("r3")), ReadVersions.assign(List.of(version(10, segments, null)), Set.of()));
    }

    @Test
    void aReadIsAssignedToTheProductItMatchesBest() {
        // Two products of the assay, 40C apart; a read of the second with an error at 65.
        String second = substituted(PRODUCT, 40, 'C');
        Map<String, List<ReadVersions.Segment>> segments = Map.of("r1",
                List.of(fromForward(substituted(second, 65, 'A'))));
        ReadVersions.Version one = version(10, segments, null);
        ReadVersions.Version two = new ReadVersions.Version(second, 10, segments, 20, 12, null);
        assertEquals(List.of(Set.of(), Set.of("r1")), ReadVersions.assign(List.of(one, two), Set.of()));
    }

    @Test
    void halfOfAVersionsBasesIsNotNearerIt() {
        // A version shows 60G and 65A; a read with 65A alone shows half of them: as near the product's.
        String other = substituted(substituted(PRODUCT, 60, 'G'), 65, 'A');
        assertEquals(List.of(Set.of("r3")), ReadVersions.assign(List.of(version(10, Map.of("r1", other,
                "r2", other, "r3", substituted(PRODUCT, 65, 'A')))), Set.of()));
    }

    @Test
    void aReadThatDiffersInManyPlacesIsNotTheProduct() {
        // 7 differences in 70 bases (1 in 10) hold it; 8 do not.
        assertEquals(7, ReadVersions.maxErrors(PRODUCT.length()));
        String seven = PRODUCT;
        for (int at : new int[]{22, 26, 30, 34, 38, 42, 46}) {
            seven = substituted(seven, at, seven.charAt(at) == 'A' ? 'C' : 'A');
        }
        String eight = substituted(seven, 65, 'A');
        assertEquals(List.of(Set.of("r1")), ReadVersions.assign(List.of(version(10, Map.of("r1", seven))), Set.of()));
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(version(10, Map.of("r1", eight))), Set.of()));
    }

    @Test
    void aSitesBasesAreJudgedWholeNotBaseByBase() {
        // Two reads with errors at the far primer's site share one wrong base: each site's bases are their own.
        String one = substituted(substituted(PRODUCT, 65, 'A'), 60, 'G');
        String two = substituted(substituted(PRODUCT, 65, 'A'), 62, 'A');
        assertEquals(List.of(Set.of("r1", "r2")),
                ReadVersions.assign(List.of(version(10, Map.of("r1", one, "r2", two))), Set.of()));
    }

    @Test
    void basesNearerAVersionsThanTheProductsAreThatVersions() {
        // A version shows 3 bases at the far primer's site (2 read pairs alike). A read with those and an error of
        // its own there, or with 2 of the 3, is that version's; a read with 1 of the 3 is nearer the product's.
        String other = substituted(substituted(substituted(PRODUCT, 60, 'G'), 62, 'A'), 65, 'A');
        String otherWithAnError = substituted(other, 67, 'C');
        String twoOfThree = substituted(substituted(PRODUCT, 60, 'G'), 62, 'A');
        String oneOfThree = substituted(PRODUCT, 65, 'A');
        assertEquals(List.of(Set.of("r5")), ReadVersions.assign(List.of(version(10, Map.of("r1", other, "r2", other,
                "r3", otherWithAnError, "r4", twoOfThree, "r5", oneOfThree))), Set.of()));
    }

    @Test
    void aDifferenceOutsideTheSitesRefusesNothing() {
        // Two reads show the same base inside the product, and an error each at the far primer's site.
        String one = substituted(substituted(PRODUCT, 40, 'C'), 65, 'A');
        String two = substituted(substituted(PRODUCT, 40, 'C'), 66, 'C');
        assertEquals(List.of(Set.of("r1", "r2")),
                ReadVersions.assign(List.of(version(10, Map.of("r1", one, "r2", two))), Set.of()));
    }

    @Test
    void theProbesSiteIsJudgedToo() {
        // The probe at 25-44: two reads show the same bases there (a version), a third its own (an error).
        ReadVersions.Span probe = new ReadVersions.Span(25, 45);
        String other = substituted(PRODUCT, 30, 'A');
        Map<String, List<ReadVersions.Segment>> segments = new HashMap<>();
        segments.put("r1", List.of(fromForward(other)));
        segments.put("r2", List.of(fromReverse(other)));
        segments.put("r3", List.of(fromForward(substituted(PRODUCT, 35, 'A'))));
        assertEquals(List.of(Set.of("r3")), ReadVersions.assign(List.of(version(10, segments, probe)), Set.of()));
    }

    @Test
    void aReadFromTheReversePrimerIsJudgedAtTheForwardPrimersSite() {
        // From the reverse primer, the far site is the forward primer's: two reads with the same base there are a
        // version; at the reverse primer's own site (accepted) the same bases refuse nothing.
        String atForward = substituted(PRODUCT, 3, 'G');
        String atReverse = substituted(PRODUCT, 65, 'A');
        Map<String, List<ReadVersions.Segment>> segments = new HashMap<>();
        segments.put("r1", List.of(fromReverse(atForward)));
        segments.put("r2", List.of(fromReverse(atForward)));
        segments.put("r3", List.of(fromReverse(atReverse)));
        segments.put("r4", List.of(fromReverse(atReverse)));
        assertEquals(List.of(Set.of("r3", "r4")), ReadVersions.assign(List.of(version(10, segments, null)),
                Set.of()));
    }

    @Test
    void aReadPairThatHoldsAProductStaysThatProducts() {
        ReadVersions.Version product = version(10, Map.of("r1", substituted(PRODUCT, 65, 'A')));
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(product), Set.of("r1")));
    }

    @Test
    void aReadMatchedAlikeByTwoProductsIsAssignedToNeither() {
        String read = substituted(PRODUCT, 65, 'A');
        ReadVersions.Version one = version(10, Map.of("r1", read));
        ReadVersions.Version two = new ReadVersions.Version(substituted(PRODUCT, 65, 'G'), 10,
                one.unheld(), 20, 12, null);
        List<Set<String>> assigned = ReadVersions.assign(List.of(one, two), Set.of());
        assertTrue(assigned.get(0).isEmpty() && assigned.get(1).isEmpty());
        // A product whose sequence is not known gets no read.
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(new ReadVersions.Version(null, 10,
                one.unheld(), 20, 12, null)), Set.of()));
    }
}
