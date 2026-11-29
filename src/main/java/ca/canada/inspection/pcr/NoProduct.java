package ca.canada.inspection.pcr;

import ca.canada.inspection.util.Numbers;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.NearMiss;
import ca.canada.inspection.model.Sample;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Why an assay made no product in a sample (since 2.0): one oligo without a site the rules accept, its best site and
 * the rule that site fails; or, every oligo with a site, that none pair into a product. The rules are the same for
 * every assay ({@link TmGate}, the 3' rule): an assay that fails them in silico is said to, with the reason, and the
 * user may then lower the annealing temperature or raise the margin.
 *
 * @param sample    the sample
 * @param assay     the assay
 * @param oligo     the oligo without an accepted site (of several primers of one role, the one that came closest), or
 *                  empty when every oligo has one
 * @param reason    why, in words
 * @param site      the oligo's best rejected site, {@code contig:start-end(strand)}; empty for none
 * @param siteTm    its Tm, °C; one that would round to {@code neededTm} or above is cut to 0.1 °C below it (49.98
 *                  is 49.9 when 50 is needed); {@code NaN} for none, or a site that fails the 3' rule
 * @param neededTm  the Tm a site of the assay needs, °C ({@link TmGate#minimumTm(String)})
 */
public record NoProduct(String sample, String assay, String oligo, String reason, String site, double siteTm,
                        double neededTm) {

    /** How the reason of an assay whose product is reported under another assay of its reaction starts. */
    private static final String REPORTED_UNDER = "its product is reported under ";

    /**
     * Whether the assay made its product, reported under another assay of its reaction ({@code mix=}): listed to
     * say where it is, not for a product missing.
     */
    public boolean reportedUnderAnother() {
        return reason.startsWith(REPORTED_UNDER);
    }

    /**
     * The assays of each sample without a product as designed in {@code rows}, with why: samples by name, assays in
     * the panel's order. A product of one of the assay's primers alone, or of two assays sharing a reaction, is not
     * the assay's, and is noted. An assay whose product is reported under another assay of its reaction
     * ({@code mix=}, both making it at the same place) is listed with that assay's name.
     */
    public static List<NoProduct> of(Map<String, Sample> samples, PrimerPanel primers, AmpliconOptions options,
                                     List<ReportRow> rows) {
        return of(samples, primers, options, rows, Map.of());
    }

    /**
     * As {@link #of(Map, PrimerPanel, AmpliconOptions, List)}, with the assays whose products a FASTQ sample's
     * reads add to the report under another assay of their reaction: by sample, assay to the assay reported
     * ({@link Products#readRowsOncePerReaction}).
     */
    public static List<NoProduct> of(Map<String, Sample> samples, PrimerPanel primers, AmpliconOptions options,
                                     List<ReportRow> rows, Map<String, Map<String, String>> readsReportedUnder) {
        Set<List<String>> made = new HashSet<>();
        Set<List<String>> onePrimer = new HashSet<>();
        // A product without its probe is no product of its assay: the assay is listed here, with the probe's reason.
        rows.stream().filter(ReportRow::detected)
                .forEach(row -> (row.pairing() == ReportRow.Pairing.DESIGNED ? made : onePrimer)
                        .add(List.of(row.sample(), row.assay())));
        TmGate gate = options.tmGate();
        List<NoProduct> found = new ArrayList<>();
        for (Sample sample : new TreeMap<>(samples).values()) {
            Map<String, List<Site>> accepted = sample.hits().byOligo();
            Map<String, NearMiss> misses = sample.hits().nearMisses();
            String where = sample.isFastq() ? " in the mini-assembly (the FASTQ diagnostics say what the reads show)" : "";
            Map<String, String> reportedUnder = Products.reportedUnder(sample, primers, options);
            Map<String, String> fromReads = readsReportedUnder.getOrDefault(sample.getName(), Map.of());
            primers.assays().forEach((assay, group) -> {
                List<String> key = List.of(sample.getName(), assay);
                if (made.contains(key)) {
                    return;
                }
                String under = reportedUnder.get(assay);
                String underFromReads = fromReads.get(assay);
                if (under != null || underFromReads != null) {
                    found.add(new NoProduct(sample.getName(), assay, "", REPORTED_UNDER
                            + (under != null ? under + ": the two assays share a reaction (mix=) and make it at the"
                            + " same place" : underFromReads + ": the two assays share a reaction (mix=), and their"
                            + " primers of the same sequences make it in the reads at the same size"),
                            "", Double.NaN, gate.minimumTm(group.forward().getFirst())));
                    return;
                }
                String alone = onePrimer.contains(key) ? "; the report has a product of one of its primers alone" : "";
                List<List<String>> roles = new ArrayList<>(List.of(group.forward(), group.reverse()));
                if (group.hasProbe()) {
                    roles.add(group.probe());
                }
                boolean everyOligoHasASite = true;
                boolean probeNotLookedFor = false;
                for (List<String> role : roles) {
                    if (role.stream().anyMatch(id -> !accepted.getOrDefault(id, List.of()).isEmpty())) {
                        continue;
                    }
                    // A probe is looked for between its primers' sites: where no two of them face each other it was
                    // not looked for, and has no best site to speak of.
                    if (group.hasProbe() && role == group.probe()
                            && role.stream().noneMatch(misses::containsKey)) {
                        probeNotLookedFor = true;
                        continue;
                    }
                    everyOligoHasASite = false;
                    found.add(withoutSite(sample.getName(), assay, role, misses, primers, gate, options, where, alone));
                }
                if (everyOligoHasASite) {
                    found.add(new NoProduct(sample.getName(), assay, "", (probeNotLookedFor ? "each primer has a site"
                            : "every oligo has a site") + where
                            + ", but no forward and reverse site face each other on one sequence" + lengths(options)
                            + (probeNotLookedFor ? " (the probe is looked for between two such sites)"
                            : group.hasProbe() ? " with a probe site between them" : "") + alone,
                            "", Double.NaN, gate.minimumTm(group.forward().getFirst())));
                }
            });
        }
        return found;
    }

    /** {@code  within 5000 bp (--max-length)}: the product sizes the run allows; empty for any. */
    private static String lengths(AmpliconOptions options) {
        int min = options.minAmpliconLength();
        int max = options.maxAmpliconLength();
        if (min > 0 && max > 0) {
            return " " + min + " to " + max + " bp apart (--min-length, --max-length)";
        }
        if (min > 0) {
            return " at least " + min + " bp apart (--min-length)";
        }
        return max > 0 ? " within " + max + " bp (--max-length)" : "";
    }

    private static NoProduct withoutSite(String sample, String assay, List<String> variants, Map<String, NearMiss> misses,
                                         PrimerPanel primers, TmGate gate, AmpliconOptions options, String where,
                                         String alone) {
        String closest = variants.getFirst();
        NearMiss best = null;
        for (String id : variants) {
            NearMiss miss = misses.get(id);
            if (miss != null && (best == null || miss.closerThan(best))) {
                best = miss;
                closest = id;
            }
        }
        // Of the role's oligos, the one that melts highest (a degenerate oligo by the highest of its sequences):
        // "below on a perfect match" only when all are.
        String highest = variants.getFirst();
        double perfect = Double.NEGATIVE_INFINITY;
        for (String id : variants) {
            double tm = gate.perfectTm(primers.sequence(id).toUpperCase(Locale.ROOT));
            if (tm > perfect) {
                perfect = tm;
                highest = id;
            }
        }
        double minimum = gate.minimumTm(highest);
        if (perfect < minimum) {
            return new NoProduct(sample, assay, best == null ? highest : closest, String.format(Locale.ROOT,
                    "no site reaches %s °C%s, and its Tm on a perfect match is %.1f °C: it is unlikely to anneal"
                            + " at this temperature (lower the annealing temperature, --anneal-temp or the assay's"
                            + " ta=, or raise --tm-margin)%s", Numbers.plain(minimum), where, below(perfect, minimum),
                    alone),
                    best == null ? "" : site(best.site()), best == null ? Double.NaN : below(best.tm(), minimum), minimum);
        }
        if (best == null) {
            return new NoProduct(sample, assay, closest, "no site: none was found" + where + alone, "", Double.NaN, gate.minimumTm(closest));
        }
        Site hit = best.site();
        String binding = binding(hit);
        double needed = gate.minimumTm(closest);
        String reason = best.failsThreePrimeRule()
                ? "no site is accepted" + where + "; the best fails the 3' rule, with a 3' penalty of "
                + best.threePrimePenalty() + ", more than " + options.maxThreePrimePenalty() + " (--3p-penalty)" + binding
                : String.format(Locale.ROOT, "no site reaches %s °C%s; the best melts at %.1f °C%s",
                Numbers.plain(needed), where, below(best.tm(), needed), binding);
        return new NoProduct(sample, assay, closest, reason + alone, site(hit), below(best.tm(), needed), needed);
    }

    /** {@code  (2 mismatches, 5 unpaired 5' bases)}: how the site differs from the oligo; empty for none. */
    private static String binding(Site hit) {
        // Each difference once: a mismatch kept aligned within the 5' end is one of its unpaired 5' bases.
        boolean probe = PrimerId.isProbe(hit.oligoId());
        List<String> parts = new ArrayList<>(ReportRow.differences(
                probe ? hit.alignedMismatches() : hit.alignedMismatchesPastFivePrimeFree(),
                probe ? 0 : hit.fivePrimeUnpairedBases()));
        int threePrimeOut = hit.threePrimeUncovered();
        if (threePrimeOut > 0) {
            parts.add(threePrimeOut + " 3' base" + (threePrimeOut == 1 ? "" : "s") + " not aligned");
        }
        return parts.isEmpty() ? "" : " (" + String.join(", ", parts) + ")";
    }

    /** {@code contig_7:101-122(+)}. */
    static String site(Site hit) {
        return hit.sequenceId() + ":" + hit.start() + "-" + hit.end() + "(" + (hit.plus() ? "+" : "-") + ")";
    }

    /**
     * The Tm of a site below {@code minimum}, as the report shows it (to 0.1 °C): rounded down when rounding to the
     * nearest would reach the minimum it failed (49.98 °C is 49.9 when 50 is needed, not 50.0).
     */
    static double below(double tm, double minimum) {
        if (!Double.isFinite(tm) || !(tm < minimum) || Math.round(tm * 10) / 10.0 < minimum) {
            return tm;
        }
        return Math.floor(tm * 10) / 10;
    }
}
