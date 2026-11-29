package ca.canada.inspection.thermo;

import java.util.Arrays;
import java.util.Locale;
import java.util.function.IntBinaryOperator;

/**
 * Whether an oligo placed on a strand can melt at a temperature or above, told without working out its Tm: the
 * answer is "no" only when {@link Thal#placed} gives no duplex of negative enthalpy that melts that high. It is
 * the test that decides which of the places a site finder aligns an oligo at are worth a Tm, and it leaves out
 * none the Tm rule accepts.
 *
 * <p><b>Why it holds.</b> The duplex {@code thal} reports is a chain of base pairs: an end, then for each further
 * pair a stack on the pair before it or a loop back to an earlier pair, then the other end. Its enthalpy and its
 * entropy are the sums of those of its parts, and its Tm is {@code H / (S + R ln(C/4))}. With a negative
 * enthalpy, a Tm of {@code T} or above is the same thing as a free energy at {@code T},
 * {@code H - T (S + R ln(C/4))}, of zero or below. That free energy is a sum over the parts too, so the least it
 * can be over every chain is found exactly, pair by pair ({@link #leastChain}). Here the ends, the stacks and the
 * single mismatches are given what {@code thal} gives them, from the same tables; every other loop (a bulge, a
 * longer internal loop) is given the least any such loop can add, whatever its bases and its length. The chains
 * looked at are all those of the lines the placement allows, {@code thal}'s among them, and none is given more
 * than {@code thal} gives it: when the least is above zero, no duplex reaches {@code T}.</p>
 *
 * <p>How {@code thal} picks its chain does not matter (it compares Tms pair by pair, and ends by the free energy
 * at 37 °C): whichever it reports is one of the chains. A structure with a positive enthalpy has no meaning as a
 * duplex, and is not one for the Tm rule.</p>
 *
 * <p>The limit is not the Tm: the loops are counted at their least, and the best chain at {@code T} need not be
 * the one {@code thal} reports. Places that pass get their Tm worked out.</p>
 *
 * <p>An object is for one oligo, one temperature and one reaction, and is used by any number of threads.</p>
 */
public final class MeltingBound {

    // As thal has them: the gas constant, and a duplex's initiation.
    private static final double R = 1.9872;
    private static final double DUPLEX_INIT_H = 200;
    private static final double DUPLEX_INIT_S = -5.7;
    /** Longest loop, bases of both strands: {@link Thal#MAX_LOOP}. */
    private static final int LONGEST_LOOP = Thal.MAX_LOOP;
    /**
     * What the least free energy may exceed zero by and still pass, cal/mol (0.004 °C or so): {@code thal} follows
     * its chain back by comparing sums to within 1e-5, and the sums here are made in another order.
     */
    static final double TOLERANCE = 2.0;

    /** A base that pairs with nothing, and what stands for no base. */
    public static final int NONE = 4;

    private final int[] oligo;
    private final int length;
    /** The duplex's initiation, cal/mol at the temperature. */
    private final double initiation;
    /**
     * The best end of a duplex whose first pair is that of base {@code i}, by the base facing base {@code i - 1};
     * likewise one whose last pair it is, by the base facing base {@code i + 1}.
     */
    private final double[][] leftEnd;
    private final double[][] rightEnd;
    /** The two ends at their best, whichever the pairs and whatever faces the bases beside them. */
    private final double bestEnds;
    /** What the stack of the pairs of bases {@code i} and {@code i + 1} adds. */
    private final double[] stack;
    /** What a single mismatch between the pairs of bases {@code i} and {@code i + 2} adds, by the base facing it. */
    private final double[][] mismatch;
    /** The least any other loop adds. */
    private final double otherLoop;

    /** A thread's working tables: the chains' free energies, and what faces each base, line by line. */
    private static final ThreadLocal<Work> WORK = ThreadLocal.withInitial(Work::new);

    private static final class Work {
        private double[] ending = new double[0];
        private double[] before = new double[0];
        private int[] facing = new int[0];

        void ensure(int cells) {
            if (ending.length < cells) {
                ending = new double[cells];
                before = new double[cells];
                facing = new int[cells];
            }
        }
    }

    /**
     * @param oligo   5' to 3'
     * @param celsius the temperature a duplex must melt at
     * @param args    the reaction, as for {@link Thal#placed}
     */
    public MeltingBound(String oligo, double celsius, Thal.Args args) {
        this(oligo, celsius, args, ThalParameters.defaults());
    }

