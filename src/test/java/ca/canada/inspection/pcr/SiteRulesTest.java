package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The rules a site is accepted by: a primer's 3' end, then the Tm of the oligo where it is aligned. */
class SiteRulesTest {

    /** Options with the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static AmpliconOptions.Builder flagging() {
        return AmpliconOptions.builder().threePrimeFlagPenalty(3);
    }

    /** The 3' rule as up to 3.0: no flag line (--3p-flag-penalty 0), a site that fails it is refused. */
    private static final AmpliconOptions STRICT = AmpliconOptions.builder().threePrimeFlagPenalty(0).build();
    private static final AmpliconOptions LENIENT_THREE_PRIME = flagging().threePrimePenalty(99).build();

    /** Options whose Tm rule needs {@code minimum} °C, the margin being 5; the flag line of 3.1.0 (3). */
    private static AmpliconOptions needing(double minimum) {
        return flagging().tmGate(TmGate.at(minimum + TmGate.DEFAULT_MARGIN)).build();
    }

    /** As {@link #needing}, without a flag line: the 3' rule as up to 3.0. */
    private static AmpliconOptions needingWithoutFlag(double minimum) {
        return AmpliconOptions.builder().threePrimeFlagPenalty(0).tmGate(TmGate.at(minimum + TmGate.DEFAULT_MARGIN))
                .build();
    }

    /** A site of the whole 20-mer on the plus strand at 101 to 120, over {@code template}. */
    private static Site whole(String oligoId, String template) {
        return Site.of("contig1", oligoId, PRIMER_20, true, 101, 1, template, PRIMER_20);
    }

    /** A site on the plus strand of the 20-mer's bases {@code from} to {@code to}: the others lie beyond an end. */
    private static Site part(String oligoId, int from, int to) {
        String aligned = PRIMER_20.substring(from - 1, to);
        return Site.of("contig1", oligoId, PRIMER_20, true, 100 + from, from, aligned, aligned);
    }

    /** {@code PRIMER_20} with another base at each of {@code indexes} (from 0). */
    private static String changed(int... indexes) {
        StringBuilder bases = new StringBuilder(PRIMER_20);
        for (int index : indexes) {
            bases.setCharAt(index, bases.charAt(index) == 'A' ? 'C' : 'A');
        }
        return bases.toString();
    }

    /** The Tm of {@code site}, whatever its 3' end. */
    private static double tm(Site site) {
        return SiteRules.judge(site, LENIENT_THREE_PRIME).tm(TmGate.DEFAULT);
    }

    @Test
    void aPerfectSiteIsAcceptedWithItsTm() {
        Optional<Site> site = SiteRules.accepted(whole("assay-F", PRIMER_20), STRICT);
        assertTrue(site.isPresent());
        assertEquals("assay-F", site.get().oligoId());
        assertEquals(TmGate.DEFAULT.perfectTm(PRIMER_20), site.get().tm(), 1e-9);
        assertTrue(SiteRules.accepts(whole("assay-F", PRIMER_20), STRICT));
    }

    @Test
    void aPrimerCutByTheContigEndNeedsTwelveBasesOrHalfOfItOnTheContig() {
        // A 20-mer whose first n bases are the last n of a contig: its 3' end runs off the end. With 12 on the
        // contig it is a cut site; with 11, a chance match of a few bases (7 to 9 made every warning on 2,022
        // genomes in 0.15.3).
        for (int onContig : new int[]{12, 11}) {
            String aligned = PRIMER_20.substring(0, onContig);
            Site site = Site.of("contig1", "assay-F", PRIMER_20, true, 11, 1, aligned, aligned);
            Optional<Site> cut = SiteRules.cutBySequenceEnd(site, STRICT, 10 + onContig, false);
            assertEquals(onContig >= 12, cut.isPresent(), onContig + " bases on the contig");
        }
        assertEquals(12, SiteRules.minimumOnSequence(20));
        assertEquals(12, SiteRules.minimumOnSequence(23));
        assertEquals(13, SiteRules.minimumOnSequence(25));
        assertEquals(15, SiteRules.minimumOnSequence(30));
    }

