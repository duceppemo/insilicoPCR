package ca.canada.inspection.pcr;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadVersionsTest {

    /** A 70-base product: forward primer, 30 bases, a run of 8 C, 12 bases. */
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
    }

    private static ReadVersions.Version version(int informative, Map<String, String> unheld) {
        Map<String, List<ReadVersions.Segment>> segments = new HashMap<>();
        unheld.forEach((fragment, bases) -> segments.put(fragment, List.of(fromForward(bases))));
        return new ReadVersions.Version(PRODUCT, informative, segments);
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
    void aReadThatDiffersInManyPlacesIsNotTheProduct() {
        String many = PRODUCT;
        for (int at : new int[]{22, 30, 38, 46}) {
            many = substituted(many, at, many.charAt(at) == 'A' ? 'C' : 'A');
        }
        assertEquals(3, ReadVersions.maxErrors(PRODUCT.length()));
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(version(10, Map.of("r1", many))), Set.of()));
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
                one.unheld());
        List<Set<String>> assigned = ReadVersions.assign(List.of(one, two), Set.of());
        assertTrue(assigned.get(0).isEmpty() && assigned.get(1).isEmpty());
        // A product whose sequence is not known gets no read.
        assertEquals(List.of(Set.of()), ReadVersions.assign(List.of(new ReadVersions.Version(null, 10,
                one.unheld())), Set.of()));
    }
}
