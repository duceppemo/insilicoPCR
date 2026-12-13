package ca.canada.inspection.pcr;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Reads at a product's locus that hold no product of the assay, assigned to the product they hold but for
 * sequencing errors (since 3.2). A read carrying the assay's primer at the locus, long enough to hold a product,
 * counts against it when it does not hold it ({@link ReadLevelCaller}): a sequencing error in the far primer's site
 * or the probe's is enough, and such reads made a product held by every copy of a locus read 14 points low (the
 * settle samples of the validation of 2026-12-13). Each such read is aligned, from its primer's 5' end, to each
 * product of the assay; the differences from the one it matches best are then judged against the other reads:
 *
 * <ul>
 *   <li>a difference that {@link #MIN_VERSION_READS} read pairs or more, and {@link #MIN_VERSION_SHARE} or more of
 *       the product's informative read pairs, show is a version of the locus the reads hold and no product shows
 *       (another strain's site that the rules refuse, an insertion): the read stays in the product's informative
 *       reads, against it;</li>
 *   <li>a difference fewer show is a sequencing error: the read holds the product, and counts for it, when its
 *       differences are all errors and no more than {@link #maxErrors} of them.</li>
 * </ul>
 *
 * <p>Differences are placed on the product as its forward primer reads it, so that a read from either end shows
 * one difference at one place; an indel is placed as far towards the forward primer as it goes.</p>
 */
final class ReadVersions {

    /** Read pairs that must show a difference for it to be a version, at the least. */
    static final int MIN_VERSION_READS = 2;

    /** Share of the product's informative read pairs that must show a difference for it to be a version. */
    static final double MIN_VERSION_SHARE = 0.01;

    /** Bases a read's alignment may drift from the product's (indels), on either side. */
    static final int BAND = ProductSizes.GAP;

    private ReadVersions() {
    }

    /**
     * Errors a read may have and still hold a product: 3, or 2% of the product's length when that is more. A read
     * of another locus that the primer's flank lets through differs in many places, each its own.
     */
    static int maxErrors(int productLength) {
        return Math.max(3, productLength / 50);
    }

    /**
     * Bases of a read from a primer's 5' end, in the primer's direction.
     *
     * @param forward whether the primer is the product's forward one: the bases then read as the product does from
     *                its start; otherwise as its reverse complement does
     */
    record Segment(boolean forward, String bases) {
    }

    /**
     * A product of an assay, as the assignment sees it.
     *
     * @param amplicon    its sequence from the forward primer's 5' end to the reverse primer's, upper case;
     *                    {@code null} when not known (no read is assigned to it)
     * @param informative how many read pairs could have held it
     * @param unheld      the read pairs that could have held it and do not, each with its reads' bases from the
     *                    assay's primer at the locus
     */
    record Version(String amplicon, int informative, Map<String, List<Segment>> unheld) {
    }

    /**
     * The read pairs assigned to each of {@code versions}, by its index.
     *
     * @param holders read pairs that hold a product of the assay: they stay that product's
     */
    static List<Set<String>> assign(List<Version> versions, Set<String> holders) {
        int n = versions.size();
        List<Map<String, Aligned>> aligned = new ArrayList<>(n);
        for (Version version : versions) {
            Map<String, Aligned> byFragment = new HashMap<>();
            if (version.amplicon() != null) {
                version.unheld().forEach((fragment, segments) -> {
                    if (!holders.contains(fragment)) {
                        Aligned best = best(version.amplicon(), segments);
                        if (best != null) {
                            byFragment.put(fragment, best);
                        }
                    }
                });
            }
            aligned.add(byFragment);
        }
        // How many read pairs show each difference from each product.
        List<Map<Difference, Integer>> shown = new ArrayList<>(n);
        for (Map<String, Aligned> byFragment : aligned) {
            Map<Difference, Integer> counts = new HashMap<>();
            byFragment.values().forEach(a -> a.differences().forEach(d -> counts.merge(d, 1, Integer::sum)));
            shown.add(counts);
        }
        Set<String> fragments = new TreeSet<>();
        aligned.forEach(byFragment -> fragments.addAll(byFragment.keySet()));
        List<Set<String>> assigned = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            assigned.add(new HashSet<>());
        }
        for (String fragment : fragments) {
            int best = -1;
            boolean tied = false;
            for (int i = 0; i < n; i++) {
                Aligned a = aligned.get(i).get(fragment);
                if (a == null) {
                    continue;
                }
                if (best < 0 || a.cost() < aligned.get(best).get(fragment).cost()) {
                    best = i;
                    tied = false;
                } else if (a.cost() == aligned.get(best).get(fragment).cost()) {
                    tied = true;
                }
            }
            if (best < 0 || tied) {
                continue; // matched alike by two products: it tells them apart in no base it covers
            }
            Version version = versions.get(best);
            Aligned a = aligned.get(best).get(fragment);
            int versionReads = Math.max(MIN_VERSION_READS,
                    (int) Math.ceil(MIN_VERSION_SHARE * version.informative()));
            Map<Difference, Integer> counts = shown.get(best);
            boolean errorsOnly = a.differences().size() <= maxErrors(version.amplicon().length())
                    && a.differences().stream().allMatch(d -> counts.get(d) < versionReads);
            if (errorsOnly) {
                assigned.get(best).add(fragment);
            }
        }
        return assigned;
    }

    /** One way a read differs from a product, at one place of it as its forward primer reads it. */
    record Difference(int position, String change) {
    }

    /** A read aligned to a product: its edit cost and its differences. */
    record Aligned(int cost, Set<Difference> differences) {
    }

    /** Of a read pair's reads, the one that aligns to the product at the least cost; {@code null} for none. */
    private static Aligned best(String amplicon, List<Segment> segments) {
        Aligned best = null;
        for (Segment segment : segments) {
            Aligned a = align(amplicon, segment);
            if (a != null && (best == null || a.cost() < best.cost())) {
                best = a;
            }
        }
        return best;
    }

    /**
     * {@code segment} aligned to the whole of {@code amplicon} (from the end its primer is at), the read free to go
     * on past it; {@code null} when the read ends before the product does, or drifts more than {@link #BAND}.
     */
    static Aligned align(String amplicon, Segment segment) {
        String target = segment.forward() ? amplicon : Dna.reverseComplement(amplicon);
        String read = segment.bases().toUpperCase(java.util.Locale.ROOT);
        int length = target.length();
        if (read.length() < length - BAND) {
            return null;
        }
        int columns = Math.min(read.length(), length + BAND);
        final int far = Integer.MAX_VALUE / 4;
        int[][] cost = new int[length + 1][columns + 1];
        for (int[] row : cost) {
            java.util.Arrays.fill(row, far);
        }
        for (int j = 0; j <= Math.min(BAND, columns); j++) {
            cost[0][j] = j;
        }
        for (int i = 1; i <= length; i++) {
            int from = Math.max(0, i - BAND);
            int to = Math.min(columns, i + BAND);
            if (from == 0) {
                cost[i][0] = i;
            }
            for (int j = Math.max(1, from); j <= to; j++) {
                int match = cost[i - 1][j - 1] + (same(target.charAt(i - 1), read.charAt(j - 1)) ? 0 : 1);
                int deletion = cost[i - 1][j] + 1;
                int insertion = cost[i][j - 1] + 1;
                cost[i][j] = Math.min(match, Math.min(deletion, insertion));
            }
        }
        int end = -1;
        for (int j = Math.max(0, length - BAND); j <= Math.min(columns, length + BAND); j++) {
            if (cost[length][j] < far && (end < 0 || cost[length][j] < cost[length][end])) {
                end = j;
            }
        }
        if (end < 0) {
            return null;
        }
        return new Aligned(cost[length][end], differences(target, read, cost, length, end, segment.forward(),
                amplicon));
    }

    /** The differences of an alignment, by its traceback, placed on the product as its forward primer reads it. */
    private static Set<Difference> differences(String target, String read, int[][] cost, int i0, int j0,
                                               boolean forward, String amplicon) {
        // Columns from the end back: 'M' a base against a base, 'D' a product base the read lacks, 'I' a read base
        // the product lacks.
        StringBuilder ops = new StringBuilder();
        int i = i0;
        int j = j0;
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && cost[i][j] == cost[i - 1][j - 1]
                    + (same(target.charAt(i - 1), read.charAt(j - 1)) ? 0 : 1)) {
                ops.append('M');
                i--;
                j--;
            } else if (i > 0 && cost[i][j] == cost[i - 1][j] + 1) {
                ops.append('D');
                i--;
            } else {
                ops.append('I');
                j--;
            }
        }
        ops.reverse();
        Set<Difference> differences = new java.util.LinkedHashSet<>();
        int length = target.length();
        i = 0;
        j = 0;
        int k = 0;
        while (k < ops.length()) {
            char op = ops.charAt(k);
            if (op == 'M') {
                if (!same(target.charAt(i), read.charAt(j))) {
                    differences.add(forward ? new Difference(i, String.valueOf(read.charAt(j)))
                            : new Difference(length - 1 - i, String.valueOf(Dna.complement(read.charAt(j)))));
                }
                i++;
                j++;
                k++;
            } else if (op == 'D') {
                int start = i;
                while (k < ops.length() && ops.charAt(k) == 'D') {
                    i++;
                    k++;
                }
                int run = i - start;
                differences.add(deletion(amplicon, forward ? start : length - start - run, run));
            } else {
                int start = j;
                while (k < ops.length() && ops.charAt(k) == 'I') {
                    j++;
                    k++;
                }
                String inserted = read.substring(start, j);
                differences.add(forward ? insertion(amplicon, i, inserted)
                        : insertion(amplicon, length - i, Dna.reverseComplement(inserted)));
            }
        }
        return differences;
    }

    /** A deletion of {@code run} bases of the product from {@code at}, moved towards its start as far as it goes. */
    private static Difference deletion(String amplicon, int at, int run) {
        while (at > 0 && amplicon.charAt(at - 1) == amplicon.charAt(at + run - 1)) {
            at--;
        }
        return new Difference(at, "-" + run);
    }

    /** {@code bases} inserted before the product's base {@code at}, moved towards its start as far as they go. */
    private static Difference insertion(String amplicon, int at, String bases) {
        while (at > 0 && amplicon.charAt(at - 1) == bases.charAt(bases.length() - 1)) {
            bases = amplicon.charAt(at - 1) + bases.substring(0, bases.length() - 1);
            at--;
        }
        return new Difference(at, "+" + bases);
    }

    /** Whether two bases are the same: an N, in the read or the product, is no difference. */
    private static boolean same(char a, char b) {
        return a == b || a == 'N' || b == 'N';
    }
}
