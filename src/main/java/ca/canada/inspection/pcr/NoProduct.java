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
 * @param siteTm    its Tm, °C; one that would round to {@code neededTm} without reaching it is cut to 0.1 °C below
 *                  it (49.98 is 49.9 when 50 is needed); for a site that fails the 3' rule too (since 3.1;
 *                  {@code NaN} up to 3.0), which can reach {@code neededTm}; {@code NaN} for none
 * @param neededTm  the Tm a site of the assay needs, °C ({@link TmGate#minimumTm(String)})
 */
public record NoProduct(String sample, String assay, String oligo, String reason, String site, double siteTm,
                        double neededTm) {

    /** How the reason of an assay whose product is reported under another assay of its reaction starts. */
    private static final String REPORTED_UNDER = "its product is reported under ";

    /**
     * Where a probe has no accepted site: in the mini-assembly's product without it, the one the sample mostly
     * holds; its accepted sites are in the minority product beside it.
     */
    private static final String IN_MINORITY_ONLY = " in the product the mini-assembly holds without it (ProbeDetected"
            + " no in the report; its accepted sites are in a minority product only)";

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
        return of(samples, primers, options, rows, readsReportedUnder, Map.of());
    }

    /**
     * As {@link #of(Map, PrimerPanel, AmpliconOptions, List, Map)}, with the assays whose product a FASTQ sample's
     * reads hold without its probe, reported under another assay of their reaction: by sample
     * ({@link Products#readRowsOncePerReaction(List, PrimerPanel, Map, Set)}). Their probe was looked for.
     *
     * <p>A minority product ({@link ReportRow#minority}) is no product of its assay here when the sample also
     * holds the assay's product without its probe, not as a minority: the assay keeps its row, with the probe's
     * reason for that product. An assay whose only products are minority products stays out.</p>
     */
    public static List<NoProduct> of(Map<String, Sample> samples, PrimerPanel primers, AmpliconOptions options,
                                     List<ReportRow> rows, Map<String, Map<String, String>> readsReportedUnder,
                                     Map<String, Set<String>> readsWithoutProbe) {
        Set<List<String>> made = new HashSet<>();
        Set<List<String>> onePrimer = new HashSet<>();
        // The assays whose designed product is in the report without its probe.
        Set<List<String>> withoutProbe = new HashSet<>();
        // Those of them the reads hold (whole, or extended): the mini-assembly has no site of the probe to name.
        Set<List<String>> heldByReads = new HashSet<>();
        // Their rows: the probe's best rejected site in the product is the one the row gives.
        Map<List<String>, ReportRow> rowsOfReads = new java.util.HashMap<>();
        rows.stream().filter(row -> !row.detected() && row.pairing() == ReportRow.Pairing.DESIGNED)
                .forEach(row -> {
                    List<String> key = List.of(row.sample(), row.assay());
                    withoutProbe.add(key);
                    if (!(row.source() instanceof ReportRow.Source.Assembly)) {
                        heldByReads.add(key);
                        rowsOfReads.merge(key, row, (one, other) -> one.probe() != null && one.probe().located()
                                ? one : other);
                    }
                });
        // And those whose product the reads hold without the probe, under another assay's row.
        readsWithoutProbe.forEach((sample, assays) -> assays.forEach(assay -> {
            withoutProbe.add(List.of(sample, assay));
            heldByReads.add(List.of(sample, assay));
        }));
        // Of those, the assays whose product without its probe is not a minority product: the product the sample
        // mostly holds, or as much as a call needs. (One the reads list under another assay's row counts as one.)
        Set<List<String>> mainlyWithoutProbe = new HashSet<>();
        rows.stream().filter(row -> !row.detected() && row.pairing() == ReportRow.Pairing.DESIGNED && !row.minority())
                .forEach(row -> mainlyWithoutProbe.add(List.of(row.sample(), row.assay())));
        readsWithoutProbe.forEach((sample, assays) -> assays.forEach(assay -> mainlyWithoutProbe.add(
                List.of(sample, assay))));
        // The assays whose probe's accepted sites are in a minority product that does not count here (below).
        Set<List<String>> probeInMinority = new HashSet<>();
        // A product without its probe is no product of its assay: the assay is listed here, with the probe's reason.
        // A minority product beside it does not take the assay out: it is neither a positive nor a negative, and
        // the product the sample mostly holds is the one without its probe (since 3.0 a minority's row, detected,
        // made the assay one with a product, and the probe's reason was lost: a quarter of the copies with the
        // probe's site, and no word on why the others are not detected). An assay whose only products are
        // minority products has no product without its probe to give a reason for, and stays out, as before:
        // a minority product without the probe beside one with it is no such product (it took the assay in,
        // the two versions each a minority).
        rows.stream().filter(ReportRow::detected).forEach(row -> {
            List<String> key = List.of(row.sample(), row.assay());
            if (row.minority() && mainlyWithoutProbe.contains(key)) {
                probeInMinority.add(key);
            } else {
                (row.pairing() == ReportRow.Pairing.DESIGNED ? made : onePrimer).add(key);
            }
        });
        TmGate gate = options.tmGate();
        List<NoProduct> found = new ArrayList<>();
        for (Sample sample : new TreeMap<>(samples).values()) {
            Map<String, List<Site>> accepted = sample.hits().byOligo();
            Map<String, NearMiss> misses = sample.hits().nearMisses();
            String where = sample.isFastq() ? " in the mini-assembly (the FASTQ diagnostics say what the reads show)" : "";
            Map<String, String> reportedUnder = Products.reportedUnder(sample, primers, options);
            // Each assay's own product on the contigs that its probe does not detect, whichever assay of its
            // reaction the report gives the product under.
            Map<String, List<ReportRow>> withoutProbeOnContigs = Products.undetected(sample, primers, options);
            Map<String, String> fromReads = readsReportedUnder.getOrDefault(sample.getName(), Map.of());
            Map<String, List<ReportRow>> flaggedOnContigs = Products.flagged(sample, primers, options);
            primers.assays().forEach((assay, group) -> {
                List<String> key = List.of(sample.getName(), assay);
                if (made.contains(key)) {
                    return;
                }
                String under = reportedUnder.get(assay);
                String underFromReads = fromReads.get(assay);
                if (under != null || underFromReads != null) {
                    // The assay it is reported under may itself be listed here: its product without the probe is
                    // the one the sample mostly holds, beside a minority product with it. Said, or this row read
                    // as "it made its product" beside that assay's row, for the same primers and probe.
                    String other = under != null ? under : underFromReads;
                    String too = made.contains(List.of(sample.getName(), other)) ? ""
                            : " (see " + other + " in this file for why it does not count)";
                    // Made, on the contigs, through a primer site the 3' rule alone refuses (since 3.1): the other
                    // assay's row counts, this one's own product would not.
                    String flaggedHere = under != null && flaggedOnContigs.containsKey(assay)
                            ? "; its own primer site there fails the 3' rule, kept by the flag line: a 3' mismatch,"
                            + " neither positive nor negative" : "";
                    found.add(new NoProduct(sample.getName(), assay, "", REPORTED_UNDER + other + too
                            + (under != null ? ": the two assays share a reaction (mix=) and make it at the"
                            + " same place" : ": the two assays share a reaction (mix=), and their"
                            + " primers of the same sequences make it in the reads at the same size") + flaggedHere,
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
                // The reads hold the assay's product, without its probe: its primers made it, whatever the
                // mini-assembly holds of them.
                boolean inReads = heldByReads.contains(key);
                for (List<String> role : roles) {
                    boolean probe = group.hasProbe() && role == group.probe();
                    // The probe's accepted sites in a minority product, the version of the product that keeps them,
                    // are not "elsewhere": it is given its reason for the product without it, as in a sample
                    // without that version (it read "its accepted sites lie elsewhere", without its best site).
                    boolean acceptedInMinorityOnly = probe && probeInMinority.contains(key);
                    // A primer whose only sites are flagged ones (since 3.1: the 3' rule alone refuses them), which
                    // pair into no product: named, with its best such site. Read as "has a site", it was left out
                    // and the assay's row said its sites did not face each other.
                    // Not when the report lists a product of the assay all the same (one its probe does not detect,
                    // or one of a primer alone): its sites gave that one.
                    boolean listed = withoutProbe.contains(key) || withoutProbeOnContigs.containsKey(assay)
                            || onePrimer.contains(key);
                    List<Site> ofRole = probe || inReads || listed ? List.of() : role.stream()
                            .flatMap(id -> accepted.getOrDefault(id, List.of()).stream()).toList();
                    if (!ofRole.isEmpty() && ofRole.stream().allMatch(site -> SiteRules.flagged(site, options))) {
                        everyOligoHasASite = false;
                        // Its own site, the one most like it, as for any oligo without an accepted site; the
                        // flagged ones said beside it. Without a rejected site to name, the best flagged one.
                        String flaggedClause = flaggedSites(ofRole, options);
                        if (role.stream().anyMatch(misses::containsKey)) {
                            NoProduct own = withoutSite(sample.getName(), assay, role, misses,
                                    sample.hits().nearestToAccepted(), primers, gate, options, where, "");
                            found.add(new NoProduct(own.sample(), own.assay(), own.oligo(), own.reason()
                                    + flaggedClause + alone, own.site(), own.siteTm(), own.neededTm()));
                        } else {
                            found.add(onlyFlagged(sample.getName(), assay, ofRole, gate, options, where, alone));
                        }
                        continue;
                    }
                    if (!acceptedInMinorityOnly && role.stream().anyMatch(id -> !accepted.getOrDefault(id, List.of())
                            .isEmpty()) || inReads && !probe) {
                        continue;
                    }
                    // A probe is looked for between its primers' sites: where no two of them face each other it was
                    // not looked for, and has no best site to speak of.
                    // Unless the report holds the product without its probe: it was looked for there, and has no
                    // site in it.
                    if (group.hasProbe() && role == group.probe() && !withoutProbe.contains(key)
                            && !withoutProbeOnContigs.containsKey(assay)
                            && role.stream().noneMatch(misses::containsKey)) {
                        probeNotLookedFor = true;
                        continue;
                    }
                    everyOligoHasASite = false;
                    if (inReads && (acceptedInMinorityOnly || role.stream().noneMatch(misses::containsKey))) {
                        // The product is one the reads hold, not the mini-assembly: what the mini-assembly
                        // holds of the probe is not what decides. (Where the mini-assembly holds the version with
                        // the probe, its best rejected site is a place beside that one, not in this product.)
                        found.add(inProductOfReads(sample.getName(), assay, rowsOfReads.get(key), role.getFirst(),
                                gate, alone));
                        continue;
                    }
                    // On the contigs, a probe whose accepted sites are in a minority product has a site in the
                    // mini-assembly: "no site reaches ... in the mini-assembly" was false. Its reason is for the
                    // product without it, and says where its accepted sites are.
                    found.add(withoutSite(sample.getName(), assay, role, misses, sample.hits().nearestToAccepted(),
                            primers, gate, options, acceptedInMinorityOnly ? IN_MINORITY_ONLY : where, alone));
                }
                if (everyOligoHasASite && group.hasProbe()
                        && (withoutProbe.contains(key) || withoutProbeOnContigs.containsKey(assay))) {
                    // The primers make a product and the probe has accepted sites, none of them in it.
                    String probe = group.probe().getFirst();
                    found.add(new NoProduct(sample.getName(), assay, probe, "the primers make a product"
                            + (inReads ? " in the reads" : where)
                            + ", but the probe has no accepted site in it: its accepted sites lie elsewhere" + alone,
                            "", Double.NaN, gate.minimumTm(probe)));
                } else if (everyOligoHasASite) {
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

    /**
     * Why the probe does not detect a product the reads hold (called from reads, or by extending them): it has no
     * accepted site in it. Its best rejected site there is the one the product's row gives ({@code held}; or
     * {@code null} for a product reported under another assay), named by the read or extended read of the row,
     * without a strand; none when the probe has no place in the product at all.
     */
    private static NoProduct inProductOfReads(String sample, String assay, ReportRow held, String firstProbe,
                                              TmGate gate, String alone) {
        ReportRow.Probe probe = held == null ? null : held.probe();
        String where = " in the product the reads hold (ProbeDetected no in the report)";
        if (probe == null || !probe.located()) {
            String id = probe == null ? firstProbe : probe.id();
            return new NoProduct(sample, assay, id, "no accepted site" + where + alone, "", Double.NaN,
                    gate.minimumTm(id));
        }
        double needed = gate.minimumTm(probe.id());
        List<String> differences = ReportRow.differences(probe.mismatches(), 0);
        String binding = differences.isEmpty() ? "" : " (" + String.join(", ", differences) + ")";
        String reason = probe.tm() < needed
                ? String.format(Locale.ROOT, "no site reaches %s °C%s; the best melts at %s °C%s",
                Numbers.plain(needed), where, Numbers.tenth(below(probe.tm(), needed)), binding)
                : "no site is accepted" + where + binding;
        return new NoProduct(sample, assay, probe.id(), reason + alone,
                held.contig() + ":" + probe.start() + "-" + probe.end(), below(probe.tm(), needed), needed);
    }

    /**
     * What a reason adds of a primer's sites that are all flagged ones ({@code sites}, since 3.1), beside its own best
     * site: {@code ; its only accepted sites fail the 3' rule, kept by the flag line 3 (--3p-flag-penalty) as 3'
     * mismatches, and give no product: the best melts at 53.1 °C (contig:1-18(+))}.
     */
    private static String flaggedSites(List<Site> sites, AmpliconOptions options) {
        Site best = sites.stream().max(java.util.Comparator.comparingDouble(Site::tm)).orElseThrow();
        return String.format(Locale.ROOT, "; its only accepted sites fail the 3' rule, kept by the flag line %d"
                + " (--3p-flag-penalty) as 3' mismatches, and give no product: the best melts at %s °C (%s)",
                options.threePrimeFlagPenalty(), Numbers.tenth(best.tm()), site(best));
    }

    /**
     * Why a primer whose only accepted sites are flagged ones ({@code sites}, since 3.1) gives no product: the 3' rule
     * alone refuses them, and they pair into none. Named with the best of them, the highest-melting.
     */
    private static NoProduct onlyFlagged(String sample, String assay, List<Site> sites, TmGate gate,
                                         AmpliconOptions options, String where, String alone) {
        Site best = sites.stream().max(java.util.Comparator.comparingDouble(Site::tm)).orElseThrow();
        String oligo = best.oligoId();
        double needed = gate.minimumTm(oligo);
        return new NoProduct(sample, assay, oligo, String.format(Locale.ROOT, "its only sites%s fail the 3' rule,"
                        + " kept by the flag line %d (--3p-flag-penalty) as 3' mismatches, and give no product; the"
                        + " best melts at %s °C with a 3' penalty of %d%s", where, options.threePrimeFlagPenalty(),
                Numbers.tenth(best.tm()), SiteRules.threePrimePenalty(best, options), binding(best)) + alone,
                site(best), best.tm(), needed);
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

    /**
     * How far below the Tm it needs a site that passes the 3' rule may melt and still be named beside the
     * oligo's best rejected site, as one nearer to being accepted, °C.
     */
    static final double NEAR_ACCEPTED = 5;

    private static NoProduct withoutSite(String sample, String assay, List<String> variants, Map<String, NearMiss> misses,
                                         Map<String, NearMiss> nearest, PrimerPanel primers, TmGate gate,
                                         AmpliconOptions options, String where, String alone) {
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
        // A probe is looked for between two sites of its primers that face each other, nowhere else: its reason
        // says so, and does not deny a site it may have elsewhere in the sequence.
        String noSite = PrimerId.isProbe(closest) ? "no site between its primers' sites" : "no site";
        if (perfect < minimum) {
            // The oligo named, and its own Tm on a perfect match: of several primers of a role, the one with the
            // best site is named, which need not be the one that melts highest.
            String named = best == null ? highest : closest;
            double own = gate.perfectTm(primers.sequence(named).toUpperCase(Locale.ROOT));
            return new NoProduct(sample, assay, named, String.format(Locale.ROOT,
                    noSite + " reaches %s °C%s, and its Tm on a perfect match is %s °C: it is unlikely to anneal"
                            + " at this temperature (lower the annealing temperature, --anneal-temp or the assay's"
                            + " ta=, or raise --tm-margin)%s", Numbers.plain(minimum), where, Numbers.tenth(below(own, minimum)),
                    alone),
                    best == null ? "" : site(best.site()), best == null ? Double.NaN : below(best.tm(), minimum), minimum);
        }
        if (best == null) {
            return new NoProduct(sample, assay, closest, "no site: none was found"
                    + (PrimerId.isProbe(closest) ? " between its primers' sites" : "") + where + alone, "", Double.NaN,
                    gate.minimumTm(closest));
        }
        Site hit = best.site();
        String binding = binding(hit);
        double needed = gate.minimumTm(closest);
        // The Tm of a site the 3' rule refuses is not worked out as the sites are judged (most such places are
        // short chance stretches): it is here, for the one site named, so that the reason says whether the 3' rule
        // alone refuses it (since 3.1).
        // A flagged site whose Tm fails has its Tm already. The column and the reason give the same figure: cut
        // below the Tm needed when it would round to it, as for any site.
        double tm = below(best.failsThreePrimeRule() && Double.isNaN(best.tm())
                ? gate.siteTm(hit, TmGate.placement(hit)) : best.tm(), needed);
        String reason = best.failsThreePrimeRule()
                ? "no site is accepted" + where + "; the best fails the 3' rule, with a 3' penalty of "
                + best.threePrimePenalty() + ", more than " + options.maxThreePrimePenalty() + " (--3p-penalty)"
                + flagLine(best.threePrimePenalty(), closest, hit, options) + binding + threePrimeAlone(tm, needed)
                : String.format(Locale.ROOT, noSite + " reaches %s °C%s; the best melts at %s °C%s",
                Numbers.plain(needed), where, Numbers.tenth(below(best.tm(), needed)), binding);
        // The best site is the one most like the oligo, its own site: said beside it, a site of another place that
        // comes nearer to being accepted (it passes the 3' rule, and melts within a few degrees of the Tm needed).
        NearMiss nearer = nearest.get(closest);
        String another = nearer != null && !nearer.samePlaceAs(best) && needed - nearer.tm() <= NEAR_ACCEPTED
                ? String.format(Locale.ROOT, "; another site comes nearer to being accepted: it melts at %s °C (%s)",
                Numbers.tenth(below(nearer.tm(), needed)), site(nearer.site())) : "";
        return new NoProduct(sample, assay, closest, reason + another + alone, site(hit), tm, needed);
    }

    /**
     * Why a site whose 3' penalty is {@code penalty} is not kept as a flagged one, when a flag line could keep sites
     * of {@code oligo} ({@code --3p-flag-penalty}, since 3.1): its penalty is above the line, or its assay declares
     * {@code 3p=strict}. Empty without a flag line.
     */
    private static String flagLine(int penalty, String oligo, Site hit, AmpliconOptions options) {
        if (!options.flagsAny()) {
            return "";
        }
        if (!options.flagsSitesOf(oligo)) {
            return PrimerId.isProbe(oligo) ? "" : ", and its assay declares 3p=strict";
        }
        if (hit.threePrimeUncovered() > 0) {
            // Its 3' bases past the end are not known to mismatch: not flagged, whatever its penalty.
            return ", not flagged: its 3' end runs past the end of the sequence";
        }
        return penalty > options.threePrimeFlagPenalty()
                ? " and the flag line " + options.threePrimeFlagPenalty() + " (--3p-flag-penalty)"
                // Within the line: its Tm fails too. Were it to reach the Tm, the product would be a 3' mismatch.
                : ", within the flag line " + options.threePrimeFlagPenalty() + " (--3p-flag-penalty): reaching the"
                + " Tm needed, it would give a 3' mismatch, not a product that counts";
    }

    /**
     * What the Tm of a site the 3' rule refuses says (since 3.1): {@code ; it melts at 59.0 °C, so the 3' rule alone
     * refuses it} when it reaches {@code needed}, {@code ; it melts at 48.2 °C} otherwise.
     */
    private static String threePrimeAlone(double tm, double needed) {
        if (!Double.isFinite(tm)) {
            return "";
        }
        return String.format(Locale.ROOT, "; it melts at %s °C", Numbers.tenth(below(tm, needed)))
                + (tm >= needed ? ", so the 3' rule alone refuses it" : "");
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
