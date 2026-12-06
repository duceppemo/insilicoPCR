package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.NearMiss;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.report.NoProductReport;
import ca.canada.inspection.util.Numbers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An assay without a product is said to be, with the rule that decided it. */
class NoProductTest {

    /** Options with the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static AmpliconOptions.Builder flagging() {
        return AmpliconOptions.builder().threePrimeFlagPenalty(3);
    }

    /** About 60 °C on a perfect match, as most primers. */
    private static final String PRIMER = "GAAGTCGGACTACCTGGTGA";
    /** About 20 °C: anneals nowhere at 60. */
    private static final String AT_RICH = "TTTATTAATATTTAATAT";
    private static final AmpliconOptions GATED = flagging().tmGate(TmGate.DEFAULT).build();

    private static PrimerPanel panel(String... idAndSequence) {
        Map<String, String> sequences = new LinkedHashMap<>();
        for (int i = 0; i < idAndSequence.length; i += 2) {
            sequences.put(idAndSequence[i], idAndSequence[i + 1]);
        }
        return PrimerPanel.of(sequences);
    }

    private static Sample sample(String name, Sample.FileType type) {
        Sample sample = new Sample(name);
        sample.setFileType(type);
        return sample;
    }

    private static Site plus(String oligo, int at, String sequence) {
        return TestHits.plusHit(oligo, "c1", at, sequence, sequence);
    }

    private static Site minus(String oligo, int at, String sequence) {
        return TestHits.minusHit(oligo, "c1", at, sequence, sequence);
    }

    private static List<NoProduct> of(PrimerPanel primers, Sample... samples) {
        Map<String, Sample> bySample = new LinkedHashMap<>();
        for (Sample sample : samples) {
            bySample.put(sample.getName(), sample);
        }
        return NoProduct.of(bySample, primers, GATED, Products.ofRun(bySample, primers, GATED, Map.of()));
    }

