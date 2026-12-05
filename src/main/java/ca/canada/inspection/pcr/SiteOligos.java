package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.thermo.MeltingBound;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.IntBinaryOperator;

/**
 * The oligos of a run as the site finder looks for them: each with what the rules need of a site before it can be
 * accepted, so that the finder proposes every such site and few others. The rules themselves stay where they are
 * ({@link TmGate}, the 3' rule): a proposed site is judged like any other.
 *
 * <p><b>The 3' rule.</b> With {@code --3p-penalty 0} and a window of {@link SiteFinder#ANCHOR} bases or more, a
 * primer's site is accepted only when the primer's last bases all pair: the primer is looked up by them
 * ({@link SiteFinder.Oligo#anchored}), and no accepted site is missed. A primer under a rule that tolerates 3'
 * mismatches is looked up by every short word it holds.</p>
 *
 * <p>A flag line ({@code --3p-flag-penalty}, since 3.1) does not change how a primer is looked up: an anchored
 * primer's places where its last bases do not pair are found too, every one within {@link SiteFinder#NEAR_SUBSTITUTIONS}
 * substitutions of it and those sharing {@link SiteFinder#LONG_WORD} bases in a row with it, and are proposed when
 * they melt high enough; the rules then keep those the flag line keeps. Looked up by every short word, a primer's
 * search took 11 to 17 times as long on assemblies.</p>
 *
 * <p><b>Probes.</b> A probe counts only inside a product of its assay: on contigs it is aligned at every base
 * between the sites of its assay's primers that the rules accept ({@link #inner}), and nowhere else. On reads,
 * which can hold a probe without its primers, it is also looked up by its short words.</p>
 *
 * <p><b>The Tm.</b> A site is proposed when its oligo, where the finder aligned it, can melt at the Tm a site
 * needs: {@link MeltingBound}, a lower limit of the free energy at that temperature of every duplex the Tm
 * calculation can choose there, from the same tables. It says no only to a place whose Tm is below the minimum:
 * that follows from how the Tm is worked out, and is not a threshold fitted to measurements. It is not the Tm
 * either: some places pass that melt a few degrees below the minimum. On random DNA, 2 in 100,000 of the places
 * that hold an ordinary primer's last bases pass it, and 0.12% for a primer melting above 66 °C: those are the
 * sites whose Tm is then computed.</p>
 */
public final class SiteOligos {

    private SiteOligos() {
    }

    /**
     * The oligos of {@code primers} as they are searched for, every sequence of a degenerate one under its own name
     * ({@link PrimerPanel#expanded}), in the panel's order: each sequence is judged as an oligo of its own. The
     * oligos of an assay are a group, and its probes are its inner oligos ({@link SiteFinder.Oligo#inner}): a
     * probe counts only inside a product of its assay's primers.
     */
    public static List<SiteFinder.Oligo> of(PrimerPanel primers, AmpliconOptions options) {
        TmGate gate = options.tmGate();
        boolean exactEnd = options.maxThreePrimePenalty() == 0 && options.threePrimeWindow() >= SiteFinder.ANCHOR;
        List<Map.Entry<String, String>> entries = new ArrayList<>(primers.expanded().entrySet());
        Map<String, Integer> groups = new HashMap<>();
        for (Map.Entry<String, String> entry : entries) {
            PrimerId parsed = PrimerId.parse(primers.searched(entry.getKey()).oligoId());
            if (parsed != null) {
                groups.putIfAbsent(parsed.assay(), groups.size());
            }
        }
        return entries.stream().map(entry -> {
            // Searched under its own name; its role, its assay and the Tm it needs are its oligo's.
            String name = entry.getKey();
            String id = primers.searched(name).oligoId();
            String sequence = entry.getValue().toUpperCase(Locale.ROOT).replace('U', 'T');
            boolean probe = PrimerId.isProbe(id);
            boolean anchored = exactEnd && !probe && sequence.length() >= SiteFinder.ANCHOR;
            PrimerId parsed = PrimerId.parse(id);
            return new SiteFinder.Oligo(name, sequence, anchored, floor(sequence, gate, gate.minimumTm(id)),
                    parsed == null ? -1 : groups.get(parsed.assay()), probe);
        }).toList();
    }