    MeltingBound(String oligo, double celsius, Thal.Args args, ThalParameters p) {
        double t = celsius + Thal.ABSOLUTE_ZERO;
        double salt = Thal.saltCorrectS(args.monovalentMm(), args.divalentMm(), args.dntpMm());
        String bases = oligo.toUpperCase(Locale.ROOT);
        length = bases.length();
        this.oligo = new int[length + 2];
        this.oligo[0] = this.oligo[length + 1] = NONE;
        for (int i = 1; i <= length; i++) {
            this.oligo[i] = Thal.str2int(bases.charAt(i - 1));
        }
        int[] o = this.oligo;
        // A strand that is its own complement gets the larger concentration term, when the other is one too.
        double rc = R * Math.log(args.dnaNm() / (Thal.symmetryThermo(bases) ? 1000000000.0 : 4000000000.0));
        initiation = DUPLEX_INIT_H - t * (DUPLEX_INIT_S + rc);
        stack = new double[length + 1];
        mismatch = new double[length + 1][NONE + 1];
        leftEnd = new double[length + 1][NONE + 1];
        rightEnd = new double[length + 1][NONE + 1];
        double left = Double.POSITIVE_INFINITY;
        double right = Double.POSITIVE_INFINITY;
        for (int i = 1; i <= length; i++) {
            int a = o[i];
            Arrays.fill(mismatch[i], Double.POSITIVE_INFINITY);
            stack[i] = Double.POSITIVE_INFINITY;
            if (a >= NONE) {
                continue;
            }
            for (int facing = 0; facing <= NONE; facing++) {
                int under = facing < NONE ? 3 - facing : NONE;
                leftEnd[i][facing] = leftEnd(p, t, a, o[i - 1], under);
                rightEnd[i][facing] = rightEnd(p, t, a, o[i + 1], under);
                left = Math.min(left, leftEnd[i][facing]);
                right = Math.min(right, rightEnd[i][facing]);
            }
            if (i < length && o[i + 1] < NONE) {
                int k = ThalParameters.idx4(a, o[i + 1], 3 - a, 3 - o[i + 1]);
                stack[i] = free(p.stackEnthalpies[k], p.stackEntropies[k] + salt, t);
            }
            if (i + 1 < length && o[i + 2] < NONE) {
                for (int facing = 0; facing <= NONE; facing++) {
                    int under = facing < NONE ? 3 - facing : NONE;
                    int near = ThalParameters.idx4(a, o[i + 1], 3 - a, under);
                    int far = ThalParameters.idx4(3 - o[i + 2], under, o[i + 2], o[i + 1]);
                    mismatch[i][facing] = free(p.stackint2Enthalpies[near] + p.stackint2Enthalpies[far],
                            p.stackint2Entropies[near] + p.stackint2Entropies[far] + salt, t);
                }
            }
        }
        bestEnds = left + right;
        otherLoop = otherLoops(p, t, salt);
    }

    /** {@code h - t s}; infinite for a part the tables do not have. */
    private static double free(double h, double s, double t) {
        return Double.isFinite(h) ? h - t * s : Double.POSITIVE_INFINITY;
    }

    /**
     * The best left end of a duplex whose first pair is base {@code a} of the oligo: {@code before} on its 5' side,
     * {@code under} the strand's base facing that one. As {@code thal} has it: a terminal mismatch, a dangling end
     * on either strand or on both, or none, with the penalty of an A-T pair. Which of them {@code thal} takes it
     * decides by their Tm; the least is taken here.
     */
    private static double leftEnd(ThalParameters p, double t, int a, int before, int under) {
        int b = 3 - a;
        double d3 = free(p.dangleEnthalpies3[ThalParameters.idx3(b, under, a)],
                p.dangleEntropies3[ThalParameters.idx3(b, under, a)], t);
        double d5 = free(p.dangleEnthalpies5[ThalParameters.idx3(b, a, before)],
                p.dangleEntropies5[ThalParameters.idx3(b, a, before)], t);
        double mismatch = free(p.tstack2Enthalpies[ThalParameters.idx4(b, under, a, before)],
                p.tstack2Entropies[ThalParameters.idx4(b, under, a, before)], t);
        return p.atpH[a * 5 + b] - t * p.atpS[a * 5 + b]
                + Math.min(Math.min(0, mismatch), Math.min(d3, Math.min(d5, d3 + d5)));
    }

