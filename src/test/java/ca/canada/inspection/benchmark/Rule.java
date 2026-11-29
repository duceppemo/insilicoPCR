package ca.canada.inspection.benchmark;

import ca.canada.inspection.thermo.Thal;

/**
 * The rule a primer or probe site is accepted by, as the documentation states it (Amplicon Calling), applied to a
 * site the benchmark planted itself: the oligo's Tm where it lies on the template strand under it must reach the
 * annealing temperature less the margin, and a primer's last bases must pair. It is worked out here from the
 * planted bases alone, by Primer3's thermodynamic alignment kept to the place the oligo lies at ({@link Thal#placed},
 * checked against {@code ntthal} by its own tests), so that the answer does not depend on how the program under
 * test finds its sites: what the benchmark measures is whether the search finds the sites the rule accepts, and
 * only those.
 *
 * <p>The template bases under an oligo are those from its 5' end to its 3' end, and no base beside them (3.0; the
 * rule of 2.x let the Tm calculation look for its own alignment, on a window that the search chose). Where the
 * oligo lies is its alignment on the template with the fewest differences, ending where the planted site ends: 2
 * for a mismatch, 3 for each base of an indel, as the documentation counts them. It is worked out here, by a small
 * alignment of its own ({@link #readings}), and not taken from how the site was planted: a site planted with four
 * substitutions near its 5' end can be read with one indel instead, which is fewer differences, and the oligo
 * then melts lower there than on the planted reading. When a site has several such alignments that the rule does
 * not judge alike, it is {@link Verdict#BORDERLINE}: run and listed, not scored.</p>
 *
 * @param minimumTm the lowest Tm of an accepted site, °C ({@code --anneal-temp} less {@code --tm-margin})
 * @param guard     how far from {@code minimumTm} the Tm must be for the site to be scored, °C
 * @param window    the 3' bases of a primer that must pair ({@code --3p-window}, with {@code --3p-penalty 0})
 */
record Rule(double minimumTm, double guard, int window) {

    /**
     * The program's defaults: 60 °C less 5, a 3' window of 5 without a mismatch. No guard: the Tm of an oligo
     * placed on its site is one number, and a site at 55.0 °C is accepted.
     */
    static final Rule DEFAULT = new Rule(55, 0, 5);

    /** The reaction of the program's defaults: 50 mM Na+, 3 mM Mg2+, 0.8 mM dNTP, 250 nM oligo. */
    private static final Thal.Args REACTION = new Thal.Args(Thal.Type.ANY, Thal.MAX_LOOP, 50, 3, 0.8, 250,
            Thal.TEMP_KELVIN);

    enum Verdict {
        ACCEPT, REJECT, BORDERLINE
    }

    /**
     * What the rule says of one site.
     *
     * @param tm     the oligo's Tm on the planted bases, read as they were planted, °C
     * @param lowest the lowest Tm over the site's alignments with the fewest differences, °C
     * @param highest the highest
     * @param why    the rule that decides, for the scorecard
     */
    record Site(Verdict verdict, double tm, double lowest, double highest, String why) {

        /** For the scorecard: {@code site Tm 57.2 (56.8 to 58.1); accept: Tm}. */
        String text() {
            return String.format(java.util.Locale.ROOT, "site Tm %.1f (%.1f to %.1f); %s: %s", tm, lowest, highest,
                    verdict.name().toLowerCase(java.util.Locale.ROOT), why);
        }
    }

    /**
     * The Tm of {@code oligo} on {@code strand}, both 5' to 3', wherever the two pair best, °C; 0 when they form no
     * duplex. For an oligo on its own complement, where that is the place it lies at.
     */
    static double tm(String oligo, String strand) {
        Thal.Result result = Thal.thal(oligo, strand, REACTION);
        return result.found() ? result.tm() : Math.min(0, result.tm());
    }

    /** The Tm of {@code oligo} on its perfect complement, °C. */
    static double perfectTm(String oligo) {
        return tm(oligo, Seq.reverseComplement(oligo));
    }

    /**
     * The Tm of {@code oligo} lying on {@code site}, the template in the oligo's own sense, end on end, °C; 0 when
     * they form no duplex there. Their bases pair as they face each other, or as far along as an indel moves them
     * when the two are not of one length: numbering each strand from its 5' end, a base of the oligo and the base
     * of the template strand it may pair with add up to the shorter length plus 1, up to the longer plus 1.
     */
    static double placedTm(String oligo, String site) {
        Thal.Result result = Thal.placed(oligo, Seq.reverseComplement(site), Math.min(oligo.length(), site.length()) + 1,
                Math.max(oligo.length(), site.length()) + 1, REACTION);
        // A structure that takes heat to form is no duplex.
        return result.found() && result.dH() < 0 ? result.tm() : Math.min(0, result.tm());
    }

    /** What a mismatch and a base of an indel count in an alignment, as the documentation states them. */
    private static final int MISMATCH = 2;
    private static final int INDEL = 3;

    /**
     * A way to lay an oligo on a template: the bases under it, counted back from where the site ends, and how far
     * its indels move its bases.
     *
     * @param length the template bases under the oligo
     * @param least  the fewest bases the oligo is ahead of the template by, over its columns that hold a base of
     *               each, counting both from the 3' end of the oligo: 0 without an indel
     * @param most   the most
     */
    record Reading(int length, int least, int most) {
    }

