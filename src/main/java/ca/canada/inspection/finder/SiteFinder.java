package ca.canada.inspection.finder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.atomic.AtomicLongArray;
import java.util.function.Consumer;
import java.util.function.IntBinaryOperator;
import java.util.function.Predicate;

/**
 * Finds the places of a sequence where the oligos of a panel may anneal, on either strand: short words of each
 * oligo are looked up as the sequence is read once, and at each place a word points at, the oligo is aligned from
 * end to end ({@link Aligner}). A site is proposed when the rules can accept it as aligned ({@link Floor}); the
 * rules themselves (a site's Tm, a primer's 3' end) are applied by the caller.
 *
 * <p>Which words are looked up decides which sites can be found:</p>
 * <ul>
 *   <li>An oligo whose last bases must pair for a site to be accepted ({@link Oligo#anchored}: a primer under the
 *   default 3' rule) is looked up by its last {@link #ANCHOR} bases. Every site the 3' rule accepts holds them, so
 *   none is missed, whatever its mismatches elsewhere.</li>
 *   <li>Any other oligo (a probe, a primer under a 3' rule that tolerates mismatches) is looked up by every word of
 *   {@link #WORD} bases it holds: a site is found when {@link #WORD} bases in a row of it are the oligo's.</li>
 *   <li>An anchored oligo is also looked up where its last bases are not, to say why an assay has no product:
 *   sites the 3' rule rejects, and sites cut by the end of a sequence. By three words of {@link #WORD} bases
 *   apart from each other before its last bases: a place within {@link #NEAR_SUBSTITUTIONS} substitutions of the
 *   oligo holds one of them, so every such place is found. And by its words of {@link #LONG_WORD} bases, for
 *   places further from it, and with indels: those are found when they hold one.</li>
 * </ul>
 *
 * <p>An oligo that counts only between the sites of others ({@link Oligo#inner}: a probe, inside the product of its
 * assay's primers) is not looked up by words: once a sequence's other sites are known, it is aligned at every base
 * between those that hold it ({@link Scan#between}). No site of it there is missed for want of a word, and it is
 * not looked for along the rest of the sequence.</p>
 *
 * <p>A finder is built once for a panel and used by any number of threads, each with its own {@link Scan}.</p>
 */
public final class SiteFinder {

    /** The last bases of an anchored oligo that are looked up. */
    public static final int ANCHOR = 5;
    /** The words of an oligo that is not anchored. */
    public static final int WORD = 4;
    /** The words that find an anchored oligo's sites without its last bases. */
    public static final int LONG_WORD = 8;
    /**
     * How many substitutions a place may differ from an anchored oligo by and be found whatever they are: a place
     * within that many is the oligo's own site, and when its last bases do not pair it is the one to name.
     */
    public static final int NEAR_SUBSTITUTIONS = 3;
    /**
     * The least the template under an oligo may be longer or shorter than it ({@link #band}), and how far from the
     * place a word points at an oligo's 3' end is looked for.
     */
    public static final int BAND = 2;

    /**
     * The largest difference in length between an oligo of {@code length} bases and the template under it: 2
     * bases, or a tenth of the oligo when that is more (3 for 30 bases, 4 for 43). One limit, whichever way the
     * place was found: a place that needs more bases inserted or deleted than that is not a site of the oligo.
     * (Up to this rule an oligo found by its last bases was allowed 2, and one found by a word up to 6: a long
     * primer's site with three single-base deletions was accepted under a 3' rule that tolerates mismatches, and
     * missed under the default one.)
     */
    public static int band(int length) {
        return Math.max(BAND, length / 10);
    }
    /**
     * What a pair of neighbouring matched columns adds to an alignment's score; a column that does not match takes 1
     * off. A duplex is held by its stacked pairs, and a mismatch or a base without a partner undoes about a third
     * of one: with these weights the sites the Tm rule accepts stand furthest from chance alignments.
     */
    public static final int STACK = 3;
    /**
     * Places their oligo's {@link Floor} leaves out that are kept for each oligo, the nearest to a site the rules
     * could accept: to say what an oligo's best site is. As many again are kept, for an anchored oligo, of the
     * places where its last bases do not pair: the 3' rule rejects those whatever their Tm, and they are not to
     * take the place of the others.
     */
    public static final int NEAR_MISSES = 3;
    /** The fewest bases of an oligo on a sequence for a site cut by the sequence's end to be proposed. */
    static final int MIN_ON_SEQUENCE = 8;
    /** In place of a slack: the oligo is aligned with its 3' end on every base in turn. */
    private static final int EVERY_BASE = -1;

    /**
     * How far an oligo, as it is aligned at a place, is from a site the rules can accept: asked of every place a
     * word points at, so that only the places that can be accepted are proposed. It must never put above zero a
     * site the rules accept; the fewer other places it puts at zero or below, the fewer are judged for nothing.
     */
    @FunctionalInterface
    public interface Floor {
        /**
         * @param facing for a base of the oligo (from 1, at its 5' end; 0 and one past its last base are the
         *               places beside it) and a line, the base that pairs with the sequence's base facing it
         *               there: 0 to 3 for A, C, G, T, the oligo's own base when the two pair; 4 where the site has
         *               no base, or one that pairs with nothing. On a line, the oligo lies along the sequence
         *               without an indel; an indel of the alignment moves it to another
         * @param low    the lowest line a pair of the alignment lies on
         * @param high   the highest
         * @param score  the alignment's score ({@link Candidate#score})
         * @param beyond from where the answer need not be exact: above it, any value above it will do
         * @return zero or below when the rules can accept the site; above zero when they cannot, the smaller
         *         the nearer the place is to a site they could accept
         */
        double shortOf(IntBinaryOperator facing, int low, int high, int score, double beyond);

        /** The floor of a score: for an oligo judged by its alignment's score alone. */
        static Floor atLeast(int score) {
            return (facing, low, high, reached, beyond) -> score - reached;
        }
    }

