package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.AmpliconCaller.Amplicon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Consumer;

/**
 * The products of a sample: its accepted primer hits paired into amplicons ({@link AmpliconCaller}),
 * an assay with a probe in the primer file only where its probe binds within the amplicon. The same
 * rules for an assembly's contigs, a read-level search's reads and extended reads; the report writes
 * what this finds.
 */
public final class Products {

    private Products() {
    }

    /** The products of {@code sample}, in report order (by assay, then primer pair, then hit). */
    public static List<ReportRow> of(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        return found(sample, primers, options).rows();
    }

    /**
     * The products {@code hits} hold, the rows naming the sample {@code sampleName}: a sample's
     * contigs, or the reads a FASTQ-mode search looks at. Worked out once per name, primer panel
     * and options while the hits stay as they are (the report, the FASTQ steps and the
     * diagnostics all ask); the list cannot be changed.
     */
    public static List<ReportRow> of(String sampleName, Hits hits, PrimerPanel primers, AmpliconOptions options) {
        return found(sampleName, hits, primers, options).rows();
    }

    /**
     * The products of {@code sample}'s contigs: of its assembly, or for a FASTQ sample of the mini-assembly of its
     * reads, which the rows say ({@link ReportRow.Source#MINI_ASSEMBLY}).
     */
    private static Found found(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        return found(sample.getName(), sample.hits(), primers, options,
                sample.isFastq() ? ReportRow.Source.MINI_ASSEMBLY : ReportRow.Source.ASSEMBLY);
    }

    private static Found found(String sampleName, Hits hits, PrimerPanel primers, AmpliconOptions options) {
        return found(sampleName, hits, primers, options, ReportRow.Source.ASSEMBLY);
    }