    /** Likewise the right end of a duplex whose last pair is base {@code a}, {@code after} on its 3' side. */
    private static double rightEnd(ThalParameters p, double t, int a, int after, int under) {
        int b = 3 - a;
        double d3 = free(p.dangleEnthalpies3[ThalParameters.idx3(a, after, b)],
                p.dangleEntropies3[ThalParameters.idx3(a, after, b)], t);
        double d5 = free(p.dangleEnthalpies5[ThalParameters.idx3(a, b, under)],
                p.dangleEntropies5[ThalParameters.idx3(a, b, under)], t);
        double mismatch = free(p.tstack2Enthalpies[ThalParameters.idx4(a, after, b, under)],
                p.tstack2Entropies[ThalParameters.idx4(a, after, b, under)], t);
        return p.atpH[a * 5 + b] - t * p.atpS[a * 5 + b]
                + Math.min(Math.min(0, mismatch), Math.min(d3, Math.min(d5, d3 + d5)));
    }

    /**
     * The least a loop other than a single mismatch adds to a duplex's free energy at {@code t}, whatever the bases:
     * a bulge of one base (the stack of the two pairs counts), a longer bulge (with the penalty of an A-T pair on
     * either side), an internal loop (with its two terminal mismatches).
     */
    static double otherLoops(ThalParameters p, double t, double salt) {
        double least = Double.POSITIVE_INFINITY;
        double atPair = Math.min(0, ThalParameters.AT_H - t * ThalParameters.AT_S);
        double nearMismatch = Double.POSITIVE_INFINITY;
        double farMismatch = Double.POSITIVE_INFINITY;
        for (int a = 0; a < NONE; a++) {
            for (int next = 0; next < NONE; next++) {
                int k = ThalParameters.idx4(a, next, 3 - a, 3 - next);
                least = Math.min(least, free(p.bulgeLoopEnthalpies[0] + p.stackEnthalpies[k],
                        p.bulgeLoopEntropies[0] + p.stackEntropies[k] + salt, t));
            }
            for (int beside = 0; beside <= NONE; beside++) {
                for (int under = 0; under <= NONE; under++) {
                    int near = ThalParameters.idx4(a, beside, 3 - a, under);
                    nearMismatch = Math.min(nearMismatch, free(p.tstackEnthalpies[near], p.tstackEntropies[near], t));
                    int far = ThalParameters.idx4(3 - a, under, a, beside);
                    farMismatch = Math.min(farMismatch, free(p.tstackEnthalpies[far], p.tstackEntropies[far], t));
                }
            }
        }
        for (int size = 2; size <= LONGEST_LOOP; size++) {
            least = Math.min(least, free(p.bulgeLoopEnthalpies[size - 1], p.bulgeLoopEntropies[size - 1] + salt, t)
                    + 2 * atPair);
        }
        // An internal loop of 3 bases or more in all. One longer on a strand than on the other costs more still
        // (Primer3's ILAS, an entropy below zero for each base of difference): left out, the limit stays one.
        for (int size = 3; size <= LONGEST_LOOP; size++) {
            least = Math.min(least, free(p.interiorLoopEnthalpies[size - 1], p.interiorLoopEntropies[size - 1] + salt,
                    t) + nearMismatch + farMismatch);
        }
        return least;
    }

    /**
     * Whether the oligo on a strand, its pairs on lines {@code low} to {@code high}, can melt at the temperature
     * or above: {@code false} only when no duplex {@link Thal#placed} can choose does.
     *
     * @param facing the strand as the oligo meets it: for a base of the oligo (from 1, at its 5' end; also asked
     *               for 0 and for one past its last base, the places beside it) and a line, the base that pairs
     *               with the strand's base facing it there, 0 to 3 for A, C, G, T (the two
     *               pair when it is the oligo's base); {@link #NONE} or more where the strand has no base, or one
     *               that pairs with nothing. Along a line the two strands lie without an indel; on the next
     *               line up, each base of the oligo faces the strand's base one further towards the oligo's 5'
     *               end
     */
    public boolean canMelt(IntBinaryOperator facing, int low, int high) {
        return least(facing, low, high) <= TOLERANCE;
    }