    /**
     * An oligo to look for.
     *
     * @param id        its name
     * @param sequence  its bases, 5' to 3', {@code ACGT} in upper case
     * @param anchored  whether a site is accepted only when the oligo's last {@link #ANCHOR} bases pair
     * @param floor     how far a site as aligned is from one the rules can accept
     * @param group     the oligos it goes with (an assay), by a number from 0; -1 for none
     * @param inner     whether its sites count only between two sites of the other oligos of its group that face
     *                  each other (a probe, inside a product of its assay's primers)
     */
    public record Oligo(String id, String sequence, boolean anchored, Floor floor, int group, boolean inner) {

        /** An oligo whose sites are proposed from a score ({@link Floor#atLeast}). */
        public Oligo(String id, String sequence, boolean anchored, int minScore, int group, boolean inner) {
            this(id, sequence, anchored, Floor.atLeast(minScore), group, inner);
        }

        /** An oligo of no group, looked for along the whole sequence, its sites proposed from a score. */
        public Oligo(String id, String sequence, boolean anchored, int minScore) {
            this(id, sequence, anchored, minScore, -1, false);
        }
    }

    /**
     * How the inner oligos ({@link Oligo#inner}) are looked for.
     *
     * @param holds      whether the rules accept a site, of any oligo. Such a site of another oligo of the group
     *                   can be one end of what holds an inner oligo; and of two readings of one place, the one the
     *                   rules accept is its site ({@link FastaSearch}). Asked from any thread
     * @param reach      the most bases from the first base of one site that holds an inner oligo (one the rules
     *                   accept, or one cut by the sequence's end) to the last base of the one facing it;
     *                   0 for any distance
     * @param everywhere whether the inner oligos are also looked up by their words along the whole sequence, as
     *                   the other oligos are: for reads, which can hold a probe without its primers
     * @param strictly   whether the rules accept a site without a flag line (since 3.1): {@link #holds} less the
     *                   flagged sites; {@code null} for {@link #holds} itself
     */
    public record Inner(Predicate<Candidate> holds, int reach, boolean everywhere, Predicate<Candidate> strictly) {
        public Inner {
            strictly = strictly == null ? holds : strictly;
        }

        /** Rules without a flag line: what holds a site is all there is to say of it. */
        public Inner(Predicate<Candidate> holds, int reach, boolean everywhere) {
            this(holds, reach, everywhere, holds);
        }
    }

    private final List<Oligo> oligos;
    private final Inner inner;
    /** For each group, its inner oligos; empty without {@link #inner}. */
    private final int[][] innerOf;
    private final boolean anyInner;
    private final byte[][] codes;
    /** Words to oligos, as lists in one array: for word {@code w}, entries from {@code heads[w]} to {@code heads[w + 1]}. */
    private final int[] anchorHeads;
    private final int[] anchorEntries;
    private final int[] wordHeads;
    private final int[] wordEntries;
    private final int[] longHeads;
    private final int[] longEntries;
    private final int longest;

    /** A finder that looks for every oligo along the whole sequence. */
    public SiteFinder(List<Oligo> oligos) {
        this(oligos, null);
    }

    /**
     * @param inner how the inner oligos are looked for; {@code null} to look for them as for the others
     */
    public SiteFinder(List<Oligo> oligos, Inner inner) {
        this.oligos = List.copyOf(oligos);
        this.inner = inner;
        codes = new byte[oligos.size()][];
        int most = 0;
        int groups = 0;
        for (int o = 0; o < oligos.size(); o++) {
            codes[o] = codes(oligos.get(o).sequence());
            most = Math.max(most, codes[o].length);
            groups = Math.max(groups, oligos.get(o).group() + 1);
        }
        longest = most;
        List<List<Integer>> innerByGroup = new ArrayList<>();
        for (int g = 0; g < groups; g++) {
            innerByGroup.add(new ArrayList<>());
        }
        boolean some = false;
        for (int o = 0; o < oligos.size() && inner != null; o++) {
            if (isInner(o)) {
                innerByGroup.get(oligos.get(o).group()).add(o);
                some = true;
            }
        }
        innerOf = new int[groups][];
        for (int g = 0; g < groups; g++) {
            innerOf[g] = innerByGroup.get(g).stream().mapToInt(Integer::intValue).toArray();
        }
        anyInner = some;
        // An entry: the oligo, its strand, and where in the oligo (or its reverse complement) the word starts.
        List<int[]> anchors = new ArrayList<>();
        List<int[]> words = new ArrayList<>();
        List<int[]> longs = new ArrayList<>();
        for (int o = 0; o < codes.length; o++) {
            byte[] forward = codes[o];
            byte[] reverse = reverseComplement(forward);
            int n = forward.length;
            if (isInner(o) && !inner.everywhere()) {
                continue;
            }
            if (oligos.get(o).anchored() && n >= ANCHOR) {
                anchors.add(new int[]{word(forward, n - ANCHOR, ANCHOR), entry(o, true, n - ANCHOR)});
                anchors.add(new int[]{word(reverse, 0, ANCHOR), entry(o, false, 0)});
                addWords(longs, o, forward, reverse, LONG_WORD);
                // Words apart from each other before the last bases, one more than the substitutions a place may
                // hold: a place within that many of the oligo has one of them whole, wherever they fall.
                int blocks = Math.min(NEAR_SUBSTITUTIONS, (n - ANCHOR) / WORD);
                for (int block = 0; block < blocks; block++) {
                    int at = block * ((n - ANCHOR) / blocks);
                    words.add(new int[]{word(forward, at, WORD), entry(o, true, at)});
                    words.add(new int[]{word(reverse, n - at - WORD, WORD), entry(o, false, n - at - WORD)});
                }
            } else {
                addWords(words, o, forward, reverse, WORD);
                if (!oligos.get(o).inner() && n >= ANCHOR) {
                    // A primer under a 3' rule that tolerates mismatches is also read from its last bases, kept
                    // paired, where they are on the sequence. Found by a word alone, a place with an indel next
                    // to the 3' window was aligned with its 3' end a base or two off, a reading that fails even
                    // the lenient rule, and the site the default rule accepts was missed.
                    anchors.add(new int[]{word(forward, n - ANCHOR, ANCHOR), entry(o, true, n - ANCHOR)});
                    anchors.add(new int[]{word(reverse, 0, ANCHOR), entry(o, false, 0)});
                }
            }
        }
        anchorHeads = new int[(1 << 2 * ANCHOR) + 1];
        anchorEntries = table(anchors, anchorHeads);
        wordHeads = new int[(1 << 2 * WORD) + 1];
        wordEntries = table(words, wordHeads);
        longHeads = new int[(1 << 2 * LONG_WORD) + 1];
        longEntries = table(longs, longHeads);
    }