    /**
     * Every way to lay the whole of {@code oligo} on {@code template} (in the oligo's sense, ending where the site
     * ends) with the fewest differences, {@link #MISMATCH} for a mismatch and {@link #INDEL} for each base of an
     * indel. Both are read from their 3' ends back: the oligo's last base lies on the template's last.
     */
    static java.util.Set<Reading> readings(String oligo, String template) {
        int n = oligo.length();
        int width = Math.min(template.length(), n + 4);
        int[][] cost = new int[n + 1][width + 1];
        // For each cell, the (least, most) pairs of the cheapest alignments that reach it; none before a column
        // holds a base of each.
        @SuppressWarnings("unchecked")
        java.util.Set<Long>[][] spans = new java.util.Set[n + 1][width + 1];
        for (int a = 0; a <= n; a++) {
            for (int b = 0; b <= width; b++) {
                spans[a][b] = new java.util.HashSet<>();
                if (a == 0 && b == 0) {
                    spans[a][b].add(span(Integer.MAX_VALUE, Integer.MIN_VALUE));
                    continue;
                }
                int pair = a > 0 && b > 0 ? cost[a - 1][b - 1]
                        + (oligo.charAt(n - a) == template.charAt(template.length() - b) ? 0 : MISMATCH) : Integer.MAX_VALUE;
                int noTemplate = a > 0 ? cost[a - 1][b] + INDEL : Integer.MAX_VALUE;
                int noOligo = b > 0 ? cost[a][b - 1] + INDEL : Integer.MAX_VALUE;
                int best = Math.min(pair, Math.min(noTemplate, noOligo));
                cost[a][b] = best;
                if (pair == best) {
                    int ahead = a - b;
                    for (long from : spans[a - 1][b - 1]) {
                        spans[a][b].add(span(Math.min(least(from), ahead), Math.max(most(from), ahead)));
                    }
                }
                if (noTemplate == best) {
                    spans[a][b].addAll(spans[a - 1][b]);
                }
                if (noOligo == best) {
                    spans[a][b].addAll(spans[a][b - 1]);
                }
            }
        }
        int fewest = Integer.MAX_VALUE;
        for (int b = 1; b <= width; b++) {
            fewest = Math.min(fewest, cost[n][b]);
        }
        java.util.Set<Reading> readings = new java.util.LinkedHashSet<>();
        for (int b = 1; b <= width; b++) {
            if (cost[n][b] == fewest) {
                for (long one : spans[n][b]) {
                    if (least(one) <= most(one)) {
                        readings.add(new Reading(b, least(one), most(one)));
                    }
                }
            }
        }
        return readings;
    }

    private static long span(int least, int most) {
        return ((long) least << 32) | (most & 0xFFFFFFFFL);
    }

    private static int least(long span) {
        return (int) (span >> 32);
    }

    private static int most(long span) {
        return (int) span;
    }

    /**
     * The Tm of {@code oligo} laid on {@code template} as {@code reading} says, °C; 0 when they form no duplex
     * there. Numbering each strand from its 5' end, the oligo's last base and the template strand's first add up
     * to the oligo's length plus 1, and a base the oligo is ahead by takes 1 from the sum.
     */
    static double tm(String oligo, String template, Reading reading) {
        String under = template.substring(template.length() - reading.length());
        Thal.Result result = Thal.placed(oligo, Seq.reverseComplement(under), oligo.length() + 1 - reading.most(),
                oligo.length() + 1 - reading.least(), REACTION);
        return result.found() && result.dH() < 0 ? result.tm() : Math.min(0, result.tm());
    }

    /**
     * Judges the site of {@code oligo} whose template reads {@code site} in the oligo's own sense (the oligo itself
     * for a perfect site).
     *
     * @param before the template bases before the site's 5' end, in the oligo's sense (the last one beside the
     *               site): an alignment with an indel can start among them
     * @param primer whether the 3' rule applies: not to a probe
     */
    Site judge(String oligo, String site, String before, boolean primer) {
        double planted = placedTm(oligo, site);
        String template = before + site;
        double lowest = Double.POSITIVE_INFINITY;
        double highest = Double.NEGATIVE_INFINITY;
        for (Reading reading : readings(oligo, template)) {
            double tm = tm(oligo, template, reading);
            lowest = Math.min(lowest, tm);
            highest = Math.max(highest, tm);
        }
        if (primer) {
            int tail = Math.min(window, Math.min(oligo.length(), site.length()));
            if (!site.endsWith(oligo.substring(oligo.length() - tail))) {
                return new Site(Verdict.REJECT, planted, lowest, highest, "3' rule");
            }
        }
        if (lowest >= minimumTm + guard) {
            return new Site(Verdict.ACCEPT, planted, lowest, highest, "Tm");
        }
        if (highest < minimumTm - guard) {
            return new Site(Verdict.REJECT, planted, lowest, highest, "Tm");
        }
        return new Site(Verdict.BORDERLINE, planted, lowest, highest, "Tm about the minimum, by how the oligo is"
                + " aligned on the site");
    }
}
