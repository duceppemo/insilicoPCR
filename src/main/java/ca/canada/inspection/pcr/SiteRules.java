package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;

import java.util.Optional;

/**
 * The rules a site is accepted by (since 2.0): its Tm on the template passes the {@link TmGate}, and a primer's
 * weighted penalty of imperfections inside the 3' window does not exceed {@code maxThreePrimePenalty} (the 3'
 * rule). Hydrolysis probes (-P) do not extend: the Tm alone decides for them.
 *
 * <p>A site is the oligo aligned from end to end ({@link Site}), so the rules read every base of it from its
 * alignment: the bases a primer has beyond the end of a sequence face nothing, and count as bases that do not
 * pair.</p>
 */
public final class SiteRules {

    private SiteRules() {
    }

    /**
     * A site with the template strand its oligo anneals to: the Tm, the costly part, can then be computed apart,
     * in parallel.
     *
     * @param site              the site; a primer's with its 5' bases counted ({@link Site#withFivePrimeFree})
     * @param placement         the template strand under the site, and where the site's alignment puts the oligo
     *                          on it; {@code null} for a site that fails the 3' rule, which needs no Tm
     * @param threePrimePenalty the 3' penalty of a primer's site ({@code --3p-penalty}); 0 for a probe
     * @param primes            whether it passes the 3' rule (a probe always does: it does not extend)
     */
    public record Judged(Site site, TmGate.Placement placement, int threePrimePenalty, boolean primes) {
        /**
         * The Tm of the site, °C ({@link TmGate#siteTm(Site, TmGate.Placement)});
         * {@link Double#NEGATIVE_INFINITY} for a site that fails the 3' rule, which has no placement: it needs no
         * Tm.
         */
        public double tm(TmGate gate) {
            return gate.siteTm(site, placement);
        }

        /** Whether the rules accept the site, its Tm being {@code tm}: the one acceptance test. */
        public boolean accepted(TmGate gate, double tm) {
            return primes && gate.accepts(site.oligoId(), tm);
        }

        /** The site, with its Tm {@code tm}, when the rules accept it ({@link #accepted}); empty otherwise. */
        public Optional<Site> acceptedSite(TmGate gate, double tm) {
            return accepted(gate, tm) ? Optional.of(site.withTm(tm)) : Optional.empty();
        }
    }

    /**
     * The 3' rule of {@code site}, and the strand under it. The 3' rule costs nothing, so a site that fails it
     * needs no Tm; it is kept, for what the run says of an oligo without an accepted site (its best site, and why
     * that one fails).
     */
    public static Judged judge(Site site, AmpliconOptions options) {
        if (PrimerId.isProbe(site.oligoId())) {
            return new Judged(site, TmGate.placement(site), 0, true);
        }
        Site primer = site.withFivePrimeFree(AmpliconOptions.FIVE_PRIME_FREE);
        int penalty = primer.threePrimePenalty(options.threePrimeWindow());
        boolean primes = penalty <= options.maxThreePrimePenalty();
        return new Judged(primer, primes ? TmGate.placement(primer) : null, penalty, primes);
    }

    /** {@code site} with its Tm, when the rules accept it; empty otherwise. One site at a time. */
    public static Optional<Site> accepted(Site site, AmpliconOptions options) {
        TmGate gate = options.tmGate();
        Judged judged = judge(site, options);
        return judged.acceptedSite(gate, judged.tm(gate));
    }

    /** Whether the rules accept {@code site}. */
    public static boolean accepts(Site site, AmpliconOptions options) {
        return accepted(site, options).isPresent();
    }

    /**
     * A primer's site the rules reject only because its 3' end runs off the end of a linear sequence (a contig
     * ends inside its site), when it would be accepted were its bases past the end to pair: for the warning that
     * a product could span the break ({@link SplitAcrossContigs}), never for a product. The site as on the
     * sequence. At least {@link #minimumOnSequence} of the primer's bases must lie on the sequence: a few bases at
     * a contig's end match some primer by chance (7 to 9 of them made every such warning on 2,022 genomes in
     * 0.15.3).
     *
     * @param sequenceLength the length of the sequence the site is on; 0 or less when it is not known (no site
     *                       is then taken as cut)
     * @param circular       whether the sequence is a circle: it has no end
     */
    public static Optional<Site> cutBySequenceEnd(Site site, AmpliconOptions options, int sequenceLength,
                                                  boolean circular) {
        if (PrimerId.isProbe(site.oligoId()) || site.fivePrimeUncovered() + site.threePrimeUncovered() == 0) {
            return Optional.empty();
        }
        Site onSequence = site.withFivePrimeFree(AmpliconOptions.FIVE_PRIME_FREE);
        Site paired = pairedPastTheEnd(onSequence, sequenceLength, circular);
        return paired != null && onSequence.alignedOligoBases() >= minimumOnSequence(onSequence.oligoLength())
                && !accepts(onSequence, options) && accepts(paired, options)
                ? Optional.of(onSequence) : Optional.empty();
    }

    /**
     * Fewest bases of a primer {@code primerLength} long that must lie on a contig for its site to be taken as cut
     * by the contig's end ({@link #cutBySequenceEnd}): 12, or half the primer when that is more.
     */
    static int minimumOnSequence(int primerLength) {
        return Math.max(MIN_CUT_ON_SEQUENCE, (primerLength + 1) / 2);
    }

    private static final int MIN_CUT_ON_SEQUENCE = 12;

    /**
     * {@code site}, a primer's, with its 3' bases that lie past the end of its linear sequence added to the
     * alignment as pairing: whether the primer binds there, its 3' end on the next piece of the genome (a contig
     * ends inside its site). {@code null} when no 3' base of it lies past the end, or the sequence is a circle or
     * of no known length.
     */
    static Site pairedPastTheEnd(Site site, int sequenceLength, boolean circular) {
        int beyond = site.threePrimeUncovered();
        if (circular || sequenceLength <= 0 || beyond == 0) {
            return null;
        }
        boolean plus = site.plus();
        if (plus ? site.end() + beyond <= sequenceLength : site.start() - beyond >= 1) {
            return null; // left out within the sequence: its bases do not pair
        }
        // The oligo's last bases, as the sequence would read them: the oligo's own on the plus strand, their
        // complement from its 3' end backwards on the minus strand.
        String oligo = site.oligo().toUpperCase(java.util.Locale.ROOT);
        String last = oligo.substring(oligo.length() - beyond);
        if (plus) {
            return Site.of(site.sequenceId(), site.oligoId(), site.oligo(), true, site.start(), site.oligoFrom(),
                    site.templateAligned() + last, site.oligoAligned() + last);
        }
        String facing = Dna.reverseComplement(last);
        return Site.of(site.sequenceId(), site.oligoId(), site.oligo(), false, site.start() - beyond,
                site.oligoFrom(), facing + site.templateAligned(), facing + site.oligoAligned());
    }
}