    /**
     * A lower limit of the free energy at the temperature, cal/mol, of the duplexes of the oligo on the strand of
     * {@code facing} ({@link #canMelt}): the oligo can melt there when it is {@link #TOLERANCE} or below. Positive
     * infinity when no two bases pair.
     *
     * <p>In two steps. First every stack and every single mismatch that lowers the free energy, of every line,
     * with the best ends: a limit too, lower than the next, quick, and enough to leave out most places. Then the
     * chains themselves ({@link #leastChain}).</p>
     */
    double least(IntBinaryOperator facing, int low, int high) {
        int lines = high - low + 1;
        int width = length + 2;
        Work work = WORK.get();
        work.ensure(lines * width);
        int[] faces = work.facing;
        int[] o = oligo;
        double sum = initiation + bestEnds;
        boolean pairs = false;
        for (int line = 0; line < lines; line++) {
            int row = line * width;
            boolean pairBefore = false;
            boolean pairTwoBefore = false;
            // What faces the places beside the oligo's ends counts for a duplex's end: a dangling base.
            faces[row] = Math.min(NONE, facing.applyAsInt(0, low + line));
            faces[row + length + 1] = Math.min(NONE, facing.applyAsInt(length + 1, low + line));
            for (int i = 1; i <= length; i++) {
                int base = Math.min(NONE, facing.applyAsInt(i, low + line));
                faces[row + i] = base;
                boolean pair = base == o[i] && base < NONE;
                if (pair) {
                    pairs = true;
                    if (pairBefore) {
                        sum += Math.min(0, stack[i - 1]);
                    }
                    if (pairTwoBefore) {
                        sum += Math.min(0, mismatch[i - 2][faces[row + i - 1]]);
                    }
                }
                pairTwoBefore = pairBefore;
                pairBefore = pair;
            }
        }
        if (!pairs) {
            return Double.POSITIVE_INFINITY;
        }
        // The sum counts no loop but those that lower it: it stands when every other loop raises the free energy.
        if (otherLoop >= 0 && sum > TOLERANCE) {
            return sum;
        }
        return leastChain(work, lines);
    }

    /**
     * The least free energy of a chain of pairs, each loop other than a single mismatch counted as the least any
     * such loop adds: for each pair, in the oligo's order, the best chain that ends with it. A chain comes to a
     * pair from the pair before it on its line (a stack), from the pair two before (a single mismatch), or by
     * another loop from any pair before it on both strands: on a line where the strand lies further along, that
     * is as many bases earlier in the oligo.
     */
    private double leastChain(Work work, int lines) {
        int width = length + 2;
        int[] faces = work.facing;
        double[] ending = work.ending;
        double[] before = work.before; // the best chain that ends at this base or an earlier one of the line
        int[] o = oligo;
        double least = Double.POSITIVE_INFINITY;
        for (int line = 0; line < lines; line++) {
            ending[line * width] = Double.POSITIVE_INFINITY;
            before[line * width] = Double.POSITIVE_INFINITY;
        }
        for (int i = 1; i <= length; i++) {
            for (int line = 0; line < lines; line++) {
                int row = line * width;
                double best = Double.POSITIVE_INFINITY;
                if (faces[row + i] == o[i] && o[i] < NONE) {
                    best = leftEnd[i][faces[row + i - 1]];
                    best = Math.min(best, ending[row + i - 1] + stack[i - 1]);
                    if (i >= 3) {
                        best = Math.min(best, ending[row + i - 2] + mismatch[i - 2][faces[row + i - 1]]);
                    }
                    double loop = i >= 4 ? before[row + i - 3] : Double.POSITIVE_INFINITY;
                    for (int other = 0; other < lines; other++) {
                        int last = other > line ? i - 1 : i - 1 - (line - other);
                        if (other != line && last >= 1) {
                            loop = Math.min(loop, before[other * width + last]);
                        }
                    }
                    best = Math.min(best, loop + otherLoop);
                    least = Math.min(least, best + rightEnd[i][faces[row + i + 1]]);
                }
                ending[row + i] = best;
                before[row + i] = Math.min(before[row + i - 1], best);
            }
        }
        return initiation + least;
    }

    /**
     * As {@link Thal#placed} takes them: whether the oligo on {@code strand} (5' to 3'), the sums of its pairs
     * from {@code low} to {@code high}, can melt at the temperature or above.
     */
    public boolean canMelt(String strand, int low, int high) {
        return least(strand, low, high) <= TOLERANCE;
    }

    double least(String strand, int low, int high) {
        int bases = strand.length();
        // Base i of the oligo and base p of the strand pair on the line i + p: thal's sum.
        return least((position, line) -> {
            int p = line - position;
            if (p < 1 || p > bases) {
                return NONE;
            }
            int code = Thal.str2int(Character.toUpperCase(strand.charAt(p - 1)));
            return code < NONE ? 3 - code : NONE;
        }, low, high);
    }

}