    @Test
    void anAssayWithAProductIsNotListed() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        assertEquals(List.of(), of(panel("a-F", PRIMER, "a-R", PRIMER), sample));
    }

    @Test
    void anOligoWithoutAnAcceptedSiteIsNamedWithItsBestSiteAndTheRuleItFails() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        Site weak = minus("a-R", 400, PRIMER);
        sample.hits().nearMiss("a-R", NearMiss.of(minus("a-R", 900, PRIMER), 41.2, 0));
        sample.hits().nearMiss("a-R", NearMiss.of(weak, 51.46, 0));
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(minus("a-R", 700, PRIMER), 3));
        // The assay's probe has no site either. It is looked for between two primer sites that face each other,
        // and there are none: it was not looked for, and is not named (2.x looked for it everywhere, and named it).
        List<NoProduct> found = of(panel("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER), sample);

        assertEquals(1, found.size(), found.toString());
        NoProduct reverse = found.getFirst();
        assertEquals(List.of("s", "a", "a-R", "c1:400-419(-)"), List.of(reverse.sample(), reverse.assay(),
                reverse.oligo(), reverse.site()));
        assertEquals("no site reaches 55 °C; the best melts at 51.5 °C", reverse.reason());
        assertEquals(51.46, reverse.siteTm());
        assertEquals(55.0, reverse.neededTm());
    }

    @Test
    void aProbeLookedForBetweenItsPrimersSitesIsNamedOnlyWhereItWasLookedFor() {
        // A probe is looked for between two sites of its primers that face each other.
        AmpliconOptions finder = GATED;
        PrimerPanel primers = panel("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER);
        // Both primers on the plus strand: nothing to hold the probe, which was not looked for and is not named.
        Sample apart = sample("s", Sample.FileType.FASTA);
        apart.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        apart.hits().add("a-R", plus("a-R", 400, PRIMER), 60);
        Map<String, Sample> samples = Map.of("s", apart);
        List<NoProduct> found = NoProduct.of(samples, primers, finder, Products.ofRun(samples, primers, finder, Map.of()));
        assertEquals(1, found.size(), found.toString());
        assertEquals("", found.getFirst().oligo());
        assertEquals("each primer has a site, but no forward and reverse site face each other on one sequence within"
                + " 5000 bp (--max-length) (the probe is looked for between two such sites)", found.getFirst().reason());

        // A primer without a site: it is named, and the probe is not.
        Sample one = sample("s", Sample.FileType.FASTA);
        one.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        samples = Map.of("s", one);
        found = NoProduct.of(samples, primers, finder, Products.ofRun(samples, primers, finder, Map.of()));
        assertEquals(List.of("a-R"), found.stream().map(NoProduct::oligo).toList());
        assertEquals("no site: none was found", found.getFirst().reason());

        // The primers face each other and the probe between them melts too low: it is named, with its best site.
        Sample between = sample("s", Sample.FileType.FASTA);
        between.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        between.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        between.hits().nearMiss("a-P", NearMiss.of(plus("a-P", 200, PRIMER), 48.3, 0));
        samples = Map.of("s", between);
        found = NoProduct.of(samples, primers, finder, Products.ofRun(samples, primers, finder, Map.of()));
        assertEquals(List.of("a-P"), found.stream().map(NoProduct::oligo).toList());
        assertEquals("no site between its primers' sites reaches 55 °C; the best melts at 48.3 °C", found.getFirst().reason());
        assertEquals("c1:200-219(+)", found.getFirst().site());
    }

    @Test
    void aSiteThatFailsTheThreePrimeRuleSaysByHowMuch() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String mismatched = PRIMER.substring(0, 19) + "C";
        // Two mismatches at the 3' end, a penalty of 6; then one, a penalty of 3: the site that differs less.
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 800,
                PRIMER.substring(0, 18) + "CC", PRIMER), 6));
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3));
        // The same penalty with an indel: it differs more.
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 600,
                PRIMER.substring(0, 18) + "-A", PRIMER), 3));
        NoProduct reverse = of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst();
        // Since 3.1 its Tm is worked out, for the site named, and said.
        // Within the flag line (3), its Tm too low: the reason says what it would be at the Tm needed.
        assertTrue(reverse.reason().startsWith("no site is accepted; the best fails the 3' rule, with a 3' penalty"
                + " of 3, more than 0 (--3p-penalty), within the flag line 3 (--3p-flag-penalty): reaching the Tm"
                + " needed, it would give a 3' mismatch, not a product that counts (1 mismatch or indel); it melts at "),
                reverse.reason());
        assertTrue(Double.isFinite(reverse.siteTm()));
        assertTrue(reverse.reason().endsWith(Numbers.tenth(reverse.siteTm()) + " °C"), reverse.reason());
    }

    @Test
    void aPrimerWhoseOnlySitesAreFlaggedOnesThatGiveNoProductIsNamed() {
        // Since 3.1: the reverse primer's only site is a flagged one (its last base), on another contig than the
        // forward's: no product. Read as "has a site", it was left out, and the row said the sites face no other.
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String ended = PRIMER.substring(0, 19) + (PRIMER.charAt(19) == 'A' ? 'C' : 'A');
        // On the plus strand, as the helpers make a site's 3' end; on another contig, so that it pairs with nothing.
        Site flagged = TestHits.plusHit("a-R", "c2", 400, ended, PRIMER).withTm(58.4);
        assertTrue(SiteRules.flagged(flagged, GATED));
        sample.hits().add("a-R", flagged);
        List<NoProduct> found = of(panel("a-F", PRIMER, "a-R", PRIMER), sample);
        assertEquals(List.of("a-R"), found.stream().map(NoProduct::oligo).toList());
        assertTrue(found.getFirst().reason().startsWith("its only sites fail the 3' rule, kept by the flag line 3"
                + " (--3p-flag-penalty) as 3' mismatches, and give no product; the best melts at 58.4 °C with a 3'"
                + " penalty of "), found.getFirst().reason());
        assertEquals("c2:400-419(+)", found.getFirst().site());
        assertEquals(58.4, found.getFirst().siteTm());
    }

    @Test
    void aPrimerWithOnlyFlaggedSitesIsNamedByItsOwnSiteWhenItHasOne() {
        // Its own site, the one most like it, is named as for any primer without an accepted site (the user's rule
        // of 2026-11-29), and its flagged sites are said after: they named a chance site in its place.
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String ended = PRIMER.substring(0, 19) + (PRIMER.charAt(19) == 'A' ? 'C' : 'A');
        sample.hits().add("a-R", TestHits.plusHit("a-R", "c2", 400, ended, PRIMER).withTm(58.4));
        sample.hits().nearMiss("a-R", NearMiss.of(minus("a-R", 900, PRIMER), 41.2, 0));
        NoProduct row = of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst();
        assertEquals("a-R", row.oligo());
        assertEquals("c1:900-919(-)", row.site());
        assertTrue(row.reason().startsWith("no site reaches 55 °C; the best melts at 41.2 °C; its only accepted"
                + " sites fail the 3' rule, kept by the flag line 3 (--3p-flag-penalty) as 3' mismatches, and give no"
                + " product: the best melts at 58.4 °C (c2:400-419(+))"), row.reason());
    }

    @Test
    void aPrimerWithOnlyFlaggedSitesThatGaveAListedProductIsNotSaidToGiveNone() {
        // The flagged sites gave a product its probe does not detect, listed in the report: the probe is named, not
        // the primer ("give no product" was false).
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String ended = PRIMER.substring(0, 19) + (PRIMER.charAt(19) == 'A' ? 'C' : 'A');
        sample.hits().add("a-R", TestHits.plusHit("a-R", "c1", 400, ended, PRIMER).withTm(58.4));
        ReportRow undetected = new ReportRow("s", "a", new ReportRow.Site(101, 419, 319, "c1", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60), new ReportRow.Binding("a-R", 1, 1, 0, 58.4, "", 3),
                ReportRow.Probe.notDetected("a-P"), ReportRow.Source.ASSEMBLY);
        Map<String, Sample> samples = Map.of("s", sample);
        List<NoProduct> found = NoProduct.of(samples, panel("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER), GATED,
                List.of(undetected));
        assertTrue(found.stream().noneMatch(row -> row.reason().contains("give no product")), found.toString());
    }

    @Test
    void aSiteWhoseThreePrimeEndRunsPastTheSequenceEndIsSaidNotFlagged() {
        // Its last base past the end of the contig: a penalty of 3, within the flag line, but no flagged site (the
        // base is not known to mismatch). The reason said "within the flag line", which it is not.
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        Site cut = TestHits.truncatedPlusHit("a-R", "c1", 981, 1, 19, PRIMER)
                .withFivePrimeFree(AmpliconOptions.FIVE_PRIME_FREE);
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(cut, 3));
        NoProduct row = of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst();
        assertTrue(row.reason().contains("(--3p-penalty), not flagged: its 3' end runs past the end of the sequence"),
                row.reason());
        assertFalse(row.reason().contains("within the flag line"), row.reason());
    }

    @Test
    void aSiteTheFlagLineDoesNotKeepSaysWhy() {
        // Since 3.1. Above the line: a G/C mismatch on the terminal base (4), its Tm reached. And the same site of an
        // assay that declares 3p=strict, whose sites are never flagged.
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        // On the plus strand, as the helpers make a whole site: what is judged here is the reason's wording.
        Site hit = TestHits.plusHit("a-R", "c1", 400, PRIMER, PRIMER)
                .withFivePrimeFree(AmpliconOptions.FIVE_PRIME_FREE);
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(hit, 4));
        Map<String, Sample> samples = Map.of("s", sample);
        PrimerPanel primers = panel("a-F", PRIMER, "a-R", PRIMER);

        NoProduct above = NoProduct.of(samples, primers, GATED, List.of()).getFirst();
        assertTrue(above.reason().startsWith("no site is accepted; the best fails the 3' rule, with a 3' penalty of 4,"
                + " more than 0 (--3p-penalty) and the flag line 3 (--3p-flag-penalty); it melts at "), above.reason());
        assertTrue(above.reason().endsWith(", so the 3' rule alone refuses it"), above.reason());
        assertTrue(above.siteTm() >= above.neededTm());

        AmpliconOptions strict = GATED.withStrictThreePrime(java.util.Set.of("a"));
        NoProduct declared = NoProduct.of(samples, primers, strict, List.of()).getFirst();
        assertTrue(declared.reason().contains(" (--3p-penalty), and its assay declares 3p=strict; it melts at "),
                declared.reason());
        // Without a flag line, neither is said.
        NoProduct off = NoProduct.of(samples, primers, GATED.withoutThreePrimeFlag(), List.of()).getFirst();
        assertTrue(off.reason().startsWith("no site is accepted; the best fails the 3' rule, with a 3' penalty of 4,"
                + " more than 0 (--3p-penalty); it melts at "), off.reason());
    }

    @Test
    void aMismatchAtThePrimers5PrimeEndIsCountedOnce() {
        // A 3' mismatch, and one at the 5' end's second base, which the report counts as an unpaired 5' base:
        // it was counted as a mismatch too ("2 mismatches and indels, 1 unpaired 5' base").
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        char second = PRIMER.charAt(1) == 'A' ? 'C' : 'A';
        char last = PRIMER.charAt(19) == 'A' ? 'C' : 'A';
        String mismatched = PRIMER.charAt(0) + String.valueOf(second) + PRIMER.substring(2, 19) + last;
        Site hit = TestHits.plusHit("a-F", "c1", 101, mismatched, PRIMER)
                .withFivePrimeFree(AmpliconOptions.FIVE_PRIME_FREE);
        sample.hits().nearMiss("a-F", NearMiss.failingThreePrimeRule(hit, 3));

        NoProduct forward = of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst();

        assertTrue(forward.reason().contains(" (1 mismatch or indel, 1 unpaired 5' base); it melts at "),
                forward.reason());
        // It reaches the Tm needed: the 3' rule alone refuses it, and says so.
        assertTrue(forward.siteTm() >= forward.neededTm(), forward.reason());
        assertTrue(forward.reason().endsWith(", so the 3' rule alone refuses it"), forward.reason());
    }

    @Test
    void aRealSiteWithAThreePrimeMismatchOutranksAChanceMatch() {
        // The primer's last nine bases found by chance, the rest of it facing other bases: the place passes the 3'
        // rule and melts at 10 °C. Not the site to send the user to.
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String mismatched = PRIMER.substring(0, 19) + "C";
        String lastNine = "CTTCAGCCTGA" + PRIMER.substring(11);
        sample.hits().nearMiss("a-R", NearMiss.of(TestHits.minusHit("a-R", "c1", 900, lastNine, PRIMER), 9.8, 0, 55));
        sample.hits().nearMiss("a-R", NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3, 55));
        NoProduct reverse = of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst();
        assertTrue(reverse.site().startsWith("c1:400-"), reverse.site());
        assertTrue(reverse.reason().startsWith("no site is accepted; the best fails the 3' rule"), reverse.reason());
        // A site without a difference comes before one with a mismatch; of two that differ alike (one mismatch
        // each), the one that passes the 3' rule.
        assertTrue(NearMiss.of(minus("a-R", 1, PRIMER), 50, 0, 55)
                .closerThan(NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3, 55)));
        String inTheMiddle = PRIMER.substring(0, 9) + (PRIMER.charAt(9) == 'A' ? 'C' : 'A') + PRIMER.substring(10);
        assertTrue(NearMiss.of(TestHits.minusHit("a-R", "c1", 1, inTheMiddle, PRIMER), 50, 0, 55)
                .closerThan(NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3, 55)));
        // A place with six mismatches that melts a few degrees short passes the 3' rule, and is not the oligo's
        // site: the site with one mismatch at its 3' end is the one to name. A search that finds every place
        // always meets such a one.
        StringBuilder scattered = new StringBuilder(PRIMER);
        for (int at : new int[]{1, 3, 5, 7, 9, 11}) {
            scattered.setCharAt(at, PRIMER.charAt(at) == 'A' ? 'C' : 'A');
        }
        NearMiss chance = NearMiss.of(TestHits.minusHit("a-R", "c1", 700, scattered.toString(), PRIMER), 47, 0, 55);
        NearMiss atTheEnd = NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3, 55);
        assertTrue(chance.plausible() && atTheEnd.plausible());
        assertTrue(atTheEnd.closerThan(chance));
        assertTrue(!chance.closerThan(atTheEnd));
    }

    @Test
    void aSiteNearerToBeingAcceptedIsNamedBesideTheOligosOwnSite() {
        // The primer's own site, with a mismatch at its 3' end, is the best to name: it says why the assay fails
        // on this target. Elsewhere a place with six mismatches passes the 3' rule and melts 0.1 °C short: nearer
        // to being accepted, and said too (it was hidden, or named in place of the primer's own site).
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        String mismatched = PRIMER.substring(0, 19) + "C";
        StringBuilder scattered = new StringBuilder(PRIMER);
        for (int at : new int[]{1, 3, 5, 7, 9, 11}) {
            scattered.setCharAt(at, PRIMER.charAt(at) == 'A' ? 'C' : 'A');
        }
        NearMiss chance = NearMiss.of(TestHits.minusHit("a-R", "c1", 700, scattered.toString(), PRIMER), 54.93, 0, 55);
        NearMiss own = NearMiss.failingThreePrimeRule(TestHits.minusHit("a-R", "c1", 400, mismatched, PRIMER), 3, 55);
        for (List<NearMiss> order : List.of(List.of(chance, own), List.of(own, chance))) {
            Sample one = sample("s", Sample.FileType.FASTA);
            one.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
            order.forEach(miss -> one.hits().nearMiss("a-R", miss));
            NoProduct reverse = of(panel("a-F", PRIMER, "a-R", PRIMER), one).getFirst();
            assertTrue(reverse.site().startsWith("c1:400-"), reverse.site());
            assertTrue(reverse.reason().startsWith("no site is accepted; the best fails the 3' rule"), reverse.reason());
            assertTrue(reverse.reason().endsWith("; another site comes nearer to being accepted: it melts at 54.9 °C"
                    + " (c1:700-719(-))"), reverse.reason());
        }
        // One that melts more than 5 °C short is not named: most primers have such a place in a genome.
        sample.hits().nearMiss("a-R", own);
        sample.hits().nearMiss("a-R", NearMiss.of(TestHits.minusHit("a-R", "c1", 700, scattered.toString(), PRIMER),
                49.9, 0, 55));
        assertTrue(!of(panel("a-F", PRIMER, "a-R", PRIMER), sample).getFirst().reason().contains("another site"));
    }

    @Test
    void anOligoThatCannotReachTheMinimumOnAPerfectMatchIsSaidToBeUnlikelyToAnneal() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        NoProduct reverse = of(panel("a-F", PRIMER, "a-R", AT_RICH), sample).getFirst();
        assertTrue(reverse.reason().startsWith("no site reaches 55 °C, and its Tm on a perfect match is "),
                reverse.reason());
        assertTrue(reverse.reason().endsWith(" °C: it is unlikely to anneal at this temperature (lower the annealing"
                + " temperature, --anneal-temp or the assay's ta=, or raise --tm-margin)"), reverse.reason());
    }

    @Test
    void aDegenerateOligoIsUnlikelyToAnnealOnlyWhenEveryOneOfItsSequencesIs() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        // a-R_1 melts at 60 °C on a perfect match: it could anneal, BLAST found no site of either.
        NoProduct one = of(panel("a-F", PRIMER, "a-R_0", AT_RICH, "a-R_1", PRIMER), sample).getFirst();
        assertEquals("no site: none was found", one.reason());
        NoProduct both = of(panel("a-F", PRIMER, "a-R_0", AT_RICH, "a-R_1", AT_RICH.replace('A', 'T')), sample)
                .getFirst();
        assertTrue(both.reason().startsWith("no site reaches 55 °C, and its Tm on a perfect match is "),
                both.reason());
    }

    @Test
    void aProductOfOnePrimerAloneIsNotTheAssaysAndIsNoted() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        // a-F at an inverted repeat: a product of a-F alone; a-R anneals nowhere.
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().add("a-F", minus("a-F", 400, PRIMER), 60);
        PrimerPanel primers = panel("a-F", PRIMER, "a-R", "CCAGCAGATTCTTTTTTACATCA");
        Map<String, Sample> bySample = Map.of("s", sample);
        List<ReportRow> rows = Products.ofRun(bySample, primers, GATED, Map.of());
        assertEquals(List.of(ReportRow.Pairing.ONE_PRIMER), rows.stream().map(ReportRow::pairing).toList());
        NoProduct reverse = NoProduct.of(bySample, primers, GATED, rows).getFirst();
        assertEquals("a-R", reverse.oligo());
        assertEquals("no site: none was found; the report has a product of one of its primers alone",
                reverse.reason());
    }

    @Test
    void anAssayWhoseProductIsReportedUnderAnotherOfItsReactionSaysSo() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        for (String assay : List.of("a", "b")) {
            sample.hits().add(assay + "-F", plus(assay + "-F", 101, PRIMER), 60);
            sample.hits().add(assay + "-R", minus(assay + "-R", 400, PRIMER), 60);
        }
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER);
        }
        PrimerPanel primers = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=m", "b-F", "mix=m")));
        Map<String, Sample> bySample = Map.of("s", sample);
        List<ReportRow> rows = Products.ofRun(bySample, primers, GATED, Map.of());
        assertEquals(List.of("a"), rows.stream().map(ReportRow::assay).distinct().toList());
        List<NoProduct> found = NoProduct.of(bySample, primers, GATED, rows);
        assertEquals(1, found.size(), found.toString());
        assertEquals("b", found.getFirst().assay());
        assertEquals("its product is reported under a: the two assays share a reaction (mix=) and make it at the same"
                + " place", found.getFirst().reason());
        assertTrue(found.getFirst().reportedUnderAnother());
    }

    /** Assays a and b, every primer {@link #PRIMER}, in one reaction; a makes its product at 101-419. */
    private static PrimerPanel mixedWithA(Sample sample) {
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER);
        }
        return PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=m", "b-F", "mix=m")));
    }

    @Test
    void anAssayWhoseReadProductIsReportedUnderAnotherSaysSo() {
        // A FASTQ sample: its mini-assembly holds a's product only, its reads b's as well, which the report
        // gives once, under a (ReportGenerator#extraRows).
        Sample sample = sample("s", Sample.FileType.FASTQ);
        PrimerPanel primers = mixedWithA(sample);
        Map<String, Sample> bySample = Map.of("s", sample);
        List<ReportRow> rows = Products.ofRun(bySample, primers, GATED, Map.of());

        List<NoProduct> found = NoProduct.of(bySample, primers, GATED, rows, Map.of("s", Map.of("b", "a")));

        assertEquals(1, found.size(), found.toString());
        assertTrue(found.getFirst().reportedUnderAnother(), found.getFirst().reason());
        assertTrue(!NoProduct.of(bySample, primers, GATED, rows).getFirst().reportedUnderAnother());
    }

    @Test
    void aProductOfOnePrimerAloneAtAnotherAssaysPlaceIsNotSaidToBeReportedUnderIt() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        PrimerPanel primers = mixedWithA(sample);
        // b-F alone at a's place, an inverted repeat; b-R anneals nowhere.
        sample.hits().add("b-F", plus("b-F", 101, PRIMER), 60);
        sample.hits().add("b-F", minus("b-F", 400, PRIMER), 60);
        List<NoProduct> found = of(primers, sample);
        assertEquals(1, found.size(), found.toString());
        assertEquals(List.of("b", "b-R", "no site: none was found"),
                List.of(found.getFirst().assay(), found.getFirst().oligo(), found.getFirst().reason()));
        assertTrue(!found.getFirst().reportedUnderAnother());
    }

    @Test
    void anAssayWhoseDesignedProductIsReportedUnderAnotherSaysSoThoughItHasAProductOfOnePrimer() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        PrimerPanel primers = mixedWithA(sample);
        sample.hits().add("b-F", plus("b-F", 101, PRIMER), 60);
        sample.hits().add("b-R", minus("b-R", 400, PRIMER), 60);
        // b-F alone elsewhere, reported under b.
        sample.hits().add("b-F", minus("b-F", 2300, PRIMER), 60);
        Map<String, Sample> bySample = Map.of("s", sample);
        List<ReportRow> rows = Products.ofRun(bySample, primers, GATED, Map.of());
        assertTrue(rows.stream().anyMatch(row -> row.assay().equals("b")
                && row.pairing() == ReportRow.Pairing.ONE_PRIMER), rows.toString());
        List<NoProduct> found = NoProduct.of(bySample, primers, GATED, rows);
        assertEquals(1, found.size(), found.toString());
        assertTrue(found.getFirst().reason().startsWith("its product is reported under a: "),
                found.getFirst().reason());
    }

    @Test
    void sitesTooCloseForTheMinimumLengthNameIt() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        Map<String, Sample> bySample = Map.of("s", sample);
        PrimerPanel primers = panel("a-F", PRIMER, "a-R", PRIMER);
        AmpliconOptions longOnly = flagging().minLength(1000).tmGate(TmGate.DEFAULT).build();
        NoProduct none = NoProduct.of(bySample, primers, longOnly, Products.ofRun(bySample, primers, longOnly,
                Map.of())).getFirst();
        assertEquals("every oligo has a site, but no forward and reverse site face each other on one sequence 1000 to"
                + " 5000 bp apart (--min-length, --max-length)", none.reason());
    }

    @Test
    void sitesThatPairIntoNoProductAreSaidToAndAMiniAssemblyIsNamed() {
        // Both primers on the plus strand: no product, though each has a site.
        Sample reads = sample("r", Sample.FileType.FASTQ);
        reads.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        reads.hits().add("a-R", plus("a-R", 400, PRIMER), 60);
        NoProduct none = of(panel("a-F", PRIMER, "a-R", PRIMER), reads).getFirst();
        assertEquals("", none.oligo());
        assertEquals("every oligo has a site in the mini-assembly (the FASTQ diagnostics say what the reads show),"
                + " but no forward and reverse site face each other on one sequence within 5000 bp (--max-length)",
                none.reason());
    }

    @Test
    void ofADegenerateOligoTheVariantThatCameClosestIsNamed() {
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().nearMiss("a-R_0", NearMiss.of(minus("a-R_0", 400, PRIMER), 30, 0));
        sample.hits().nearMiss("a-R_1", NearMiss.of(minus("a-R_1", 500, PRIMER), 50, 0));
        assertEquals("a-R_1", of(panel("a-F", PRIMER, "a-R_0", PRIMER, "a-R_1", PRIMER), sample).getFirst().oligo());
    }

    @Test
    void theFileListsEveryRowBesideTheReport(@TempDir Path dir) throws IOException {
        NoProduct row = new NoProduct("s", "a", "a-R", "no site reaches 55 °C", "c1:1-20(+)", 51.46, 55);
        Path file = NoProductReport.write(dir.resolve("report.tsv"), List.of(row));
        assertEquals(dir.resolve("no_product.tsv"), file);
        assertEquals(List.of(NoProductReport.HEADER, "s\ta\ta-R\tno site reaches 55 °C\tc1:1-20(+)\t51.5\t55.0"),
                Files.readAllLines(file));
    }

    @Test
    void aRejectedSitesTmNeverReadsAsTheMinimumItFailed() {
        assertEquals(49.9, NoProduct.below(49.979, 50), 1e-9);
        assertEquals(51.46, NoProduct.below(51.46, 55), 1e-9, "far below: as computed, rounded when shown");
        assertEquals(52.4, NoProduct.below(52.47, 52.5), 1e-9);
        assertTrue(Double.isNaN(NoProduct.below(Double.NaN, 50)));
    }

    @Test
    void theBestRejectedSiteDoesNotDependOnTheOrderTheSitesAreMetIn() {
        // Three plausible sites of an oligo that needs 55 °C. A passes the 3' rule and melts at 54 °C with three
        // mismatches; C passes at 51 °C with one; B fails the 3' rule with two. Up to this order A was closer
        // than C (it melts higher), C than B and B than A (each differs less): the one kept depended on their
        // order in the table. The one that differs least is the oligo's site: C, whatever the order.
        String three = changed(PRIMER, 6, 9, 13);
        String one = changed(PRIMER, 10);
        String two = changed(PRIMER, 6, 19);
        NearMiss a = NearMiss.of(TestHits.plusHit("a-F", "c1", 101, three, PRIMER), 54, 0, 55);
        NearMiss c = NearMiss.of(TestHits.plusHit("a-F", "c1", 301, one, PRIMER), 51, 0, 55);
        NearMiss b = NearMiss.failingThreePrimeRule(TestHits.plusHit("a-F", "c1", 501, two, PRIMER), 3, 55);
        assertTrue(c.closerThan(b) && b.closerThan(a) && c.closerThan(a));
        assertTrue(!a.closerThan(c) && !b.closerThan(c) && !a.closerThan(b));

        java.util.Set<Integer> kept = new java.util.HashSet<>();
        for (List<NearMiss> order : List.of(List.of(a, b, c), List.of(a, c, b), List.of(b, a, c), List.of(b, c, a),
                List.of(c, a, b), List.of(c, b, a))) {
            Sample sample = sample("s", Sample.FileType.FASTA);
            order.forEach(miss -> sample.hits().nearMiss("a-F", miss));
            kept.add(sample.hits().nearMisses().get("a-F").site().start());
        }
        assertEquals(java.util.Set.of(301), kept);
        // Sites that differ alike: the one that passes the 3' rule, then the one that melts higher.
        NearMiss lower = NearMiss.of(TestHits.plusHit("a-F", "c1", 701, changed(PRIMER, 12), PRIMER), 49, 0, 55);
        NearMiss failing = NearMiss.failingThreePrimeRule(TestHits.plusHit("a-F", "c1", 901, changed(PRIMER, 19),
                PRIMER), 3, 55);
        assertTrue(c.closerThan(lower) && lower.closerThan(failing) && c.closerThan(failing));
    }

    @Test
    void aProductTheReadsHoldWithoutItsProbeIsTheProbesNotThePrimers() {
        // The reads hold the product, the mini-assembly holds nothing of it: the primers made a product, so they
        // are not listed as without a site; the probe is, as having no accepted site in the product (it was "none
        // was found in the mini-assembly", and each primer "none was found" too).
        PrimerPanel primers = PrimerPanel.of(Map.of("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER));
        AmpliconOptions options = flagging().build();
        Map<String, Sample> samples = Map.of("s", sample("s", Sample.FileType.FASTQ));
        ReportRow held = new ReportRow("s", "a", new ReportRow.Site(31, 150, 120, "read_126", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60.0), new ReportRow.Binding("a-R", 0, 0, 0, 60.0),
                ReportRow.Probe.notDetected("a-P"), new ReportRow.Source.Reads(11, 11, "100%"));
        List<String> expected = List.of("a-P no accepted site in the product the reads hold (ProbeDetected no in the"
                + " report)");

        List<NoProduct> found = NoProduct.of(samples, primers, options, List.of(held));
        assertEquals(expected, found.stream().map(row -> row.oligo() + " " + row.reason()).toList());
        assertEquals("", found.getFirst().site());

        // The row gives the probe's best rejected site in the product: named, with its Tm, as for a contig.
        ReportRow located = held.withProbe(new ReportRow.Probe("a-P", 68, 91, 5, 24, 34.1, false));
        found = NoProduct.of(samples, primers, options, List.of(located));
        assertEquals(List.of("a-P no site reaches 55 °C in the product the reads hold (ProbeDetected no in the report);"
                + " the best melts at 34.1 °C (5 mismatches and indels) read_126:68-91 34.1"), found.stream()
                .map(row -> row.oligo() + " " + row.reason() + " " + row.site() + " " + row.siteTm()).toList());

        // Held under another assay of the reaction (mix=): no row of its own, the same reason.
        found = NoProduct.of(samples, primers, options, List.of(), Map.of(), Map.of("s", java.util.Set.of("a")));
        assertEquals(expected, found.stream().map(row -> row.oligo() + " " + row.reason()).toList());
    }

    @Test
    void aMinorityProductDoesNotTakeAwayTheProbesReasonForTheProductMostReadsHold() {
        // Decided 2026-12 (M1). A quarter of the copies keep the probe's site: the reads hold the product without
        // its probe in 40 of 58, and with it in 12 of 58, a minority product. The assay is not detected, and stays
        // listed with the probe's reason (the minority's row, detected, made it an assay with a product, and the
        // file said nothing of it).
        PrimerPanel primers = PrimerPanel.of(Map.of("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER));
        AmpliconOptions options = flagging().build();
        Map<String, Sample> samples = Map.of("s", sample("s", Sample.FileType.FASTQ));
        ReportRow without = new ReportRow("s", "a", new ReportRow.Site(31, 150, 120, "read_117", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60.0), new ReportRow.Binding("a-R", 0, 0, 0, 60.0),
                new ReportRow.Probe("a-P", 68, 91, 5, 24, 34.1, false), new ReportRow.Source.Reads(40, 58, "69%"));
        ReportRow minority = new ReportRow("s", "a", new ReportRow.Site(11, 130, 120, "read_0", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60.0), new ReportRow.Binding("a-R", 0, 0, 0, 60.0),
                new ReportRow.Probe("a-P", 48, 71, 0, 24, 65.0), new ReportRow.Source.Reads(12, 58, "21%", true));
        assertTrue(minority.detected() && minority.minority() && !minority.counted());
        List<String> reason = List.of("a-P no site reaches 55 °C in the product the reads hold (ProbeDetected no in"
                + " the report); the best melts at 34.1 °C (5 mismatches and indels) read_117:68-91");

        assertEquals(reason, NoProduct.of(samples, primers, options, List.of(minority, without)).stream()
                .map(row -> row.oligo() + " " + row.reason() + " " + row.site()).toList());
        // Without the minority's row the file is the same: it neither adds a reason nor takes one away.
        assertEquals(NoProduct.of(samples, primers, options, List.of(without)),
                NoProduct.of(samples, primers, options, List.of(minority, without)));
        // Nor do the probe's accepted sites in that version, where the mini-assembly holds it (a contig's sites, the
        // sample's hits): they lie in the product, not elsewhere (with no hits in the sample, this passed whatever
        // the probe's sites did).
        Sample assembled = sample("s", Sample.FileType.FASTQ);
        assembled.hits().add("a-F", TestHits.plusHit("a-F", "contig_1", 11, PRIMER, PRIMER));
        assembled.hits().add("a-R", TestHits.minusHit("a-R", "contig_1", 111, PRIMER, PRIMER));
        assembled.hits().add("a-P", TestHits.plusHit("a-P", "contig_1", 48, PRIMER, PRIMER));
        assertEquals(reason, NoProduct.of(Map.of("s", assembled), primers, options, List.of(minority, without))
                .stream().map(row -> row.oligo() + " " + row.reason() + " " + row.site()).toList());
        // On contigs of the mini-assembly too, where the minority product is the contig's.
        ReportRow.Source.Assembly few = new ReportRow.Source.Assembly(true, new ReportRow.Source.Reads(0, 39, "0%", true));
        List<NoProduct> onContigs = NoProduct.of(samples, primers, options,
                List.of(without.withSource(ReportRow.Source.MINI_ASSEMBLY)));
        assertTrue(!onContigs.isEmpty());
        // The same rows; the probe's says where its accepted sites are.
        List<NoProduct> besideMinority = NoProduct.of(samples, primers, options, List.of(minority.withSource(few),
                without.withSource(ReportRow.Source.MINI_ASSEMBLY)));
        assertEquals(onContigs.subList(0, 2), besideMinority.subList(0, 2));
        assertEquals(3, besideMinority.size());
        assertEquals("no site: none was found between its primers' sites in the product the mini-assembly holds"
                + " without it (ProbeDetected no in the report; its accepted sites are in a minority product only)",
                besideMinority.get(2).reason());

        // The same product where it counts makes the assay one with a product, as before, whatever else the
        // sample holds without its probe.
        ReportRow counted = minority.withSource(new ReportRow.Source.Reads(40, 58, "69%"));
        assertTrue(NoProduct.of(samples, primers, options, List.of(counted, without)).isEmpty());
        // An assay whose only products are minority products has no product without its probe to give a reason
        // for: it stays out of the file, as before (neither positive nor negative; the report and the diagnostics
        // say what the reads hold). So too when its product without the probe is a minority product as well (7 of
        // 24 reads without the probe, 4 with it): it was listed, as if most reads held that one.
        assertTrue(NoProduct.of(samples, primers, options, List.of(minority)).isEmpty());
        ReportRow fewWithout = without.withSource(new ReportRow.Source.Reads(7, 24, "29.1%", true));
        assertTrue(fewWithout.minority() && !fewWithout.detected());
        assertTrue(NoProduct.of(samples, primers, options, List.of(minority, fewWithout)).isEmpty());
    }

    @Test
    void theProbesSitesInAMinorityVersionOfTheProductDoNotLieElsewhere() {
        // The probe's accepted site is in the version of the product that keeps it, a minority product on a contig
        // of the mini-assembly. Its reason for the product without it is the one a sample without that version
        // gets, best site and Tm included (it read "the primers make a product ..., but the probe has no accepted
        // site in it: its accepted sites lie elsewhere", without a site: a sample's probe hits were not looked at).
        PrimerPanel primers = PrimerPanel.of(Map.of("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER));
        AmpliconOptions options = flagging().build();
        java.util.function.BiFunction<String, Boolean, ReportRow> onContig = (contig, detected) -> new ReportRow("s",
                "a", new ReportRow.Site(11, 130, 120, contig, "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60.0), new ReportRow.Binding("a-R", 0, 0, 0, 60.0),
                detected ? new ReportRow.Probe("a-P", 48, 71, 0, 24, 65.0)
                        : new ReportRow.Probe("a-P", 48, 71, 5, 24, 27.9, false),
                new ReportRow.Source.Assembly(true, detected ? new ReportRow.Source.Reads(0, 39, "0%", true)
                        : new ReportRow.Source.Reads(39, 39, "100%")));
        ReportRow without = onContig.apply("contig_1", false);
        ReportRow minority = onContig.apply("contig_2", true);
        java.util.function.Function<Boolean, Sample> sample = twoVersions -> {
            Sample made = sample("s", Sample.FileType.FASTQ);
            for (String contig : twoVersions ? List.of("contig_1", "contig_2") : List.of("contig_1")) {
                made.hits().add("a-F", TestHits.plusHit("a-F", contig, 11, PRIMER, PRIMER));
                made.hits().add("a-R", TestHits.minusHit("a-R", contig, 111, PRIMER, PRIMER));
            }
            made.hits().nearMiss("a-P", NearMiss.of(TestHits.plusHit("a-P", "contig_1", 48, PRIMER, PRIMER), 27.9,
                    0));
            if (twoVersions) {
                made.hits().add("a-P", TestHits.plusHit("a-P", "contig_2", 48, PRIMER, PRIMER));
            }
            return made;
        };

        List<NoProduct> oneVersion = NoProduct.of(Map.of("s", sample.apply(false)), primers, options,
                List.of(without));
        assertEquals(List.of("a-P no site between its primers' sites reaches 55 °C in the mini-assembly (the FASTQ"
                + " diagnostics say what the reads show); the best melts at 27.9 °C contig_1:48-67(+) 27.9"),
                oneVersion.stream().map(row -> row.oligo() + " " + row.reason() + " " + row.site() + " "
                        + row.siteTm()).toList());
        // The same site and Tm, and where: in the product without the probe, not "in the mini-assembly", which
        // holds an accepted site of the probe, in the minority product.
        assertEquals(List.of("a-P no site between its primers' sites reaches 55 °C in the product the mini-assembly"
                + " holds without it (ProbeDetected no in the report; its accepted sites are in a minority product"
                + " only); the best melts at 27.9 °C contig_1:48-67(+) 27.9"),
                NoProduct.of(Map.of("s", sample.apply(true)), primers, options, List.of(minority, without)).stream()
                        .map(row -> row.oligo() + " " + row.reason() + " " + row.site() + " " + row.siteTm())
                        .toList());

        // The product without the probe in the reads, the minority version on the contig: the reason is the one
        // the reads' product gives, not the contig's best rejected place, which lies beside the accepted site in
        // the other version (it read "-7.5 °C (10 mismatches and indels)" of such a place).
        ReportRow inReads = new ReportRow("s", "a", new ReportRow.Site(31, 150, 120, "read_117", "", '+'),
                new ReportRow.Binding("a-F", 0, 0, 0, 60.0), new ReportRow.Binding("a-R", 0, 0, 0, 60.0),
                new ReportRow.Probe("a-P", 68, 91, 5, 24, 34.1, false), new ReportRow.Source.Reads(2, 2, "100%"));
        Sample contigOnly = sample("s", Sample.FileType.FASTQ);
        contigOnly.hits().add("a-F", TestHits.plusHit("a-F", "contig_2", 11, PRIMER, PRIMER));
        contigOnly.hits().add("a-R", TestHits.minusHit("a-R", "contig_2", 111, PRIMER, PRIMER));
        contigOnly.hits().add("a-P", TestHits.plusHit("a-P", "contig_2", 48, PRIMER, PRIMER));
        contigOnly.hits().nearMiss("a-P", NearMiss.of(TestHits.minusHit("a-P", "contig_2", 52, PRIMER, PRIMER), -7.5,
                0));
        assertEquals(List.of("a-P no site reaches 55 °C in the product the reads hold (ProbeDetected no in the"
                        + " report); the best melts at 34.1 °C (5 mismatches and indels) read_117:68-91"),
                NoProduct.of(Map.of("s", contigOnly), primers, options, List.of(minority, inReads)).stream()
                        .map(row -> row.oligo() + " " + row.reason() + " " + row.site()).toList());
    }

    @Test
    void aProbeWithNoSiteInAProductTheReportHoldsWasLookedFor() {
        // The primers face each other and the probe has no site at all: the report has the product, not
        // detected. The reason is the probe's, not that no two primer sites face each other.
        PrimerPanel primers = PrimerPanel.of(Map.of("a-F", PRIMER, "a-R", PRIMER, "a-P", PRIMER));
        AmpliconOptions options = flagging().build();
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().add("a-F", plus("a-F", 101, PRIMER), 60);
        sample.hits().add("a-R", minus("a-R", 400, PRIMER), 60);
        Map<String, Sample> samples = Map.of("s", sample);
        List<ReportRow> rows = Products.ofRun(samples, primers, options, Map.of());
        assertEquals(List.of(false), rows.stream().map(ReportRow::detected).toList());

        List<NoProduct> found = NoProduct.of(samples, primers, options, rows);
        assertEquals(List.of("a-P"), found.stream().map(NoProduct::oligo).toList());
        assertEquals("no site: none was found between its primers' sites", found.getFirst().reason());

        // The probe has an accepted site, on another contig: not in the product. The primers do face each other.
        sample.hits().add("a-P", TestHits.plusHit("a-P", "c2", 200, PRIMER, PRIMER), 60);
        rows = Products.ofRun(samples, primers, options, Map.of());
        assertEquals(List.of(false), rows.stream().map(ReportRow::detected).toList());
        found = NoProduct.of(samples, primers, options, rows);
        assertEquals(List.of("a-P"), found.stream().map(NoProduct::oligo).toList());
        assertEquals("the primers make a product, but the probe has no accepted site in it: its accepted sites lie"
                + " elsewhere", found.getFirst().reason());
    }

    @Test
    void anOligoTooWeakToAnnealIsQuotedItsOwnTmOnAPerfectMatch() {
        // Two forward primers of the role, both below the minimum on a perfect match; the shorter has the best
        // site. It is named, with its own Tm, not that of the other, which melts higher.
        String shorter = PRIMER.substring(6);
        String longer = PRIMER.substring(3);
        PrimerPanel primers = PrimerPanel.of(Map.of("a-F", shorter, "a-F_2", longer, "a-R", PRIMER));
        AmpliconOptions options = flagging().tmGate(TmGate.at(75)).build();
        TmGate gate = options.tmGate();
        assertTrue(gate.perfectTm(shorter) < gate.perfectTm(longer) && gate.perfectTm(longer) < 70);
        Sample sample = sample("s", Sample.FileType.FASTA);
        sample.hits().nearMiss("a-F", NearMiss.of(plus("a-F", 101, shorter), 40, 0, 70));
        Map<String, Sample> samples = Map.of("s", sample);

        NoProduct forward = NoProduct.of(samples, primers, options, List.of()).stream()
                .filter(row -> row.oligo().startsWith("a-F")).findFirst().orElseThrow();
        assertEquals("a-F", forward.oligo());
        assertTrue(forward.reason().contains(String.format(java.util.Locale.ROOT,
                "its Tm on a perfect match is %.1f °C", gate.perfectTm(shorter))), forward.reason());
    }

    /** {@code sequence} with another base at each of {@code indexes} (from 0). */
    private static String changed(String sequence, int... indexes) {
        StringBuilder bases = new StringBuilder(sequence);
        for (int index : indexes) {
            bases.setCharAt(index, bases.charAt(index) == 'A' ? 'C' : 'A');
        }
        return bases.toString();
    }
}
