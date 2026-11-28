package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.SiteFinder;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The oligos of a run as the site finder looks for them: each with what the rules need of a site before it can be
 * accepted, so that the finder proposes every such site and few others. The rules themselves stay where they are
 * ({@link TmGate}, the 3' rule): a proposed site is judged like any other.
 *
 * <p><b>The 3' rule.</b> With {@code --3p-penalty 0} and a window of {@link SiteFinder#ANCHOR} bases or more, a
 * primer's site is accepted only when the primer's last bases all pair: the primer is looked up by them
 * ({@link SiteFinder.Oligo#anchored}), and no accepted site is missed. A probe, and a primer under a rule that
 * tolerates 3' mismatches, are looked up by every short word they hold.</p>
 *
 * <p><b>The Tm.</b> A duplex is held by its stacked pairs, and a site is proposed by a score of them
 * ({@link ca.canada.inspection.finder.Site#score}). The lowest score of an accepted site is worked out from the oligo
 * itself: the shortest stretch of it that, alone on its perfect complement, melts within {@link #BELOW} of the Tm a
 * site needs, scores {@link SiteFinder#STACK} for each of its stacks; a site is proposed with {@link #SLACK} less.
 * Measured on 355,000 sites the rules accept, of 600 random oligos of 18 to 30 bases, changed every way (scattered
 * mismatches, a single stretch left whole, bubbles, a mismatch every few bases, an insertion or a deletion): none
 * scored more than 9 below its oligo's stretch. On random DNA, 2.8% of the places that hold an ordinary primer's last
 * bases are proposed, and 15% for a primer melting above 68 °C: those are the sites whose Tm is then computed.</p>
 */
public final class SiteOligos {

    /** How far below the Tm a site needs the shortest stretch counted may melt, °C: a site's unpaired ends add a little. */
    static final double BELOW = 2.5;
    /** How far below that stretch's score a proposed site may score. */
    static final int SLACK = 12;
    /** No shorter stretch is tried: none melts near an annealing temperature. */
    private static final int SHORTEST = 8;

    private SiteOligos() {
    }

    /** The oligos of {@code primers}, every sequence of a degenerate one, in the panel's order. */
    public static List<SiteFinder.Oligo> of(PrimerPanel primers, AmpliconOptions options) {
        TmGate gate = options.tmGate();
        boolean exactEnd = options.maxThreePrimePenalty() == 0 && options.threePrimeWindow() >= SiteFinder.ANCHOR;
        List<Map.Entry<String, String>> entries = new ArrayList<>(primers.sequences().entrySet());
        // The Tms of every stretch of every oligo: on every core, there can be thousands of sequences.
        return entries.parallelStream().map(entry -> {
            String id = entry.getKey();
            String sequence = entry.getValue().toUpperCase(Locale.ROOT).replace('U', 'T');
            boolean anchored = exactEnd && !PrimerId.isProbe(id) && sequence.length() >= SiteFinder.ANCHOR;
            return new SiteFinder.Oligo(id, sequence, anchored, minScore(sequence, gate, gate.minimumTm(id)));
        }).toList();
    }

    /**
     * The lowest score of a site of {@code oligo} that can melt at {@code minimumTm}; more than any site of the
     * oligo scores when no stretch of it melts that high, the whole of it included: none of its sites can be accepted.
     */
    static int minScore(String oligo, TmGate gate, double minimumTm) {
        int shortest = shortestStretch(oligo, gate, minimumTm - BELOW);
        return shortest > oligo.length() ? SiteFinder.STACK * oligo.length()
                : Math.max(1, SiteFinder.STACK * (shortest - 1) - SLACK);
    }

    /**
     * The length of the shortest stretch of {@code oligo} that melts at {@code tm} or above on its perfect
     * complement; one more than the oligo's length when none does.
     */
    static int shortestStretch(String oligo, TmGate gate, double tm) {
        int n = oligo.length();
        for (int length = Math.min(SHORTEST, n); length <= n; length++) {
            for (int start = 0; start + length <= n; start++) {
                String stretch = oligo.substring(start, start + length);
                if (gate.tm(stretch, Dna.reverseComplement(stretch)) >= tm) {
                    return length;
                }
            }
        }
        return n + 1;
    }
}