    @Test
    void aSiteIsCutOnlyByTheEndOfALinearSequenceOfKnownLength() {
        String aligned = PRIMER_20.substring(0, 14);
        Site atEnd = Site.of("contig1", "assay-F", PRIMER_20, true, 101, 1, aligned, aligned);
        assertTrue(SiteRules.cutBySequenceEnd(atEnd, STRICT, 114, false).isPresent());
        assertTrue(SiteRules.cutBySequenceEnd(atEnd, STRICT, 114, true).isEmpty(), "a circle has no end");
        assertTrue(SiteRules.cutBySequenceEnd(atEnd, STRICT, 0, false).isEmpty(), "a length that is not known");
        assertTrue(SiteRules.cutBySequenceEnd(atEnd, STRICT, 200, false).isEmpty(), "the sequence goes on");
        // A probe makes no product; a whole site is not cut; and one the rules accept as it is needs no warning.
        assertTrue(SiteRules.cutBySequenceEnd(Site.of("contig1", "assay-P", PRIMER_20, true, 101, 1, aligned,
                aligned), STRICT, 114, false).isEmpty());
        assertTrue(SiteRules.cutBySequenceEnd(whole("assay-F", PRIMER_20), STRICT, 120, false).isEmpty());
        assertTrue(SiteRules.cutBySequenceEnd(part("assay-F", 3, 20), needing(1), 120, false).isEmpty());
    }

    @Test
    void thePrimersBasesPastTheEndAreTakenToPairOnEitherStrand() {
        // Plus strand: the last 6 bases lie past the end of a sequence of 114.
        String first = PRIMER_20.substring(0, 14);
        Site plus = SiteRules.pairedPastTheEnd(Site.of("c", "assay-F", PRIMER_20, true, 101, 1, first, first), 114,
                false);
        assertEquals(Site.of("c", "assay-F", PRIMER_20, true, 101, 1, PRIMER_20, PRIMER_20), plus);
        // Minus strand: the sequence starts inside the site, whose 3' end lies before its first base.
        String reverse = Dna.reverseComplement(PRIMER_20);
        String last = reverse.substring(6);
        Site minus = SiteRules.pairedPastTheEnd(Site.of("c", "assay-F", PRIMER_20, false, 1, 1, last, last), 500,
                false);
        assertEquals(Site.of("c", "assay-F", PRIMER_20, false, -5, 1, reverse, reverse), minus);
        assertEquals(0, minus.threePrimeUncovered());
        // No base past the end: nothing to add.
        assertNull(SiteRules.pairedPastTheEnd(whole("assay-F", PRIMER_20), 120, false));
    }

    @Test
    void aPrimerWhoseThreePrimeEndLiesPastTheEndIsRejectedByTheThreePrimeRuleWhateverItsTm() {
        // Bases 1 to 18 on the sequence: the 2 at the 3' end face nothing.
        Site site = part("assay-F", 1, 18);
        assertFalse(SiteRules.accepts(site, needing(1)));
        SiteRules.Judged judged = SiteRules.judge(site, STRICT);
        assertTrue(!judged.primes() && judged.placement() == null, "no Tm is worked out for it");
        assertEquals(Double.NEGATIVE_INFINITY, judged.tm(TmGate.DEFAULT));
    }

    @Test
    void aSiteMissingFivePrimeBasesIsJudgedByTheTmOfTheBasesItHas() {
        // 2 bases beyond the sequence's end at the 5' side melt a little lower than the whole site, 10 much lower;
        // neither is rejected for the count, as --5p-truncation did in 1.x.
        Site two = part("assay-F", 3, 20);
        Site ten = part("assay-F", 11, 20);
        double wholeTm = tm(whole("assay-F", PRIMER_20));
        double twoTm = tm(two);
        double tenTm = tm(ten);
        assertTrue(wholeTm > twoTm && twoTm > tenTm, wholeTm + " " + twoTm + " " + tenTm);
        assertTrue(SiteRules.accepts(two, needing(twoTm - 0.1)));
        assertFalse(SiteRules.accepts(two, needing(twoTm + 0.1)));
        assertTrue(SiteRules.accepts(ten, needing(tenTm - 0.1)), "not refused by count");
    }

