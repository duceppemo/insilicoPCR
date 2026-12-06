package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.thermo.Thal;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TmGateTest {

    /** Not its own reverse complement, so that a strand mixed up shows. */
    private static final String PRIMER = "GAAGTCGGACTACCTGGTGA";
    private static final PrimerPanel PRIMERS = PrimerPanel.of(Map.of("g-F", PRIMER, "g-P", PRIMER));
    /** The 3' rule as up to 3.0: no flag line (--3p-flag-penalty 0), a site that fails it is refused. */
    private static final AmpliconOptions STRICT = AmpliconOptions.builder().threePrimeFlagPenalty(0).build();

    // A line of the table of sites (SiteTable): the sequence's row, the oligo's first and last base, its row.
    private static String line(String sseqid, int mismatch, int qstart, int qend, String qseq, int sstart, int send,
                               String sseq) {
        return String.join("\t", "contig1", sseqid, String.valueOf(qseq.length() - mismatch),
                String.valueOf(mismatch), "0", "1e-5", "40.1", "20", String.valueOf(qseq.length()),
                String.valueOf(qstart), String.valueOf(qend), qseq, String.valueOf(sstart), String.valueOf(send), sseq);
    }

    /** The site of a line, as read. */
    private static Site site(String line) {
        return SiteTable.parse(line, PRIMERS).orElseThrow();
    }

    /** The site of a line, when {@code options} accept it. */
    private static Optional<Site> parse(String line, AmpliconOptions options) {
        return SiteRules.accepted(site(line), options);
    }

    /** The Tm rule with a site needing {@code minimumTm}, above 0 °C ({@link #ANY}: any site with a duplex). */
    private static AmpliconOptions gated(double minimumTm) {
        return STRICT.withTmGate(new TmGate(minimumTm + 5, 5, 50, 3, 0.8, 250));
    }

    /** A minimum any site with a duplex reaches. */
    private static final double ANY = 0.01;

    private static double tm(String line) {
        return TmGate.at(60).siteTm(site(line));
    }

    @Test
    void theOligoAnnealsToTheOtherStrandOfItsSite() {
        String reverse = Dna.reverseComplement(PRIMER);
        Site plus = site(line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER));
        // The oligo's first base on the strand's last: 1 + 20, all along a site without an indel.
        assertEquals(new TmGate.Placement(reverse, 21, 21), TmGate.placement(plus));

        Site minus = site(line("g-F", 0, 21, 40, reverse, 20, 1, reverse));
        assertEquals(new TmGate.Placement(reverse, 21, 21), TmGate.placement(minus));

        // A mismatch is a base of the strand like any other (the primer's 2nd base, contig position 39).
        String changed = reverse.substring(0, 18) + (reverse.charAt(18) == 'A' ? 'C' : 'A') + reverse.substring(19);
        Site mismatched = site(line("g-F", 1, 21, 40, changed, 20, 1, reverse));
        assertEquals(new TmGate.Placement(changed, 21, 21), TmGate.placement(mismatched));

        // The oligo's bases beyond the end of the sequence face nothing: the strand is the bases under the others,
        // and the oligo lies on it as on the whole site (its 9th base on the strand's 12th; its 12th on the 1st).
        Site cutFive = site(line("g-F", 0, 1, 12, PRIMER.substring(8), 9, 20, PRIMER.substring(8)));
        assertEquals(new TmGate.Placement(Dna.reverseComplement(PRIMER.substring(8)), 21, 21),
                TmGate.placement(cutFive));
        Site cutThree = site(line("g-F", 0, 21, 32, PRIMER.substring(0, 12), 1, 12, PRIMER.substring(0, 12)));
        assertEquals(new TmGate.Placement(Dna.reverseComplement(PRIMER.substring(0, 12)), 13, 13),
                TmGate.placement(cutThree));
    }

    @Test
    void aPerfectSiteHasThePrimersTmOnItsComplement() {
        double expected = Thal.thal(PRIMER, Dna.reverseComplement(PRIMER),
                new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, 50, 3, 0.8, 250, Thal.TEMP_KELVIN)).tm();
        assertEquals(expected, tm(line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER)), 1e-9);
        assertTrue(expected > 55 && expected < 70, String.valueOf(expected));
    }

    @Test
    void theTmDecidesInsteadOfTheMismatchCount() {
        // Two central mismatches (rejected at 1.x's -m 0): accepted by a Tm gate the site reaches, rejected by one it
        // does not.
        String site = PRIMER.substring(0, 8) + "TC" + PRIMER.substring(10);
        String blastLine = line("g-F", 2, 21, 40, site, 1, 20, PRIMER);
        double siteTm = tm(blastLine);
        double perfect = tm(line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER));
        assertTrue(siteTm < perfect - 5, siteTm + " vs " + perfect);
        assertTrue(parse(blastLine, gated(siteTm - 0.5)).isPresent());
        assertTrue(parse(blastLine, gated(siteTm + 0.5)).isEmpty());
    }

    @Test
    void basesPastTheContigEndLowerTheTmInsteadOfCountingAsFree() {
        // The primer's first 8 bases hang off the contig start: 1.x's --5p-truncation 8 accepted the 12 left at
        // -m 0. They melt far below the whole site, and the site is accepted only when that Tm is enough.
        String blastLine = line("g-F", 0, 1, 12, PRIMER.substring(8), 9, 20, PRIMER.substring(8));
        double cut = tm(blastLine);
        double whole = tm(line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER));
        assertTrue(cut < whole - 15, cut + " vs " + whole);
        assertTrue(parse(blastLine, gated(cut - 0.5)).isPresent());
        assertTrue(parse(blastLine, gated(cut + 0.5)).isEmpty());
    }

    @Test
    void aPrimerMustStillPassThe3PrimeRule() {
        // The last base mismatched: the duplex is stable, the 3' end does not pair.
        String site = PRIMER.substring(0, 19) + "T";
        String primerLine = line("g-F", 1, 21, 40, site, 1, 20, PRIMER);
        double siteTm = tm(primerLine);
        assertTrue(siteTm > 40, String.valueOf(siteTm));
        assertTrue(parse(primerLine, gated(siteTm - 5)).isEmpty(), "3' penalty 3 > 0");
        // A probe does not extend: its Tm alone decides.
        String probeLine = primerLine.replace("g-F", "g-P");
        assertTrue(parse(probeLine, gated(siteTm - 5)).isPresent());
    }

    @Test
    void aSiteWithUnpairedFivePrimeBasesIsJudgedByItsTmLikeAnyOther() {
        // The first 5 bases mismatched, as the ITS5 primer's on G. pallida. No count decides: the site's Tm does,
        // for a primer and a probe alike.
        StringBuilder tail = new StringBuilder();
        for (char base : PRIMER.substring(0, 5).toCharArray()) {
            tail.append("ACGT".charAt(("CATG".indexOf(base))));
        }
        String primerLine = line("g-F", 5, 21, 40, tail + PRIMER.substring(5), 1, 20, PRIMER);
        double site = tm(primerLine);
        double perfect = tm(line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER));
        assertTrue(site < perfect - 3, site + " vs " + perfect);
        assertTrue(parse(primerLine, gated(site - 0.1)).isPresent());
        assertTrue(parse(primerLine, gated(site + 0.1)).isEmpty());
        assertTrue(parse(primerLine.replace("g-F", "g-P"), gated(site - 0.1)).isPresent());
        assertTrue(parse(primerLine.replace("g-F", "g-P"), gated(site + 0.1)).isEmpty());
    }

    @Test
    void theReadKeepsEachAcceptedSitesTmForTheReport() throws java.io.IOException {
        String blastLine = line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER);
        ca.canada.inspection.model.Hits into = new ca.canada.inspection.model.Hits();
        SiteTable.read(new java.io.BufferedReader(new java.io.StringReader(blastLine + "\n")), into, PRIMERS,
                gated(40), ignored -> { }, false);
        Site hit = into.byOligo().get("g-F").getFirst();
        assertEquals(tm(blastLine), hit.tm(), 1e-9);
        assertEquals(hit.tm(), into.filtered(kept -> true).byOligo().get("g-F").getFirst().tm(), 1e-9);
        assertTrue(Double.isNaN(site(blastLine).tm()), "not worked out yet");

        // On the run's threads (-t), not every core: the same Tm.
        SiteTable.tmThreads(1);
        try {
            ca.canada.inspection.model.Hits one = new ca.canada.inspection.model.Hits();
            SiteTable.read(new java.io.BufferedReader(new java.io.StringReader(blastLine + "\n")), one, PRIMERS,
                    gated(40), ignored -> { }, false);
            assertEquals(hit.tm(), one.byOligo().get("g-F").getFirst().tm(), 1e-9);
        } finally {
            SiteTable.tmThreads(0);
        }
    }

    @Test
    void anAssayThatDeclaresItsAnnealingTemperatureIsJudgedAtIt() {
        String blastLine = line("g-F", 0, 21, 40, PRIMER, 1, 20, PRIMER);
        double perfect = tm(blastLine);
        // --anneal-temp above the site's Tm: rejected; its assay's ta= below it: accepted, the other assays unchanged.
        TmGate gate = new TmGate(perfect + 3, 0, 50, 3, 0.8, 250);
        assertTrue(parse(blastLine, STRICT.withTmGate(gate)).isEmpty());
        TmGate own = gate.withAssayTemps(AnnealTemps.of(new java.util.HashMap<>(Map.of("g", perfect - 1))));
        assertTrue(parse(blastLine, STRICT.withTmGate(own)).isPresent());
        assertEquals(perfect - 1, own.minimumTm("g-F_1"), 1e-9);
        assertEquals(perfect + 3, own.minimumTm("other-F"), 1e-9);
        assertEquals(perfect + 3, own.minimumTm(), 1e-9);
        assertTrue(own.describe().endsWith("; assays at their own annealing temperature (ta=): g "
                + java.math.BigDecimal.valueOf(perfect - 1).stripTrailingZeros().toPlainString() + " °C"),
                own.describe());
        // The log gives each oligo the minimum of its assay.
        PrimerPanel panel = PrimerPanel.of(new java.util.LinkedHashMap<>(Map.of("g-F", PRIMER)));
        java.util.List<String> lines = own.withAssayTemps(AnnealTemps.of(new java.util.HashMap<>(Map.of("g", 60.0))))
                .oligoLines(panel);
        assertEquals("Oligo Tm on the perfect complement (a site's Tm must reach its assay's annealing temperature"
                + " less 0 °C):", lines.get(0));
        assertTrue(lines.get(1).endsWith(" °C (needs 60)"), lines.get(1));
    }

    @Test
    void theLogGivesADegenerateOligoOneLine() {
        java.util.Map<String, String> sequences = new java.util.LinkedHashMap<>();
        // Its last base A or G: two sequences.
        sequences.put("d-F", PRIMER.substring(0, PRIMER.length() - 1) + "R");
        sequences.put("d-R", PRIMER);
        // Written so by the user, not expanded: two lines.
        sequences.put("e-F_1", PRIMER);
        sequences.put("e-F_2", PRIMER);
        java.util.List<String> lines = TmGate.DEFAULT.oligoLines(PrimerPanel.of(sequences));
        assertEquals(5, lines.size(), lines.toString());
        assertTrue(lines.get(1).matches("  d-F \\d+\\.\\d to \\d+\\.\\d °C \\(2 sequences\\)"), lines.get(1));
        assertTrue(lines.get(3).startsWith("  e-F_1 "), lines.get(3));
    }

    @Test
    void anOligosTmOnItsComplementIsWhatPrimer3GivesItAndHasNoLongestOligo() {
        // Primer3 lets the two strands slide along each other; a perfect site pairs them end on end. One number.
        Thal.Args reaction = new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, 50, 3, 0.8, 250, Thal.TEMP_KELVIN);
        TmGate gate = TmGate.DEFAULT;
        java.util.Random random = new java.util.Random(11);
        for (int oligos = 0; oligos < 300; oligos++) {
            StringBuilder bases = new StringBuilder();
            // Now and then a repeat of a few bases, or a palindrome: where a slid alignment could tempt.
            String unit = "ACGT".substring(random.nextInt(3));
            int length = 7 + random.nextInt(54);
            while (bases.length() < length) {
                bases.append(oligos % 7 == 0 ? unit : String.valueOf("ACGT".charAt(random.nextInt(4))));
            }
            String oligo = oligos % 11 == 0 ? bases.substring(0, length / 2) + Dna.reverseComplement(bases.substring(0,
                    length / 2)) : bases.substring(0, length);
            double primer3 = Thal.thal(oligo, Dna.reverseComplement(oligo), reaction).tm();
            assertEquals(primer3, gate.perfectTm(oligo), 1e-9, oligo);
        }
        // Primer3 aligns no pair longer than 60 on both sides (2.x scored a longer oligo on its 3'-most 60).
        String longOligo = "T".repeat(23) + PRIMER + PRIMER;
        assertTrue(gate.perfectTm(longOligo) > 60, "" + gate.perfectTm(longOligo));
        assertEquals(gate.perfectTm(longOligo.substring(3)), gate.perfectTm(longOligo), 0.5);
    }

    @Test
    void aPlacedOligoLongerThanSixtyBasesIsScoredWhole() {
        // Placed on its site, an oligo of any length has its Tm: no search for an alignment, no longest pair.
        String tail = "TTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTTT";
        String longOligo = tail.substring(0, 63 - 40) + PRIMER + PRIMER;
        TmGate gate = TmGate.DEFAULT;
        double whole = gate.tm(longOligo, TmGate.Placement.endOnEnd(Dna.reverseComplement(longOligo)));
        // The 3 bases more than 60 barely count (three T: a hair lower).
        assertEquals(gate.perfectTm(longOligo.substring(3)), whole, 0.5);
        // A site one base longer than the oligo (an insertion near its 5' end): the oligo's two ends a base apart.
        String strand = Dna.reverseComplement(longOligo.substring(0, 10) + "A" + longOligo.substring(10));
        double inserted = gate.tm(longOligo, new TmGate.Placement(strand, 64, 65));
        assertTrue(inserted > 60 && inserted < whole, inserted + " vs " + whole);
    }

    @Test
    void aPlacedOligoRunningOffEitherEndOfItsSequenceIsScoredOnTheBasesUnderIt() {
        // A 70-mer on 62 bases of a sequence: the Tm of the 62 that have a template.
        TmGate gate = TmGate.DEFAULT;
        String seventy = "ACGTTGCAAGTCCATGGTAC" + "TTGACCAGTAGCATCAGGTC" + PRIMER + "GATTACAGGC";
        // Its 3' end past the sequence's end: its 5' base lies on the strand's last (1 + 62), and the 8 3'-most
        // bases pair with nothing.
        String first62 = seventy.substring(0, 62);
        double threePrimeOff = gate.tm(seventy, new TmGate.Placement(Dna.reverseComplement(first62), 63, 63));
        assertEquals(gate.tm(first62, TmGate.Placement.endOnEnd(Dna.reverseComplement(first62))), threePrimeOff, 0.5);
        // Its 5' end past the sequence's start: its 3' base lies on the strand's first (70 + 1).
        String last62 = seventy.substring(8);
        double fivePrimeOff = gate.tm(seventy, new TmGate.Placement(Dna.reverseComplement(last62), 71, 71));
        assertEquals(gate.tm(last62, TmGate.Placement.endOnEnd(Dna.reverseComplement(last62))), fivePrimeOff, 0.5);
        // Put a base off its place, the oligo pairs with next to nothing: no other place is looked for.
        assertTrue(gate.tm(seventy, new TmGate.Placement(Dna.reverseComplement(last62), 72, 72)) < fivePrimeOff - 40);
    }

    @Test
    void anAlignmentPlacesItsOligoAndAnIndelMovesItByItsLength() {
        // The contig lacks the primer's 9th base: 8 bases, a gap, 11 bases. On the minus strand of the contig the
        // primer's first base lies on the last of the 19 under it (1 + 19), its last on the first (20 + 1).
        String site = PRIMER.substring(0, 8) + PRIMER.substring(9);
        String gapped = PRIMER.substring(0, 8) + "-" + PRIMER.substring(9);
        Site deleted = site(line("g-F", 0, 21, 39, gapped, 1, 20, PRIMER));
        TmGate.Placement placed = TmGate.placement(deleted);
        assertEquals(new TmGate.Placement(Dna.reverseComplement(site), 20, 21), placed);
        // The same site read from the other strand of the contig.
        String reverseGapped = Dna.reverseComplement(PRIMER.substring(9)) + "-"
                + Dna.reverseComplement(PRIMER.substring(0, 8));
        Site minus = site(line("g-F", 0, 21, 39, reverseGapped, 20, 1, Dna.reverseComplement(PRIMER)));
        assertEquals(placed, TmGate.placement(minus));
        // A contig with a base more: the sums the other way.
        String longer = PRIMER.substring(0, 8) + "T" + PRIMER.substring(8);
        Site inserted = site(line("g-F", 0, 21, 41, longer, 1, 20, PRIMER.substring(0, 8) + "-" + PRIMER.substring(8)));
        assertEquals(new TmGate.Placement(Dna.reverseComplement(longer), 21, 22), TmGate.placement(inserted));
        // The Tm is that of the two stretches with the bulge between them: here what Primer3 finds too, left to
        // look for its own alignment on the strand, as 2.x judged every site.
        TmGate gate = TmGate.at(60);
        double primer3 = Thal.thal(PRIMER, placed.strand(), new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, 50, 3, 0.8,
                250, Thal.TEMP_KELVIN)).tm();
        assertEquals(primer3, gate.siteTm(deleted, placed), 1e-9);
        assertTrue(gate.siteTm(deleted, placed) < gate.perfectTm(PRIMER) - 5);
    }

    @Test
    void whatTellsThatAnOligoCannotMeltIsMadeForTheGatesReaction() {
        String primer = "TTTCCTCATGCAATTCAAAACC";
        String strand = Dna.reverseComplement(primer);
        TmGate gate = TmGate.DEFAULT;
        double perfect = gate.perfectTm(primer);
        int line = primer.length() + 1;
        assertTrue(gate.meltingBound(primer, perfect - 0.5).canMelt(strand, line, line));
        assertFalse(gate.meltingBound(primer, perfect + 5).canMelt(strand, line, line));
        // With less salt the oligo melts lower, and what it can melt at follows.
        TmGate lessSalt = new TmGate(60, 5, 10, 0, 0, 250);
        assertTrue(lessSalt.perfectTm(primer) < perfect - 5);
        assertFalse(lessSalt.meltingBound(primer, perfect - 0.5).canMelt(strand, line, line));
    }

    @Test
    void aSiteMustNeedATmAboveZero() {
        // A site without a duplex melts at 0 °C here: a minimum of 0 or below would accept every hit.
        IllegalArgumentException run = assertThrows(IllegalArgumentException.class,
                () -> new TmGate(40, 45, 50, 3, 0.8, 250));
        assertEquals("--tm-margin must be below --anneal-temp, so that a site needs a Tm above 0 °C; got 45 and"
                + " 40 °C", run.getMessage());
        assertThrows(IllegalArgumentException.class, () -> new TmGate(40, 40, 50, 3, 0.8, 250));
        IllegalArgumentException assay = assertThrows(IllegalArgumentException.class,
                () -> TmGate.DEFAULT.withAssayTemps(AnnealTemps.of(java.util.Map.of("a", 5.0))));
        assertTrue(assay.getMessage().contains("a has ta=5"), assay.getMessage());
        assertEquals(1, new TmGate(6, 5, 50, 3, 0.8, 250).minimumTm(), 1e-9);
    }

    @Test
    void aReactionWithNoCationsForATmIsRefused() {
        assertTrue(TmGate.saltError(50, 0, 0.8).isEmpty());
        assertTrue(TmGate.saltError(0, 3, 0.8).isEmpty());
        assertTrue(TmGate.saltError(0, 0.8, 0.8).isPresent());
        assertThrows(IllegalArgumentException.class, () -> new TmGate(60, 5, 0, 0, 0.8, 250));
    }

    @Test
    void theLogListsEachOligosOwnTmAndThoseThatCannotReachTheMinimum() {
        PrimerPanel panel = PrimerPanel.of(new java.util.LinkedHashMap<>(Map.of("g-F", PRIMER)));
        double perfect = TmGate.at(60).perfectTm(PRIMER);
        java.util.List<String> ok = new TmGate(perfect + 4, 5, 50, 3, 0.8, 250).oligoLines(panel);
        assertEquals(String.format(java.util.Locale.ROOT, "  g-F %.1f °C", perfect), ok.get(1));
        java.util.List<String> low = new TmGate(perfect + 6, 5, 50, 3, 0.8, 250).oligoLines(panel);
        assertTrue(low.get(1).endsWith(": below the minimum, unlikely to anneal anywhere"), low.get(1));
    }

    @Test
    void theReadKeepsEachOligosBestRejectedSite() throws java.io.IOException {
        // Two sites, one central mismatch and three: both under a gate above the better one; the better is kept.
        String one = PRIMER.substring(0, 9) + "A" + PRIMER.substring(10);
        String three = PRIMER.substring(0, 6) + "AAA" + PRIMER.substring(9);
        String table = line("g-F", 3, 21, 40, three, 1, 20, PRIMER).replaceFirst("^contig1", "c3") + "\n"
                + line("g-F", 1, 21, 40, one, 1, 20, PRIMER).replaceFirst("^contig1", "c1") + "\n";
        ca.canada.inspection.model.Hits into = new ca.canada.inspection.model.Hits();
        SiteTable.read(new java.io.BufferedReader(new java.io.StringReader(table)), into, PRIMERS, gated(80),
                ignored -> { }, false);
        assertTrue(into.byOligo().isEmpty());
        ca.canada.inspection.model.NearMiss best = into.nearMisses().get("g-F");
        assertEquals("c1", best.site().sequenceId());
        assertTrue(best.tm() < 80 && !best.failsThreePrimeRule(), String.valueOf(best.tm()));
    }

    @Test
    void settingsAreChecked() {
        assertThrows(IllegalArgumentException.class, () -> new TmGate(Double.NaN, 5, 50, 3, 0.8, 250));
        assertThrows(IllegalArgumentException.class, () -> new TmGate(60, -1, 50, 3, 0.8, 250));
        assertThrows(IllegalArgumentException.class, () -> new TmGate(60, 5, 50, -3, 0.8, 250));
        assertThrows(IllegalArgumentException.class, () -> new TmGate(60, 5, 50, 3, 0.8, 0));
        assertEquals(55.0, TmGate.DEFAULT.minimumTm());
        assertEquals(TmGate.at(60), TmGate.DEFAULT);
        assertEquals("site Tm at least 55 °C (60 - 5); 50 mM Na+, 3 mM Mg2+, 0.8 mM dNTP, 250 nM oligo",
                TmGate.at(60).describe());
    }

    @Test
    void theParallelReadKeepsTheHitsAndTheirOrder() throws java.io.IOException {
        // More sites than SiteTable.read holds back at once, sites of 0 to 3 mismatches: the gate keeps some, rejects others.
        AmpliconOptions options = gated(50);
        StringBuilder table = new StringBuilder();
        java.util.List<String> expected = new java.util.ArrayList<>();
        java.util.Random random = new java.util.Random(7);
        for (int n = 0; n < 20_000; n++) {
            char[] site = PRIMER.toCharArray();
            int changes = random.nextInt(4);
            for (int k = 0; k < changes; k++) {
                int at = 2 + random.nextInt(13);
                site[at] = site[at] == 'A' ? 'C' : 'A';
            }
            String siteText = new String(site);
            int mismatches = 0;
            for (int k = 0; k < 20; k++) {
                mismatches += site[k] == PRIMER.charAt(k) ? 0 : 1;
            }
            String id = "contig_" + n;
            String hit = line("g-F", mismatches, 21, 40, siteText, 1, 20, PRIMER).replaceFirst("^contig1", id);
            table.append(hit).append('\n');
            parse(hit, options).ifPresent(accepted -> expected.add(accepted.sequenceId()));
        }
        ca.canada.inspection.model.Hits into = new ca.canada.inspection.model.Hits();
        java.util.List<String> acceptedLines = new java.util.ArrayList<>();
        SiteTable.read(new java.io.BufferedReader(new java.io.StringReader(table.toString())), into, PRIMERS, options,
                acceptedLines::add, false);
        java.util.List<String> read = into.byOligo().getOrDefault("g-F", java.util.List.of()).stream()
                .map(Site::sequenceId).toList();
        assertTrue(expected.size() > 1000 && expected.size() < 19_000, expected.size() + " accepted");
        assertEquals(expected, read);
        assertEquals(expected, acceptedLines.stream().map(l -> l.substring(0, l.indexOf('\t'))).toList());
    }

    @Test
    void theTmCacheKeepsTheSitesItKeepsMeetingAndHoldsAtMostTwoGenerations() {
        TmGate.remember("hot", 1.5);
        for (int i = 0; i < 3 * TmGate.CACHE_GENERATION; i++) {
            TmGate.remember("site " + i, i);
            if (i % (TmGate.CACHE_GENERATION / 2) == 0) {
                assertEquals(1.5, TmGate.cached("hot"), "a site met again is kept");
            }
            assertTrue(TmGate.cachedTms() <= 2 * TmGate.CACHE_GENERATION + 1, TmGate.cachedTms() + " kept");
        }
        assertEquals(1.5, TmGate.cached("hot"));
        assertEquals(null, TmGate.cached("site 0"), "a site not met again is dropped");
        assertEquals(3.0 * TmGate.CACHE_GENERATION - 1, TmGate.cached("site " + (3 * TmGate.CACHE_GENERATION - 1)));
        // Computed Tms are the same whether kept or not.
        TmGate gate = TmGate.at(60);
        double first = gate.perfectTm(PRIMER);
        for (int i = 0; i < 2 * TmGate.CACHE_GENERATION; i++) {
            TmGate.remember("filler " + i, i);
        }
        assertEquals(first, gate.perfectTm(PRIMER), 0);
    }
}
