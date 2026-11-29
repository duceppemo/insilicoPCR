package ca.canada.inspection.model;

import java.util.Locale;

/**
 * An oligo on a sequence (a contig, a read): where it lies, and how its bases face the sequence's, column for
 * column. What the search finds, the rules judge and the reports describe (since 3.0, in place of a BLAST hit).
 *
 * <p>The oligo is aligned from end to end. Only where it hangs off the end of a linear sequence are some of its
 * bases not in the alignment ({@link #fivePrimeUncovered}, {@link #threePrimeUncovered}): they have no base to face,
 * and count as bases that do not pair.</p>
 *
 * <p>Made by {@link #of}, which counts the alignment's mismatches and indels: the counts are never given apart from
 * the columns they count.</p>
 *
 * @param sequenceId      the sequence, by its ID
 * @param oligoId         the oligo, by its ID in the primer file
 * @param oligo           the oligo's bases, 5' to 3', as the primer file gives them; of a degenerate oligo, the
 *                        sequence it is read as on this site: the one of those it stands for that was found here
 * @param plus            whether the oligo reads as the sequence does: it anneals to the other strand, and a primer
 *                        is extended towards higher positions
 * @param start           the first base of the sequence in the alignment, from 1
 * @param end             the last one; past the sequence's length for a site across the origin of a circle
 * @param oligoFrom       the first base of the oligo in the alignment, from 1 at its 5' end
 * @param oligoTo         the last one
 * @param templateAligned the sequence's bases in the alignment, as the sequence reads (upper case, U as T),
 *                        {@code -} where the oligo has a base the sequence lacks
 * @param oligoAligned    the oligo's bases in the same columns ({@code plus}), or their complement (the oligo's
 *                        reverse complement, read as the sequence does); {@code -} where the sequence has a base
 *                        the oligo lacks
 * @param mismatches      columns of two different bases
 * @param gaps            columns with a {@code -}
 * @param fivePrimeFree   how many of the mismatches and indels lie within a primer's first 5' bases, which a
 *                        primer's count of mismatches leaves out ({@link #withFivePrimeFree}); 0 until then
 * @param tm              the Tm of the oligo on this site, °C, as the Tm rule worked it out ({@link #withTm});
 *                        {@code NaN} until then, and for a site it was not worked out for
 */
