package ca.canada.inspection.model;

/**
 * The best site an oligo has that the Tm rule rejected (since 2.0): what the run says of an assay without a product.
 *
 * @param site                the site, with its Tm ({@link Site#tm}); {@code NaN} for a site that fails the 3'
 *                            rule, whose Tm is not worked out
 * @param threePrimePenalty   its 3' penalty ({@code --3p-penalty}); 0 for a probe
 * @param neededTm            the Tm a site of the oligo needs, °C; {@code NaN} when unknown
 * @param failsThreePrimeRule whether the site fails the 3' rule
 */
public record NearMiss(Site site, int threePrimePenalty, double neededTm, boolean failsThreePrimeRule) {

    /** How far below the Tm it needs a site may melt and still look like the oligo's site ({@link #plausible}), °C. */
    public static final double PLAUSIBLE_TM_RANGE = 10;

    /**
     * How many bases a site failing the 3' rule may differ from its oligo by and still look like the oligo's site
     * ({@link #plausible}): as many mismatches, or fewer differences with an indel among them
     * ({@link #differences}).
     */
    public static final int PLAUSIBLE_DIFFERENCES = 3;
    /** What a mismatched or unpaired base counts in {@link #differences}; each base of an indel one more. */
    private static final int MISMATCH = 2;

    /** A site that passes the 3' rule and melts at {@code tm} °C, below the {@code neededTm} it needs. */
    public static NearMiss of(Site site, double tm, int threePrimePenalty, double neededTm) {
        return new NearMiss(site.withTm(tm), threePrimePenalty, neededTm, false);
    }

    /** {@link #of(Site, double, int, double)} of a site whose needed Tm is unknown. */
    public static NearMiss of(Site site, double tm, int threePrimePenalty) {
        return of(site, tm, threePrimePenalty, Double.NaN);
    }

    /** A site that fails the 3' rule, with a 3' penalty of {@code threePrimePenalty}: its Tm is not worked out. */
    public static NearMiss failingThreePrimeRule(Site site, int threePrimePenalty, double neededTm) {
        return new NearMiss(site.withTm(Double.NaN), threePrimePenalty, neededTm, true);
    }

    /**
     * A site that fails the 3' rule and melts at {@code tm} °C below the {@code neededTm} it needs: one the flag line
     * would keep at that Tm (since 3.1), so its Tm was worked out. It fails both rules; the 3' rule is said of it, as
     * of any site that fails it.
     */
    public static NearMiss failingBoth(Site site, double tm, int threePrimePenalty, double neededTm) {
        return new NearMiss(site.withTm(tm), threePrimePenalty, neededTm, true);
    }

    /** {@link #failingThreePrimeRule(Site, int, double)} of a site whose needed Tm is unknown. */
    public static NearMiss failingThreePrimeRule(Site site, int threePrimePenalty) {
        return failingThreePrimeRule(site, threePrimePenalty, Double.NaN);
    }

    /** The site's Tm, °C; {@code NaN} when it was not worked out (it fails the 3' rule). */
    public double tm() {
        return site.tm();
    }

    /**
     * Whether the site looks like a site of the oligo, not a chance match of a few bases: it melts within
     * {@link #PLAUSIBLE_TM_RANGE} of the Tm it needs (any Tm when that is unknown), or it fails the 3' rule only,
     * differing from the oligo by at most {@link #PLAUSIBLE_DIFFERENCES} bases.
     */
    public boolean plausible() {
        if (failsThreePrimeRule()) {
            return differences() <= MISMATCH * PLAUSIBLE_DIFFERENCES;
        }
        return Double.isNaN(neededTm) || tm() >= neededTm - PLAUSIBLE_TM_RANGE;
    }

    /**
     * How far the site is from its oligo: 2 for each mismatch and each base left unpaired, 3 for each base of an
     * indel, as an alignment of the two is costed. A stretch of the oligo found by chance and the rest made to
     * fit with indels is then further from the oligo than its own site with as many substitutions.
     */
    private int differences() {
        return MISMATCH * (site.alignedMismatchesPastFivePrimeFree() + site.fivePrimeUnpairedBases()
                + site.threePrimeUncovered()) + site.gaps();
    }

    /**
     * Whether this site is more like the oligo's own site than {@code other}: the one to name as the oligo's best
     * rejected site. An order: of any three sites, if the first comes before the second and the second before the
     * third, the first comes before the third, so the site kept of many does not depend on the order they are met
     * in.
     *
     * <ol>
     *   <li>The site that differs less from the oligo ({@link #differences}).</li>
     *   <li>Then a site that passes the 3' rule before one that does not.</li>
     *   <li>Then the higher Tm; between two that fail the 3' rule, the lower penalty, then the longer
     *   alignment.</li>
     * </ol>
     *
     * <p>Measured (2026-11): on 5,737 primers' own sites degraded on purpose and rejected, among the chance sites
     * of their genomes, this order names the degraded site 93.5 % of the time, and 88.7 % on 177 sites of
     * <i>L. monocytogenes</i> primers in <i>L. innocua</i>; the order before it (sites within 10 °C of the Tm
     * needed first, then as here) 91.1 % and 75.1 %; one that puts the 3' rule or the Tm first, 24 to 62 %. Such
     * an order names the site nearest to being accepted instead, which is another question:
     * {@link #nearerToAcceptedThan} answers it, and the run says both.</p>
     */
    public boolean closerThan(NearMiss other) {
        if (differences() != other.differences()) {
            return differences() < other.differences();
        }
        if (failsThreePrimeRule() != other.failsThreePrimeRule()) {
            return !failsThreePrimeRule();
        }
        if (!failsThreePrimeRule()) {
            return tm() > other.tm();
        }
        if (threePrimePenalty != other.threePrimePenalty) {
            return threePrimePenalty < other.threePrimePenalty;
        }
        return matched() > other.matched();
    }

    /**
     * Whether this site is nearer to being accepted than {@code other}, of sites that pass the 3' rule and fail
     * the Tm rule alone: the one that melts higher. A site that fails the 3' rule is not nearer than any.
     */
    public boolean nearerToAcceptedThan(NearMiss other) {
        if (failsThreePrimeRule() || other.failsThreePrimeRule()) {
            return !failsThreePrimeRule() && other.failsThreePrimeRule();
        }
        return tm() > other.tm();
    }

    /** Whether the two are the same place of the same sequence, on the same strand. */
    public boolean samePlaceAs(NearMiss other) {
        return site.sequenceId().equals(other.site.sequenceId()) && site.start() == other.site.start()
                && site.end() == other.site.end() && site.plus() == other.site.plus();
    }

    /** The columns of the site's alignment, less those of two different bases. */
    private int matched() {
        return site.templateAligned().length() - site.mismatches();
    }
}
