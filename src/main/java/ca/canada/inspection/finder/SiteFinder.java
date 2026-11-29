package ca.canada.inspection.finder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Finds the places of a sequence where the oligos of a panel may anneal, on either strand: short words of each
 * oligo are looked up as the sequence is read once, and at each place a word points at, the oligo is aligned from
 * end to end ({@link Aligner}). A site is proposed when its alignment scores enough for the rules to
 * accept it ({@link Oligo#minScore}); the rules themselves (a site's Tm, a primer's 3' end) are applied by the
 * caller.
 *
 * <p>Which words are looked up decides which sites can be found:</p>
 * <ul>
 *   <li>An oligo whose last bases must pair for a site to be accepted ({@link Oligo#anchored}: a primer under the
 *   default 3' rule) is looked up by its last {@link #ANCHOR} bases. Every site the 3' rule accepts holds them, so
 *   none is missed, whatever its mismatches elsewhere.</li>
 *   <li>Any other oligo (a probe, a primer under a 3' rule that tolerates mismatches) is looked up by every word of
 *   {@link #WORD} bases it holds: a site is found when {@link #WORD} bases in a row of it are the oligo's.</li>
 *   <li>An anchored oligo is also looked up by its words of {@link #LONG_WORD} bases. This finds sites the 3' rule
 *   rejects and sites cut by the end of a sequence, which are reported to say why an assay has no product.</li>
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
    /** The largest difference in length between an oligo and the template under it. */
    public static final int BAND = 2;
    /**
     * What a pair of neighbouring matched columns adds to an alignment's score; a column that does not match takes 1
     * off. A duplex is held by its stacked pairs, and a mismatch or a base without a partner undoes about a third
     * of one: with these weights the sites the Tm rule accepts stand furthest from chance alignments.
     */
    public static final int STACK = 3;
    /** Sites below {@link Oligo#minScore} kept for each oligo, the best ones: to say what an oligo's best site is. */
    public static final int NEAR_MISSES = 3;
    /** The fewest bases of an oligo on a sequence for a site cut by the sequence's end to be proposed. */
    static final int MIN_ON_SEQUENCE = 8;
    /** In place of a slack: the oligo is aligned with its 3' end on every base in turn. */
    private static final int EVERY_BASE = -1;

    /**
     * An oligo to look for.
     *
     * @param id        its name
     * @param sequence  its bases, 5' to 3', {@code ACGT} in upper case
     * @param anchored  whether a site is accepted only when the oligo's last {@link #ANCHOR} bases pair
     * @param minScore  the lowest score ({@link Site#score}) of a site the rules can accept
     * @param group     the oligos it goes with (an assay), by a number from 0; -1 for none
     * @param inner     whether its sites count only between two sites of the other oligos of its group that face
     *                  each other (a probe, inside a product of its assay's primers)
     */
    public record Oligo(String id, String sequence, boolean anchored, int minScore, int group, boolean inner) {

        /** An oligo of no group, looked for along the whole sequence. */
        public Oligo(String id, String sequence, boolean anchored, int minScore) {
            this(id, sequence, anchored, minScore, -1, false);
        }
    }

    /**
     * How the inner oligos ({@link Oligo#inner}) are looked for.
     *
     * @param holds      whether a site of another oligo of the group can be one end of what holds an inner oligo:
     *                   whether the rules accept it. Asked from any thread
     * @param reach      the most bases from the first base of one such site to the last base of the one facing it;
     *                   0 for any distance
     * @param everywhere whether the inner oligos are also looked up by their words along the whole sequence, as
     *                   the other oligos are: for reads, which can hold a probe without its primers
     */
    public record Inner(Predicate<Site> holds, int reach, boolean everywhere) {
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
            } else {
                addWords(words, o, forward, reverse, WORD);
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
        return new Scan();
    }

    /** A site below its oligo's {@link Oligo#minScore}, kept while it is among the best of its oligo. */
    public record NearMiss(int sequence, Site site) {
    }

    /**
     * Near misses, the worst first: a lower score, then a later sequence, then a later place. One order for every
     * thread, so that the ones kept do not depend on which thread met them first.
     */
    public static final Comparator<NearMiss> WORST_FIRST = Comparator.comparingInt((NearMiss miss) -> miss.site().score())
            .thenComparing(Comparator.comparingInt(NearMiss::sequence).reversed())
            .thenComparing(NearMiss::site, Comparator.comparing((Site site) -> site, SiteFinder.order()).reversed());

    private static Comparator<Site> order() {
        return Comparator.comparingLong(Site::start).thenComparingLong(Site::end)
                .thenComparingInt(Site::oligo).thenComparing(Site::plus).thenComparingInt(Site::oligoFrom)
                .thenComparingInt(Site::oligoTo).thenComparing(Site::templateAligned).thenComparing(Site::oligoAligned);
    }

    /** The order of sites in a table: by place, then oligo, then strand. */
    public static final Comparator<Site> ORDER = order();

    public final class Scan {
        private final Aligner aligner = new Aligner();
        private final StringBuilder templateAligned = new StringBuilder();
        private final StringBuilder oligoAligned = new StringBuilder();
        /** For each oligo, its best sites below the score an accepted site needs, the worst first. */
        private final List<PriorityQueue<NearMiss>> nearMisses = new ArrayList<>();
        private byte[] sequence;
        private int length;
        private boolean circular;
        private int sequenceNumber;

        private Scan() {
            for (int o = 0; o < oligos.size(); o++) {
                nearMisses.add(new PriorityQueue<>(WORST_FIRST));
            }
        }

        /** The best sites below the score an accepted site needs, of each oligo, from every sequence scanned. */
        public List<NearMiss> nearMisses() {
            List<NearMiss> all = new ArrayList<>();
            nearMisses.forEach(all::addAll);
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
                         Consumer<Site> sites) {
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
        public void between(byte[] sequence, int length, boolean circular, int sequenceNumber, List<Site> found,
                            Consumer<Site> sites) {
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
            for (Site site : found) {
                int group = oligos.get(site.oligo()).group();
                if (group < 0 || innerOf[group].length == 0 || isInner(site.oligo()) || !inner.holds().test(site)) {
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
        private void align(int[] inner, List<long[]> spans, Consumer<Site> sites) {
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
                    for (long position = from; position <= to; position++) {
                        candidate(oligo, true, (int) (position - 1), EVERY_BASE, sites);
                        candidate(oligo, false, (int) (position - 1), EVERY_BASE, sites);
                    }
                }
                if (i < spans.size()) {
                    from = spans.get(i)[0];
                    to = spans.get(i)[1];
                }
            }
        }

        private void lookUp(int[] heads, int[] entries, int key, int wordLength, int position, Consumer<Site> sites) {
            int wordStart = position - (wordLength - 1);
            for (int e = heads[key]; e < heads[key + 1]; e++) {
                int entry = entries[e];
                int oligo = entry >>> 9;
                boolean plus = (entry & 1 << 8) != 0;
                int at = entry & 0xFF;
                byte[] bases = codes[oligo];
                int n = bases.length;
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
                candidate(oligo, plus, threePrime, BAND, sites);
            }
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
         * when it scores enough.
         *
         * @param slack how far from {@code threePrime} the oligo's 3' end may lie; {@link #EVERY_BASE} when every
         *              base is tried in turn: the 3' end is then on that base, and an alignment that starts with an
         *              indel there is left to the next base, which gives the same site without it
         */
        private void candidate(int oligo, boolean plus, int threePrime, int slack, Consumer<Site> sites) {
            byte[] bases = codes[oligo];
            int n = bases.length;
            Aligner.View view = offset -> {
                int base = base(plus ? threePrime - offset : threePrime + offset);
                return plus || base > 3 ? base : 3 - base;
            };
            boolean everyBase = slack == EVERY_BASE;
            Aligner.Result alignment = aligner.align(bases, view, everyBase ? 0 : slack, BAND);
            if (everyBase && alignment.ops()[0] != Aligner.PAIR) {
                return;
            }
            // Columns beyond the end of a linear sequence, and indels left at an end by them, are not the site's.
            int firstColumn = 0;
            int lastColumn = alignment.columns() - 1;
            int offset = alignment.offset();
            int clippedThree = 0;
            int clippedFive = 0;
            while (firstColumn <= lastColumn && !onSequence(alignment, firstColumn, view, offset)) {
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
            // Enough for the rules to accept it; or, cut by the sequence's end, enough were the bases past the end
            // to pair; or one of the oligo's best sites so far.
            boolean enough = score >= wanted.minScore();
            boolean cut = clipped > 0 && score + STACK * clipped >= wanted.minScore()
                    && n - clipped >= Math.min(MIN_ON_SEQUENCE, n);
            PriorityQueue<NearMiss> kept = nearMisses.get(oligo);
            if (!enough && !cut && kept.size() >= NEAR_MISSES && score < kept.peek().site().score()) {
                return;
            }
            Site site = site(oligo, plus, threePrime, alignment, firstColumn, lastColumn, offset, templateBases,
                    clippedThree, clippedFive, matches, mismatches, gaps, score);
            if (enough || cut) {
                sites.accept(site);
                return;
            }
            NearMiss miss = new NearMiss(sequenceNumber, site);
            if (!kept.contains(miss)) {
                kept.add(miss);
                if (kept.size() > NEAR_MISSES) {
                    kept.poll();
                }
            }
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

        /** Whether a column holds a base of the sequence paired with a base of the oligo. */
        private boolean onSequence(Aligner.Result alignment, int column, Aligner.View view, int offset) {
            return alignment.ops()[column] == Aligner.PAIR && view.base(offset) != Aligner.View.BEYOND;
        }

        private Site site(int oligo, boolean plus, int threePrime, Aligner.Result alignment, int firstColumn,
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
            return new Site(oligo, plus, start + 1, start + templateBases, clippedFive + 1, n - clippedThree,
                    templateAligned.toString(), oligoAligned.toString(), matches, mismatches, gaps, score);
        }
    }

    private static final String LETTERS = "ACGTNN";
}