public record Site(String sequenceId, String oligoId, String oligo, boolean plus, int start, int end, int oligoFrom,
                   int oligoTo, String templateAligned, String oligoAligned, int mismatches, int gaps,
                   int fivePrimeFree, double tm) {

    /**
     * The site of an alignment: its last positions and its counts are read from its columns.
     *
     * @param start     the first base of the sequence in the alignment, from 1
     * @param oligoFrom the first base of the oligo in the alignment, from 1 at its 5' end (on either strand: on the
     *                  minus strand it is in the alignment's last column)
     * @throws IllegalArgumentException when the two rows of the alignment are not of one length
     */
    public static Site of(String sequenceId, String oligoId, String oligo, boolean plus, int start, int oligoFrom,
                          String templateAligned, String oligoAligned) {
        String template = bases(templateAligned);
        String facing = bases(oligoAligned);
        if (template.length() != facing.length()) {
            throw new IllegalArgumentException("The alignment of " + oligoId + " on " + sequenceId
                    + " has rows of " + template.length() + " and " + facing.length() + " columns");
        }
        int mismatches = 0;
        int gaps = 0;
        int templateBases = 0;
        int oligoBases = 0;
        for (int i = 0; i < template.length(); i++) {
            char t = template.charAt(i);
            char o = facing.charAt(i);
            templateBases += t == '-' ? 0 : 1;
            oligoBases += o == '-' ? 0 : 1;
            if (t == '-' || o == '-') {
                gaps++;
            } else if (t != o) {
                mismatches++;
            }
        }
        return new Site(sequenceId, oligoId, oligo, plus, start, start + templateBases - 1, oligoFrom,
                oligoFrom + oligoBases - 1, template, facing, mismatches, gaps, 0, Double.NaN);
    }

    private static String bases(String aligned) {
        return aligned.toUpperCase(Locale.ROOT).replace('U', 'T');
    }

    /** The oligo's length. */
    public int oligoLength() {
        return oligo.length();
    }

    /** The oligo's bases in the alignment. */
    public int alignedOligoBases() {
        return oligoTo - oligoFrom + 1;
    }

    /** The oligo's base in the alignment's first column: its first on the plus strand, its last on the minus. */
    private int oligoAtStart() {
        return plus ? oligoFrom : oligoTo;
    }

    /**
     * Mismatches and indels of the alignment at the oligo's positions past its first {@code n} (from its
     * 5' end): those a primer's budget counts when {@code n} is {@code AmpliconOptions.FIVE_PRIME_FREE}.
     */
    public int alignedMismatchesPast(int n) {
        if (n <= 0) {
            return alignedMismatches();
        }
        int direction = plus ? 1 : -1;
        int position = oligoAtStart(); // the oligo position of the next oligo base in the alignment
        int past = 0;
        for (int i = 0; i < oligoAligned.length(); i++) {
            char t = templateAligned.charAt(i);
            char o = oligoAligned.charAt(i);
            boolean oligoBase = o != '-';
            // A gap in the oligo (a template base it lacks) sits between two oligo bases: it is counted at the one
            // on its 3' side, on either strand (the plus strand counted it at the 3' side, the minus at the 5').
            int at = oligoBase ? position : Math.max(position, position - direction);
            if (t != o && at > n) {
                past++;
            }
            if (oligoBase) {
                position += direction;
            }
        }
        return past;
    }

    /**
     * This primer's site with its mismatches and indels in its first {@code n} 5' bases
     * ({@code AmpliconOptions.FIVE_PRIME_FREE}) counted as 5' bases that do not pair, not as mismatches (5'-tailed
     * primers do not pair there on purpose).
     */
    public Site withFivePrimeFree(int n) {
        int free = alignedMismatches() - alignedMismatchesPast(n);
        return free == fivePrimeFree ? this : new Site(sequenceId, oligoId, oligo, plus, start, end, oligoFrom,
                oligoTo, templateAligned, oligoAligned, mismatches, gaps, free, tm);
    }

    /** This site with its Tm, °C ({@link #tm}). */
    public Site withTm(double tm) {
        return new Site(sequenceId, oligoId, oligo, plus, start, end, oligoFrom, oligoTo, templateAligned,
                oligoAligned, mismatches, gaps, fivePrimeFree, tm);
    }

    /**
     * Number of the oligo's bases that lie past the sequence's end on its 3' side: they face no base, and count as
     * mismatches at a primer's 3' end.
     */
    public int threePrimeUncovered() {
        return oligo.length() - oligoTo;
    }

    /** Number of the oligo's bases that lie past the sequence's end on its 5' side. */
    public int fivePrimeUncovered() {
        return oligoFrom - 1;
    }

    /** Mismatches and indels in the alignment: a probe's mismatches, as the report gives them. */
    public int alignedMismatches() {
        return mismatches + gaps;
    }

    /**
     * A primer's mismatches, as the report gives them: those in the alignment past its first
     * {@code AmpliconOptions.FIVE_PRIME_FREE} 5' bases ({@link #withFivePrimeFree}), and the 3' bases left out of
     * it, which lie beyond the sequence's end. The one place this count is written.
     */
    public int primerMismatches() {
        return alignedMismatchesPastFivePrimeFree() + threePrimeUncovered();
    }

    /**
     * The mismatches and indels of the alignment, less those within the primer's first 5' bases that
     * {@link #fivePrimeUnpairedBases} counts once {@link #withFivePrimeFree} applied: with it, each difference
     * counted once.
     */
    public int alignedMismatchesPastFivePrimeFree() {
        return alignedMismatches() - fivePrimeFree;
    }

    /**
     * Position on the sequence of the oligo's 5'-terminal base, bases beyond the sequence's end included: where a
     * product made with it starts (plus strand) or ends (minus strand). May lie beyond the sequence (before 1, or
     * past its end) when the oligo hangs off it.
     */
    public int fivePrimeTerminus() {
        return plus ? start - fivePrimeUncovered() : end + fivePrimeUncovered();
    }

    /**
     * Position on the sequence next to the mismatch or indel of the alignment nearest the oligo's 3' end, on that
     * side: from there to the end of the alignment, the oligo pairs without a break (plus strand: right of it;
     * minus strand: left of it). {@link Integer#MIN_VALUE} when the alignment has none.
     */
    public int pairsAgainAfterLastMismatch() {
        // Walked from the oligo's 3' end: right to left on the plus strand, left to right on the minus strand.
        int position = plus ? end + 1 : start - 1;
        for (int k = 0; k < templateAligned.length(); k++) {
            int i = plus ? templateAligned.length() - 1 - k : k;
            char t = templateAligned.charAt(i);
            char o = oligoAligned.charAt(i);
            if (t != '-') {
                position += plus ? -1 : 1;
            }
            if (t != o) {
                // A gap in the sequence lies between two of its bases: pairing resumes at the one on the 3' side,
                // the last walked. Otherwise at the base past this one.
                return t == '-' ? position : plus ? position + 1 : position - 1;
            }
        }
        return Integer.MIN_VALUE;
    }

    /** Position on the sequence of the oligo's leftmost base, bases beyond the sequence's end included. */
    public int fullStart() {
        return start - (plus ? fivePrimeUncovered() : threePrimeUncovered());
    }

    /** Position on the sequence of the oligo's rightmost base, bases beyond the sequence's end included. */
    public int fullEnd() {
        return end + (plus ? threePrimeUncovered() : fivePrimeUncovered());
    }

    /**
     * Bases from the oligo's 5' end to the end of the sequence it is extended towards, the oligo included: the
     * longest product the sequence (a read, a contig) could hold with it.
     *
     * @param sequenceLength the sequence's length
     */
    public int toSequenceEnd(int sequenceLength) {
        return plus ? sequenceLength - fivePrimeTerminus() + 1 : fivePrimeTerminus();
    }

    /**
     * Number of a primer's 5' bases that do not pair with the template: those beyond the sequence's end, and the
     * mismatches and indels within {@code AmpliconOptions.FIVE_PRIME_FREE} of the 5' end
     * ({@link #withFivePrimeFree}).
     */
    public int fivePrimeUnpairedBases() {
        return fivePrimeUncovered() + fivePrimeFree;
    }

    /**
     * Counts imperfections (mismatches, indel columns, and bases beyond the sequence's end) within the last
     * {@code window} bases of the oligo's 3' end.
     */
    public int threePrimeMismatches(int window) {
        return scanThreePrimeWindow(window, false);
    }

    /**
     * Weighted penalty of the imperfections within the last {@code window} bases
     * of the primer's 3' end. Events closer to the 3' terminus weigh more, an
     * event that breaks a G/C pair near the terminus weighs extra, and indels
     * weigh more than substitutions:
     *
     * <pre>
     * distance from 3' terminus:  0 -> 3   1-2 -> 2   3+ -> 1
     * primer base is G or C at distance 0-2: +1
     * insertion/deletion: as a mismatch at its place (a template base with no primer base: no G/C point), +1
     * </pre>
     *
     * <p>A perfect 3' window scores 0. A single mismatch on the terminal base of
     * an A/T-ending primer scores 3; on a G/C-ending primer it scores 4.</p>
     */
    public int threePrimePenalty(int window) {
        return scanThreePrimeWindow(window, true);
    }

    private int scanThreePrimeWindow(int window, boolean weighted) {
        if (window <= 0) {
            return 0;
        }
        int total = 0;

        // The oligo's 3' bases beyond the sequence's end face nothing: mismatches.
        int uncovered = Math.min(threePrimeUncovered(), window);
        for (int i = 0; i < uncovered; i++) {
            total += weighted ? substitutionPenalty(i, oligoBaseAtDistance(i)) : 1;
        }

        int length = oligo.length();
        int direction = plus ? 1 : -1;
        int oligoPosition = oligoAtStart();
        for (int i = 0; i < oligoAligned.length(); i++) {
            char oligoBase = oligoAligned.charAt(i);
            char templateBase = templateAligned.charAt(i);
            if (oligoBase == '-') {
                // A base of the sequence between two of the oligo's: attributed to the neighbouring oligo position
                // closest to the 3' end.
                int distance = direction > 0 ? length - oligoPosition : length - oligoPosition - 1;
                if (distance >= 0 && distance < window) {
                    total += weighted ? substitutionPenalty(distance, 'N') + 1 : 1;
                }
                continue;
            }
            int distance = length - oligoPosition;
            if (distance >= 0 && distance < window) {
                if (templateBase == '-') {
                    total += weighted ? substitutionPenalty(distance, oligoBase) + 1 : 1;
                } else if (templateBase != oligoBase) {
                    total += weighted ? substitutionPenalty(distance, oligoBase) : 1;
                }
            }
            oligoPosition += direction;
        }
        return total;
    }

    private static int substitutionPenalty(int distanceFromThreePrime, char primerBase) {
        int positional = distanceFromThreePrime == 0 ? 3 : distanceFromThreePrime <= 2 ? 2 : 1;
        boolean strongPair = primerBase == 'G' || primerBase == 'C';
        return positional + (strongPair && distanceFromThreePrime <= 2 ? 1 : 0);
    }

    private char oligoBaseAtDistance(int distanceFromThreePrime) {
        int index = oligo.length() - 1 - distanceFromThreePrime;
        return index >= 0 ? Character.toUpperCase(oligo.charAt(index)) : 'N';
    }
}