    @Test
    void aThreePrimeBasePastTheEndCountsAsAMismatchAndForTheThreePrimeRule() {
        // Bases 1 to 19 on the sequence: the 3' base faces nothing. It counts as a mismatch, and its 3' penalty
        // (3) is over the default 0.
        Site site = part("assay-F", 1, 19);
        assertFalse(SiteRules.accepts(site, STRICT));
        Optional<Site> accepted = SiteRules.accepted(site,
                flagging().threePrimePenalty(3).tmGate(TmGate.at(10)).build());
        assertTrue(accepted.isPresent());
        assertEquals(1, accepted.get().primerMismatches());
        // A base past the end is not known to mismatch: no flagged site (since 3.1), and a product could span the
        // break from it, as without a flag line.
        SiteRules.Judged judged = SiteRules.judge(site, needing(10));
        assertFalse(judged.flagged() || judged.primes());
        assertFalse(SiteRules.accepts(site, needing(10)));
        assertTrue(SiteRules.cutBySequenceEnd(site, needing(10), 1000, false).isEmpty(), "not past the end of 1000");
        assertTrue(SiteRules.cutBySequenceEnd(site, needing(10), 119, false).isPresent(), "past the end of 119");
        // Joined, a site the flag line would keep is still refused by the 3' rule: no product across the break
        // that counts, and so no cut site (a mismatch 2 bases from the 3' end, and its last base past the end).
        String twoFromEnd = changed(17).substring(0, 19);
        Site mismatched = Site.of("contig1", "assay-F", PRIMER_20, true, 101, 1, twoFromEnd,
                PRIMER_20.substring(0, 19));
        assertTrue(SiteRules.cutBySequenceEnd(mismatched, needing(10), 119, false).isEmpty());
    }

    @Test
    void aMismatchWithinTheFivePrimeFreeBasesIsAnUnpairedFivePrimeBase() {
        // One mismatch at base 5: within the first 5 bases, it is a 5' base that does not pair, and the report
        // says so.
        Optional<Site> site = SiteRules.accepted(whole("assay-F", changed(4)), needing(1));
        assertTrue(site.isPresent());
        assertEquals(0, site.get().primerMismatches());
        assertEquals(1, site.get().fivePrimeUnpairedBases());
    }

    @Test
    void mismatchesOnEitherSideOfTheFivePrimeFreeBasesAreCountedApart() {
        // Mismatches at bases 4 and 7: base 4 is within the first 5, an unpaired base; base 7 is one mismatch.
        // The Tm is the whole site's, both included.
        Site twice = whole("assay-F", changed(3, 6));
        Optional<Site> site = SiteRules.accepted(twice, needing(1));
        assertTrue(site.isPresent());
        assertEquals(1, site.get().primerMismatches());
        assertEquals(1, site.get().fivePrimeUnpairedBases(), "base 4");
        assertEquals(101, site.get().fivePrimeTerminus());
        assertTrue(tm(twice) < tm(whole("assay-F", changed(6))));
    }

    @Test
    void aMismatchOutsideTheThreePrimeWindowLowersTheTm() {
        // A mismatch at primer position 6: the site is accepted when its Tm reaches the minimum, whatever the count.
        Site site = whole("assay-F", changed(5));
        double siteTm = tm(site);
        assertTrue(siteTm < tm(whole("assay-F", PRIMER_20)));
        assertTrue(SiteRules.accepts(site, needing(siteTm - 0.1)));
        assertFalse(SiteRules.accepts(site, needing(siteTm + 0.1)));
    }