    /** The products {@code hits} hold and the assays merged into another's, worked out once (see {@link #of}). */
    private static Found found(String sampleName, Hits hits, PrimerPanel primers, AmpliconOptions options,
                               ReportRow.Source contigs) {
        return hits.derived(new Key(sampleName, primers, options, contigs), () -> {
            List<ReportRow> rows = new ArrayList<>();
            Map<String, String> mergedInto = new HashMap<>();
            Map<String, List<ReportRow>> designed = new TreeMap<>();
            Map<String, List<ReportRow>> undetected = new TreeMap<>();
            Map<String, List<Shared>> listedUnder = new TreeMap<>();
            Map<String, List<ReportRow>> flagged = new TreeMap<>();
            // Probe requirement is decided per assay from the primer FILE, so standard PCR and qPCR
            // assays can be mixed in one run: an assay whose probe is defined but never hits stays
            // negative, while a probe-less assay is reported on its primer pair alone.
            find(contigs == ReportRow.Source.ASSEMBLY ? rows::add : row -> rows.add(row.withSource(contigs)),
                    sampleName, hits, options, primers, mergedInto, designed, undetected, listedUnder, flagged);
            if (contigs != ReportRow.Source.ASSEMBLY) {
                designed.replaceAll((assay, assayRows) ->
                        assayRows.stream().map(row -> row.withSource(contigs)).toList());
                undetected.replaceAll((assay, assayRows) ->
                        assayRows.stream().map(row -> row.withSource(contigs)).toList());
                flagged.replaceAll((assay, assayRows) ->
                        assayRows.stream().map(row -> row.withSource(contigs)).toList());
                listedUnder.replaceAll((assay, shared) -> shared.stream().map(one ->
                        new Shared(one.own().withSource(contigs), one.kept().withSource(contigs))).toList());
            }
            rows.stream().filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED && row.detected())
                    .forEach(row -> mergedInto.remove(row.assay()));
            Map<String, List<ReportRow>> designedCopy = new TreeMap<>();
            designed.forEach((assay, assayRows) -> designedCopy.put(assay, List.copyOf(assayRows)));
            Map<String, List<ReportRow>> undetectedCopy = new TreeMap<>();
            undetected.forEach((assay, assayRows) -> undetectedCopy.put(assay, List.copyOf(assayRows)));
            Map<String, List<Shared>> listedCopy = new TreeMap<>();
            listedUnder.forEach((assay, assayRows) -> listedCopy.put(assay, List.copyOf(assayRows)));
            Map<String, List<ReportRow>> flaggedCopy = new TreeMap<>();
            flagged.forEach((assay, assayRows) -> flaggedCopy.put(assay, List.copyOf(assayRows)));
            return new Found(List.copyOf(rows), Map.copyOf(mergedInto),
                    java.util.Collections.unmodifiableMap(designedCopy),
                    java.util.Collections.unmodifiableMap(undetectedCopy),
                    java.util.Collections.unmodifiableMap(listedCopy),
                    java.util.Collections.unmodifiableMap(flaggedCopy));
        });
    }

    /**
     * The assays of {@code sample} whose designed products (forward with reverse primer) are all reported under
     * another assay of their reaction ({@code mix=}, the two making them at the same place; see
     * {@link #oncePerReaction}): by assay, the assay reported. An assay with a designed row of its own is not one
     * of them; nor is one whose only merged row is of one primer alone.
     */
    public static Map<String, String> reportedUnder(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        return found(sample, primers, options).mergedInto();
    }

    /**
     * A product of an assay that the report lists under another assay of its reaction ({@code mix=}).
     *
     * @param own  the assay's own row of the product, which the report does not list: its primers, and what its
     *             own probe says of the product (a product of one primer alone is listed once whatever the
     *             assays' probes, so the row kept may be one whose probe detects it while this assay's does not)
     * @param kept the row the report lists for the molecule, under the other assay's name: made as this assay
     *             makes it, or the other assay's designed product, which one primer of this assay makes alone
     */
    public record Shared(ReportRow own, ReportRow kept) {
    }

    /**
     * The products of {@code sample} that the report lists under another assay of an assay's reaction
     * ({@code mix=}), by the assay that makes them too ({@link #oncePerReaction}). Its primers make that
     * molecule, at that place: what the sample shows for the assay is decided from these products with its own
     * (the report's grid; it showed "No product" for an assay whose product was listed under its neighbour).
     * An assay with no such product is absent.
     */
    public static Map<String, List<Shared>> listedUnderAnother(Sample sample, PrimerPanel primers,
                                                               AmpliconOptions options) {
        return found(sample, primers, options).listedUnder();
    }

    /**
     * A sample's products, the assays whose designed products are reported under another's, each assay's
     * designed products before that merge, and the rows kept for the products an assay shares with another.
     */
    private record Found(List<ReportRow> rows, Map<String, String> mergedInto,
                         Map<String, List<ReportRow>> designed, Map<String, List<ReportRow>> undetected,
                         Map<String, List<Shared>> listedUnder, Map<String, List<ReportRow>> flagged) {
    }

    /** What a sample's products depend on besides its hits; the panel by identity, one per run. */
    private record Key(String sampleName, PrimerPanel primers, AmpliconOptions options, ReportRow.Source contigs)
            implements Hits.Key<Found> {
    }

    /**
     * The sizes of the products {@code sample}'s assays make as designed (a forward with a reverse primer),
     * per assay; an assay without one is absent. A product of one primer alone, or of two assays, is no
     * sign of the assay's own product: the FASTQ steps and the split check ask about that one.
     */
    public static Map<String, Set<Integer>> sizes(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        Map<String, Set<Integer>> sizes = new TreeMap<>();
        designed(sample, primers, options).forEach((assay, rows) ->
                rows.forEach(row -> sizes.computeIfAbsent(assay, ignored -> new TreeSet<>()).add(row.size())));
        return sizes;
    }

    /**
     * The rows of the products {@code sample}'s assays make as designed, per assay, as {@link #sizes} counts
     * them: for what each primer site shows besides the size. An assay of a reaction ({@code mix=}) whose
     * product the report gives under another assay keeps its own row here: it made the product, which the
     * FASTQ steps and the split check must not look for again.
     */
    public static Map<String, List<ReportRow>> designed(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        return found(sample, primers, options).designed();
    }

    /** As {@link #designed(Sample, PrimerPanel, AmpliconOptions)}, for the reads or extended reads {@code hits}. */
    public static Map<String, List<ReportRow>> designed(String sampleName, Hits hits, PrimerPanel primers,
                                                        AmpliconOptions options) {
        return found(sampleName, hits, primers, options).designed();
    }

    /**
     * The designed products of {@code sample}'s assays that the 3' rule alone refuses and their probe detects (since
     * 3.1, a flagged primer site), per assay, before a reaction's products are listed once: an assay whose flagged
     * product is listed under another assay of its reaction ({@code mix=}) has it here too.
     */
    public static Map<String, List<ReportRow>> flagged(Sample sample, PrimerPanel primers, AmpliconOptions options) {
        return found(sample, primers, options).flagged();
    }

    /**
     * The designed products of {@code sample}'s assays that their probe does not detect, per assay: reported, but
     * not among {@link #designed}, which are the products that make an assay positive.
     */
    public static Map<String, List<ReportRow>> undetected(Sample sample, PrimerPanel primers,
                                                          AmpliconOptions options) {
        return found(sample, primers, options).undetected();
    }

    /** As {@link #undetected(Sample, PrimerPanel, AmpliconOptions)}, for the reads or extended reads {@code hits}. */
    public static Map<String, List<ReportRow>> undetected(String sampleName, Hits hits, PrimerPanel primers,
                                                          AmpliconOptions options) {
        return found(sampleName, hits, primers, options).undetected();
    }

    /**
     * The rows of a run's report, in its order: each sample's products, then its rows from
     * {@code extraRows} (the products FASTQ mode calls on reads rather than contigs), samples
     * in alphabetical order. What the report file, the HTML report and the gel show.
     */
    public static List<ReportRow> ofRun(Map<String, Sample> samples, PrimerPanel primers, AmpliconOptions options,
                                        Map<String, List<ReportRow>> extraRows) {
        List<ReportRow> rows = new ArrayList<>();
        for (Sample sample : new TreeMap<>(samples).values()) {
            rows.addAll(of(sample, primers, options));
            rows.addAll(extraRows.getOrDefault(sample.getName(), List.of()));
        }
        return List.copyOf(rows);
    }

    private static void find(Consumer<ReportRow> rows, String sampleName, Hits sample, AmpliconOptions options,
                             PrimerPanel primers, Map<String, String> mergedInto,
                             Map<String, List<ReportRow>> designed, Map<String, List<ReportRow>> undetected,
                             Map<String, List<Shared>> listedUnder, Map<String, List<ReportRow>> flagged) {
        Map<String, List<Site>> byOligo = sample.byOligo();
        if (byOligo.isEmpty()) {
            return;
        }

        // Fetched once: both accessors copy, and a FASTQ sample searched at read level
        // has one "contig" per read.
        Map<String, String> contigs = sample.descriptions();
        HitIndex hits = new HitIndex(byOligo, sample.circles(), sample.rejectedProbes());
        // The panel's assays (by name) and their oligos (in primer-file order, the variants of a
        // degenerate oligo as expanded): the report lists products in this order on every run,
        // whatever order the hits are held in.
        Set<String> assaysWithProbe = primers.assaysWithProbe();
        List<ReportRow> found = new ArrayList<>();
        for (Map.Entry<String, PrimerId.Assay> assayEntry : primers.assays().entrySet()) {
            String assayName = assayEntry.getKey();
            PrimerId.Assay group = assayEntry.getValue();
            boolean probeRequired = assaysWithProbe.contains(assayName);
            List<ReportRow> assayRows = new ArrayList<>();
            // The oligos with a hit only: a pair of 256-variant primers made 65,536 pairs a sample to look at.
            List<String> forward = group.forward().stream().filter(hits::has).toList();
            List<String> reverse = group.reverse().stream().filter(hits::has).toList();
            for (String forwardPrimer : forward) {
                for (String reversePrimer : reverse) {
                    pairs(assayRows::add, sampleName, contigs, hits, assayName, group,
                            forwardPrimer, reversePrimer, options, probeRequired, false);
                }
            }
            // One primer alone, on both strands where a sequence repeats inverted: a product of the tube
            // as well, reported under its assay (ReportRow#onePrimer marks it).
            for (List<String> role : List.of(forward, reverse)) {
                for (String plusStrand : role) {
                    for (String minusStrand : role) {
                        pairs(assayRows::add, sampleName, contigs, hits, assayName, group,
                                plusStrand, minusStrand, options, probeRequired, true);
                    }
                }
            }
            for (ReportRow row : bestPerProduct(assayRows)) {
                found.add(row);
                // A product without its probe is reported, but is not the assay's product: the assay is not
                // detected, and the steps that ask whether it has one (the read steps, the split check, the report
                // of the assays without a product) are told it has none.
                // A product the 3' rule alone refuses (a flagged site, since 3.1) is listed, but is no sign of the
                // assay's own product: the read steps look further for that one (a chance product kept it out of
                // read extension, as one of a lenient 3' rule did), and the split check asks of it.
                if (row.pairing() == ReportRow.Pairing.DESIGNED && row.threePrime() && row.detected()) {
                    flagged.computeIfAbsent(assayName, ignored -> new ArrayList<>()).add(row);
                }
                if (row.pairing() == ReportRow.Pairing.DESIGNED && !row.threePrime()) {
                    // Each assay's own, before a reaction's products are reported once: the steps that ask what
                    // the sample already shows for an assay ask of these.
                    (row.detected() ? designed : undetected).computeIfAbsent(assayName, ignored -> new ArrayList<>())
                            .add(row);
                }
            }
        }
        crossAssayProducts(found::add, sampleName, contigs, hits, options, primers);
        oncePerReaction(found, primers, mergedInto, listedUnder).forEach(rows);
    }

    /**
     * {@code rows} with each product of a multiplex reported once. Two assays of one reaction may repeat a
     * shared primer under each one's ID: the one molecule it makes was reported under each assay and again
     * as a product of the two. At one place (contig, start, end, size) in one reaction, the row kept is
     * the assay's designed product if one is, else a product of one primer, else of two assays; between
     * equals, the first assay by name. Rows of assays run on their own are all kept: each is its own tube.
     *
     * <p>Assays with different probes each keep their designed product's row (since 3.0): the molecule is one,
     * but each probe detects it or not, and that is each assay's result (a duplex with a probe for each target,
     * or for each allele, read "no product" for the second assay whatever its probe did). Reported once are the
     * designed products of assays without a probe, and of assays with the same probe.</p>
     */
    private static List<ReportRow> oncePerReaction(List<ReportRow> rows, PrimerPanel primers,
                                                   Map<String, String> mergedInto,
                                                   Map<String, List<Shared>> listedUnder) {
        MixGroups mix = primers.mixGroups();
        return oncePerReaction(rows, primers, mergedInto, listedUnder, row -> place(row, mix), false);
    }

    /**
     * The rows a FASTQ sample's reads add to its report ({@code rows}: called from reads, then by extending
     * them) with each product of a multiplex reported once, as {@link #oncePerReaction} does for contigs. Each
     * assay's read product is called on reads of its own, so the same molecule lies on different reads: it is
     * the one made in one reaction by primers of the same sequences at the same size. Two assays' products of
     * one size made by other primers are two products, both reported; so are the two versions of a product, one
     * with an accepted site of the probe and one without, which the reads each hold on reads of their own (the
     * version without the probe was merged into the other, in any reaction, and its row and counts were lost: the
     * contigs, which differ, kept both). The assays whose read products are all
     * reported under another assay are put in {@code mergedInto}, with that assay; one with a row of its own
     * is not.
     */
    public static List<ReportRow> readRowsOncePerReaction(List<ReportRow> rows, PrimerPanel primers,
                                                         Map<String, String> mergedInto) {
        return readRowsOncePerReaction(rows, primers, mergedInto, new java.util.HashSet<>());
    }

    /**
     * As {@link #readRowsOncePerReaction(List, PrimerPanel, Map)}; the assays whose product the reads hold
     * without its probe, and that have no row of their own for it (it is reported once, under another assay of
     * the reaction), are put in {@code withoutProbe}: their probe was looked for, and has no site in the product.
     */
    public static List<ReportRow> readRowsOncePerReaction(List<ReportRow> rows, PrimerPanel primers,
                                                         Map<String, String> mergedInto, Set<String> withoutProbe) {
        return readRowsOncePerReaction(rows, primers, mergedInto, withoutProbe, new HashMap<>());
    }

    /**
     * As {@link #readRowsOncePerReaction(List, PrimerPanel, Map, Set)}; the products an assay shares with another
     * of its reaction are put in {@code listedUnder}, by the assay that makes them too (see
     * {@link #listedUnderAnother}).
     */
    public static List<ReportRow> readRowsOncePerReaction(List<ReportRow> rows, PrimerPanel primers,
                                                         Map<String, String> mergedInto, Set<String> withoutProbe,
                                                         Map<String, List<Shared>> listedUnder) {
        MixGroups mix = primers.mixGroups();
        Map<String, String> merged = new HashMap<>();
        List<ReportRow> once = oncePerReaction(rows, primers, merged, listedUnder, row -> {
            PrimerId primer = PrimerId.parse(row.forwardPrimer());
            String reaction = primer == null ? null : mix.groupOf(primer.assay());
            return reaction == null ? null : List.of(reaction, row.size(), sequenceOf(primers, row.forward()),
                    sequenceOf(primers, row.reverse()));
        }, true);
        once.stream().filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED && row.detected())
                .forEach(row -> merged.remove(row.assay()));
        mergedInto.putAll(merged);
        Set<String> dropped = new java.util.HashSet<>();
        rows.stream().filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED && !row.detected())
                .forEach(row -> dropped.add(row.assay()));
        // A row of its own for that product: one without the probe (its row with the probe is another product).
        once.stream().filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED && !row.detected())
                .forEach(row -> dropped.remove(row.assay()));
        withoutProbe.addAll(dropped);
        return once;
    }

    /**
     * As {@link #oncePerReaction(List, PrimerPanel, Map, Map)}, a product's place given by {@code placeOf}; with
     * {@code byProbeVerdict}, a designed row whose probe detects its product and one whose probe does not are
     * never one (the reads: see {@link #readRowsOncePerReaction}).
     */
    private static List<ReportRow> oncePerReaction(List<ReportRow> rows, PrimerPanel primers,
                                                   Map<String, String> mergedInto,
                                                   Map<String, List<Shared>> listedUnder,
                                                   java.util.function.Function<ReportRow, List<Object>> placeOf,
                                                   boolean byProbeVerdict) {
        if (primers.mixGroups().isEmpty()) {
            return rows;
        }
        // The places an assay's designed product lies at: there the products of one primer, and of two assays, are
        // the same molecule under another name, and are not reported.
        Set<List<Object>> designedAt = new java.util.HashSet<>();
        for (ReportRow row : rows) {
            List<Object> place = placeOf.apply(row);
            if (place != null && row.pairing() == ReportRow.Pairing.DESIGNED) {
                designedAt.add(place);
            }
        }
        // Of the designed products at one place, one for each probe the assays ask (one for all those that ask
        // none): the one its probe detects before one its probe does not, one whose primer sites the 3' rule
        // accepts before one it alone refuses (since 3.1), then the first assay by name. Without a designed
        // product, a product of one primer before one of two assays, as before.
        java.util.Comparator<ReportRow> preference = java.util.Comparator.comparing(ReportRow::pairing)
                .thenComparing((ReportRow row) -> !row.detected()).thenComparing(ReportRow::threePrime)
                .thenComparing(ReportRow::assay);
        java.util.function.Function<ReportRow, List<Object>> keyOf = row -> {
            List<Object> place = placeOf.apply(row);
            if (place == null) {
                return null;
            }
            boolean designed = row.pairing() == ReportRow.Pairing.DESIGNED;
            if (!designed && designedAt.contains(place)) {
                return List.of(place, List.of(), false); // no row of its own kept: see below
            }
            // On reads, a designed product with its probe and one without are two: what the probe says of the row.
            return designed ? List.of(place, probesOf(primers, row.assay()), true, byProbeVerdict && row.detected())
                    : List.of(place, List.of(), false);
        };
        Map<List<Object>, ReportRow> kept = new HashMap<>();
        for (ReportRow row : rows) {
            List<Object> key = keyOf.apply(row);
            boolean hidden = key != null && row.pairing() != ReportRow.Pairing.DESIGNED
                    && designedAt.contains(placeOf.apply(row));
            if (key != null && !hidden) {
                kept.merge(key, row, (one, other) -> preference.compare(other, one) < 0 ? other : one);
            }
        }
        List<ReportRow> once = new ArrayList<>();
        // By assay, the rows kept that already stand for a product of it: one molecule once, when two rows of
        // the assay (two variants of a primer at one site) are dropped for the same one.
        Map<String, Set<ReportRow>> standsFor = new HashMap<>();
        // The designed product listed at each place: the first by the same preference, where assays of
        // different probes each keep theirs.
        Map<List<Object>, ReportRow> designedListedAt = new HashMap<>();
        for (ReportRow row : rows) {
            List<Object> key = keyOf.apply(row);
            if (key != null && row.pairing() == ReportRow.Pairing.DESIGNED && kept.get(key) == row) {
                designedListedAt.merge(placeOf.apply(row), row,
                        (one, other) -> preference.compare(other, one) < 0 ? other : one);
            }
        }
        for (ReportRow row : rows) {
            List<Object> key = keyOf.apply(row);
            ReportRow keptHere = key == null ? null : kept.get(key);
            if (key == null || keptHere == row) {
                once.add(row);
                continue;
            }
            if (keptHere == null && row.pairing() == ReportRow.Pairing.ONE_PRIMER) {
                // One of the assay's primers makes, alone, the molecule that is another assay's designed
                // product: listed as that one's. The assay's primer makes it too (it read "No product" in the
                // reaction, and "One primer alone" run on its own).
                // (No row of its own is kept only where a designed product lies: one is listed there.)
                ReportRow designedHere = designedListedAt.get(placeOf.apply(row));
                if (!designedHere.assay().equals(row.assay())
                        && standsFor.computeIfAbsent(row.assay(), ignored -> java.util.Collections.newSetFromMap(
                                new java.util.IdentityHashMap<>())).add(designedHere)) {
                    listedUnder.computeIfAbsent(row.assay(), ignored -> new ArrayList<>())
                            .add(new Shared(row, designedHere));
                }
            }
            // (A row the 3' rule accepts is kept before a flagged one: a flagged row merged into another is that
            // assay's product made through its flagged site, a 3' mismatch of its own, which its cell says.)
            if (keptHere != null && row.pairing() == ReportRow.Pairing.DESIGNED && row.detected()
                    && keptHere.detected() && !keptHere.assay().equals(row.assay())) {
                // The assay made its product, reported under the other's. Not one whose probe does not detect
                // it: that assay has no product of its own, under any name.
                mergedInto.putIfAbsent(row.assay(), keptHere.assay());
            }
            // The row kept stands for this one: the same molecule, made as this assay makes it (its pair, or one
            // of its primers alone), listed under another assay's name. This row is kept with it: a product of
            // one primer alone is listed once whatever the assays' probes, and what this assay's probe says of
            // it is this row's (judged by the row kept, an assay whose probe has no site in the product read
            // as detected). A product of two assays is no assay's, and stands for none.
            if (keptHere != null && keptHere.pairing() == row.pairing()
                    && row.pairing() != ReportRow.Pairing.TWO_ASSAYS && !keptHere.assay().equals(row.assay())
                    && standsFor.computeIfAbsent(row.assay(), ignored -> java.util.Collections.newSetFromMap(
                            new java.util.IdentityHashMap<>())).add(keptHere)) {
                listedUnder.computeIfAbsent(row.assay(), ignored -> new ArrayList<>()).add(new Shared(row, keptHere));
            }
        }
        return once;
    }

    /** The sequences of the probes an assay asks, sorted; empty for an assay without a probe, or not of the panel. */
    private static List<String> probesOf(PrimerPanel primers, String assay) {
        PrimerId.Assay group = primers.assays().get(assay);
        if (group == null || !group.hasProbe()) {
            return List.of();
        }
        return group.probe().stream().map(id -> primers.sequence(id).toUpperCase(java.util.Locale.ROOT)).sorted()
                .toList();
    }

    /**
     * The sequence of a product's primer: the one found on its site ({@link ReportRow.Binding#sequence}), so that
     * a degenerate primer of one assay and the same sequence written plainly in another are one primer; when the
     * row does not hold it, the primer as the panel writes it, or its ID for one the panel does not hold.
     */
    private static String sequenceOf(PrimerPanel primers, ReportRow.Binding binding) {
        if (!binding.sequence().isEmpty()) {
            return binding.sequence();
        }
        String sequence = primers.sequence(binding.primer());
        return sequence == null ? binding.primer() : sequence.toUpperCase(java.util.Locale.ROOT);
    }

    /** Where {@code row}'s product is in its reaction, or {@code null} for an assay run on its own. */
    private static List<Object> place(ReportRow row, MixGroups mix) {
        PrimerId primer = PrimerId.parse(row.forwardPrimer());
        String reaction = primer == null ? null : mix.groupOf(primer.assay());
        return reaction == null ? null : List.of(reaction, row.contig(), row.start(), row.end(), row.size());
    }

    /**
     * Products of the primers of two assays that share a reaction ({@code mix=} in the primer file),
     * reported under {@link MixGroups#crossAssayName}: any primer of one, either role, with any of the
     * other. Assays run on their own make none.
     */
    private static void crossAssayProducts(Consumer<ReportRow> rows, String sampleName, Map<String, String> contigs,
                                           HitIndex hits, AmpliconOptions options, PrimerPanel primers) {
        MixGroups mix = primers.mixGroups();
        Map<String, List<ReportRow>> byName = new java.util.LinkedHashMap<>();
        primers.assays().forEach((first, firstGroup) -> primers.assays().forEach((second, secondGroup) -> {
            if (!mix.shareAReaction(first, second)) {
                return;
            }
            String name = MixGroups.crossAssayName(first, second);
            List<ReportRow> named = byName.computeIfAbsent(name, ignored -> new ArrayList<>());
            for (String plusStrand : primersOf(firstGroup, hits)) {
                for (String minusStrand : primersOf(secondGroup, hits)) {
                    // No probe asked for: a product two assays make is in the tube whichever probe sees it.
                    pairs(named::add, sampleName, contigs, hits, name, firstGroup, plusStrand, minusStrand,
                            options, false, true);
                }
            }
        }));
        byName.values().forEach(named -> bestPerProduct(named).forEach(rows));
    }

    /** The primers of an assay, forward then reverse: not its probe, which primes nothing. */
    private static List<String> primersOf(PrimerId.Assay group, HitIndex hits) {
        List<String> primers = new ArrayList<>(group.forward());
        primers.addAll(group.reverse());
        primers.removeIf(primer -> !hits.has(primer));
        return primers;
    }

    /**
     * One row per product: of the rows that differ only by which primers or probe (variants
     * of a degenerate oligo, or several oligos of one role) made the same amplicon, one whose primer sites the
     * 3' rule accepts before one it alone refuses (since 3.1: a tube with both primers makes it through the one
     * it accepts), then the one that binds best ({@link ReportRow#BEST_BOUND}, then
     * {@link ReportRow#VARIANT_ORDER}), as a call from reads shows. Products keep the order they were found in.
     */
    private static List<ReportRow> bestPerProduct(List<ReportRow> rows) {
        Map<List<Object>, ReportRow> best = new java.util.LinkedHashMap<>();
        java.util.Comparator<ReportRow> order = java.util.Comparator.comparing(ReportRow::threePrime)
                .thenComparing(ReportRow.BEST_BOUND).thenComparing(ReportRow.VARIANT_ORDER)
                .thenComparing(ReportRow.PROBE_FIRST);
        for (ReportRow row : rows) {
            // The size too: the start is clamped to 1 at a contig start, where primers of different
            // lengths make products of different sizes at one location.
            best.merge(List.of(row.contig(), row.start(), row.end(), row.strand(), row.size()), row,
                    (kept, other) -> order.compare(other, kept) < 0 ? other : kept);
        }
        return List.copyOf(best.values());
    }

    /**
     * Accepted hits of one sample, by oligo and by the contig they sit on. Primers only
     * pair, and probes only count, on one contig, so looking hits up per contig keeps the
     * work proportional to the hits rather than to every forward/reverse combination in
     * the sample (millions of reads each carry a hit or two in a read-level search).
     */
    private static final class HitIndex {
        private final Map<String, List<Site>> byOligo;
        private final Map<String, Map<String, OnContig>> byOligoAndContig = new HashMap<>();
        private final Map<String, Integer> circles;

        /** The sites of each probe the rules rejected ({@link Hits#rejectedProbes}). */
        private final Map<String, List<Site>> rejectedProbes;

        HitIndex(Map<String, List<Site>> byOligo, Map<String, Integer> circles,
                 Map<String, List<Site>> rejectedProbes) {
            this.byOligo = byOligo;
            this.circles = circles;
            this.rejectedProbes = rejectedProbes;
        }

        /** The rejected sites of probe {@code oligoId} on {@code contig}. */
        List<Site> rejected(String oligoId, String contig) {
            return rejectedProbes.getOrDefault(oligoId, List.of()).stream()
                    .filter(site -> site.sequenceId().equals(contig)).toList();
        }

        /** The length of {@code contig} as a circle, or 0 for a linear sequence. */
        int circle(String contig) {
            return circles.getOrDefault(contig, 0);
        }

        List<Site> of(String oligoId) {
            return byOligo.getOrDefault(oligoId, List.of());
        }

        /** Whether {@code oligoId} has a hit at all: of a degenerate primer's variants, most have none. */
        boolean has(String oligoId) {
            return !of(oligoId).isEmpty();
        }

        /** Sites of {@code oligoId} on {@code contig}, in the order the search found them. */
        List<Site> on(String oligoId, String contig) {
            OnContig hits = onContig(oligoId, contig);
            return hits == null ? List.of() : hits.inOrder();
        }

        /**
         * Sites of {@code oligoId} on {@code contig} starting from {@code from} to {@code to}, in the order
         * the search found them: a primer pairs only with sites within a product's length of it, and on a
         * chromosome with tens of thousands of sites, comparing each with every other took seconds a sample.
         */
        List<Site> near(String oligoId, String contig, long from, long to) {
            OnContig hits = onContig(oligoId, contig);
            return hits == null ? List.of() : hits.between(from, to);
        }

        private OnContig onContig(String oligoId, String contig) {
            return byOligoAndContig.computeIfAbsent(oligoId, id -> {
                Map<String, List<Site>> byContig = new HashMap<>();
                for (Site hit : of(id)) {
                    byContig.computeIfAbsent(hit.sequenceId(), ignored -> new ArrayList<>()).add(hit);
                }
                Map<String, OnContig> indexed = new HashMap<>();
                byContig.forEach((name, list) -> indexed.put(name, new OnContig(list)));
                return indexed;
            }).get(contig);
        }
    }

    /** One oligo's sites on one contig: in the search's order, and by start for the sites near a place. */
    private static final class OnContig {
        private final List<Site> inOrder;
        /** Indices into {@link #inOrder}, by start. */
        private final int[] byStart;

        OnContig(List<Site> inOrder) {
            this.inOrder = List.copyOf(inOrder);
            this.byStart = java.util.stream.IntStream.range(0, inOrder.size()).boxed()
                    .sorted(java.util.Comparator.comparingInt(i -> inOrder.get(i).start()))
                    .mapToInt(Integer::intValue).toArray();
        }

        List<Site> inOrder() {
            return inOrder;
        }

        List<Site> between(long from, long to) {
            int low = 0;
            int high = byStart.length;
            while (low < high) { // the first hit starting at from or after
                int middle = (low + high) >>> 1;
                if (inOrder.get(byStart[middle]).start() < from) {
                    low = middle + 1;
                } else {
                    high = middle;
                }
            }
            List<Integer> found = new ArrayList<>();
            for (int i = low; i < byStart.length && inOrder.get(byStart[i]).start() <= to; i++) {
                found.add(byStart[i]);
            }
            found.sort(null); // back in the search's order: the report lists products in it
            List<Site> near = new ArrayList<>(found.size());
            found.forEach(index -> near.add(inOrder.get(index)));
            return near;
        }
    }

    /** How far beyond the longest product a partner's start may lie: its length, and bases beyond a contig's end. */
    private static final int PARTNER_SLACK = 1_000;

    private static void pairs(Consumer<ReportRow> rows, String sampleName, Map<String, String> contigs,
                                               HitIndex hits,
                                               String assayName, PrimerId.Assay group, String forwardPrimer,
                                               String reversePrimer, AmpliconOptions options, boolean probeRequired,
                                               boolean plusStrandFirst) {
        for (Site forwardHit : hits.of(forwardPrimer)) {
            // Two primers of one role, or of two assays: each product is found once, from the primer on
            // its plus strand, not again with the two swapped.
            if (plusStrandFirst && !forwardHit.plus()) {
                continue;
            }
            int longest = options.maxAmpliconLength();
            int circle = hits.circle(forwardHit.sequenceId());
            // On a circle, a partner may be at the other end, across the origin.
            List<Site> partners = longest > 0 && circle == 0
                    ? hits.near(reversePrimer, forwardHit.sequenceId(), (long) forwardHit.start() - longest - PARTNER_SLACK,
                    (long) forwardHit.start() + longest + PARTNER_SLACK)
                    : hits.on(reversePrimer, forwardHit.sequenceId());
            for (Site reverseHit : partners) {
                Amplicon amplicon = AmpliconCaller.call(forwardHit, reverseHit, options, circle).orElse(null);
                if (amplicon == null) {
                    continue;
                }
                ReportRow row = new ReportRow(sampleName, assayName,
                        new ReportRow.Site(amplicon.start(), amplicon.end(), amplicon.size(), amplicon.contig(),
                                contigs.getOrDefault(amplicon.contig(), ""), amplicon.forwardStrand()),
                        binding(forwardPrimer, forwardHit, options, hits), binding(reversePrimer, reverseHit, options, hits),
                        null, ReportRow.Source.ASSEMBLY);
                if (probeRequired) {
                    probeRows(rows, hits, group, amplicon, row);
                } else {
                    rows.accept(row);
                }
            }
        }
    }

    private static ReportRow.Binding binding(String primer, Site hit, AmpliconOptions options, HitIndex hits) {
        return new ReportRow.Binding(primer, hit.primerMismatches(), hit.threePrimeMismatches(options.threePrimeWindow()),
                hit.fivePrimeUnpairedBases(), hit.tm(), hit.oligo().toUpperCase(java.util.Locale.ROOT),
                SiteRules.flagged(hit, options) ? SiteRules.threePrimePenalty(hit, options) : 0);
    }

    /**
     * One row per accepted probe site within the amplicon: the product is detected. When the probe has none there,
     * one row all the same (since 3.0; before, none): the product is in the tube, not detected, and the row gives
     * the probe's best rejected site within it, the highest-melting, or no site when none was kept.
     */
    private static void probeRows(Consumer<ReportRow> rows, HitIndex hits, PrimerId.Assay group, Amplicon amplicon,
                                       ReportRow pair) {
        boolean detected = false;
        for (String probeId : group.probe()) {
            for (Site probeHit : hits.on(probeId, amplicon.contig())) {
                ReportRow.Probe probe = within(amplicon, probeId, probeHit, true);
                if (probe != null) {
                    rows.accept(pair.withProbe(probe));
                    detected = true;
                }
            }
        }
        if (detected) {
            return;
        }
        ReportRow.Probe best = null;
        for (String probeId : group.probe()) {
            for (Site rejected : hits.rejected(probeId, amplicon.contig())) {
                // Whole on the sequence: a place cut by the sequence's end (a read's, most often) has bases of the
                // probe past it, outside the product.
                if (rejected.oligoFrom() > 1 || rejected.oligoTo() < rejected.oligo().length()) {
                    continue;
                }
                ReportRow.Probe probe = within(amplicon, probeId, rejected, false);
                if (probe != null && (best == null || probe.tm() > best.tm())) {
                    best = probe;
                }
            }
        }
        rows.accept(pair.withProbe(best != null ? best : ReportRow.Probe.notDetected(group.probe().getFirst())));
    }

    /** The site {@code probeHit} of a probe as the report gives it, when it lies within the amplicon; else {@code null}. */
    private static ReportRow.Probe within(Amplicon amplicon, String probeId, Site probeHit, boolean detected) {
        int probeStart = Math.min(probeHit.start(), probeHit.end());
        int probeEnd = Math.max(probeHit.start(), probeHit.end());
        // The probe must anneal within the amplified product.
        if (!amplicon.contains(probeStart, probeEnd)) {
            return null;
        }
        // A probe across a circle's origin ends on the circle's start, as the product does, and one that
        // starts before the origin starts at the circle's end (it read -2).
        int circle = amplicon.circle();
        int shownStart = ca.canada.inspection.util.Circles.onCircle(probeStart, circle);
        int shownEnd = ca.canada.inspection.util.Circles.onCircle(probeEnd, circle);
        return new ReportRow.Probe(probeId, shownStart, shownEnd, probeHit.alignedMismatches(),
                probeEnd - probeStart + 1, probeHit.tm(), detected);
    }

}