    /**
     * How a run's probes are looked for ({@link SiteFinder.Inner}): between two sites of their assay's primers that
     * the rules accept, a product's length apart at most.
     *
     * <p>The test of a site is the run's own ({@link SiteRules#accepts}), on the site the run makes of the place
     * ({@link SiteTable#site}), so that no product the run can report lacks its probe's sites. (A site cut by a
     * sequence's end holds a probe too, which the finder sees to.) The same test tells the finder which of two
     * readings of one place is its site. The reach is the longest product ({@code -l}; 0 for any) and the two
     * longest oligos more: a product's length counts from its primers' ends.</p>
     *
     * @param oligos     {@link #of}, for the same primers and options
     * @param everywhere whether the probes are also looked up along whole sequences: for reads
     */
    public static SiteFinder.Inner inner(List<SiteFinder.Oligo> oligos, PrimerPanel primers, AmpliconOptions options,
                                         boolean everywhere) {
        int longest = oligos.stream().mapToInt(oligo -> oligo.sequence().length()).max().orElse(0);
        int reach = options.maxAmpliconLength() > 0 ? options.maxAmpliconLength() + 2 * longest : 0;
        // Without a flag line, what passes the 3' rule: of two readings of a place, that one before a flagged one.
        AmpliconOptions strictly = options.withoutThreePrimeFlag();
        return new SiteFinder.Inner(place -> SiteRules.accepts(SiteTable.site("", oligos.get(place.oligo()), place,
                primers), options), reach, everywhere, strictly == options ? null : place -> SiteRules.accepts(
                SiteTable.site("", oligos.get(place.oligo()), place, primers), strictly));
    }

    /**
     * How far a site of {@code oligo}, as the finder aligned it, is from melting at {@code minimumTm}
     * ({@link TmFloor}).
     */
    static SiteFinder.Floor floor(String oligo, TmGate gate, double minimumTm) {
        return new TmFloor(oligo, gate, minimumTm);
    }

    /**
     * The Tm rule as the finder asks it of each place it aligns an oligo at. Zero where the oligo can melt at the
     * Tm a site needs ({@link MeltingBound}, without a Tm: the run works it out for the sites proposed). Elsewhere,
     * how many degrees below that Tm the place melts: its Tm is worked out, where the oligo is aligned
     * ({@link TmGate#placement} of the same alignment), but only when it may be among its oligo's nearest, which
     * the same limit tells at a lower temperature. So the places kept to say what an oligo's best site is are
     * the highest-melting of all those aligned, not a guess.
     */
    private static final class TmFloor implements SiteFinder.Floor {
        /** The temperatures below the minimum at which a place is asked whether it can melt, °C apart. */
        private static final double STEP = 2.5;
        private static final int STEPS = 24;

        private final String oligo;
        private final TmGate gate;
        private final double minimumTm;
        private final MeltingBound atMinimum;
        /** At {@code i} steps below the minimum, made when first needed; any thread's will do. */
        private final AtomicReferenceArray<MeltingBound> below = new AtomicReferenceArray<>(STEPS + 1);

        TmFloor(String oligo, TmGate gate, double minimumTm) {
            this.oligo = oligo;
            this.gate = gate;
            this.minimumTm = minimumTm;
            atMinimum = gate.meltingBound(oligo, minimumTm);
        }

        @Override
        public double shortOf(IntBinaryOperator facing, int low, int high, int score, double beyond) {
            // Within `beyond` of the minimum only if it can melt at the step at or below that: asked first, since
            // most places cannot, and then they cannot melt at the minimum either.
            double steps = Math.ceil(beyond / STEP);
            if (steps >= 1 && steps <= STEPS && !below((int) steps).canMelt(facing, low, high)) {
                return Double.POSITIVE_INFINITY;
            }
            if (atMinimum.canMelt(facing, low, high)) {
                return 0;
            }
            if (beyond <= 0) {
                return Double.POSITIVE_INFINITY;
            }
            return Math.max(Double.MIN_VALUE, minimumTm - gate.tm(oligo, placement(facing, low, high)));
        }

        private MeltingBound below(int steps) {
            MeltingBound bound = below.get(steps);
            if (bound == null) {
                bound = gate.meltingBound(oligo, minimumTm - steps * STEP);
                below.set(steps, bound);
            }
            return bound;
        }

        /**
         * The strand under the alignment and the sums of its pairs, as {@link TmGate#placement} gives them for
         * the site's line of the table: the strand's bases from the one facing the oligo's 3' end on the lowest
         * line, each line up one base further.
         */
        private TmGate.Placement placement(IntBinaryOperator facing, int low, int high) {
            int n = oligo.length();
            StringBuilder strand = new StringBuilder();
            int first = -1;
            int last = -1;
            // Base q of the stretch faces the oligo's base n - q on the lowest line; past the oligo's 5' end, the
            // place beside it on the lines above.
            for (int q = -1; q <= n + high - low; q++) {
                int base = q <= n ? facing.applyAsInt(n - q, low) : facing.applyAsInt(0, low + q - n);
                if (base > 3 && first < 0) {
                    continue;
                }
                if (first < 0) {
                    first = q;
                }
                // The base that pairs with it is given: the strand holds its complement.
                strand.append(base > 3 ? 'N' : "TGCA".charAt(base));
                if (base <= 3) {
                    last = q;
                }
            }
            if (first < 0) {
                return new TmGate.Placement("", 1, 1);
            }
            strand.setLength(last - first + 1);
            int sum = n - first + 1;
            return new TmGate.Placement(strand.toString(), sum, sum + high - low);
        }
    }
}