    @Test
    void mismatchInsideThreePrimeWindowIsRejectedByDefaultWhateverItsTm() {
        // Mismatch at primer position 18 (distance 2): the default 3' penalty of 0 rejects it.
        Site site = whole("assay-F", changed(17));
        assertFalse(SiteRules.accepts(site, needingWithoutFlag(1)));
        // Raising the 3' penalty allowance rescues it (G/C mismatch at distance 2 scores 2+1).
        assertTrue(SiteRules.accepts(site,
                flagging().threePrimePenalty(3).tmGate(TmGate.at(10)).build()));
        assertFalse(SiteRules.flagged(site, flagging().threePrimePenalty(3).build()),
                "accepted by the 3' rule: not a flagged site");
    }

    @Test
    void theFlagLineKeepsASiteTheThreePrimeRuleAloneRefuses() {
        // Since 3.1 the flag line (3, the default of 3.1.0) keeps it, as a flagged site: its Tm is worked out and passes.
        Site site = whole("assay-F", changed(17));
        SiteRules.Judged judged = SiteRules.judge(site, needing(1));
        assertFalse(judged.primes());
        assertTrue(judged.flagged());
        assertTrue(judged.needsTm() && judged.placement() != null);
        assertEquals(3, judged.threePrimePenalty());
        Optional<Site> kept = SiteRules.accepted(site, needing(1));
        assertTrue(kept.isPresent());
        assertTrue(SiteRules.flagged(kept.get(), needing(1)));
        assertEquals(3, SiteRules.threePrimePenalty(kept.get(), needing(1)));
        // Not when its Tm fails, nor above the line, nor for an assay that declares 3p=strict.
        assertFalse(SiteRules.accepts(site, needing(tm(site) + 0.1)));
        assertFalse(SiteRules.accepts(site, AmpliconOptions.builder().threePrimeFlagPenalty(2)
                .tmGate(TmGate.at(1 + TmGate.DEFAULT_MARGIN)).build()));
        assertFalse(SiteRules.accepts(site, needing(1).withStrictThreePrime(java.util.Set.of("assay"))));
        assertTrue(SiteRules.accepts(site, needing(1).withStrictThreePrime(java.util.Set.of("other"))));
        // Two mismatches at the 3' end score more than the line: refused, no Tm worked out.
        SiteRules.Judged twice = SiteRules.judge(whole("assay-F", changed(17, 19)), needing(1));
        assertFalse(twice.flagged() || twice.needsTm());
    }

    @Test
    void probesAreExemptFromThreePrimeRules() {
        // A probe whose last 2 bases lie past the sequence's end: judged by its Tm alone, probes do not extend.
        assertTrue(SiteRules.accepts(part("assay-P", 1, 18), needing(1)));
        SiteRules.Judged judged = SiteRules.judge(part("assay-P", 1, 18), STRICT);
        assertTrue(judged.primes());
        assertEquals(0, judged.threePrimePenalty());
        assertEquals(0, judged.site().fivePrimeFree(), "a probe has no free 5' bases");
    }

    @Test
    void aProbeMismatchLowersItsTm() {
        // One internal mismatch in the probe, probe position 10: no 3' rules apply, its Tm decides.
        Site site = whole("assay-P", changed(9));
        double siteTm = tm(site);
        assertTrue(siteTm < tm(whole("assay-P", PRIMER_20)));
        assertTrue(SiteRules.accepts(site, needing(siteTm - 0.1)));
        assertFalse(SiteRules.accepts(site, needing(siteTm + 0.1)));
    }

    @Test
    void theParallelReadAndTheOneSiteTestApplyTheSameTest() {
        // SiteTable.read works the Tms out in parallel and decides with Judged.accepted, as accepted does.
        SiteRules.Judged judged = SiteRules.judge(whole("assay-F", PRIMER_20), STRICT);
        double siteTm = judged.tm(TmGate.DEFAULT);
        for (double minimum : new double[]{siteTm - 0.1, siteTm + 0.1}) {
            TmGate gate = TmGate.at(minimum + TmGate.DEFAULT_MARGIN);
            assertEquals(judged.accepted(gate, siteTm), SiteRules.accepts(judged.site(), needing(minimum)),
                    "at " + minimum);
            assertEquals(judged.accepted(gate, siteTm), judged.acceptedSite(gate, siteTm).isPresent());
        }
    }
}
