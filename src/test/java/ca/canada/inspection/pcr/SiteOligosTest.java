package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.Site;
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
        assertFalse(SiteOligos.of(panel, AmpliconOptions.builder().threePrimePenalty(1).build()).getFirst().anchored());
        assertFalse(SiteOligos.of(panel, AmpliconOptions.builder().threePrimeWindow(4).build()).getFirst().anchored());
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
        AmpliconOptions options = AmpliconOptions.defaults().withPlacedSites(true);

        List<SiteFinder.Oligo> oligos = SiteOligos.of(panel, options);
        assertEquals(List.of(0, 0, 0, 1, 1, 1, -1), oligos.stream().map(SiteFinder.Oligo::group).toList());
        assertEquals(List.of(false, false, true, false, false, false, false),
                oligos.stream().map(SiteFinder.Oligo::inner).toList());

        // The reach: the longest product and the two longest oligos; any distance without a longest product.
        SiteFinder.Inner inner = SiteOligos.inner(oligos, panel, options, false);
        assertEquals(5_000 + 2 * 24, inner.reach());
        assertFalse(inner.everywhere());
        assertEquals(0, SiteOligos.inner(oligos, panel, AmpliconOptions.builder().maxLength(0).build(), true).reach());
        assertTrue(SiteOligos.inner(oligos, panel, options, true).everywhere());

        // A primer's site holds its probe when the run would accept it: its Tm, and its 3' end.
        String primer = "TTTCCTCATGCAATTCAAAACC";
        assertTrue(inner.holds().test(new Site(0, true, 101, 122, 1, 22, primer, primer, 22, 0, 0, 63)));
        String oneOff = "GTTCCTCATGCAATTCAAAACC";
        assertTrue(inner.holds().test(new Site(0, true, 101, 122, 1, 22, oneOff, primer, 21, 1, 0, 60)),
                "a mismatch on the 5' base");
        String manyOff = "TTAGCTGATGGAAATCAAAACC";
        assertFalse(inner.holds().test(new Site(0, true, 101, 122, 1, 22, manyOff, primer, 16, 6, 0, 18)),
                "a site that melts far below the minimum");
        String endOff = "TTTCCTCATGCAATTCAAAACA";
        assertFalse(inner.holds().test(new Site(0, true, 101, 122, 1, 22, endOff, primer, 21, 1, 0, 60)),
                "a site whose 3' base does not pair");
        // A site cut by the sequence's end is judged by the run with the sequence at hand: it holds.
        assertTrue(inner.holds().test(new Site(0, true, 1, 18, 5, 22, primer.substring(4), primer.substring(4), 18, 0,
                0, 51)));
    }

    @Test
    void aSiteIsWrittenAsALineOfBlastnsTable() {
        SiteFinder.Oligo oligo = new SiteFinder.Oligo("toxA-F", "TTTCCTCATGCAATTCAAAACC", true, 1);
        String reverse = "GGTTTTGAATTGCATGAGGAAA";
        assertEquals("contig_1\ttoxA-F\t22\t0\t0\t0\t63\t22\t22\t101\t122\t" + reverse + "\t22\t1\t" + reverse,
                SiteOligos.line("contig_1", oligo, new Site(0, false, 101, 122, 1, 22, reverse, reverse, 22, 0, 0, 63)));
    }

    @Test
    void theLowestScoreComesFromTheShortestStretchThatMeltsNearTheMinimum() {
        String primer = "TTTCCTCATGCAATTCAAAACC";
        double minimum = GATE.minimumTm();
        int shortest = SiteOligos.shortestStretch(primer, GATE, minimum - SiteOligos.BELOW);
        assertTrue(shortest > 8 && shortest <= primer.length(), "shortest stretch: " + shortest);
        // That stretch melts there, and none a base shorter does.
        boolean some = false;
        for (int start = 0; start + shortest <= primer.length(); start++) {
            String stretch = primer.substring(start, start + shortest);
            some |= GATE.perfectTm(stretch) >= minimum - SiteOligos.BELOW;
        }
        assertTrue(some);
        for (int start = 0; start + shortest - 1 <= primer.length(); start++) {
            String stretch = primer.substring(start, start + shortest - 1);
            assertTrue(GATE.perfectTm(stretch) < minimum - SiteOligos.BELOW, stretch);
        }
        assertEquals(SiteFinder.STACK * (shortest - 1) - SiteOligos.SLACK, SiteOligos.minScore(primer, GATE, minimum));

        // An oligo that melts too low on its own perfect site: no site of it scores enough.
        String cold = "ATTATTAATTATATTA";
        assertEquals(cold.length() + 1, SiteOligos.shortestStretch(cold, GATE, minimum - SiteOligos.BELOW));
        assertEquals(SiteFinder.STACK * cold.length(), SiteOligos.minScore(cold, GATE, minimum));
    }

    /**
     * What the finder's completeness rests on: a site the rules accept (its Tm, and the primer's last bases paired)
     * scores at least what its oligo's floor asks. Random oligos, their sites changed every way that keeps a duplex:
     * scattered mismatches, one stretch left whole, a bubble and a frayed 5' end, a mismatch every few bases, an
     * insertion, a deletion.
     */
    @Test
    void everySiteTheRulesAcceptIsProposed() {
        Random random = new Random(20261128);
        double minimum = GATE.minimumTm();
        int accepted = 0;
        for (int oligos = 0; oligos < 24; oligos++) {
            String oligo;
            double perfect;
            do {
                oligo = random(random, 18 + random.nextInt(13));
                perfect = GATE.perfectTm(oligo);
            } while (perfect < 57 || perfect > 75);
            int n = oligo.length();
            int shortest = SiteOligos.shortestStretch(oligo, GATE, minimum - SiteOligos.BELOW);
            SiteFinder finder = new SiteFinder(List.of(new SiteFinder.Oligo("o-F", oligo, true,
                    SiteOligos.minScore(oligo, GATE, minimum))));
            for (int sites = 0; sites < 120; sites++) {
                StringBuilder site = new StringBuilder(oligo);
                switch (random.nextInt(6)) {
                    case 0 -> {
                        for (int changes = 1 + random.nextInt(8); changes > 0; changes--) {
                            change(random, site, random.nextInt(site.length()));
                        }
                    }
                    case 1 -> {
                        int kept = Math.min(n, Math.max(6, shortest - 3 + random.nextInt(6)));
                        int from = n - kept; // the stretch at the 3' end: the anchor must pair
                        for (int at = 0; at < from; at++) {
                            change(random, site, at);
                        }
                    }
                    case 2 -> {
                        int bubble = 1 + random.nextInt(4);
                        int from = 3 + random.nextInt(Math.max(1, n - 6 - bubble));
                        for (int at = from; at < from + bubble && at < n; at++) {
                            change(random, site, at);
                        }
                        for (int at = random.nextInt(6) - 1; at >= 0; at--) {
                            change(random, site, at);
                        }
                    }
                    case 3 -> {
                        int every = 3 + random.nextInt(4);
                        for (int at = random.nextInt(every); at < n; at += every) {
                            change(random, site, at);
                        }
                    }
                    case 4 -> site.deleteCharAt(2 + random.nextInt(n - 4));
                    default -> site.insert(2 + random.nextInt(n - 4), "ACGT".charAt(random.nextInt(4)));
                }
                String changed = site.toString();
                // The oligo lies on the site from end to end: with an indel, its two ends a base apart.
                TmGate.Placement placed = new TmGate.Placement(Dna.reverseComplement(changed),
                        Math.min(n, changed.length()) + 1, Math.max(n, changed.length()) + 1);
                if (!changed.endsWith(oligo.substring(n - SiteFinder.ANCHOR)) || GATE.tm(oligo, placed) < minimum) {
                    continue;
                }
                accepted++;
                String left = random(random, 12);
                String sequence = left + changed + random(random, 12);
                byte[] codes = new byte[sequence.length()];
                for (int i = 0; i < codes.length; i++) {
                    codes[i] = (byte) SiteFinder.code(sequence.charAt(i));
                }
                List<Site> proposed = new ArrayList<>();
                finder.scan().scan(codes, codes.length, false, 0, 0, codes.length, proposed::add);
                long end = left.length() + changed.length();
                assertTrue(proposed.stream().anyMatch(found -> found.plus() && found.end() == end),
                        "not proposed: " + oligo + " on " + changed + ", among " + proposed);
            }
        }
        assertTrue(accepted > 500, "sites the rules accept: " + accepted);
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