    public List<Oligo> oligos() {
        return oligos;
    }

    /** Whether an oligo is looked for between the sites of its group. */
    private boolean isInner(int oligo) {
        return inner != null && oligos.get(oligo).inner() && oligos.get(oligo).group() >= 0;
    }

    /** Whether the rules accept a site, as far as the finder is told ({@link Inner#holds}); true when it is not told. */
    public boolean holds(Candidate site) {
        return inner == null || inner.holds().test(site);
    }

    /**
     * What the rules say of a site, as a rank: 2 accepted outright, 1 accepted as a flagged site (since 3.1: the 3'
     * rule alone refuses it, the flag line keeps it; {@link Inner#strictly} says no where {@link Inner#holds} says
     * yes), 0 rejected. Of two readings of one place, the higher rank is its site.
     */
    public int standing(Candidate site) {
        if (inner == null) {
            return 2;
        }
        return !inner.holds().test(site) ? 0 : inner.strictly() == inner.holds() || inner.strictly().test(site) ? 2 : 1;
    }

    /** Whether some oligo is looked for between the sites of its group: {@link Scan#between} has work to do. */
    public boolean hasInner() {
        return anyInner;
    }

    private static void addWords(List<int[]> into, int oligo, byte[] forward, byte[] reverse, int length) {
        for (int at = 0; at + length <= forward.length; at++) {
            into.add(new int[]{word(forward, at, length), entry(oligo, true, at)});
            into.add(new int[]{word(reverse, at, length), entry(oligo, false, at)});
        }
    }

    private static int entry(int oligo, boolean plus, int at) {
        return oligo << 9 | (plus ? 1 << 8 : 0) | at;
    }

    private static int[] table(List<int[]> pairs, int[] heads) {
        for (int[] pair : pairs) {
            heads[pair[0] + 1]++;
        }
        for (int w = 1; w < heads.length; w++) {
            heads[w] += heads[w - 1];
        }
        int[] entries = new int[pairs.size()];
        int[] next = heads.clone();
        for (int[] pair : pairs) {
            entries[next[pair[0]]++] = pair[1];
        }
        return entries;
    }

    private static int word(byte[] bases, int from, int length) {
        int word = 0;
        for (int i = from; i < from + length; i++) {
            word = word << 2 | bases[i];
        }
        return word;
    }

    /** How far an alignment is from the oligo on its perfect site, as the aligner counts. */
    static int differences(int mismatched, int gaps) {
        return Aligner.MISMATCH * mismatched + Aligner.GAP * gaps;
    }

    /** {@code ACGT} as 0 to 3; any other letter is refused: an oligo's variants are given one by one. */
    static byte[] codes(String sequence) {
        byte[] codes = new byte[sequence.length()];
        for (int i = 0; i < codes.length; i++) {
            int code = code(sequence.charAt(i));
            if (code > 3) {
                throw new IllegalArgumentException("An oligo of A, C, G and T is needed, got: " + sequence);
            }
            codes[i] = (byte) code;
        }
        if (codes.length > 255) {
            throw new IllegalArgumentException("An oligo of 255 bases at most is needed, got " + codes.length);
        }
        return codes;
    }

    /** A base of a sequence as 0 to 3, or 4 for any other letter (it pairs with nothing). */
    public static int code(int base) {
        return switch (base) {
            case 'A', 'a' -> 0;
            case 'C', 'c' -> 1;
            case 'G', 'g' -> 2;
            case 'T', 't', 'U', 'u' -> 3;
            default -> 4;
        };
    }

    private static byte[] reverseComplement(byte[] bases) {
        byte[] reverse = new byte[bases.length];
        for (int i = 0; i < bases.length; i++) {
            reverse[i] = (byte) (3 - bases[bases.length - 1 - i]);
        }
        return reverse;
    }

    /** How far past a chunk's start its scan must look back for the words that end in it. */
    public int overlap() {
        return LONG_WORD - 1;
    }

    /** The longest oligo, in bases. */
    public int longestOligo() {
        return longest;
    }

    /** A scan of sequences, one thread's: it holds the working tables. */
    public Scan scan() {
        return new Scan(nearest());
    }

    /** A scan that is one of several of a search, which share {@code nearest}. */
    public Scan scan(Nearest nearest) {
        return new Scan(nearest);
    }

    /** What the scans of one search share ({@link Nearest}). */
    public Nearest nearest() {
        return new Nearest(2 * oligos.size());
    }

    /**
     * What the scans of one search share, so that each need not find out for itself which places are worth
     * keeping: for each oligo, how far from a site the worst of the places some scan keeps is, once it keeps as
     * many as are wanted. The search has that many places at least as near, so a place further than that is not
     * one of its nearest, whichever scan meets it. The places kept in the end are the same whatever the threads.
     */
    public static final class Nearest {
        private final AtomicLongArray worst;

