package ca.canada.inspection.finder;

/**
 * Aligns an oligo to the template at a place a seed points at: the oligo from end to end, the template from the
 * base under the oligo's 3' end towards its 5' end, with the fewest differences. This is the one alignment a site
 * has: its place, its mismatches and indels, and the bases under the oligo all come from it.
 *
 * <p>A mismatch costs {@link #MISMATCH} and each base of an indel {@link #GAP}, so differences are read as
 * mismatches unless an indel removes two or more of them. Among alignments of one cost, an indel is placed as far
 * from the oligo's 3' end as the bases allow (in a run of one base, at its 5' side): the 3' end is what primes.</p>
 *
 * <p>The oligo is walked from its 3' end. An object holds its working tables and is used by one thread.</p>
 */
final class Aligner {

    static final int MISMATCH = 2;
    static final int GAP = 3;

    /** An oligo base on a template base. */
    static final byte PAIR = 0;
    /** An oligo base with no template base under it. */
    static final byte OLIGO_ONLY = 1;
    /** A template base with no oligo base over it. */
    static final byte TEMPLATE_ONLY = 2;

    private static final int INFINITE = Integer.MAX_VALUE / 2;

    /** The template as an oligo meets it. */
    interface View {
        /** A template base no oligo base pairs with: an ambiguous base. */
        int UNKNOWN = 4;
        /** Past the end of a linear sequence. */
        int BEYOND = 5;

        /**
         * The base the oligo would pair with (0 to 3, as the oligo's own bases are coded: the template strand's
         * complement), {@code offset} bases from the expected place of the oligo's 3' end towards its 5' end; or
         * {@link #UNKNOWN}, or {@link #BEYOND}.
         */
        int base(int offset);
    }

    /**
     * An alignment, walked from the oligo's 3' end.
     *
     * @param offset   where its first template base is, as the view counts ({@link View#base})
     * @param ops      a column each: {@link #PAIR}, {@link #OLIGO_ONLY} or {@link #TEMPLATE_ONLY}
     * @param matched  for each column, whether it is a pair of the same base
     * @param columns  how many columns {@code ops} holds
     */
    record Result(int offset, byte[] ops, boolean[] matched, int columns) {
    }

    private int[][] cost = new int[0][];
    private int[][] start = new int[0][];
    private byte[] ops = new byte[0];
    private boolean[] matched = new boolean[0];

    /** {@link #align(byte[], View, int, int, int)} with none of the oligo's bases known to pair. */
    Result align(byte[] oligo, View view, int slack, int band) {
        return align(oligo, view, slack, band, 0);
    }

    /**
     * The best alignment of {@code oligo} (bases 0 to 3, 5' to 3') on {@code view}.
     *
     * @param slack  how far from the expected place the oligo's 3' end may lie, either way: 0 when a seed fixes it
     * @param band   the largest difference between the oligo's length and the template's under it
     * @param paired how many of the oligo's last bases are known to pair at the expected place (a seed found
     *               them there, {@code slack} 0): they stay paired, no indel among them. An alignment of fewer
     *               differences that leaves them unpaired is another place's
     * @return the alignment; the arrays of the result are this object's, valid until its next call
     */
    Result align(byte[] oligo, View view, int slack, int band, int paired) {
        int n = oligo.length;
        // Column c is the template base at view offset c - slack; row i, the oligo's i bases from its 3' end.
        int columns = n + 2 * slack + band;
        ensure(n, columns);
        int widest = 2 * slack + band;
        for (int c = 0; c <= columns; c++) {
            cost[0][c] = c <= 2 * slack ? 0 : INFINITE;
            start[0][c] = c;
        }
        for (int i = 1; i <= n; i++) {
            int base = oligo[n - i];
            int from = Math.max(0, i - band);
            int to = Math.min(columns, i + widest);
            int[] row = cost[i];
            int[] above = cost[i - 1];
            if (from > 0) {
                row[from - 1] = INFINITE;
            }
            if (to < columns) {
                row[to + 1] = INFINITE;
            }
            if (i <= paired) {
                for (int c = from; c <= to; c++) {
                    row[c] = c == i ? 0 : INFINITE;
                    start[i][c] = 0;
                }
                continue;
            }
            for (int c = from; c <= to; c++) {
                int best = c - (i - 1) <= widest ? above[c] + GAP : INFINITE; // the oligo's base with no template base
                int origin = start[i - 1][c];
                if (c > 0) {
                    int diagonal = above[c - 1] + (view.base(c - 1 - slack) == base ? 0 : MISMATCH);
                    if (diagonal <= best) {
                        best = diagonal;
                        origin = start[i - 1][c - 1];
                    }
                    int left = c - 1 >= from ? row[c - 1] + GAP : INFINITE; // a template base with no oligo base
                    if (left < best) {
                        best = left;
                        origin = start[i][c - 1];
                    }
                }
                row[c] = best;
                start[i][c] = origin;
            }
        }
        // The end: the lowest cost; then the template as long as the oligo; then nearest the expected place.
        int end = -1;
        for (int c = Math.max(0, n - band); c <= Math.min(columns, n + widest); c++) {
            if (cost[n][c] >= INFINITE) {
                continue;
            }
            if (end < 0 || better(n, c, end, slack)) {
                end = c;
            }
        }
        return trace(oligo, view, slack, band, end);
    }

    private boolean better(int n, int c, int end, int slack) {
        if (cost[n][c] != cost[n][end]) {
            return cost[n][c] < cost[n][end];
        }
        int indel = Math.abs(c - start[n][c] - n);
        int kept = Math.abs(end - start[n][end] - n);
        if (indel != kept) {
            return indel < kept;
        }
        return Math.abs(start[n][c] - slack) < Math.abs(start[n][end] - slack);
    }

    /** Walks back from the oligo's 5' end, taking an indel as soon as one costs no more than a pair. */
    private Result trace(byte[] oligo, View view, int slack, int band, int end) {
        int n = oligo.length;
        int widest = 2 * slack + band;
        int i = n;
        int c = end;
        int length = 0;
        while (i > 0) {
            int here = cost[i][c];
            int from = Math.max(0, i - band);
            if (c - (i - 1) <= widest && cost[i - 1][c] + GAP == here) {
                ops[length] = OLIGO_ONLY;
                matched[length++] = false;
                i--;
            } else if (c > from && cost[i][c - 1] + GAP == here) {
                ops[length] = TEMPLATE_ONLY;
                matched[length++] = false;
                c--;
            } else {
                boolean same = view.base(c - 1 - slack) == oligo[n - i];
                ops[length] = PAIR;
                matched[length++] = same;
                i--;
                c--;
            }
        }
        // Written from the 5' end: turned to start at the 3' end.
        for (int a = 0, b = length - 1; a < b; a++, b--) {
            byte op = ops[a];
            ops[a] = ops[b];
            ops[b] = op;
            boolean pair = matched[a];
            matched[a] = matched[b];
            matched[b] = pair;
        }
        return new Result(c - slack, ops, matched, length);
    }

    private void ensure(int n, int columns) {
        if (cost.length < n + 1 || cost[0].length < columns + 2) {
            cost = new int[n + 1][columns + 2];
            start = new int[n + 1][columns + 2];
        }
        if (ops.length < n + columns + 2) {
            ops = new byte[n + columns + 2];
            matched = new boolean[n + columns + 2];
        }
    }
}
