package ca.canada.inspection.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteTest {

    private static final String BASES = "ACGTACGTACGTACGTACGT";

    @Test
    void theCountsAndTheLastPositionsAreReadFromTheAlignment() {
        // One mismatch, one base the sequence lacks and one the oligo lacks: 20 oligo bases on 20 of the sequence.
        String template = "ACGTACGAACG-ACGTAGCGT";
        String oligo = "ACGTACGTACGTACGTA-CGT";
        Site site = Site.of("c", "a-F", BASES, true, 101, 1, template, oligo);

        assertEquals(120, site.end());
        assertEquals(20, site.oligoTo());
        assertEquals(1, site.mismatches());
        assertEquals(2, site.gaps());
        assertEquals(3, site.alignedMismatches());
        assertEquals(20, site.alignedOligoBases());
        assertEquals(0, site.fivePrimeUncovered());
        assertEquals(0, site.threePrimeUncovered());
        assertTrue(Double.isNaN(site.tm()));
        assertEquals(55.5, site.withTm(55.5).tm());
    }

    @Test
    void theRowsOfAnAlignmentAreOfOneLength() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> Site.of("c", "a-F", BASES, true, 101, 1, "ACGT", "ACGTACGT"));
        assertTrue(error.getMessage().contains("a-F") && error.getMessage().contains("4"), error.getMessage());
    }

    @Test
    void lowerCaseAndRnaLettersPairAsTheirDnaDoes() {
        // A sequence written in lower case, or with U for T: the same site.
        Site site = Site.of("c", "a-F", BASES, true, 101, 1, "acguacguacguacguacgu", BASES);
        assertEquals(0, site.mismatches());
        assertEquals(BASES, site.templateAligned());
        assertEquals(0, site.threePrimePenalty(5));
    }

    @Test
    void anAmbiguousBaseOfTheSequencePairsWithNothing() {
        Site site = Site.of("c", "a-F", BASES, true, 101, 1, BASES.substring(0, 19) + "N", BASES);
        assertEquals(1, site.mismatches());
        assertEquals(3, site.threePrimePenalty(5)); // on the last base, a T
    }

    @Test
    void basesBeyondTheEndOfTheSequenceDoNotPair() {
        // The oligo's first two bases lie before the sequence's first: bases 3 to 20 are on it.
        Site five = Site.of("c", "a-F", BASES, true, 1, 3, BASES.substring(2), BASES.substring(2));
        assertEquals(2, five.fivePrimeUncovered());
        assertEquals(2, five.fivePrimeUnpairedBases());
        assertEquals(0, five.primerMismatches());
        assertEquals(-1, five.fivePrimeTerminus());
        assertEquals(-1, five.fullStart());
        assertEquals(18, five.fullEnd());
        // Its last two lie past the sequence's last, 118: mismatches at its 3' end.
        Site three = Site.of("c", "a-F", BASES, true, 101, 1, BASES.substring(0, 18), BASES.substring(0, 18));
        assertEquals(2, three.threePrimeUncovered());
        assertEquals(2, three.primerMismatches());
        assertEquals(120, three.fullEnd());
        assertEquals(20, three.toSequenceEnd(120));
        // On the minus strand the 3' end is on the left.
        Site minus = Site.of("c", "a-R", BASES, false, 1, 1, BASES.substring(2), BASES.substring(2));
        assertFalse(minus.plus());
        assertEquals(2, minus.threePrimeUncovered());
        assertEquals(-1, minus.fullStart());
        assertEquals(18, minus.fivePrimeTerminus());
        assertEquals(18, minus.toSequenceEnd(500));
    }

    @Test
    void whereTheOligoPairsAgainIsThePlaceNextToItsLastMismatch() {
        // Every base pairs: no such place.
        assertEquals(Integer.MIN_VALUE, Site.of("c", "a-F", BASES, true, 101, 1, BASES, BASES)
                .pairsAgainAfterLastMismatch());
        // A mismatch at the oligo's base 4, on the sequence's 104: it pairs again from 105 on the plus strand,
        // and from 103 on the minus strand, whose 3' end is on the left.
        String template = "ACGAACGTACGTACGTACGT";
        assertEquals(105, Site.of("c", "a-F", BASES, true, 101, 1, template, BASES).pairsAgainAfterLastMismatch());
        assertEquals(103, Site.of("c", "a-R", BASES, false, 101, 1, template, BASES).pairsAgainAfterLastMismatch());
    }

    @Test
    void mismatchesInAPrimersFirstBasesAreCountedApart() {
        // Mismatches at the oligo's bases 2 and 12: with its first 5 bases free, one is a 5' base that does not
        // pair, and one a mismatch.
        String template = "AGGTACGTACGAACGTACGT";
        Site site = Site.of("c", "a-F", BASES, true, 101, 1, template, BASES);
        assertEquals(2, site.primerMismatches());
        assertEquals(0, site.fivePrimeUnpairedBases());
        Site primer = site.withFivePrimeFree(5);
        assertEquals(1, primer.fivePrimeFree());
        assertEquals(1, primer.primerMismatches());
        assertEquals(1, primer.fivePrimeUnpairedBases());
        assertEquals(2, primer.alignedMismatches());
        assertEquals(primer, primer.withFivePrimeFree(5));
    }

    @Test
    void aGapAtTheEdgeOfTheFivePrimeAllowanceCountsTheSameOnBothStrands() {
        // A template base between oligo bases 5 and 6, with 5 free 5' bases: free on the plus strand, counted on
        // the minus strand. Counted at the oligo base on its 3' side (6) on both, it counts on both.
        String plusTemplate = BASES.substring(0, 5) + "G" + BASES.substring(5);
        String plusOligo = BASES.substring(0, 5) + "-" + BASES.substring(5);
        Site plus = Site.of("c", "a-F", BASES, true, 101, 1, plusTemplate, plusOligo);
        // On the minus strand the alignment runs from oligo base 20 down: the gap comes after 15 oligo bases.
        String minusTemplate = BASES.substring(0, 15) + "G" + BASES.substring(15);
        String minusOligo = BASES.substring(0, 15) + "-" + BASES.substring(15);
        Site minus = Site.of("c", "a-F", BASES, false, 101, 1, minusTemplate, minusOligo);

        assertEquals(1, plus.alignedMismatchesPast(5));
        assertEquals(1, minus.alignedMismatchesPast(5));
        assertEquals(0, plus.alignedMismatchesPast(6));
        assertEquals(0, minus.alignedMismatchesPast(6));
    }
}
