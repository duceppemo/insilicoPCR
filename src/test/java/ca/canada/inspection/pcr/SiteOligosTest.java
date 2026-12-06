package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.Candidate;
import ca.canada.inspection.finder.SiteFinder;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SiteOligosTest {

    /** Options with the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static AmpliconOptions.Builder flagging() {
        return AmpliconOptions.builder().threePrimeFlagPenalty(3);
    }

    private static final TmGate GATE = TmGate.DEFAULT;

    @Test
    void aPrimerIsAnchoredWhenTheRuleAsksItsLastBasesToPair() {
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("toxA-F", "tttcctcatgcaattcaaaacc");
        sequences.put("toxA-R", "ATGTCCGTAATGTAGGCGAAA");
        sequences.put("toxA-P", "TCAGGACCTAACCTGAGGTAAACC");
        PrimerPanel panel = PrimerPanel.of(sequences);

        List<SiteFinder.Oligo> byDefault = SiteOligos.of(panel, AmpliconOptions.defaults());
        assertEquals(List.of("toxA-F", "toxA-R", "toxA-P"), byDefault.stream().map(SiteFinder.Oligo::id).toList());
        assertEquals("TTTCCTCATGCAATTCAAAACC", byDefault.getFirst().sequence());
        assertEquals(List.of(true, true, false), byDefault.stream().map(SiteFinder.Oligo::anchored).toList());

        // A 3' rule that takes a mismatch, or looks at fewer bases than the anchor, anchors nothing.
        assertFalse(SiteOligos.of(panel, flagging().threePrimePenalty(1).build()).getFirst().anchored());
        assertFalse(SiteOligos.of(panel, flagging().threePrimeWindow(4).build()).getFirst().anchored());
    }

    @Test
    void anAssaysOligosAreAGroupAndItsProbeIsHeldByThePrimerSitesTheRulesAccept() {
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("toxA-F", "TTTCCTCATGCAATTCAAAACC");
        sequences.put("toxA-R", "ATGTCCGTAATGTAGGCGAAA");
        sequences.put("toxA-P", "TCAGGACCTAACCTGAGGTAAACC");
        sequences.put("stx-F_0", "GATTCAGGCTTACCGTGACATC");
        sequences.put("stx-F_1", "GATTCAGGCTTACCGTGACATT");
        sequences.put("stx-R", "CTGAAGTCGGACTACCTGGTGA");
        sequences.put("control", "ACGGTTCAGGTCAAGTCCATCGTA");
        PrimerPanel panel = PrimerPanel.of(sequences);
        AmpliconOptions options = flagging().build();

        List<SiteFinder.Oligo> oligos = SiteOligos.of(panel, options);
        assertEquals(List.of(0, 0, 0, 1, 1, 1, -1), oligos.stream().map(SiteFinder.Oligo::group).toList());
        assertEquals(List.of(false, false, true, false, false, false, false),
                oligos.stream().map(SiteFinder.Oligo::inner).toList());

        // The reach: the longest product and the two longest oligos; any distance without a longest product.
        SiteFinder.Inner inner = SiteOligos.inner(oligos, panel, options, false);
        assertEquals(5_000 + 2 * 24, inner.reach());
        assertFalse(inner.everywhere());
        // With a flag line, what holds a site without it is asked apart (a reading passing the 3' rule before a
        // flagged one, since 3.1); without one, it is what holds a site.
        org.junit.jupiter.api.Assertions.assertNotSame(inner.holds(), inner.strictly());
        SiteFinder.Inner noFlag = SiteOligos.inner(oligos, panel, options.withoutThreePrimeFlag(), false);
        org.junit.jupiter.api.Assertions.assertSame(noFlag.holds(), noFlag.strictly());
        assertEquals(0, SiteOligos.inner(oligos, panel, flagging().maxLength(0).build(), true).reach());
        assertTrue(SiteOligos.inner(oligos, panel, options, true).everywhere());

        // A primer's site holds its probe when the run would accept it: its Tm, and its 3' end.
        String primer = "TTTCCTCATGCAATTCAAAACC";
        assertTrue(inner.holds().test(new Candidate(0, true, 101, 122, 1, 22, primer, primer, 22, 0, 0, 63)));
        String oneOff = "GTTCCTCATGCAATTCAAAACC";
        assertTrue(inner.holds().test(new Candidate(0, true, 101, 122, 1, 22, oneOff, primer, 21, 1, 0, 60)),
                "a mismatch on the 5' base");
        String manyOff = "TTAGCTGATGGAAATCAAAACC";
        assertFalse(inner.holds().test(new Candidate(0, true, 101, 122, 1, 22, manyOff, primer, 16, 6, 0, 18)),
                "a site that melts far below the minimum");
        String endOff = "TTTCCTCATGCAATTCAAAACA";
        assertFalse(inner.holds().test(new Candidate(0, true, 101, 122, 1, 22, endOff, primer, 21, 1, 0, 60)),
                "a site whose 3' base does not pair");
    }

    @Test
    void anOligosFloorIsHowFarItIsFromMeltingAtTheMinimumWhereItIsAligned() {
        String primer = "TTTCCTCATGCAATTCAAAACC";
        int n = primer.length();
        double perfect = GATE.perfectTm(primer);
        // The oligo on its perfect site: every base faces its own, on the one line of an alignment without indel.
        java.util.function.IntBinaryOperator site = (position, line) -> line == 0 && position >= 1 && position <= n
                ? SiteFinder.code(primer.charAt(position - 1)) : 4;
        assertTrue(SiteOligos.floor(primer, GATE, perfect - 1).shortOf(site, 0, 0, 0, 0) <= 0);
        assertTrue(SiteOligos.floor(primer, GATE, perfect + 5).shortOf(site, 0, 0, 0, 0) > 0);
        // Only its last 8 bases pair: far from melting at the minimum of a run.
        java.util.function.IntBinaryOperator end = (position, line) -> line == 0 && position > n - 8 && position <= n
                ? SiteFinder.code(primer.charAt(position - 1)) : 4;
        SiteFinder.Floor floor = SiteOligos.floor(primer, GATE, GATE.minimumTm());
        double ofTheEnd = floor.shortOf(end, 0, 0, 0, Double.POSITIVE_INFINITY);
        assertTrue(ofTheEnd > 0);
        // Its last 14 bases: nearer, and still short of it. Asked only whether it is beyond the first, any
        // value above that one will do.
        java.util.function.IntBinaryOperator more = (position, line) -> line == 0 && position > n - 14 && position <= n
                ? SiteFinder.code(primer.charAt(position - 1)) : 4;
        double ofMore = floor.shortOf(more, 0, 0, 0, Double.POSITIVE_INFINITY);
        assertTrue(ofMore > 0 && ofMore < ofTheEnd, ofMore + " and " + ofTheEnd);
        assertTrue(floor.shortOf(end, 0, 0, 0, ofMore) > ofMore);
        // An oligo that melts too low on its own perfect site: no site of it passes.
        String cold = "ATTATTAATTATATTA";
        java.util.function.IntBinaryOperator coldSite = (position, line) -> position >= 1 && position <= cold.length()
                ? SiteFinder.code(cold.charAt(position - 1)) : 4;
        assertTrue(GATE.perfectTm(cold) < GATE.minimumTm() - 10);
        assertTrue(SiteOligos.floor(cold, GATE, GATE.minimumTm()).shortOf(coldSite, 0, 0, 0, 0) > 0);
    }

    /**
     * What the finder's completeness rests on: of all the places it aligns an oligo at, the floor says no to
     * none the run accepts. That follows from how a site's Tm is worked out ({@link
     * ca.canada.inspection.thermo.MeltingBound}); here it is checked through the finder itself, the floor asked
     * about each place and the run's own test ({@link BlastHitParser#parse}) applied to all of them: random DNA
     * with the oligos' sites planted in it, changed every way (substitutions, insertions, deletions).
     */
    @Test
    void theFloorSaysNoToNoSiteTheRunAccepts() {
        // Primers under the default 3' rule, at two annealing temperatures; then a rule that takes any 3' end, the
        // oligos looked up by all their words.
        int[] defaults = floorAgainstTheRun(20261130, 12, 150_000, true, 60);
        assertTrue(defaults[1] > 100, "sites the run accepts: " + defaults[1]);
        assertTrue(defaults[2] > 15, "accepted sites with an indel: " + defaults[2]);
        // Few other places pass, and most of those are planted sites changed too much: the sites whose Tm is
        // worked out for nothing.
        assertTrue(defaults[3] * 10 < defaults[0], defaults[3] + " of " + defaults[0] + " places pass the floor");
        assertTrue(floorAgainstTheRun(20261131, 12, 100_000, true, 50)[1] > 60);
        assertTrue(floorAgainstTheRun(20261132, 6, 40_000, false, 60)[1] > 40);
    }

    /**
     * What an oligo's best site in {@code report_no_product.tsv} rests on: of all the places the finder aligns an
     * oligo at, the highest-melting ones the run rejects are in its table, proposed or kept as the oligo's
     * nearest, and those kept are put at the degrees their Tm, as the run works it out, is below the minimum.
     */
    @Test
    void thePlacesKeptForAnOligosBestSiteAreTheHighestMeltingOfAllThoseAligned() {
        int kept = 0;
        for (boolean defaultEnd : new boolean[]{true, false}) {
            Random random = new Random(defaultEnd ? 20261133 : 20261134);
            TmGate gate = TmGate.DEFAULT;
            AmpliconOptions options = (defaultEnd ? flagging() : flagging().threePrimePenalty(99)).build();
            Map<String, String> sequences = new LinkedHashMap<>();
            while (sequences.size() < (defaultEnd ? 6 : 3)) {
                String oligo = random(random, 18 + random.nextInt(9));
                if (gate.perfectTm(oligo) >= 57 && gate.perfectTm(oligo) <= 70) {
                    sequences.put("p" + sequences.size() + "-F", oligo);
                }
            }
            PrimerPanel panel = PrimerPanel.of(sequences);
            List<SiteFinder.Oligo> oligos = SiteOligos.of(panel, options);
            List<SiteFinder.Oligo> all = oligos.stream().map(oligo -> new SiteFinder.Oligo(oligo.id(), oligo.sequence(),
                    oligo.anchored(), 0, oligo.group(), oligo.inner())).toList();
            // Sites changed a little too much to be accepted, some with a mismatch at the 3' end, in random DNA.
            int bases = defaultEnd ? 60_000 : 20_000;
            StringBuilder dna = new StringBuilder(random(random, bases));
            for (int planted = 0; planted < 40; planted++) {
                String oligo = oligos.get(random.nextInt(oligos.size())).sequence();
                StringBuilder site = new StringBuilder(random.nextBoolean() ? oligo : Dna.reverseComplement(oligo));
                for (int changes = 3 + random.nextInt(4); changes > 0; changes--) {
                    change(random, site, random.nextInt(site.length()));
                }
                int at = 100 + random.nextInt(bases - 200);
                dna.replace(at, at + site.length(), site.toString());
            }
            byte[] codes = new byte[dna.length()];
            for (int i = 0; i < codes.length; i++) {
                codes[i] = (byte) SiteFinder.code(dna.charAt(i));
            }
            // Every place aligned, with its Tm as the run works it out.
            List<Candidate> aligned = new ArrayList<>();
            new SiteFinder(all).scan().scan(codes, codes.length, false, 0, 0, codes.length, aligned::add);
            // What the run's table holds: the sites proposed, and the places kept.
            List<Candidate> table = new ArrayList<>();
            SiteFinder.Scan scan = new SiteFinder(oligos).scan();
            scan.scan(codes, codes.length, false, 0, 0, codes.length, table::add);
            int fewest = Integer.MAX_VALUE;
            for (SiteFinder.NearMiss miss : scan.nearMisses()) {
                SiteFinder.Oligo oligo = oligos.get(miss.site().oligo());
                if (miss.kept() != SiteFinder.Kept.NEAREST) {
                    continue; // the places most like the oligo, kept beside these by their differences
                }
                if (miss.endPairs()) {
                    assertEquals(gate.minimumTm() - siteTm(oligo, miss.site(), panel, gate), miss.shortOf(), 1e-9,
                            () -> oligo.sequence() + " at " + miss.site());
                    kept++;
                } else {
                    // Where a primer's last bases do not pair, the 3' rule rejects the place whatever its Tm:
                    // those kept are the ones that differ least from the primer.
                    assertEquals(differences(miss.site()), miss.shortOf());
                    fewest = Math.min(fewest, differences(miss.site()));
                }
                assertTrue(miss.shortOf() > 0);
                table.add(miss.site());
            }
            if (defaultEnd) {
                assertEquals(aligned.stream().filter(site -> !lastBasesPair(site)).mapToInt(SiteOligosTest::differences)
                        .min().orElseThrow(), fewest);
            }
            for (int o = 0; o < oligos.size(); o++) {
                SiteFinder.Oligo oligo = oligos.get(o);
                int number = o;
                List<Candidate> rejected = aligned.stream().filter(site -> site.oligo() == number).distinct()
                        .filter(site -> !defaultEnd || lastBasesPair(site))
                        .filter(site -> siteTm(oligo, site, panel, gate) < gate.minimumTm())
                        .sorted(java.util.Comparator.comparingDouble((Candidate site) -> siteTm(oligo, site, panel, gate))
                                .reversed()).limit(SiteFinder.NEAR_MISSES).toList();
                assertEquals(SiteFinder.NEAR_MISSES, rejected.size());
                for (Candidate site : rejected) {
                    assertTrue(table.contains(site), () -> "not in the table: " + oligo.sequence() + " at " + site
                            + ", Tm " + siteTm(oligo, site, panel, gate));
                }
            }
        }
        assertTrue(kept >= 27, "places kept: " + kept);
    }

    /** Whether the last 5 bases of a whole oligo pair in its alignment, without an indel. */
    private static boolean lastBasesPair(Candidate site) {
        int columns = site.templateAligned().length();
        String template = site.plus() ? site.templateAligned().substring(columns - 5) : site.templateAligned().substring(0, 5);
        String oligo = site.plus() ? site.oligoAligned().substring(columns - 5) : site.oligoAligned().substring(0, 5);
        return template.equals(oligo) && !template.contains("-");
    }

    /** As the finder counts them: 2 for a mismatch, 3 for each base of an indel. */
    private static int differences(Candidate site) {
        return 2 * site.mismatches() + 3 * site.gaps();
    }

    /** A place's Tm as the run works it out for the site it makes of it. */
    private static double siteTm(SiteFinder.Oligo oligo, Candidate site, PrimerPanel panel, TmGate gate) {
        return gate.siteTm(SiteTable.site("dna", oligo, site, panel));
    }

    /** @return places aligned, sites the run accepts, those of them with an indel, places the floor passes */
    private static int[] floorAgainstTheRun(long seed, int primers, int bases, boolean defaultEnd, double annealTemp) {
        Random random = new Random(seed);
        TmGate gate = TmGate.at(annealTemp);
        AmpliconOptions options = (defaultEnd ? flagging() : flagging().threePrimePenalty(99)).build().withTmGate(gate);
        Map<String, String> sequences = new LinkedHashMap<>();
        while (sequences.size() < primers) {
            String oligo = random(random, 18 + random.nextInt(11));
            double perfect = gate.perfectTm(oligo);
            if (perfect >= annealTemp - 3 && perfect <= annealTemp + 14) {
                sequences.put("p" + sequences.size() + "-F", oligo);
            }
        }
        PrimerPanel panel = PrimerPanel.of(sequences);
        List<SiteFinder.Oligo> oligos = SiteOligos.of(panel, options);
        // The same oligos, every place they are aligned at proposed, and what their floor said of it kept.
        boolean[] said = new boolean[1];
        List<SiteFinder.Oligo> asked = new ArrayList<>();
        for (SiteFinder.Oligo oligo : oligos) {
            asked.add(new SiteFinder.Oligo(oligo.id(), oligo.sequence(), oligo.anchored(),
                    (facing, low, high, score, beyond) -> {
                        said[0] = oligo.floor().shortOf(facing, low, high, score, 0) <= 0;
                        return 0;
                    }, oligo.group(), oligo.inner()));
        }
        StringBuilder dna = new StringBuilder(random(random, bases));
        for (int planted = 0; planted < bases / 400; planted++) {
            String oligo = oligos.get(random.nextInt(primers)).sequence();
            StringBuilder site = new StringBuilder(random.nextBoolean() ? oligo : Dna.reverseComplement(oligo));
            for (int changes = random.nextInt(5) == 0 ? 0 : 1 + random.nextInt(4); changes > 0; changes--) {
                int at = random.nextInt(site.length());
                switch (random.nextInt(6)) {
                    case 0 -> site.deleteCharAt(at);
                    case 1 -> site.insert(at, "ACGT".charAt(random.nextInt(4)));
                    default -> change(random, site, at);
                }
            }
            int at = random.nextInt(bases - 100);
            dna.replace(at, at + site.length(), site.toString());
        }
        byte[] codes = new byte[dna.length()];
        for (int i = 0; i < codes.length; i++) {
            codes[i] = (byte) SiteFinder.code(dna.charAt(i));
        }
        int[] counts = new int[4];
        new SiteFinder(asked).scan().scan(codes, codes.length, false, 0, 0, codes.length, site -> {
            SiteFinder.Oligo oligo = oligos.get(site.oligo());
            if (site.oligoFrom() > 1 || site.oligoTo() < oligo.sequence().length()) {
                return; // cut by the sequence's end: proposed on what the bases past the end could be
            }
            boolean passes = said[0];
            boolean accepted = SiteRules.accepts(SiteTable.site("dna", oligo, site, panel), options);
            assertTrue(passes || !accepted, () -> "the floor says no to " + oligo.sequence() + " at " + site);
            counts[0]++;
            counts[1] += accepted ? 1 : 0;
            counts[2] += accepted && site.gaps() > 0 ? 1 : 0;
            counts[3] += passes ? 1 : 0;
        });
        return counts;
    }

    private static void change(Random random, StringBuilder site, int at) {
        char now;
        do {
            now = "ACGT".charAt(random.nextInt(4));
        } while (now == site.charAt(at));
        site.setCharAt(at, now);
    }

    private static String random(Random random, int length) {
        StringBuilder bases = new StringBuilder();
        for (int i = 0; i < length; i++) {
            bases.append("ACGT".charAt(random.nextInt(4)));
        }
        return bases.toString();
    }
}
