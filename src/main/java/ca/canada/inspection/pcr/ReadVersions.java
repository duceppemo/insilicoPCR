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
 * is enough, and such reads made a product held by every copy of a locus read 14 points low (the settle samples of
 * the validation of 2026-12-13). Each such read that reaches the product's far end is aligned, from its primer's
 * 5' end, to each product of the assay, and judged against the one it matches best by the bases it shows at the
 * sites that could refuse it, the far primer's and the probe's (a read whose only error is in the probe's site holds
 * the product without the probe, and stays that product's):
 *
 * <ul>
 *   <li>bases at one of those sites that {@link #MIN_VERSION_READS} read pairs or more, and
 *       {@link #MIN_VERSION_SHARE} or more of the product's informative read pairs, show alike are a version of the
 *       locus that no product shows (another strain's site that the rules refuse): the read stays in the product's
 *       informative reads, against it;</li>
 *   <li>so are bases nearer such a version's than the product's at the site: bases that show more than half of the
 *       version's differences there (that version's read, with a sequencing error of its own at the site);</li>
 *   <li>bases fewer show are sequencing errors: the read holds the product, and counts for it, unless it differs
 *       from the product in more places than {@link #maxErrors} (a read of another version, or another locus, that
 *       the primer's flank lets through).</li>
 * </ul>
 *
 * <p>A site's bases are judged whole, not base by base: reads with many errors (the settle samples' reads differed
 * from their product in up to 1 base in 6) share one wrong base by chance, and seldom all of a site's, or most of
 * them. A difference elsewhere in the product refuses no site, and a read that holds the product shows such
 * differences too.
 * Differences are placed on the product as its forward primer reads it, so that a read from either end shows one
 * difference at one place; an indel is placed as far towards the forward primer as it goes.</p>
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
     * Differences a read may have from a product and still hold it: 1 in 10 of its bases, or 3 when that is more.
     * The settle samples' reads of a product differed from it in up to 1 in 6, mostly fewer than 1 in 10; reads of
     * another version, a single one each, in 1 in 5 or more.
     */
    static int maxErrors(int productLength) {
        return Math.max(3, productLength / 10);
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
     * @param forward     the forward primer's site: the product's first bases, this many
     * @param reverse     the reverse primer's site: its last bases, this many
     * @param probe       the probe's site, as the forward primer reads the product; {@code null} for none
     */
    record Version(String amplicon, int informative, Map<String, List<Segment>> unheld, int forward, int reverse,
                   Span probe) {
    }

    /** Bases {@code from} (inclusive) to {@code to} (exclusive) of a product, as its forward primer reads it. */
    record Span(int from, int to) {

        /**
         * Whether a difference changes these bases: a base changed among them, a deletion that takes one of them
         * (wherever it starts), or bases inserted between two of them.
         */
        boolean holds(Difference difference) {
            int at = difference.position();
            String change = difference.change();
            if (change.startsWith("-")) {
                return at < to && at + Integer.parseInt(change.substring(1)) > from;
            }
            if (change.startsWith("+")) {
                return at > from && at < to;
            }
            return at >= from && at < to;
        }
    }

    /**
     * The read pairs assigned to each of {@code versions}, by its index.
     *
     * @param holders read pairs that hold a product of the assay: they stay that product's
     */
    static List<Set<String>> assign(List<Version> versions, Set<String> holders) {
        int n = versions.size();
        List<Map<String, Read>> aligned = new ArrayList<>(n);
        // Of each product, the site bases that make a version: shown alike by enough read pairs.
        List<List<SiteBases>> versionBases = new ArrayList<>(n);
        for (Version version : versions) {
            Map<String, Read> byFragment = new HashMap<>();
            Map<SiteBases, Integer> counts = new HashMap<>();
            if (version.amplicon() != null) {
                version.unheld().forEach((fragment, segments) -> {
                    if (!holders.contains(fragment)) {
                        Read read = best(version, segments);
                        if (read != null) {
                            byFragment.put(fragment, read);
                            read.sites().forEach(site -> counts.merge(site, 1, Integer::sum));
                        }
                    }
                });
            }
            aligned.add(byFragment);
            int versionReads = Math.max(MIN_VERSION_READS,
                    (int) Math.ceil(MIN_VERSION_SHARE * version.informative()));
            List<SiteBases> shown = new ArrayList<>();
            counts.forEach((site, count) -> {
                if (count >= versionReads) {
                    shown.add(site);
                }
            });
            versionBases.add(shown);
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
                Read read = aligned.get(i).get(fragment);
                if (read == null) {
                    continue;
                }
                int cost = read.cost();
                if (best < 0 || cost < aligned.get(best).get(fragment).cost()) {
                    best = i;
                    tied = false;
                } else if (cost == aligned.get(best).get(fragment).cost()) {
                    tied = true;
                }
            }
            if (best < 0 || tied) {
                continue; // matched alike by two products: it tells them apart in no base it covers
            }
            Read read = aligned.get(best).get(fragment);
            List<SiteBases> shown = versionBases.get(best);
            boolean errorsOnly = read.differences() <= maxErrors(versions.get(best).amplicon().length())
                    && read.sites().stream().noneMatch(site -> shown.stream().anyMatch(site::nearer));
            if (errorsOnly) {
                assigned.get(best).add(fragment);
            }
        }
        return assigned;
    }

    /**
     * A read pair aligned to a product, by its read that aligns at the least cost: that read's edit cost, how many
     * differences it has, and its bases at each site that could refuse it where they differ from the product's.
     */
    private record Read(int cost, int differences, List<SiteBases> sites) {
    }

    /** A read's bases at a site where they differ from the product's: its differences there, never none. */
    private record SiteBases(Span site, Set<String> differences) {

        /** Whether these bases are {@code version}'s, or nearer them than the product's at the same site. */
        boolean nearer(SiteBases version) {
            if (!site.equals(version.site)) {
                return false;
            }
            long shared = differences.stream().filter(version.differences::contains).count();
            return 2 * shared > version.differences.size();
        }
    }

    /** Of a read pair's reads, the one that aligns to the product at the least cost; {@code null} for none. */
    private static Read best(Version version, List<Segment> segments) {
        Aligned best = null;
        boolean forward = true;
        for (Segment segment : segments) {
            Aligned a = align(version.amplicon(), segment);
            if (a != null && (best == null || a.cost() < best.cost())) {
                best = a;
                forward = segment.forward();
            }
        }
        if (best == null) {
            return null;
        }
        int length = version.amplicon().length();
        // The far primer's site: of a read from the forward primer, the reverse primer's; and the probe's.
        Span far = forward ? new Span(length - version.reverse(), length) : new Span(0, version.forward());
        List<SiteBases> sites = new ArrayList<>(2);
        for (Span span : version.probe() == null ? List.of(far) : List.of(far, version.probe())) {
            Set<String> there = new TreeSet<>();
            best.differences().stream().filter(span::holds).forEach(d -> there.add(d.position() + d.change()));
            if (!there.isEmpty()) {
                sites.add(new SiteBases(span, there));
            }
        }
        return new Read(best.cost(), best.differences().size(), sites);
    }

    /** One way a read differs from a product, at one place of it as its forward primer reads it. */
    record Difference(int position, String change) {
    }

    /** A read aligned to a product: its edit cost and its differences. */
    record Aligned(int cost, Set<Difference> differences) {
    }

    /**
     * {@code segment} aligned to the whole of {@code amplicon} (from the end its primer is at), the read free to go
     * on past it; {@code null} when the read ends before the product does (it does not show the far primer's site
     * whole), or drifts more than {@link #BAND}. Of two ends at the same cost, the one nearer the product's length
     * is taken: a wrong last base is a substitution, not a deletion.
     */
    static Aligned align(String amplicon, Segment segment) {
        String target = segment.forward() ? amplicon : Dna.reverseComplement(amplicon);
        String read = segment.bases().toUpperCase(java.util.Locale.ROOT);
        int length = target.length();
        if (read.length() < length) {
            return null;
        }
        int columns = Math.min(read.length(), length + BAND);
        Band cost = new Band(length);
        for (int j = 0; j <= Math.min(BAND, columns); j++) {
            cost.set(0, j, j);
        }
        for (int i = 1; i <= length; i++) {
            int from = Math.max(0, i - BAND);
            int to = Math.min(columns, i + BAND);
            if (from == 0) {
                cost.set(i, 0, i);
            }
            for (int j = Math.max(1, from); j <= to; j++) {
                int match = cost.at(i - 1, j - 1) + (same(target.charAt(i - 1), read.charAt(j - 1)) ? 0 : 1);
                int deletion = cost.at(i - 1, j) + 1;
                int insertion = cost.at(i, j - 1) + 1;
                cost.set(i, j, Math.min(match, Math.min(deletion, insertion)));
            }
        }
        int end = -1;
        for (int j = Math.max(0, length - BAND); j <= Math.min(columns, length + BAND); j++) {
            int c = cost.at(length, j);
            if (c < Band.FAR && (end < 0 || c < cost.at(length, end)
                    || c == cost.at(length, end) && Math.abs(j - length) < Math.abs(end - length))) {
                end = j;
            }
        }
        if (end < 0) {
            return null;
        }
        return new Aligned(cost.at(length, end), differences(target, read, cost, length, end, segment.forward(),
                amplicon));
    }

    /**
     * Edit costs of an alignment, kept only within {@link #BAND} of the diagonal: row {@code i} (product bases),
     * column {@code j} (read bases); a cell outside the band is {@link #FAR}, out of reach.
     */
    private static final class Band {
        static final int FAR = Integer.MAX_VALUE / 4;
        private static final int WIDTH = 2 * BAND + 1;
        private final int[] cells;

        Band(int length) {
            cells = new int[(length + 1) * WIDTH];
            java.util.Arrays.fill(cells, FAR);
        }

        int at(int i, int j) {
            int k = j - i + BAND;
            return j < 0 || k < 0 || k >= WIDTH ? FAR : cells[i * WIDTH + k];
        }

        void set(int i, int j, int value) {
            cells[i * WIDTH + j - i + BAND] = value;
        }
    }

    /** The differences of an alignment, by its traceback, placed on the product as its forward primer reads it. */
    private static Set<Difference> differences(String target, String read, Band cost, int i0, int j0,
                                               boolean forward, String amplicon) {
        // Columns from the end back: 'M' a base against a base, 'D' a product base the read lacks, 'I' a read base
        // the product lacks.
        StringBuilder ops = new StringBuilder();
        int i = i0;
        int j = j0;
        while (i > 0 || j > 0) {
            if (i > 0 && j > 0 && cost.at(i, j) == cost.at(i - 1, j - 1)
                    + (same(target.charAt(i - 1), read.charAt(j - 1)) ? 0 : 1)) {
                ops.append('M');
                i--;
                j--;
            } else if (i > 0 && cost.at(i, j) == cost.at(i - 1, j) + 1) {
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
