package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;

/** Builders for the sites used across the amplicon tests. */
public final class TestHits {

    public static final String PRIMER_20 = "ACGTACGTACGTACGTACGT"; // 20-mer ending in T
    public static final String PRIMER_GC = "ACGTACGTACGTACGTACGC"; // 20-mer ending in C

    private TestHits() {
    }

    /** Perfect site of the whole primer on the plus strand: the primer occupies [start, start+19]. */
    public static Site plusHit(String primerId, String contig, int start) {
        return plusHit(primerId, contig, start, PRIMER_20, PRIMER_20);
    }

    /** Site of the whole primer on the plus strand, with its alignment: the sequence's row, then the primer's. */
    public static Site plusHit(String primerId, String contig, int start, String templateAligned,
                               String oligoAligned) {
        return Site.of(contig, primerId, oligoAligned.replace("-", ""), true, start, 1, templateAligned,
                oligoAligned);
    }

    /** Perfect site of the whole primer on the minus strand: the primer occupies [start, start+19]. */
    public static Site minusHit(String primerId, String contig, int start) {
        return minusHit(primerId, contig, start, PRIMER_20, PRIMER_20);
    }

    /**
     * Site of the whole primer on the minus strand, with its alignment as the sequence reads: the primer's row is
     * its reverse complement, and stands for the primer here.
     */
    public static Site minusHit(String primerId, String contig, int start, String templateAligned,
                                String oligoAligned) {
        return Site.of(contig, primerId, oligoAligned.replace("-", ""), false, start, 1, templateAligned,
                oligoAligned);
    }

    /**
     * Site on the plus strand of a primer whose bases [from, to] only are on the sequence: the others lie beyond
     * its ends.
     */
    public static Site truncatedPlusHit(String primerId, String contig, int start, int from, int to,
                                        String primer) {
        String aligned = primer.substring(from - 1, to);
        return Site.of(contig, primerId, primer, true, start, from, aligned, aligned);
    }
}