        private Nearest(int queues) {
            worst = new AtomicLongArray(queues);
            for (int queue = 0; queue < queues; queue++) {
                worst.set(queue, Double.doubleToRawLongBits(Double.POSITIVE_INFINITY));
            }
        }

        private double worst(int queue) {
            return Double.longBitsToDouble(worst.get(queue));
        }

        private void lower(int queue, double to) {
            long seen = worst.get(queue);
            while (to < Double.longBitsToDouble(seen)) {
                long now = worst.compareAndExchange(queue, seen, Double.doubleToRawLongBits(to));
                if (now == seen) {
                    return;
                }
                seen = now;
            }
        }
    }

    /**
     * A place its oligo's {@link Floor} leaves out, kept while it is among the nearest of its oligo.
     *
     * @param sequence the number of the sequence it is on
     * @param endPairs whether the oligo's last bases pair there, when the oligo is anchored; true for any other
     * @param shortOf  how far the floor puts it from a site the rules could accept ({@link Floor#shortOf}); for a
     *                 place where an anchored oligo's last bases do not pair, the differences of its alignment
     *                 (2 for a mismatch or a base off the sequence, 3 for each base of an indel)
     */
    public record NearMiss(int sequence, Candidate site, boolean endPairs, double shortOf, Kept kept) {
        /** A place kept as one of its oligo's nearest to a site the rules could accept. */
        public NearMiss(int sequence, Candidate site, boolean endPairs, double shortOf) {
            this(sequence, site, endPairs, shortOf, Kept.NEAREST);
        }
    }

    /**
     * What a place its oligo's floor leaves out is kept as. The run names two places of an oligo without an
     * accepted site: the one most like the oligo, its own site where the sequence has one, and the one nearest to
     * being accepted. They are seldom the same place, and the search kept only the second kind: of primers' own
     * sites degraded on purpose and rejected, one in five was not among the places kept (2026-11).
     */
    public enum Kept {
        /** One of the oligo's places nearest to a site the rules could accept ({@link NearMiss#shortOf}). */
        NEAREST,
        /**
         * One of the oligo's places most like it, among those where its last bases pair (all places, for an
         * oligo that is not anchored): {@link NearMiss#shortOf} is then the differences of its alignment (2 for a
         * mismatch or a base off the sequence, 3 for each base of an indel). For the places where an anchored
         * oligo's last bases do not pair, the nearest are the most alike already.
         */
        ALIKE,
        /**
         * The place most like an inner oligo (a probe) in one stretch between sites of its group that hold it:
         * every such stretch keeps one, so that a product without its probe can be shown the probe's best place
         * in it, on a contig and on each read alike ({@link NearMiss#shortOf}: the differences, as for
         * {@link #ALIKE}).
         */
        REGION
    }

    /**
     * Near misses, the worst first: further from a site the rules could accept, then a later sequence, then a
     * later place. One order for every thread, so that the ones kept do not depend on which thread met them first.
     */
    public static final Comparator<NearMiss> WORST_FIRST = Comparator.comparingDouble(NearMiss::shortOf).reversed()
            .thenComparing(Comparator.comparingInt(NearMiss::sequence).reversed())
            .thenComparing(NearMiss::site, Comparator.comparing((Candidate site) -> site, SiteFinder.order()).reversed());

    private static Comparator<Candidate> order() {
        return Comparator.comparingLong(Candidate::start).thenComparingLong(Candidate::end)
                .thenComparingInt(Candidate::oligo).thenComparing(Candidate::plus).thenComparingInt(Candidate::oligoFrom)
                .thenComparingInt(Candidate::oligoTo).thenComparing(Candidate::templateAligned).thenComparing(Candidate::oligoAligned);
    }

    /** The order of sites in a table: by place, then oligo, then strand. */
    public static final Comparator<Candidate> ORDER = order();

    public final class Scan {
        private final Aligner aligner = new Aligner();
        private final StringBuilder templateAligned = new StringBuilder();
        private final StringBuilder oligoAligned = new StringBuilder();
        /**
         * For each oligo, its best places among those the rules cannot accept, the worst first: at twice the
         * oligo's number those where its last bases pair (all of them, for an oligo that is not anchored), and
         * after them the others.
         */
        private final List<PriorityQueue<NearMiss>> nearMisses = new ArrayList<>();
        /** For each oligo, the places most like it among those the rules cannot accept ({@link Kept#ALIKE}). */
        private final List<PriorityQueue<NearMiss>> mostAlike = new ArrayList<>();
        /** The place most like an inner oligo in each stretch searched for it ({@link Kept#REGION}). */
        private final List<NearMiss> regions = new ArrayList<>();
        /** Whether a stretch is being searched for an inner oligo, and the place most like it there so far. */
        private boolean inRegion;
        private NearMiss regionBest;
        private byte[] sequence;
        private int length;
        private boolean circular;
        private int sequenceNumber;
        // The alignment in hand, as its oligo's floor reads it (facing).
        private byte[] alignedBases;
        private boolean alignedPlus;
        private int alignedThreePrime;
        private int firstFacing;
        private int lastFacing;
        /** Whether the bases past the end of the sequence are taken to pair: for a site cut by the end. */
        private boolean pastEndPairs;
        private final IntBinaryOperator facing = this::facing;
        private final Nearest shared;

        private Scan(Nearest shared) {
            this.shared = shared;
            for (int o = 0; o < 2 * oligos.size(); o++) {
                nearMisses.add(new PriorityQueue<>(WORST_FIRST));
            }
            for (int o = 0; o < oligos.size(); o++) {
                mostAlike.add(new PriorityQueue<>(WORST_FIRST));
            }
        }

        /** The best sites among those the rules cannot accept, of each oligo, from every sequence scanned. */
        public List<NearMiss> nearMisses() {
            List<NearMiss> all = new ArrayList<>();
            nearMisses.forEach(all::addAll);
            mostAlike.forEach(all::addAll);
            all.addAll(regions);
            return all;
        }

