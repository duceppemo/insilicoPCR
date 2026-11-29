package ca.canada.inspection.thermo;

import ca.canada.inspection.thermo.Thal.Args;
import ca.canada.inspection.thermo.Thal.Result;
import ca.canada.inspection.thermo.Thal.Type;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MeltingBoundTest {

    private static final double R = 1.9872;
    /** The reaction of a run by default, and others: no magnesium, little salt, 1 M, much oligo. */
    private static final double[][] REACTIONS = {{50, 3, 0.8, 250}, {50, 0, 0.8, 50}, {10, 0, 0, 50},
            {1000, 0, 0, 500}, {50, 1.5, 0.6, 1000}};
    /** From where some loops lower the free energy to above any annealing temperature, °C. */
    private static final double[] TEMPERATURES = {5, 20, 37, 50, 55, 60, 65, 72, 90};

    private static Args reaction(double[] of) {
        return new Args(Type.ANY, Thal.MAX_LOOP, of[0], of[1], of[2], of[3], Thal.TEMP_KELVIN);
    }

    /**
     * The argument's two halves, on every duplex {@code thal} reports for oligos placed on their sites changed
     * every way, and on unrelated strands: the limit is never above the duplex's own free energy at the
     * temperature (to the last decimal: on some it is that free energy, so the parts are given what {@code thal}
     * gives them), and no duplex that melts at the temperature is said not to.
     */
    @Test
    void theLimitIsNeverAboveTheFreeEnergyOfTheDuplexThalReports() {
        Random random = new Random(20261129);
        int duplexes = 0;
        int melting = 0;
        int saidNo = 0;
        double closest = Double.POSITIVE_INFINITY;
        for (int oligos = 0; oligos < 1_500; oligos++) {
            int length = 12 + random.nextInt(24);
            String oligo = random(random, length);
            double[] reaction = REACTIONS[random.nextInt(REACTIONS.length)];
            double celsius = TEMPERATURES[random.nextInt(TEMPERATURES.length)];
            Args args = reaction(reaction);
            MeltingBound bound = new MeltingBound(oligo, celsius, args);
            double concentration = R * Math.log(reaction[3] / 4000000000.0);
            for (int sites = 0; sites < 20; sites++) {
                String site = site(random, oligo);
                String strand = reverseComplement(site);
                // The lines an alignment from end to end spans, and sometimes a few more on either side.
                int low = Math.min(length, strand.length()) + 1 - random.nextInt(3) * random.nextInt(2);
                int high = Math.max(length, strand.length()) + 1 + random.nextInt(3) * random.nextInt(2);
                Result placed = Thal.placed(oligo, strand, low, high, args);
                double least = bound.least(strand, low, high);
                boolean can = bound.canMelt(strand, low, high);
                assertEquals(least <= MeltingBound.TOLERANCE, can);
                if (!can) {
                    saidNo++;
                }
                if (!placed.found() || placed.dH() >= 0 || Thal.symmetryThermo(oligo)) {
                    continue;
                }
                duplexes++;
                double free = placed.dH() - (celsius + Thal.ABSOLUTE_ZERO) * (placed.dS() + concentration);
                String what = oligo + " on " + strand + ", lines " + low + " to " + high + ", at " + celsius + " °C";
                assertTrue(least <= free + 1e-6, () -> what + ": limit " + least + ", thal " + free);
                closest = Math.min(closest, free - least);
                if (placed.tm() >= celsius) {
                    melting++;
                    assertTrue(can, what + ": melts at " + placed.tm());
                }
            }
        }
        assertTrue(duplexes > 25_000, "duplexes: " + duplexes);
        assertTrue(melting > 5_000, "duplexes that melt at the temperature: " + melting);
        assertTrue(saidNo > 5_000, "places said not to melt: " + saidNo);
        assertTrue(closest < 1e-3, "the limit is reached by some duplex: " + closest);
    }

    @Test
    void aPerfectSiteCanMeltBelowItsTmAndNotFarAboveIt() {
        String oligo = "GATTCAGGCTTACCGTGACATC";
        String strand = reverseComplement(oligo);
        Args args = reaction(REACTIONS[0]);
        int line = oligo.length() + 1;
        double tm = Thal.placed(oligo, strand, line, line, args).tm();
        assertTrue(new MeltingBound(oligo, tm - 0.01, args).canMelt(strand, line, line));
        assertFalse(new MeltingBound(oligo, tm + 5, args).canMelt(strand, line, line));
        // On another line the oligo does not lie on its site: a few chance pairs.
        assertFalse(new MeltingBound(oligo, tm - 20, args).canMelt(strand, line + 7, line + 7));
        // A strand with which nothing pairs, and none at all.
        MeltingBound bound = new MeltingBound(oligo, 20, args);
        assertEquals(Double.POSITIVE_INFINITY, bound.least("N".repeat(22), line, line));
        assertFalse(bound.canMelt("", 1, 1));
        assertFalse(bound.canMelt(oligo, line, line), "the oligo's own sequence is not its complement");
    }

    /** What the test is for: of the places a finder aligns a primer at by its last bases, few pass. */
    @Test
    void fewPlacesThatHoldOnlyAPrimersLastBasesPass() {
        Random random = new Random(7);
        Args args = reaction(REACTIONS[0]);
        int passed = 0;
        int places = 0;
        for (int oligos = 0; oligos < 200; oligos++) {
            String oligo = random(random, 18 + random.nextInt(11));
            int length = oligo.length();
            double tm = Thal.placed(oligo, reverseComplement(oligo), length + 1, length + 1, args).tm();
            if (tm < 57 || tm > 64) {
                continue;
            }
            MeltingBound bound = new MeltingBound(oligo, 55, args);
            for (int sites = 0; sites < 100; sites++) {
                String site = random(random, length - 5 + random.nextInt(3) - 1) + oligo.substring(length - 5);
                places++;
                if (bound.canMelt(reverseComplement(site), Math.min(length, site.length()) + 1,
                        Math.max(length, site.length()) + 1)) {
                    passed++;
                }
            }
        }
        assertTrue(places > 2_000, "places: " + places);
        assertTrue(passed * 100 < places, passed + " of " + places + " places pass");
    }

    @Test
    void loopsOtherThanASingleMismatchRaiseTheFreeEnergyAtAnnealingTemperatures() {
        ThalParameters parameters = ThalParameters.defaults();
        double salt = Thal.saltCorrectS(50, 3, 0.8);
        for (double celsius = 25; celsius <= 100; celsius += 5) {
            double least = MeltingBound.otherLoops(parameters, celsius + Thal.ABSOLUTE_ZERO, salt);
            assertTrue(least > 0, "at " + celsius + " °C: " + least);
        }
        // Not in the cold, where the limit comes from the chains alone (the first test, at 5 °C).
        assertTrue(MeltingBound.otherLoops(parameters, Thal.ABSOLUTE_ZERO, salt) < 0);
    }

    /** The oligo's site as it is, changed here and there (substitutions, indels, an N), or mostly another sequence. */
    private static String site(Random random, String oligo) {
        int length = oligo.length();
        int kind = random.nextInt(6);
        StringBuilder site = new StringBuilder(oligo);
        if (kind == 5) {
            site = new StringBuilder(random(random, length + random.nextInt(5) - 2));
            int kept = Math.min(site.length(), random.nextInt(length));
            return site.replace(site.length() - kept, site.length(), oligo.substring(length - kept)).toString();
        }
        for (int changes = kind == 0 ? 0 : 1 + random.nextInt(kind * 2); changes > 0; changes--) {
            int at = random.nextInt(site.length());
            int what = random.nextInt(8);
            if (what == 0 && site.length() > 6) {
                site.deleteCharAt(at);
            } else if (what == 1) {
                site.insert(at, "ACGT".charAt(random.nextInt(4)));
            } else {
                site.setCharAt(at, "ACGTN".charAt(random.nextInt(what == 2 ? 5 : 4)));
            }
        }
        return site.toString();
    }

    private static String random(Random random, int length) {
        StringBuilder bases = new StringBuilder();
        for (int i = 0; i < length; i++) {
            bases.append("ACGT".charAt(random.nextInt(4)));
        }
        return bases.toString();
    }

    private static String reverseComplement(String sequence) {
        StringBuilder reverse = new StringBuilder();
        for (int i = sequence.length() - 1; i >= 0; i--) {
            char base = sequence.charAt(i);
            reverse.append(base == 'A' ? 'T' : base == 'C' ? 'G' : base == 'G' ? 'C' : base == 'T' ? 'A' : 'N');
        }
        return reverse.toString();
    }
}
