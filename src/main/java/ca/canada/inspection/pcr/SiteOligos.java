package ca.canada.inspection.pcr;

import ca.canada.inspection.finder.Site;
import ca.canada.inspection.finder.SiteFinder;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The oligos of a run as the site finder looks for them: each with what the rules need of a site before it can be
 * accepted, so that the finder proposes every such site and few others. The rules themselves stay where they are
 * ({@link TmGate}, the 3' rule): a proposed site is judged like any other.
 *
 * <p><b>The 3' rule.</b> With {@code --3p-penalty 0} and a window of {@link SiteFinder#ANCHOR} bases or more, a
 * primer's site is accepted only when the primer's last bases all pair: the primer is looked up by them
 * ({@link SiteFinder.Oligo#anchored}), and no accepted site is missed. A primer under a rule that tolerates 3'
 * mismatches is looked up by every short word it holds.</p>
 *
 * <p><b>Probes.</b> A probe counts only inside a product of its assay: on contigs it is aligned at every base
 * between the sites of its assay's primers that the rules accept ({@link #inner}), and nowhere else. On reads,
 * which can hold a probe without its primers, it is also looked up by its short words.</p>
 *
 * <p><b>The Tm.</b> A duplex is held by its stacked pairs, and a site is proposed by a score of them
 * ({@link ca.canada.inspection.finder.Site#score}). The lowest score of an accepted site is worked out from the oligo
 * itself: the shortest stretch of it that, alone on its perfect complement, melts within {@link #BELOW} of the Tm a
 * site needs, scores {@link SiteFinder#STACK} for each of its stacks; a site is proposed with {@link #SLACK} less.
 * Measured on 355,000 sites the rules accept, of 600 random oligos of 18 to 30 bases, changed every way (scattered
 * mismatches, a single stretch left whole, bubbles, a mismatch every few bases, an insertion or a deletion): none
 * scored more than 9 below its oligo's stretch. On random DNA, 2.8% of the places that hold an ordinary primer's last
 * bases are proposed, and 15% for a primer melting above 68 °C: those are the sites whose Tm is then computed.</p>
 */
public final class SiteOligos {

    /** How far below the Tm a site needs the shortest stretch counted may melt, °C: a site's unpaired ends add a little. */
    static final double BELOW = 2.5;
    /** How far below that stretch's score a proposed site may score. */
    static final int SLACK = 12;
    /** No shorter stretch is tried: none melts near an annealing temperature. */
    private static final int SHORTEST = 8;

    private SiteOligos() {
    }

    /**
     * The oligos of {@code primers}, every sequence of a degenerate one, in the panel's order. The oligos of an
     * assay are a group, and its probes are its inner oligos ({@link SiteFinder.Oligo#inner}): a probe counts only
     * inside a product of its assay's primers.
     */
    public static List<SiteFinder.Oligo> of(PrimerPanel primers, AmpliconOptions options) {
        TmGate gate = options.tmGate();
        boolean exactEnd = options.maxThreePrimePenalty() == 0 && options.threePrimeWindow() >= SiteFinder.ANCHOR;
        List<Map.Entry<String, String>> entries = new ArrayList<>(primers.sequences().entrySet());
        Map<String, Integer> groups = new HashMap<>();
        for (Map.Entry<String, String> entry : entries) {
            PrimerId parsed = PrimerId.parse(entry.getKey());
            if (parsed != null) {
                groups.putIfAbsent(parsed.assay(), groups.size());
            }
        }
        // The Tms of every stretch of every oligo: on every core, there can be thousands of sequences.
        return entries.parallelStream().map(entry -> {
            String id = entry.getKey();
            String sequence = entry.getValue().toUpperCase(Locale.ROOT).replace('U', 'T');
            boolean probe = PrimerId.isProbe(id);
            boolean anchored = exactEnd && !probe && sequence.length() >= SiteFinder.ANCHOR;
            PrimerId parsed = PrimerId.parse(id);
            return new SiteFinder.Oligo(id, sequence, anchored, minScore(sequence, gate, gate.minimumTm(id)),
                    parsed == null ? -1 : groups.get(parsed.assay()), probe);
        }).toList();
    }

    /**
     * How a run's probes are looked for ({@link SiteFinder.Inner}): between two sites of their assay's primers that
     * the rules accept, a product's length apart at most.
     *
     * <p>The test of a primer's site is the run's own ({@link BlastHitParser#parse}), on the line the site is
     * written as ({@link #line}), so that no product the run can report lacks its probe's sites. A site cut by a
     * sequence's end holds too: the run judges it with the sequence at hand. The reach is the longest product
     * ({@code -l}; 0 for any) and the two longest oligos more: a product's length counts from its primers' ends.</p>
     *
     * @param oligos     {@link #of}, for the same primers and options
     * @param everywhere whether the probes are also looked up along whole sequences: for reads
     */
    public static SiteFinder.Inner inner(List<SiteFinder.Oligo> oligos, PrimerPanel primers, AmpliconOptions options,
                                         boolean everywhere) {
        int longest = oligos.stream().mapToInt(oligo -> oligo.sequence().length()).max().orElse(0);
        int reach = options.maxAmpliconLength() > 0 ? options.maxAmpliconLength() + 2 * longest : 0;
        return new SiteFinder.Inner(site -> {
            SiteFinder.Oligo oligo = oligos.get(site.oligo());
            boolean cut = site.oligoFrom() > 1 || site.oligoTo() < oligo.sequence().length();
            return cut || BlastHitParser.parse(line("", oligo, site), primers, options).isPresent();
        }, reach, everywhere);
    }

    /** A site as a line of blastn's table: the sequence is the query, the oligo the subject. */
    public static String line(String sequence, SiteFinder.Oligo oligo, Site site) {
        String[] fields = new String[BlastField.values().length];
        fields[BlastField.QSEQID.ordinal()] = sequence;
        fields[BlastField.SSEQID.ordinal()] = oligo.id();
        fields[BlastField.POSITIVE.ordinal()] = String.valueOf(site.matches());
        fields[BlastField.MISMATCH.ordinal()] = String.valueOf(site.mismatches());
        fields[BlastField.GAPS.ordinal()] = String.valueOf(site.gaps());
        // BLAST's statistics have no meaning here: the score that proposed the site stands for BLAST's.
        fields[BlastField.EVALUE.ordinal()] = "0";
        fields[BlastField.BITSCORE.ordinal()] = String.valueOf(site.score());
        fields[BlastField.SLEN.ordinal()] = String.valueOf(oligo.sequence().length());
        fields[BlastField.LENGTH.ordinal()] = String.valueOf(site.templateAligned().length());
        fields[BlastField.QSTART.ordinal()] = String.valueOf(site.start());
        fields[BlastField.QEND.ordinal()] = String.valueOf(site.end());
        fields[BlastField.QSEQ.ordinal()] = site.templateAligned();
        // On the minus strand BLAST numbers the subject backwards: from the oligo's 3' end to its 5' end.
        fields[BlastField.SSTART.ordinal()] = String.valueOf(site.plus() ? site.oligoFrom() : site.oligoTo());
        fields[BlastField.SEND.ordinal()] = String.valueOf(site.plus() ? site.oligoTo() : site.oligoFrom());
        fields[BlastField.SSEQ.ordinal()] = site.oligoAligned();
        return String.join("\t", fields);
    }

    /**
     * The lowest score of a site of {@code oligo} that can melt at {@code minimumTm}; more than any site of the
     * oligo scores when no stretch of it melts that high, the whole of it included: none of its sites can be accepted.
     */
    static int minScore(String oligo, TmGate gate, double minimumTm) {
        int shortest = shortestStretch(oligo, gate, minimumTm - BELOW);
        return shortest > oligo.length() ? SiteFinder.STACK * oligo.length()
                : Math.max(1, SiteFinder.STACK * (shortest - 1) - SLACK);
    }

    /**
     * The length of the shortest stretch of {@code oligo} that melts at {@code tm} or above on its perfect
     * complement; one more than the oligo's length when none does.
     */
    static int shortestStretch(String oligo, TmGate gate, double tm) {
        int n = oligo.length();
        for (int length = Math.min(SHORTEST, n); length <= n; length++) {
            for (int start = 0; start + length <= n; start++) {
                String stretch = oligo.substring(start, start + length);
                if (gate.perfectTm(stretch) >= tm) {
                    return length;
                }
            }
        }
        return n + 1;
    }
}