        /**
         * Proposes the sites whose word ends at a base of {@code sequence} from {@code from} to before {@code to}
         * (from 0), in no order: a site may be proposed more than once, by two of its words.
         *
         * @param sequence       the bases, as {@link SiteFinder#code} gives them
         * @param length         how many of them are the sequence
         * @param circular       whether its last base is followed by its first
         * @param sequenceNumber the sequence's number, kept with its near misses
         */
        public void scan(byte[] sequence, int length, boolean circular, int sequenceNumber, int from, int to,
                         Consumer<Candidate> sites) {
            this.sequence = sequence;
            this.length = length;
            this.circular = circular;
            this.sequenceNumber = sequenceNumber;
            int word = 0;
            int valid = 0;
            int mask = (1 << 2 * LONG_WORD) - 1;
            // The bases before the first one, for the words that end in the chunk.
            int first = from - (LONG_WORD - 1);
            if (!circular) {
                first = Math.max(0, first);
            }
            for (int position = first; position < to; position++) {
                int base = sequence[Math.floorMod(position, length)];
                if (base > 3) {
                    valid = 0;
                    continue;
                }
                word = (word << 2 | base) & mask;
                valid++;
                if (position < from) {
                    continue;
                }
                if (valid >= WORD && wordEntries.length > 0) {
                    lookUp(wordHeads, wordEntries, word & (1 << 2 * WORD) - 1, WORD, position, sites);
                }
                if (valid >= ANCHOR && anchorEntries.length > 0) {
                    int key = word & (1 << 2 * ANCHOR) - 1;
                    for (int e = anchorHeads[key]; e < anchorHeads[key + 1]; e++) {
                        int entry = anchorEntries[e];
                        boolean plus = (entry & 1 << 8) != 0;
                        // The oligo's 3' base: the word's last base on the plus strand, its first on the minus.
                        candidate(entry >>> 9, plus, plus ? position : position - (ANCHOR - 1), 0, sites);
                    }
                }
                if (valid >= LONG_WORD && longEntries.length > 0) {
                    lookUp(longHeads, longEntries, word, LONG_WORD, position, sites);
                }
            }
        }

        /**
         * Proposes the sites of the inner oligos ({@link Oligo#inner}) of a sequence whose other sites are known:
         * each inner oligo is aligned with its 3' end on every base, on both strands, from the first base of a
         * site of its group read as the sequence to the last base of one read the other way, when both hold it
         * ({@link Inner#holds}) and lie within reach ({@link Inner#reach}). On a circle, round the origin too.
         *
         * @param found the sites proposed on the whole sequence ({@link #scan}); read, not changed
         * @param sites takes the inner oligos' sites, in no order; a site may be proposed more than once
         */
        public void between(byte[] sequence, int length, boolean circular, int sequenceNumber, List<Candidate> found,
                            Consumer<Candidate> sites) {
            if (!anyInner || found.isEmpty()) {
                return;
            }
            this.sequence = sequence;
            this.length = length;
            this.circular = circular;
            this.sequenceNumber = sequenceNumber;
            // By group: where a held site that reads as the sequence starts, and where one read the other way ends.
            List<long[]> starts = new ArrayList<>();
            List<long[]> ends = new ArrayList<>();
            for (Candidate site : found) {
                int group = oligos.get(site.oligo()).group();
                if (group < 0 || innerOf[group].length == 0 || isInner(site.oligo())) {
                    continue;
                }
                // A site cut by the sequence's end holds too: the run judges it with the sequence at hand.
                boolean cut = site.oligoFrom() > 1 || site.oligoTo() < codes[site.oligo()].length;
                if (!cut && !inner.holds().test(site)) {
                    continue;
                }
                (site.plus() ? starts : ends).add(new long[]{group, site.plus() ? site.start() : site.end()});
            }
            if (starts.isEmpty() || ends.isEmpty()) {
                return;
            }
            Comparator<long[]> order = Comparator.<long[]>comparingLong(pair -> pair[0]).thenComparingLong(pair -> pair[1]);
            starts.sort(order);
            ends.sort(order);
            List<long[]> spans = new ArrayList<>();
            int e = 0;
            for (int s = 0; s < starts.size(); ) {
                long group = starts.get(s)[0];
                int nextStart = s;
                while (nextStart < starts.size() && starts.get(nextStart)[0] == group) {
                    nextStart++;
                }
                while (e < ends.size() && ends.get(e)[0] < group) {
                    e++;
                }
                int nextEnd = e;
                while (nextEnd < ends.size() && ends.get(nextEnd)[0] == group) {
                    nextEnd++;
                }
                spans.clear();
                for (int a = s; a < nextStart; a++) {
                    for (int b = e; b < nextEnd; b++) {
                        long from = starts.get(a)[1];
                        long to = ends.get(b)[1];
                        // On a circle a site's end can be given past the sequence's end: brought back first.
                        if (circular && to > length && to - length >= from) {
                            to -= length;
                        }
                        if (to < from) {
                            if (!circular) {
                                continue;
                            }
                            to += length;
                        }
                        long span = to - from + 1;
                        if ((inner.reach() > 0 && span > inner.reach()) || (circular && span > length)) {
                            continue;
                        }
                        spans.add(new long[]{from, to});
                    }
                }
                align(innerOf[(int) group], spans, sites);
                s = nextStart;
                e = nextEnd;
            }
        }

