package ca.canada.inspection.finder;

/**
 * A place of a sequence where an oligo may anneal, with its alignment: what {@link SiteFinder} proposes. Whether
 * the oligo anneals there is for the rules to say (the site's Tm, a primer's 3' end).
 *
 * @param oligo           the oligo, by its place in the finder's list
 * @param plus            whether the oligo reads as the sequence does (it anneals to the other strand, and is
 *                        extended towards higher positions)
 * @param start           the first base of the sequence under the oligo, from 1
 * @param end             the last one; past the sequence's length for a site across the origin of a circle
 * @param oligoFrom       the first base of the oligo in the alignment, from 1 at its 5' end: above 1 when the
 *                        oligo's 5' end lies beyond the end of a linear sequence
 * @param oligoTo         the last one: below the oligo's length when its 3' end lies beyond the sequence's end
 * @param templateAligned the bases of the sequence in the alignment, as the sequence reads, {@code -} where the
 *                        oligo has a base the sequence lacks
 * @param oligoAligned    the oligo's bases in the same columns ({@code plus}), or their complement (the oligo's
 *                        reverse complement, read as the sequence does), {@code -} where the sequence has a base
 *                        the oligo lacks
 * @param matches         columns of the same base
 * @param mismatches      columns of two different bases
 * @param gaps            columns with a {@code -}
 * @param score           what the alignment's best stretch holds ({@link SiteFinder#STACK} for each pair of
 *                        neighbouring columns that both match, the stacked pairs that hold a duplex, less 1 for
 *                        each column that does not match): what a site is proposed by
 */
public record Candidate(int oligo, boolean plus, long start, long end, int oligoFrom, int oligoTo,
                        String templateAligned, String oligoAligned, int matches, int mismatches, int gaps, int score) {
}
