package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.Sample;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Assembly input: assays with no product whose primers bind near the ends of two contigs,
 * or near both ends of one, each pointing off its end. A product needs both primers on one
 * contig, so one that spans a break in the assembly, or the end of a circular sequence such
 * as a plasmid, is not reported; these say where one could be, so that such a negative is
 * not taken for a true one.
 */
public final class SplitAcrossContigs {

    private SplitAcrossContigs() {
    }

    /**
     * The pair of primer hits that would give the smallest product if the sequence went on
     * past the contig ends.
     *
     * @param forwardToEnd bases of the contig past the forward primer's 3' end, in the
     *                     direction it extends
     * @param minimumSize  size of the product if nothing lay between the two contig ends
     * @param sameContig   both primers point off the two ends of one contig
     * @param probe        the assay has a probe, which cannot be checked across the break
     */
    public record Split(String sample, String assay, Site forward, int forwardToEnd, Site reverse,
                        int reverseToEnd, int minimumSize, boolean sameContig, boolean probe) {

        /** What the user is told, without a {@code Warning:} prefix. */
        public String message() {
            String where = sameContig
                    ? "near both ends of " + forward.sequenceId() + ": " + hit(forward, forwardToEnd) + ", and "
                    + hit(reverse, reverseToEnd) + ". If " + forward.sequenceId() + " is circular (a plasmid or a"
                    + " closed chromosome), a product of at least " + minimumSize + " bp spans its end"
                    : "near the ends of two contigs: " + hit(forward, forwardToEnd) + " on " + forward.sequenceId()
                    + ", and " + hit(reverse, reverseToEnd) + " on " + reverse.sequenceId() + ". Joined, they would"
                    + " give a product of at least " + minimumSize + " bp: the assembly may break inside it";
            return "sample " + sample + ", assay " + assay + ": no product, but the primers bind " + where
                    + (probe ? " (the probe cannot be checked across the break)" : "")
                    + ". Check with a more complete assembly, or with the reads.";
        }

        /** Report cell note. */
        public String note() {
            return sameContig
                    ? "No product, but the primers point off both ends of " + forward.sequenceId() + ": if it is"
                    + " circular, a product of at least " + minimumSize + " bp spans its end."
                    : "No product, but the primers point off the ends of " + forward.sequenceId() + " and "
                    + reverse.sequenceId() + ": joined, they would give a product of at least " + minimumSize + " bp.";
        }

        private static String hit(Site hit, int toEnd) {
            return hit.oligoId() + " at " + hit.start() + "-" + hit.end() + "(" + (hit.plus() ? '+' : '-')
                    + "), " + (hit.threePrimeUncovered() > 0 ? "its 3' end past the contig's end"
                    : toEnd + " bp from the end");
        }
    }

    /**
     * @param contigLengths the sample's sequence lengths by ID as BLAST reports it; read only
     *                      when an assay has no product but hits of both primers
     * @return one split per assay that could have one, in assay order
     */
    public static List<Split> find(Sample sample, PrimerPanel primers, AmpliconOptions options,
                                   Supplier<Map<String, Integer>> contigLengths) {
        Set<String> reported = Products.sizes(sample, primers, options).keySet();
        Map<String, Integer> lengths = null;
        List<Split> splits = new ArrayList<>();
        for (Map.Entry<String, PrimerId.Assay> entry : primers.assays().entrySet()) {
            String assay = entry.getKey();
            PrimerId.Assay group = entry.getValue();
            if (reported.contains(assay)) {
                continue;
            }
            // With the primers whose 3' end runs off a contig end: a break inside a primer's site left the assay
            // negative without a word.
            // Not the flagged sites (since 3.1): a product joined from one would be one the 3' rule alone refuses,
            // and the assay's cell would read "primers at contig ends" for it.
            List<Site> forward = new ArrayList<>(sample.hits().of(group.forward()));
            forward.removeIf(site -> SiteRules.flagged(site, options));
            forward.addAll(sample.hits().cutByEnd(group.forward()));
            List<Site> reverse = new ArrayList<>(sample.hits().of(group.reverse()));
            reverse.removeIf(site -> SiteRules.flagged(site, options));
            reverse.addAll(sample.hits().cutByEnd(group.reverse()));
            if (forward.isEmpty() || reverse.isEmpty()) {
                continue; // a primer that does not bind: an ordinary negative
            }
            if (lengths == null) {
                lengths = contigLengths.get();
            }
            Split best = null;
            // A circle is whole: a product across its origin is searched (AmpliconCaller), and none joins it to
            // another sequence.
            Map<String, Integer> circles = sample.hits().circles();
            for (Site f : forward) {
                for (Site r : reverse) {
                    if (circles.containsKey(f.sequenceId()) || circles.containsKey(r.sequenceId())) {
                        continue;
                    }
                    Split split = split(sample.getName(), assay, f, r, lengths, group.hasProbe());
                    if (split != null && (best == null || split.minimumSize() < best.minimumSize())) {
                        best = split;
                    }
                }
            }
            if (best != null && best.minimumSize() <= reach(options)) {
                splits.add(best);
            }
        }
        return splits;
    }

    private static Split split(String sample, String assay, Site forward, Site reverse,
                               Map<String, Integer> lengths, boolean probe) {
        Integer forwardLength = lengths.get(forward.sequenceId());
        Integer reverseLength = lengths.get(reverse.sequenceId());
        if (forwardLength == null || reverseLength == null) {
            return null;
        }
        boolean sameContig = forward.sequenceId().equals(reverse.sequenceId());
        if (sameContig) {
            // Only primers pointing off opposite ends, each beyond the other: divergent on the contig.
            if (forward.plus() == reverse.plus()) {
                return null;
            }
            Site right = forward.plus() ? forward : reverse; // extends towards the end
            Site left = forward.plus() ? reverse : forward;  // extends towards the start
            if (right.start() <= left.end()) {
                return null; // convergent: a product on the contig, or none for another reason
            }
        }
        // Summed as a long: two chromosomes of over a gigabase overflowed an int into a negative size. A product
        // holds each primer in full, so never less than the longer one: two 17-mers each cut after 7 bases made "at
        // least 15 bp". Not more either: the primer bases past a contig end may be on the other contig (contigs that
        // overlap, as a de Bruijn assembler's do), so adding them (0.15.4) could overstate it.
        long minimumSize = Math.max((long) forward.toSequenceEnd(forwardLength) + reverse.toSequenceEnd(reverseLength),
                Math.max(forward.oligoLength(), reverse.oligoLength()));
        if (minimumSize > Integer.MAX_VALUE) {
            return null; // longer than any product looked for
        }
        return new Split(sample, assay, forward, toEnd(forward, forwardLength), reverse, toEnd(reverse, reverseLength),
                (int) minimumSize, sameContig, probe);
    }

    /**
     * The longest product a split may hide: the maximum product length, or without one
     * ({@code -l 0}) the reach of the read extension, which looks for products longer than a
     * read no further. Without a limit, any two primers pointing off two contig ends, megabases
     * from them, were a split.
     */
    static int reach(AmpliconOptions options) {
        return options.maxAmpliconLength() > 0 ? options.maxAmpliconLength() : ReadExtensionCaller.DEFAULT_REACH;
    }

    /** Contig bases past the primer's 3' end, in the direction it extends (also in the FASTQ diagnostics). */
    static int toEnd(Site hit, int contigLength) {
        return hit.plus() ? contigLength - hit.end() : hit.start() - 1;
    }

}