        /** Aligns each of {@code inner} with its 3' end on every base of {@code spans} (from 1), each base once. */
        private void align(int[] inner, List<long[]> spans, Consumer<Candidate> sites) {
            if (spans.isEmpty()) {
                return;
            }
            spans.sort(Comparator.<long[]>comparingLong(span -> span[0]).thenComparingLong(span -> span[1]));
            long from = spans.getFirst()[0];
            long to = spans.getFirst()[1];
            for (int i = 1; i <= spans.size(); i++) {
                if (i < spans.size() && spans.get(i)[0] <= to + 1) {
                    to = Math.max(to, spans.get(i)[1]);
                    continue;
                }
                for (int oligo : inner) {
                    inRegion = true;
                    regionBest = null;
                    for (long position = from; position <= to; position++) {
                        candidate(oligo, true, (int) (position - 1), EVERY_BASE, sites);
                        candidate(oligo, false, (int) (position - 1), EVERY_BASE, sites);
                    }
                    inRegion = false;
                    if (regionBest != null) {
                        regions.add(regionBest);
                    }
                }
                if (i < spans.size()) {
                    from = spans.get(i)[0];
                    to = spans.get(i)[1];
                }
            }
        }

        private void lookUp(int[] heads, int[] entries, int key, int wordLength, int position, Consumer<Candidate> sites) {
            int wordStart = position - (wordLength - 1);
            for (int e = heads[key]; e < heads[key + 1]; e++) {
                int entry = entries[e];
                int oligo = entry >>> 9;
                boolean plus = (entry & 1 << 8) != 0;
                int at = entry & 0xFF;
                byte[] bases = codes[oligo];
                int n = bases.length;
                if (wordLength == WORD && oligos.get(oligo).anchored()) {
                    // One of an anchored oligo's words apart: a place worth aligning it at when the oligo lies
                    // there with few substitutions, and its last bases are not there (its anchor finds those).
                    int end = plus ? wordStart + (n - 1 - at) : wordStart - at;
                    if (near(bases, plus, end) && !anchorNear(bases, plus, end)) {
                        candidate(oligo, plus, end, BAND, sites);
                    }
                    continue;
                }
                // One candidate for each run of matching bases: only the run's first word makes one.
                if (at > 0) {
                    int before = base(wordStart - 1);
                    int expected = plus ? bases[at - 1] : 3 - bases[n - at];
                    if (before == expected) {
                        continue;
                    }
                }
                // The oligo's 3' base, when no indel lies between it and the word.
                int threePrime = plus ? wordStart + (n - 1 - at) : wordStart - at;
                // An anchored oligo whose last bases are there, or as far off as an alignment may shift them, is
                // read from them: aligned from this word, the same place could be read with an indel among its
                // last bases, as a site that fails the 3' rule.
                if (oligos.get(oligo).anchored() && anchorNear(bases, plus, threePrime)) {
                    continue;
                }
                candidate(oligo, plus, threePrime, BAND, sites);
            }
        }

        /** Whether the oligo lies with its 3' end on a base with {@link #NEAR_SUBSTITUTIONS} substitutions at most. */
        private boolean near(byte[] bases, boolean plus, int threePrime) {
            int n = bases.length;
            int other = 0;
            for (int back = 0; back < n && other <= NEAR_SUBSTITUTIONS; back++) {
                int base = base(plus ? threePrime - back : threePrime + back);
                if (base != (plus ? bases[n - 1 - back] : 3 - bases[n - 1 - back])) {
                    other++;
                }
            }
            return other <= NEAR_SUBSTITUTIONS;
        }

        /** Whether the oligo's last {@link #ANCHOR} bases are on the sequence, its 3' end within {@link #BAND} of a base. */
        private boolean anchorNear(byte[] bases, boolean plus, int threePrime) {
            int n = bases.length;
            if (n < ANCHOR) {
                return false;
            }
            for (int shift = -BAND; shift <= BAND; shift++) {
                boolean there = true;
                for (int back = 0; back < ANCHOR && there; back++) {
                    int base = base(plus ? threePrime + shift - back : threePrime + shift + back);
                    there = base == (plus ? bases[n - 1 - back] : 3 - bases[n - 1 - back]);
                }
                if (there) {
                    return true;
                }
            }
            return false;
        }

        /** The sequence's base at {@code position}, or a value no base equals. */
        private int base(int position) {
            if (circular) {
                return sequence[Math.floorMod(position, length)];
            }
            return position < 0 || position >= length ? Aligner.View.BEYOND : sequence[position];
        }

