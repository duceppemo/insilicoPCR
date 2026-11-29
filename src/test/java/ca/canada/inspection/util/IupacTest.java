package ca.canada.inspection.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IupacTest {

    @Test
    void aDegenerateCodeStandsForItsBasesInTheOrderTheyAreNumbered() {
        assertEquals("AG", Iupac.bases('R'));
        assertEquals("TC", Iupac.bases('Y'));
        assertEquals("ATCG", Iupac.bases('N'));
        assertEquals("A", Iupac.bases('A'));
        for (char letter : "RYSWKMBDHVN".toCharArray()) {
            assertTrue(Iupac.isDegenerate(letter));
            assertTrue(Iupac.bases(letter).length() > 1 && Iupac.bases(letter).chars().distinct().count()
                    == Iupac.bases(letter).length(), "the bases of " + letter);
        }
        for (char letter : "ACGTUX-acgtn".toCharArray()) {
            assertFalse(Iupac.isDegenerate(letter), String.valueOf(letter));
        }
        assertFalse(Iupac.isDegenerate('\u00e9'));
    }

    @Test
    void anOligosSequencesAreNumberedFromItsFivePrimeEnd() {
        assertFalse(Iupac.isDegenerate("ACGT"));
        assertTrue(Iupac.isDegenerate("ACRT"));
        assertEquals(List.of("ACGT"), Iupac.expand("ACGT"));
        // The degenerate base nearest the 5' end changes slowest: R is A then G, Y is T then C.
        assertEquals(List.of("TTGACAAT", "TTGACAAC", "TTGGCAAT", "TTGGCAAC"), Iupac.expand("TTGRCAAY"));
        assertEquals(4, Iupac.sequences("TTGRCAAY"));
        assertEquals(1, Iupac.sequences("ACGT"));
        assertEquals(12, Iupac.sequences("NAB"));
        assertEquals(Long.MAX_VALUE, Iupac.sequences("N".repeat(40)));
    }
}
