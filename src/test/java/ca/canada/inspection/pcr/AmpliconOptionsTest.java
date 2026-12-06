package ca.canada.inspection.pcr;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AmpliconOptionsTest {

    @Test
    void theDefaultsAreTheDocumentedOnes() {
        AmpliconOptions options = AmpliconOptions.defaults();
        assertEquals(5, options.threePrimeWindow());
        assertEquals(0, options.maxThreePrimePenalty());
        assertEquals(0, options.minAmpliconLength());
        assertEquals(5000, options.maxAmpliconLength());
        assertSame(TmGate.DEFAULT, options.tmGate());
        assertEquals(5, AmpliconOptions.FIVE_PRIME_FREE);
        assertEquals(0, options.threePrimeFlagPenalty()); // since 3.1.1: the call is not judged yet
        assertFalse(options.flagsAny());
        assertTrue(options.strictThreePrime().isEmpty());
    }

    @Test
    void theFlagLineKeepsWhatTheThreePrimeRuleAloneRefusesUpToIt() {
        AmpliconOptions options = AmpliconOptions.builder().threePrimeFlagPenalty(3).build();
        assertTrue(options.flagsAny());
        assertFalse(options.flags("a-F", 0), "accepted by the 3' rule");
        assertTrue(options.flags("a-F", 1) && options.flags("a-R", 3));
        assertFalse(options.flags("a-F", 4), "above the line");
        assertFalse(options.flags("a-P", 2), "a probe does not extend");
        assertTrue(options.flagsSitesOf("a-F") && !options.flagsSitesOf("a-P"));
        // An ID without a role is its own assay.
        assertTrue(options.flagsSitesOf("loose"));

        // An assay that declares 3p=strict is never flagged; the others are.
        AmpliconOptions strict = options.withStrictThreePrime(java.util.Set.of("a"));
        assertFalse(strict.flags("a-F", 2) || strict.flagsSitesOf("a-R"));
        assertTrue(strict.flags("b-F", 2));
        assertEquals(java.util.Set.of("a"), strict.strictThreePrime());
        assertEquals(java.util.Set.of("a"), strict.withTmGate(TmGate.at(55)).strictThreePrime(), "kept");

        // Off: a line of 0, or at or below --3p-penalty; and without a line, as the reads take it in 3.1.
        AmpliconOptions off = options.withoutThreePrimeFlag();
        assertEquals(0, off.threePrimeFlagPenalty());
        assertFalse(off.flagsAny() || off.flags("a-F", 1));
        assertSame(off, off.withoutThreePrimeFlag());
        assertFalse(AmpliconOptions.builder().threePrimePenalty(3).build().flagsAny());
        assertTrue(AmpliconOptions.builder().threePrimeFlagPenalty(3).threePrimePenalty(1).build().flags("a-F", 2));
        assertFalse(AmpliconOptions.builder().threePrimeFlagPenalty(3).threePrimePenalty(1).build().flags("a-F", 1),
                "accepted");
        // The constructor of 3.0's fields gives no line.
        assertEquals(0, new AmpliconOptions(5, 0, 0, 5000, TmGate.DEFAULT).threePrimeFlagPenalty());
        assertThrows(IllegalArgumentException.class,
                () -> AmpliconOptions.builder().threePrimeFlagPenalty(-1).build());
    }

    @Test
    void negativeValuesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AmpliconOptions(-1, 0, 0, 5000, TmGate.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> new AmpliconOptions(5, -1, 0, 5000, TmGate.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> new AmpliconOptions(5, 0, -1, 5000, TmGate.DEFAULT));
        assertThrows(IllegalArgumentException.class, () -> new AmpliconOptions(5, 0, 0, -1, TmGate.DEFAULT));
    }

    @Test
    void theTmRuleIsAlwaysOn() {
        assertThrows(IllegalArgumentException.class, () -> new AmpliconOptions(5, 0, 0, 5000, null));
        TmGate at55 = TmGate.at(55);
        assertSame(at55, AmpliconOptions.defaults().withTmGate(at55).tmGate());
    }

    @Test
    void minAboveMaxIsRejectedUnlessMaxIsUnlimited() {
        assertThrows(IllegalArgumentException.class, () -> AmpliconOptions.builder().minLength(600).maxLength(500).build());
        // max = 0 means unlimited, so any min is allowed.
        assertEquals(600, AmpliconOptions.builder().minLength(600).maxLength(0).build().minAmpliconLength());
    }
}