        /**
         * Aligns an oligo with its 3' end on a base, or within {@code slack} bases of it, and proposes the site
         * when the rules can accept it ({@link Floor}).
         *
         * @param slack how far from {@code threePrime} the oligo's 3' end may lie; {@link #EVERY_BASE} when every
         *              base is tried in turn: the 3' end is then on that base, and an alignment that starts with an
         *              indel there is left to the next base, which gives the same site without it
         */
        private void candidate(int oligo, boolean plus, int threePrime, int slack, Consumer<Candidate> sites) {
            byte[] bases = codes[oligo];
            int n = bases.length;
            Aligner.View view = offset -> {
                int base = base(plus ? threePrime - offset : threePrime + offset);
                return plus || base > 3 ? base : 3 - base;
            };
            boolean everyBase = slack == EVERY_BASE;
            // Found by its last bases (no slack), an anchored oligo keeps them paired.
            int band = band(n);
            Aligner.Result alignment = aligner.align(bases, view, everyBase ? 0 : slack, band,
                    slack == 0 ? Math.min(ANCHOR, n) : 0);
            if (slack > 0 && Math.abs(lengthDifference(alignment)) > band) {
                // Aligned with its 3' end free to lie a few bases off, the template under the oligo can come out
                // longer or shorter than any site's may be: aligned again from where its 3' end was put, within
                // the limit.
                int shift = alignment.offset();
                Aligner.Result within = aligner.align(bases, offset -> view.base(offset + shift), 0, band, 0);
                alignment = new Aligner.Result(shift + within.offset(), within.ops(), within.matched(),
                        within.columns());
            }
            if (everyBase && alignment.ops()[0] != Aligner.PAIR) {
                return;
            }
            // Columns beyond the end of a linear sequence, and indels left at an end by them, are not the site's.
            int firstColumn = 0;
            int lastColumn = alignment.columns() - 1;
            int offset = alignment.offset();
            int clippedThree = 0;
            int clippedFive = 0;
            boolean pastThree = false;
            boolean pastFive = false;
            while (firstColumn <= lastColumn && !onSequence(alignment, firstColumn, view, offset)) {
                pastThree |= alignment.ops()[firstColumn] == Aligner.PAIR;
                if (alignment.ops()[firstColumn] != Aligner.TEMPLATE_ONLY) {
                    clippedThree++;
                }
                if (alignment.ops()[firstColumn] != Aligner.OLIGO_ONLY) {
                    offset++;
                }
                firstColumn++;
            }
            int templateBases = 0;
            for (int column = firstColumn; column <= lastColumn; column++) {
                if (alignment.ops()[column] != Aligner.OLIGO_ONLY) {
                    templateBases++;
                }
            }
            while (lastColumn >= firstColumn
                    && !onSequence(alignment, lastColumn, view, offset + templateBases - 1)) {
                pastFive |= alignment.ops()[lastColumn] == Aligner.PAIR;
                if (alignment.ops()[lastColumn] != Aligner.TEMPLATE_ONLY) {
                    clippedFive++;
                }
                if (alignment.ops()[lastColumn] != Aligner.OLIGO_ONLY) {
                    templateBases--;
                }
                lastColumn--;
            }
            if (lastColumn < firstColumn) {
                return;
            }
            // The limit holds for what is left on the sequence too: a column past the end counted as a template
            // base, and the site kept could have one more base deleted than any site may.
            int leftLonger = 0;
            for (int column = firstColumn; column <= lastColumn; column++) {
                byte op = alignment.ops()[column];
                leftLonger += op == Aligner.TEMPLATE_ONLY ? 1 : op == Aligner.OLIGO_ONLY ? -1 : 0;
            }
            if (Math.abs(leftLonger) > band) {
                return;
            }
            // An end base of the oligo left without a template base where the sequence does not end: the
            // alignment ran into the edge of what it may use. The oligo is not from end to end on this place; where
            // it is, another word points.
            if ((clippedThree > 0 && !pastThree) || (clippedFive > 0 && !pastFive)) {
                return;
            }
            // An anchored oligo's site whose last bases pair is proposed by its anchor: once is enough.
            if (slack > 0 && oligos.get(oligo).anchored() && clippedThree == 0 && anchorPairs(alignment)) {
                return;
            }
            int matches = 0;
            int mismatches = 0;
            int gaps = 0;
            // The best stretch of the alignment: stacked pairs, less the columns that do not match.
            int score = 0;
            int running = 0;
            for (int column = firstColumn; column <= lastColumn; column++) {
                if (alignment.matched()[column]) {
                    matches++;
                    if (column > firstColumn && alignment.matched()[column - 1]) {
                        running += STACK;
                        score = Math.max(score, running);
                    }
                } else {
                    running = Math.max(0, running - 1);
                    if (alignment.ops()[column] == Aligner.PAIR) {
                        mismatches++;
                    } else {
                        gaps++;
                    }
                }
            }
            Oligo wanted = oligos.get(oligo);
            int clipped = clippedThree + clippedFive;
            // The lines of the alignment's pairs: how far the sequence lies from where the oligo's 3' end puts it,
            // changed by each indel.
            int low = Integer.MAX_VALUE;
            int high = Integer.MIN_VALUE;
            int shift = offset - clippedThree;
            for (int column = firstColumn; column <= lastColumn; column++) {
                byte op = alignment.ops()[column];
                if (op == Aligner.PAIR) {
                    low = Math.min(low, shift);
                    high = Math.max(high, shift);
                } else {
                    shift += op == Aligner.TEMPLATE_ONLY ? 1 : -1;
                }
            }
            // The rules can accept it; or, cut by the sequence's end, they could were the bases past the end to
            // pair; or it is one of the oligo's best sites so far.
            alignedBases = bases;
            alignedPlus = plus;
            alignedThreePrime = threePrime;
            firstFacing = offset;
            lastFacing = offset + templateBases - 1;
            pastEndPairs = false;
            // An anchored oligo aligned from one of its long words: its last bases do not pair, or are past the end.
            boolean endPairs = !(slack > 0 && wanted.anchored());
            int queue = 2 * oligo + (endPairs ? 0 : 1);
            PriorityQueue<NearMiss> kept = nearMisses.get(queue);
            // How far it is from a site matters only while it can be among the oligo's nearest: no further than
            // the worst this scan keeps, or another scan of the search does.
            double worstKept = Math.min(shared.worst(queue),
                    kept.size() >= NEAR_MISSES ? kept.peek().shortOf() : Double.POSITIVE_INFINITY);
            double shortOf;
            if (endPairs) {
                shortOf = wanted.floor().shortOf(facing, low, high, score, Math.max(0, worstKept));
            } else {
                // The 3' rule rejects it whatever its Tm: how near it is to the oligo's site is told by its
                // differences, which is how the place to name is chosen among such.
                shortOf = wanted.floor().shortOf(facing, low, high, score, 0) <= 0 ? 0
                        : Math.max(1, differences(mismatches + clipped, gaps));
            }
            boolean enough = shortOf <= 0;
            boolean cut = false;
            if (!enough && clipped > 0 && n - clipped >= Math.min(MIN_ON_SEQUENCE, n)) {
                pastEndPairs = true;
                cut = wanted.floor().shortOf(facing, low, high, score + STACK * clipped, 0) <= 0;
            }
            // Kept too: the places most like the oligo, whatever their distance from a site the rules could accept
            // (of those where an anchored oligo's last bases do not pair, the nearest are the most alike already),
            // and the one most like an inner oligo in the stretch searched for it.
            int alikeness = Math.max(1, differences(mismatches + clipped, gaps));
            PriorityQueue<NearMiss> alike = endPairs ? mostAlike.get(oligo) : null;
            boolean amongAlike = alike != null
                    && (alike.size() < NEAR_MISSES || alikeness <= alike.peek().shortOf());
            boolean bestOfRegion = inRegion && (regionBest == null || alikeness <= regionBest.shortOf());
            boolean nearest = shortOf <= worstKept;
            if (!enough && !cut && !nearest && !amongAlike && !bestOfRegion) {
                return;
            }
            Candidate site = site(oligo, plus, threePrime, alignment, firstColumn, lastColumn, offset, templateBases,
                    clippedThree, clippedFive, matches, mismatches, gaps, score);
            if (enough || cut) {
                sites.accept(site);
                return;
            }
            if (nearest) {
                NearMiss miss = new NearMiss(sequenceNumber, site, endPairs, shortOf);
                if (!kept.contains(miss)) {
                    kept.add(miss);
                    if (kept.size() > NEAR_MISSES) {
                        kept.poll();
                    }
                    if (kept.size() >= NEAR_MISSES) {
                        shared.lower(queue, kept.peek().shortOf());
                    }
                }
            }
            if (amongAlike) {
                NearMiss miss = new NearMiss(sequenceNumber, site, true, alikeness, Kept.ALIKE);
                if (!alike.contains(miss)) {
                    alike.add(miss);
                    if (alike.size() > NEAR_MISSES) {
                        alike.poll();
                    }
                }
            }
            if (bestOfRegion) {
                NearMiss miss = new NearMiss(sequenceNumber, site, endPairs, alikeness, Kept.REGION);
                // Of two places as like the oligo, the first in the order of every thread.
                if (regionBest == null || WORST_FIRST.compare(miss, regionBest) > 0) {
                    regionBest = miss;
                }
            }
        }

        /**
         * {@link Floor#reached}'s view of the alignment in hand: the base that pairs with the sequence's base
         * facing base {@code position} of the oligo on {@code line}. Only the bases under the alignment are the
         * site's; for a site cut by the sequence's end, the bases past the end are the oligo's own.
         */
        private int facing(int position, int line) {
            int fromThreePrime = alignedBases.length - position;
            int offset = fromThreePrime + line;
            if (pastEndPairs) {
                int base = base(alignedPlus ? alignedThreePrime - offset : alignedThreePrime + offset);
                if (base == Aligner.View.BEYOND) {
                    return position >= 1 && position <= alignedBases.length ? alignedBases[position - 1] : 4;
                }
                return base > 3 ? 4 : alignedPlus ? base : 3 - base;
            }
            if (offset < firstFacing || offset > lastFacing) {
                return 4;
            }
            int base = base(alignedPlus ? alignedThreePrime - offset : alignedThreePrime + offset);
            return base > 3 ? 4 : alignedPlus ? base : 3 - base;
        }

        /** Whether the oligo's last {@link #ANCHOR} bases all pair, without an indel. */
        private boolean anchorPairs(Aligner.Result alignment) {
            if (alignment.columns() < ANCHOR) {
                return false;
            }
            for (int column = 0; column < ANCHOR; column++) {
                if (!alignment.matched()[column]) {
                    return false;
                }
            }
            return true;
        }

        /** How many more bases the template has than the oligo in an alignment: below zero for fewer. */
        private static int lengthDifference(Aligner.Result alignment) {
            int difference = 0;
            for (int column = 0; column < alignment.columns(); column++) {
                byte op = alignment.ops()[column];
                difference += op == Aligner.TEMPLATE_ONLY ? 1 : op == Aligner.OLIGO_ONLY ? -1 : 0;
            }
            return difference;
        }

        /** Whether a column holds a base of the sequence paired with a base of the oligo. */
        private boolean onSequence(Aligner.Result alignment, int column, Aligner.View view, int offset) {
            return alignment.ops()[column] == Aligner.PAIR && view.base(offset) != Aligner.View.BEYOND;
        }

        private Candidate site(int oligo, boolean plus, int threePrime, Aligner.Result alignment, int firstColumn,
                          int lastColumn, int offset, int templateBases, int clippedThree, int clippedFive,
                          int matches, int mismatches, int gaps, int score) {
            byte[] bases = codes[oligo];
            int n = bases.length;
            templateAligned.setLength(0);
            oligoAligned.setLength(0);
            // Columns run from the oligo's 3' end: as the sequence reads on the minus strand, backwards on the plus.
            int templateAt = offset;
            int oligoAt = n - 1 - clippedThree;
            for (int column = firstColumn; column <= lastColumn; column++) {
                byte op = alignment.ops()[column];
                if (op == Aligner.OLIGO_ONLY) {
                    templateAligned.append('-');
                } else {
                    templateAligned.append(LETTERS.charAt(base(plus ? threePrime - templateAt : threePrime + templateAt)));
                    templateAt++;
                }
                if (op == Aligner.TEMPLATE_ONLY) {
                    oligoAligned.append('-');
                } else {
                    oligoAligned.append(LETTERS.charAt(plus ? bases[oligoAt] : 3 - bases[oligoAt]));
                    oligoAt--;
                }
            }
            long start;
            if (plus) {
                templateAligned.reverse();
                oligoAligned.reverse();
                start = (long) threePrime - offset - templateBases + 1;
            } else {
                start = (long) threePrime + offset;
            }
            // On a circle, a site is named from its first base on the sequence, and runs past its end if it must.
            if (circular) {
                start = Math.floorMod(start, (long) length);
            }
            return new Candidate(oligo, plus, start + 1, start + templateBases, clippedFive + 1, n - clippedThree,
                    templateAligned.toString(), oligoAligned.toString(), matches, mismatches, gaps, score);
        }
    }

    private static final String LETTERS = "ACGTNN";
}
