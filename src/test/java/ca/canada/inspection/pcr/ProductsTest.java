package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Site;
import ca.canada.inspection.model.Sample;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static ca.canada.inspection.pcr.TestHits.minusHit;
import static ca.canada.inspection.pcr.TestHits.plusHit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProductsTest {

    /** With the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static final AmpliconOptions FLAGGING = AmpliconOptions.builder().threePrimeFlagPenalty(3).build();

    /** A degenerate forward primer expanded into twelve variants, each hitting the same site. */
    private static PrimerPanel degenerate() {
        Map<String, String> sequences = new LinkedHashMap<>();
        for (int i = 1; i <= 12; i++) {
            sequences.put("toxA-F_" + i, PRIMER_20);
        }
        sequences.put("toxA-R", PRIMER_20);
        return PrimerPanel.of(sequences);
    }

    @Test
    void aProductOfAFlaggedSiteIsListedButIsNoSignOfTheAssaysOwnProduct() {
        // Since 3.1: the forward primer's last base does not pair (an A/T mismatch on the terminal base, a 3'
        // penalty of 3), its site kept by the flag line. The product is listed, flagged, not counted; the steps
        // that ask whether the assay has its product (the reads, the split check) are told it has none.
        PrimerPanel primers = PrimerPanel.of(Map.of("toxA-F", PRIMER_20, "toxA-R", PRIMER_20));
        Sample sample = new Sample("S");
        sample.hits().add("toxA-F", plusHit("toxA-F", "c1", 101, PRIMER_20.substring(0, 19) + "A", PRIMER_20));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));
        AmpliconOptions options = FLAGGING;

        List<ReportRow> rows = Products.of(sample, primers, options);
        assertEquals(1, rows.size());
        ReportRow row = rows.getFirst();
        assertEquals(3, row.forward().flagged());
        assertEquals(0, row.reverse().flagged());
        assertEquals(3, row.threePrimePenalty());
        assertTrue(row.threePrime() && row.detected() && !row.counted());
        assertTrue(Products.designed(sample, primers, options).isEmpty());
        assertTrue(Products.sizes(sample, primers, options).isEmpty());
        assertTrue(Products.undetected(sample, primers, options).isEmpty());
        // A product of the mini-assembly the 3' rule alone refuses gets no read counts: the reads keep the rule.
        ReportRow mini = row.withSource(ReportRow.Source.MINI_ASSEMBLY);
        assertSame(mini, ReadLevelCaller.withReadSupport(List.of(mini),
                new ReadLevelCaller.ReadEvidence(Map.of(), Map.of(), Map.of())).getFirst());
    }

    @Test
    void aProductTheThreePrimeRuleAcceptsIsListedBeforeAFlaggedOneOfTheSameMolecule() {
        // Two forward primers make the same product: toxA-F_1 with one mismatch, flagged (its last base); toxA-F_2
        // with two mismatches outside the 3' window. A tube with both makes it through toxA-F_2: that row is kept,
        // and the assay is positive (the fewest mismatches made it a 3' mismatch).
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("toxA-F_1", PRIMER_20);
        sequences.put("toxA-F_2", PRIMER_20);
        sequences.put("toxA-R", PRIMER_20);
        PrimerPanel primers = PrimerPanel.of(sequences);
        Sample sample = new Sample("S");
        sample.hits().add("toxA-F_1", plusHit("toxA-F_1", "c1", 101, PRIMER_20.substring(0, 19) + "A", PRIMER_20));
        sample.hits().add("toxA-F_2", plusHit("toxA-F_2", "c1", 101, "ACGTACCTACGTAGGTACGT", PRIMER_20));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));

        List<ReportRow> rows = Products.of(sample, primers, FLAGGING);
        assertEquals(List.of("toxA-F_2"), rows.stream().map(ReportRow::forwardPrimer).toList());
        assertTrue(rows.getFirst().counted());
    }

    @Test
    void ofTwoAssaysOfAReactionMakingOneMoleculeTheOneTheThreePrimeRuleAcceptsIsListed() {
        // aaa-F's site is flagged, bbb-F's perfect, at one place, with the same reverse primer, in one reaction: the
        // molecule is listed under bbb, which makes it as the 3' rule accepts (it was listed under aaa, the first
        // by name, flagged, and bbb read "reported under aaa" beside a row that does not count).
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("aaa-F", PRIMER_20);
        sequences.put("aaa-R", PRIMER_20);
        sequences.put("bbb-F", PRIMER_20);
        sequences.put("bbb-R", PRIMER_20);
        PrimerPanel primers = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("aaa-F", "mix=m1", "bbb-F", "mix=m1")));
        Sample sample = new Sample("S");
        sample.hits().add("aaa-F", plusHit("aaa-F", "c1", 101, PRIMER_20.substring(0, 19) + "A", PRIMER_20));
        sample.hits().add("bbb-F", plusHit("bbb-F", "c1", 101));
        sample.hits().add("aaa-R", minusHit("aaa-R", "c1", 581));
        sample.hits().add("bbb-R", minusHit("bbb-R", "c1", 581));

        List<ReportRow> designed = Products.of(sample, primers, FLAGGING).stream()
                .filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED).toList();
        assertEquals(List.of("bbb"), designed.stream().map(ReportRow::assay).distinct().toList(),
                designed.toString());
        assertTrue(designed.stream().allMatch(ReportRow::counted));
        // aaa's own product is flagged, before the reaction's products are listed once: the read steps and the
        // diagnostics know it; no_product.tsv says it is reported under bbb, made through a flagged site.
        assertEquals(java.util.Set.of("aaa"), Products.flagged(sample, primers, FLAGGING).keySet());
        Map<String, Sample> samples = Map.of("S", sample);
        List<NoProduct> none = NoProduct.of(samples, primers, FLAGGING, Products.ofRun(samples,
                primers, FLAGGING, Map.of()));
        assertEquals(List.of("aaa"), none.stream().map(NoProduct::assay).toList());
        assertTrue(none.getFirst().reason().startsWith("its product is reported under bbb: the two assays share a"
                + " reaction (mix=) and make it at the same place; its own primer site there fails the 3' rule, kept"
                + " by the flag line: a 3' mismatch, neither positive nor negative"), none.getFirst().reason());
    }

    @Test
    void aProductOfSeveralVariantsIsOneRowWhateverOrderTheHitsCameIn() {
        // Twelve variants make the same product: one row, the same one every run.
        Sample sample = new Sample("S");
        for (int i = 12; i >= 1; i--) {
            sample.hits().add("toxA-F_" + i, plusHit("toxA-F_" + i, "c1", 101));
        }
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));

        List<String> forward = Products.of(sample, degenerate(), AmpliconOptions.defaults()).stream()
                .map(ReportRow::forwardPrimer).toList();

        assertEquals(List.of("toxA-F_1"), forward);
    }

    @Test
    void aFastqSamplesContigProductsAreOfItsMiniAssembly() {
        Sample reads = new Sample("R");
        reads.setFileType(Sample.FileType.FASTQ);
        Sample assembly = new Sample("A");
        for (Sample sample : List.of(reads, assembly)) {
            sample.hits().add("toxA-F_1", plusHit("toxA-F_1", "c1", 101));
            sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));
        }
        AmpliconOptions options = AmpliconOptions.defaults();

        assertEquals(List.of(ReportRow.Source.MINI_ASSEMBLY),
                Products.of(reads, degenerate(), options).stream().map(ReportRow::source).toList());
        assertEquals(List.of(ReportRow.Source.MINI_ASSEMBLY), Products.designed(reads, degenerate(), options)
                .values().stream().flatMap(List::stream).map(ReportRow::source).toList());
        assertEquals(List.of(ReportRow.Source.ASSEMBLY),
                Products.of(assembly, degenerate(), options).stream().map(ReportRow::source).toList());
        // The reads themselves, searched at read level: rows the read-level calls are made from.
        assertEquals(List.of(ReportRow.Source.ASSEMBLY), Products.of("R", reads.hits(), degenerate(), options).stream()
                .map(ReportRow::source).toList());
    }

    @Test
    void theRowOfAProductNamesTheVariantsThatBindBest() {
        // toxA-F_1 binds with a mismatch, toxA-F_2 perfectly: the row names toxA-F_2. A product
        // elsewhere on the contig keeps its own row.
        Sample sample = new Sample("S");
        String mismatched = "ACGTTCGTACGTACGTACGT"; // a mismatch at base 5, outside the 3' window
        sample.hits().add("toxA-F_1", plusHit("toxA-F_1", "c1", 101, mismatched, PRIMER_20));
        sample.hits().add("toxA-F_2", plusHit("toxA-F_2", "c1", 101));
        sample.hits().add("toxA-F_2", plusHit("toxA-F_2", "c1", 1101));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 1581));

        List<ReportRow> rows = Products.of(sample, degenerate(),
                AmpliconOptions.builder().maxLength(1000).build());

        assertEquals(List.of("toxA-F_2 0 500", "toxA-F_2 0 500"), rows.stream()
                .map(row -> row.forwardPrimer() + " " + row.forwardMismatches() + " " + row.size()).toList());
        assertEquals(List.of(101, 1101), rows.stream().map(ReportRow::start).toList());
    }

    @Test
    void aVariantWhose5PrimeBaseDoesNotPairDoesNotStandForThePerfectOne() {
        // blastn-short leaves a mismatch at a primer's first bases out of the alignment: toxA-F_1
        // aligns from its base 2 (base 1 unpaired), toxA-F_2 over all 20. Both have no mismatch in
        // the alignment and make one product; the row names the one that pairs over its length.
        Sample sample = new Sample("S");
        sample.hits().add("toxA-F_1", TestHits.truncatedPlusHit("toxA-F_1", "c1", 102, 2, 20, PRIMER_20));
        sample.hits().add("toxA-F_2", plusHit("toxA-F_2", "c1", 101));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));

        List<ReportRow> rows = Products.of(sample, degenerate(), AmpliconOptions.defaults());

        assertEquals(List.of("toxA-F_2 0 500"), rows.stream()
                .map(row -> row.forwardPrimer() + " " + row.forwardUnpaired() + " " + row.size()).toList());
    }

    @Test
    void aPrimerAloneOnBothStrandsMakesAProductOfItsAssay() {
        // An inverted repeat: toxA-F binds the plus strand at 101 and the minus strand at 581, facing.
        Sample sample = new Sample("S");
        sample.hits().add("toxA-F_1", plusHit("toxA-F_1", "c1", 101));
        sample.hits().add("toxA-F_1", minusHit("toxA-F_1", "c1", 581));

        List<ReportRow> rows = Products.of(sample, degenerate(), AmpliconOptions.defaults());

        // Found once, from its plus-strand site, not again with the two hits swapped.
        assertEquals(List.of("toxA toxA-F_1 toxA-F_1 500 + ONE_PRIMER"), rows.stream().map(row -> row.assay() + " "
                + row.forwardPrimer() + " " + row.reversePrimer() + " " + row.size() + " " + row.strand() + " "
                + row.pairing()).toList());
    }

    @Test
    void aReversePrimerAloneOnBothStrandsMakesAProductOfItsAssayToo() {
        Sample sample = new Sample("S");
        sample.hits().add("toxA-R", plusHit("toxA-R", "c1", 101));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));

        List<ReportRow> rows = Products.of(sample, degenerate(), AmpliconOptions.defaults());

        assertEquals(List.of("toxA toxA-R toxA-R 500 ONE_PRIMER"), rows.stream().map(row -> row.assay() + " "
                + row.forwardPrimer() + " " + row.reversePrimer() + " " + row.size() + " " + row.pairing()).toList());
    }

    @Test
    void aOnePrimerProductOfAnAssayWithAProbeIsDetectedOnlyWithTheProbeInsideIt() {
        // As for its designed product: in a qPCR tube, a product the probe does not bind gives no signal. It is
        // reported all the same (since 3.0), not detected.
        Map<String, String> sequences = Map.of("q-F", PRIMER_20, "q-R", PRIMER_20, "q-P", PRIMER_20);
        AmpliconOptions options = AmpliconOptions.defaults();
        java.util.function.IntFunction<List<String>> withProbeAt = at -> {
            Sample sample = new Sample("S");
            sample.hits().add("q-F", plusHit("q-F", "c1", 101));
            sample.hits().add("q-F", minusHit("q-F", "c1", 581));
            sample.hits().add("q-P", plusHit("q-P", "c1", at));
            return Products.of(sample, PrimerPanel.of(sequences), options).stream()
                    .map(row -> row.assay() + " " + row.size() + " " + row.pairing()
                            + (row.detected() ? "" : " not detected")).toList();
        };

        assertEquals(List.of("q 500 ONE_PRIMER"), withProbeAt.apply(301));
        assertEquals(List.of("q 500 ONE_PRIMER not detected"), withProbeAt.apply(2_001));
    }

    @Test
    void ofTwoEquallyBoundProbeSitesInAProductTheFirstFromItsStartIsShown() {
        // BLAST listed the site at 450 first: the row showed it, not the one at 301 before it.
        Map<String, String> sequences = Map.of("q-F", PRIMER_20, "q-R", PRIMER_20, "q-P", PRIMER_20);
        Sample sample = new Sample("S");
        sample.hits().add("q-F", plusHit("q-F", "c1", 101));
        sample.hits().add("q-R", minusHit("q-R", "c1", 581));
        sample.hits().add("q-P", plusHit("q-P", "c1", 450));
        sample.hits().add("q-P", plusHit("q-P", "c1", 301));

        List<ReportRow> rows = Products.of(sample, PrimerPanel.of(sequences), AmpliconOptions.defaults());

        assertEquals(List.of("101-600 probe 301-320"), rows.stream().map(row -> row.start() + "-" + row.end()
                + " probe " + row.probe().start() + "-" + row.probe().end()).toList());
    }

    @Test
    void onACircleAProbeSitePastTheOriginComesAfterTheSitesBeforeIt() {
        // A product 1,700-100 round the origin: a site at 1,750 is nearer its start than one at 20.
        ReportRow.Probe early = new ReportRow.Probe("q-P", 1_750, 1_769, 0);
        ReportRow.Probe late = new ReportRow.Probe("q-P", 20, 39, 0);
        ReportRow first = TestRows.of("S", "q", 1_700, 100, 201, "c1", "", "q-F", "q-R", 0, 0, 0, 0, '+', early, 0, 0);
        ReportRow second = TestRows.of("S", "q", 1_700, 100, 201, "c1", "", "q-F", "q-R", 0, 0, 0, 0, '+', late, 0, 0);

        assertTrue(ReportRow.PROBE_FIRST.compare(first, second) < 0);
        assertTrue(ReportRow.PROBE_FIRST.compare(second, first) > 0);
        assertEquals(0, ReportRow.PROBE_FIRST.compare(TestRows.row("S", "q", 1, 100, "c1", ""),
                TestRows.row("S", "q", 1, 100, "c1", "")), "rows without a probe tie");
    }

    @Test
    void twoForwardPrimersOfAssaysInOneReactionMakeAProductOfBoth() {
        // a-F on the plus strand, b-F on the minus strand facing it: a product of the two assays' mix.
        Sample sample = new Sample("S");
        sample.hits().add("a-F", plusHit("a-F", "c1", 101));
        sample.hits().add("b-F", minusHit("b-F", "c1", 581));
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        MixGroups mix = MixGroups.fromHeaders(Map.of("a-F", "mix=panel1", "b-F", "mix=panel1"));

        List<ReportRow> rows = Products.of(sample, PrimerPanel.of(sequences, ExpectedSizes.NONE, mix),
                AmpliconOptions.defaults());

        assertEquals(List.of("a+b a-F b-F 500 TWO_ASSAYS"), rows.stream().map(row -> row.assay() + " "
                + row.forwardPrimer() + " " + row.reversePrimer() + " " + row.size() + " " + row.pairing()).toList());
    }

    @Test
    void primersOfTwoAssaysPairOnlyWhenTheyShareAReaction() {
        Sample sample = new Sample("S");
        sample.hits().add("a-F", plusHit("a-F", "c1", 101));
        sample.hits().add("b-R", minusHit("b-R", "c1", 581));
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        AmpliconOptions options = AmpliconOptions.defaults();

        // Run on their own (no mix=): no product of a-F with b-R.
        assertEquals(List.of(), Products.of(sample, PrimerPanel.of(sequences), options));

        MixGroups mix = MixGroups.fromHeaders(Map.of("a-F", "mix=panel1", "b-R", "size=300 mix=panel1"));
        List<ReportRow> rows = Products.of(sample, PrimerPanel.of(sequences, ExpectedSizes.NONE, mix), options);
        assertEquals(List.of("a+b a-F b-R 500 TWO_ASSAYS"), rows.stream().map(row -> row.assay() + " "
                + row.forwardPrimer() + " " + row.reversePrimer() + " " + row.size() + " " + row.pairing()).toList());
    }

    /** Assays a and b, one reaction, the same primers: what an allele-discrimination duplex with two probes is. */
    private static PrimerPanel sharedPrimers() {
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        return PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
    }

    @Test
    void theRowKeptStandsForTheProductOfEachOtherAssayThatMakesIt() {
        // The report lists the one molecule under a; what the sample shows for b is decided from that row.
        Sample assembly = new Sample("S");
        Sample reads = new Sample("R");
        reads.setFileType(Sample.FileType.FASTQ);
        for (Sample sample : List.of(assembly, reads)) {
            for (String id : List.of("a-F", "b-F")) {
                sample.hits().add(id, plusHit(id, "c1", 101));
            }
            for (String id : List.of("a-R", "b-R")) {
                sample.hits().add(id, minusHit(id, "c1", 581));
            }
        }
        AmpliconOptions options = AmpliconOptions.defaults();

        Map<String, List<Products.Shared>> listed = Products.listedUnderAnother(assembly, sharedPrimers(), options);
        assertEquals(java.util.Set.of("b"), listed.keySet());
        // The row the report lists, under a; and b's own row of the molecule, which it does not list.
        assertEquals(Products.of(assembly, sharedPrimers(), options),
                listed.get("b").stream().map(Products.Shared::kept).toList());
        ReportRow own = listed.get("b").get(0).own();
        ReportRow kept = listed.get("b").get(0).kept();
        assertEquals(List.of("b", "b-F", "b-R", "a"), List.of(own.assay(), own.forwardPrimer(), own.reversePrimer(),
                kept.assay()));
        assertEquals(List.of(kept.contig(), kept.start(), kept.end(), kept.size()),
                List.of(own.contig(), own.start(), own.end(), own.size()));
        // Of a FASTQ sample's mini-assembly, as the rows of the report are: both rows.
        assertEquals(List.of(ReportRow.Source.MINI_ASSEMBLY, ReportRow.Source.MINI_ASSEMBLY),
                Products.listedUnderAnother(reads, sharedPrimers(), options).get("b").stream()
                        .flatMap(shared -> java.util.stream.Stream.of(shared.own(), shared.kept()))
                        .map(ReportRow::source).toList());
        // An assay alone in its reaction shares nothing.
        Sample alone = new Sample("T");
        alone.hits().add("a-F", plusHit("a-F", "c1", 101));
        alone.hits().add("a-R", minusHit("a-R", "c1", 581));
        assertEquals(Map.of(), Products.listedUnderAnother(alone, sharedPrimers(), options));
        // Nor do assays with the same primers that are not in one reaction: each has its row, as in two tubes.
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel apart = PrimerPanel.of(sequences, ExpectedSizes.NONE, MixGroups.fromHeaders(Map.of("a-F", "mix=one")));
        assertEquals(List.of("a", "b"), Products.of(assembly, apart, options).stream().map(ReportRow::assay).toList());
        assertEquals(Map.of(), Products.listedUnderAnother(assembly, apart, options));
    }

    @Test
    void aProductCalledFromReadsStandsOnceForEachAssayThatSharesIt() {
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel shared = sharedPrimers();
        java.util.function.BiFunction<String, String, ReportRow> found = (forward, reverse) -> new ReportRow("S",
                forward.substring(0, 1).equals(reverse.substring(0, 1)) ? forward.substring(0, 1) : "a+b",
                new ReportRow.Site(1, 100, 100, "read_" + forward + reverse, "", '+'),
                new ReportRow.Binding(forward, 0, 0, 0, 60.0, PRIMER_20),
                new ReportRow.Binding(reverse, 0, 0, 0, 60.0, PRIMER_20), null,
                new ReportRow.Source.Reads(5, 5, "100%"));
        ReportRow a = found.apply("a-F", "a-R");
        ReportRow aAgain = found.apply("a-F", "a-R");
        ReportRow b = found.apply("b-F", "b-R");
        ReportRow bAgain = found.apply("b-F", "b-R");
        Map<String, List<Products.Shared>> listed = new java.util.HashMap<>();

        assertEquals(List.of(a), Products.readRowsOncePerReaction(List.of(a, aAgain, b, bAgain), shared,
                new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        // The row kept, once, for the other assay, with the first of its own rows; not for its own assay's other row.
        assertEquals(java.util.Set.of("b"), listed.keySet());
        assertEquals(1, listed.get("b").size());
        assertTrue(listed.get("b").get(0).kept() == a && listed.get("b").get(0).own() == b);

        // A product that one primer of each makes alone: the same, under the first.
        ReportRow aAlone = found.apply("a-F", "a-F");
        ReportRow bAlone = found.apply("b-F", "b-F");
        assertEquals(ReportRow.Pairing.ONE_PRIMER, bAlone.pairing());
        listed.clear();
        assertEquals(List.of(aAlone), Products.readRowsOncePerReaction(List.of(aAlone, bAlone), shared,
                new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        assertTrue(listed.get("b").get(0).kept() == aAlone && listed.get("b").get(0).own() == bAlone
                && listed.size() == 1);

        // Products of the two assays' primers together are no assay's: none stands for another. Nor does an
        // assay's designed product for the same molecule under the name of one primer, or of two assays.
        ReportRow across = found.apply("a-F", "b-R");
        ReportRow acrossToo = found.apply("b-F", "a-R");
        assertEquals(ReportRow.Pairing.TWO_ASSAYS, across.pairing());
        listed.clear();
        assertEquals(1, Products.readRowsOncePerReaction(List.of(across, acrossToo), shared, new java.util.HashMap<>(),
                new java.util.HashSet<>(), listed).size());
        assertEquals(Map.of(), listed);
        listed.clear();
        assertEquals(List.of(a), Products.readRowsOncePerReaction(List.of(a, across), shared,
                new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        assertEquals(Map.of(), listed);
        // One primer of an assay makes, alone, the molecule that is another assay's designed product: listed as
        // that one's, and the row kept stands for the assay's own, of one primer (it read "No product" in the
        // reaction, and "One primer alone" run on its own). Not for the assay whose designed product it is.
        ReportRow aToo = found.apply("a-F", "a-F");
        listed.clear();
        assertEquals(List.of(a), Products.readRowsOncePerReaction(List.of(a, aToo, bAlone, found.apply("b-F", "b-F"),
                across), shared, new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        assertEquals(java.util.Set.of("b"), listed.keySet());
        assertTrue(listed.get("b").size() == 1 && listed.get("b").get(0).kept() == a
                && listed.get("b").get(0).own() == bAlone);

        // A product of one primer alone is listed once whatever the assays' probes, under the assay whose probe
        // detects it: the other's own row says what its own probe does. (Judged by the row kept, an assay whose
        // probe has no site in the product read "One primer alone", as detected.)
        ReportRow aSeen = aAlone.withProbe(new ReportRow.Probe("a-P", 30, 49, 0, 20, 61.0, true));
        ReportRow bSilent = bAlone.withProbe(ReportRow.Probe.notDetected("b-P"));
        listed.clear();
        assertEquals(List.of(aSeen), Products.readRowsOncePerReaction(List.of(aSeen, bSilent), shared,
                new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        assertTrue(listed.get("b").get(0).kept() == aSeen && listed.get("b").get(0).own() == bSilent
                && !listed.get("b").get(0).own().detected());
        // Whichever of the two is first by name.
        ReportRow aSilent = aAlone.withProbe(ReportRow.Probe.notDetected("a-P"));
        listed.clear();
        assertEquals(List.of(bAlone), Products.readRowsOncePerReaction(List.of(aSilent, bAlone), shared,
                new java.util.HashMap<>(), new java.util.HashSet<>(), listed));
        assertEquals(java.util.Set.of("a"), listed.keySet());
        assertTrue(listed.get("a").get(0).kept() == bAlone && listed.get("a").get(0).own() == aSilent);

        // Many products of one assay shared with another: each once, in a time that does not grow with the
        // square of their number (a scan of the rows kept, for each row, took minutes on a contig of repeats;
        // at this number it takes over a minute, and the set a second).
        int number = 200_000;
        List<ReportRow> many = new ArrayList<>();
        for (int at = 0; at < number; at++) {
            for (String assay : List.of("a", "b")) {
                many.add(new ReportRow("S", assay, new ReportRow.Site(1, 100, 100, "read_" + at, "", '+'),
                        new ReportRow.Binding(assay + "-F", 0, 0, 0, 60.0, PRIMER_20 + at),
                        new ReportRow.Binding(assay + "-R", 0, 0, 0, 60.0, PRIMER_20), null,
                        new ReportRow.Source.Reads(5, 5, "100%")));
            }
        }
        listed.clear();
        assertEquals(number, org.junit.jupiter.api.Assertions.assertTimeout(java.time.Duration.ofSeconds(30),
                () -> Products.readRowsOncePerReaction(many, shared, new java.util.HashMap<>(),
                        new java.util.HashSet<>(), listed)).size());
        assertEquals(number, listed.get("b").size());
    }

    @Test
    void anAssayWhoseProductIsReportedUnderAnotherStillMadeItsDesignedProduct() {
        // The report gives the one molecule under a; b made it too: the FASTQ steps and the split check, which
        // ask for an assay's designed product, must not look for b's again (they extended reads for it).
        Sample sample = new Sample("S");
        for (String id : List.of("a-F", "b-F")) {
            sample.hits().add(id, plusHit(id, "c1", 101));
        }
        for (String id : List.of("a-R", "b-R")) {
            sample.hits().add(id, minusHit(id, "c1", 581));
        }
        AmpliconOptions options = AmpliconOptions.defaults();

        assertEquals(List.of("a"), Products.of(sample, sharedPrimers(), options).stream().map(ReportRow::assay).toList());
        assertEquals(Map.of("b", "a"), Products.reportedUnder(sample, sharedPrimers(), options));
        assertEquals(java.util.Set.of("a", "b"), Products.designed(sample, sharedPrimers(), options).keySet());
        assertEquals(Map.of("a", java.util.Set.of(500), "b", java.util.Set.of(500)),
                Products.sizes(sample, sharedPrimers(), options));
    }

    @Test
    void aProductOneAssaysProbeDetectsIsNotHiddenByTheOtherAssaysThatDoesNot() {
        // a and b share their primers, their probe (one sequence under two IDs) and the reaction. Only b's probe
        // has an accepted site in the product: the product is reported once, detected, under b (it was reported
        // under a, by its name, as not detected, and b, the positive assay, had no row).
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "a-P", "b-F", "b-R", "b-P")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel duplex = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        AmpliconOptions options = AmpliconOptions.defaults();
        java.util.function.Function<List<String>, Sample> with = probes -> {
            Sample sample = new Sample("S");
            for (String id : List.of("a-F", "b-F")) {
                sample.hits().add(id, plusHit(id, "c1", 101));
            }
            for (String id : List.of("a-R", "b-R")) {
                sample.hits().add(id, minusHit(id, "c1", 581));
            }
            probes.forEach(id -> sample.hits().add(id, plusHit(id, "c1", 301)));
            return sample;
        };
        java.util.function.Function<Sample, List<String>> rows = sample -> Products.of(sample, duplex, options)
                .stream().map(row -> row.assay() + (row.detected() ? " yes" : " no")).toList();

        Sample onlyB = with.apply(List.of("b-P"));
        assertEquals(List.of("b yes"), rows.apply(onlyB));
        // a made no product of its own, under any name: it is listed with its probe's reason.
        assertEquals(Map.of(), Products.reportedUnder(onlyB, duplex, options));
        assertEquals(java.util.Set.of("b"), Products.designed(onlyB, duplex, options).keySet());
        assertEquals(java.util.Set.of("a"), Products.undetected(onlyB, duplex, options).keySet());
        assertEquals(List.of("a a-P no site: none was found between its primers' sites"), NoProduct.of(Map.of("S", onlyB), duplex, options,
                Products.ofRun(Map.of("S", onlyB), duplex, options, Map.of())).stream()
                .map(row -> row.assay() + " " + row.oligo() + " " + row.reason()).toList());

        // The other way round: under a, and b is not said to have made its product.
        Sample onlyA = with.apply(List.of("a-P"));
        assertEquals(List.of("a yes"), rows.apply(onlyA));
        assertEquals(Map.of(), Products.reportedUnder(onlyA, duplex, options));
        assertEquals(java.util.Set.of("b"), Products.undetected(onlyA, duplex, options).keySet());

        // Neither probe: the product once, not detected; each assay keeps its own for the steps that ask.
        Sample neither = with.apply(List.of());
        assertEquals(List.of("a no"), rows.apply(neither));
        assertEquals(Map.of(), Products.reportedUnder(neither, duplex, options));
        assertEquals(java.util.Set.of("a", "b"), Products.undetected(neither, duplex, options).keySet());

        // Both: as before, once under a, and b made it too.
        Sample both = with.apply(List.of("a-P", "b-P"));
        assertEquals(List.of("a yes"), rows.apply(both));
        assertEquals(Map.of("b", "a"), Products.reportedUnder(both, duplex, options));

        // Called from reads, on reads of their own: the reads that hold the product without an accepted site of the
        // probe are not those that hold it with one. Two versions of the product, each listed (the one without the
        // probe was merged into the other, and its reads were lost).
        ReportRow aNo = readRow("a", "read_1", 500).withProbe(ReportRow.Probe.notDetected("a-P"));
        ReportRow bYes = readRow("b", "read_7", 500);
        Map<String, String> mergedInto = new java.util.HashMap<>();
        assertEquals(List.of(aNo, bYes), Products.readRowsOncePerReaction(List.of(aNo, bYes), duplex, mergedInto));
        assertEquals(Map.of(), mergedInto);

        // Neither probe detects it: once, under a. b has no row and made no detected product: it is named apart,
        // as an assay whose probe was looked for in the product (it was told no two of its primer sites face
        // each other).
        ReportRow bNo = readRow("b", "read_7", 500).withProbe(ReportRow.Probe.notDetected("b-P"));
        java.util.Set<String> withoutProbe = new java.util.HashSet<>();
        assertEquals(List.of(aNo), Products.readRowsOncePerReaction(List.of(aNo, bNo), duplex, mergedInto,
                withoutProbe));
        assertEquals(Map.of(), mergedInto);
        assertEquals(java.util.Set.of("b"), withoutProbe);
        withoutProbe.clear();
        Products.readRowsOncePerReaction(List.of(aNo, bYes), duplex, mergedInto, withoutProbe);
        assertEquals(java.util.Set.of(), withoutProbe, "a has its own row of the product without the probe");
    }

    @Test
    void readRowsOfADegeneratePrimerAreOneProductWithThoseOfTheSequenceItWasFoundAs() {
        // a's primers are degenerate (R: A or G), b's are one of their sequences. In a read where a's primer is
        // found as that sequence, the molecule is the one b makes: reported once. (The two were compared as
        // written, never equal, and the molecule was reported twice.)
        String degenerate = "R" + PRIMER_20.substring(1);
        String asA = "A" + PRIMER_20.substring(1);
        String asG = "G" + PRIMER_20.substring(1);
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("a-F", degenerate);
        sequences.put("a-R", degenerate);
        sequences.put("b-F", asA);
        sequences.put("b-R", asA);
        PrimerPanel duplex = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        java.util.function.BiFunction<String, String, ReportRow> found = (assay, sequence) -> new ReportRow("S", assay,
                new ReportRow.Site(1, 100, 100, "read_" + assay + sequence.charAt(0), "", '+'),
                new ReportRow.Binding(assay + "-F", 0, 0, 0, 60.0, sequence),
                new ReportRow.Binding(assay + "-R", 0, 0, 0, 60.0, sequence), null,
                new ReportRow.Source.Reads(5, 5, "100%"));
        ReportRow a = found.apply("a", asA);
        ReportRow b = found.apply("b", asA);
        Map<String, String> mergedInto = new java.util.HashMap<>();
        assertEquals(List.of(a), Products.readRowsOncePerReaction(List.of(a, b), duplex, mergedInto));
        assertEquals(Map.of("b", "a"), mergedInto);

        // Found as its other sequence, a's product is another molecule than b's.
        ReportRow other = found.apply("a", asG);
        mergedInto.clear();
        assertEquals(List.of(other, b), Products.readRowsOncePerReaction(List.of(other, b), duplex, mergedInto));
        assertEquals(Map.of(), mergedInto);
    }

    @Test
    void assaysOfAReactionWithDifferentProbesEachKeepTheirRowOfTheMolecule() {
        // A duplex: a and b share their primers and the reaction, each with a probe of its own (two targets, or
        // two alleles). The molecule is one, but each probe detects it or not, and that is each assay's result:
        // a row each. (It was reported once, under the first assay whose probe detects it, and the other read
        // "no product" whatever its probe did.)
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "a-P", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        sequences.put("b-P", "TTTTGGGGCCCCAAAATTTT");
        PrimerPanel duplex = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        AmpliconOptions options = AmpliconOptions.defaults();
        java.util.function.Function<List<String>, Sample> with = probes -> {
            Sample sample = new Sample("S");
            for (String id : List.of("a-F", "b-F")) {
                sample.hits().add(id, plusHit(id, "c1", 101));
            }
            for (String id : List.of("a-R", "b-R")) {
                sample.hits().add(id, minusHit(id, "c1", 581));
            }
            probes.forEach(id -> sample.hits().add(id, plusHit(id, "c1", 301)));
            return sample;
        };
        java.util.function.Function<Sample, List<String>> rows = sample -> Products.of(sample, duplex, options)
                .stream().map(row -> row.assay() + (row.detected() ? " yes" : " no")).toList();

        Sample both = with.apply(List.of("a-P", "b-P"));
        assertEquals(List.of("a yes", "b yes"), rows.apply(both));
        assertEquals(Map.of(), Products.reportedUnder(both, duplex, options));
        assertEquals(List.of("a no", "b yes"), rows.apply(with.apply(List.of("b-P"))));
        assertEquals(List.of("a yes", "b no"), rows.apply(with.apply(List.of("a-P"))));
        assertEquals(List.of("a no", "b no"), rows.apply(with.apply(List.of())));
        // The assay whose probe does not detect it is listed with its probe's reason; the other is not listed.
        Sample onlyB = with.apply(List.of("b-P"));
        assertEquals(List.of("a a-P no site: none was found between its primers' sites"), NoProduct.of(
                Map.of("S", onlyB), duplex, options, Products.ofRun(Map.of("S", onlyB), duplex, options, Map.of()))
                .stream().map(row -> row.assay() + " " + row.oligo() + " " + row.reason()).toList());

        // Called from reads, on reads of their own: likewise a row each, and neither under the other.
        ReportRow aNo = readRow("a", "read_1", 500).withProbe(ReportRow.Probe.notDetected("a-P"));
        ReportRow bYes = readRow("b", "read_7", 500).withProbe(new ReportRow.Probe("b-P", 200, 219, 0, 20, 60.0));
        Map<String, String> mergedInto = new java.util.HashMap<>();
        assertEquals(List.of(aNo, bYes), Products.readRowsOncePerReaction(List.of(aNo, bYes), duplex, mergedInto));
        assertEquals(Map.of(), mergedInto);
        // An assay without a probe sharing the primers keeps its row too: it asks no probe of the molecule.
        Map<String, String> withPlain = new LinkedHashMap<>(sequences);
        withPlain.put("c-F", PRIMER_20);
        withPlain.put("c-R", PRIMER_20);
        PrimerPanel triplex = PrimerPanel.of(withPlain, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one", "c-F", "mix=one")));
        Sample three = with.apply(List.of("b-P"));
        three.hits().add("c-F", plusHit("c-F", "c1", 101));
        three.hits().add("c-R", minusHit("c-R", "c1", 581));
        assertEquals(List.of("a no", "b yes", "c yes"), Products.of(three, triplex, options).stream()
                .map(row -> row.assay() + (row.detected() ? " yes" : " no")).toList());
    }

    @Test
    void readRowsOfOneProductOfAReactionAreReportedOnce() {
        // Called on reads of their own, a's and b's read products lie on different reads: the same product at
        // one size in one reaction, reported once, under a. Another size of b is b's own.
        ReportRow a = readRow("a", "read_1", 500);
        ReportRow b = readRow("b", "read_7", 500);
        ReportRow bLonger = readRow("b", "read_9", 620);
        Map<String, String> mergedInto = new java.util.HashMap<>();

        assertEquals(List.of(a, bLonger),
                Products.readRowsOncePerReaction(List.of(a, b, bLonger), sharedPrimers(), mergedInto));
        assertEquals(Map.of(), mergedInto, "b has a row of its own");

        assertEquals(List.of(a), Products.readRowsOncePerReaction(List.of(b, a), sharedPrimers(), mergedInto));
        assertEquals(Map.of("b", "a"), mergedInto);
    }

    @Test
    void readRowsOfOneSizeMadeByOtherPrimersAreTwoProducts() {
        // A qPCR duplex: a and b share the reaction, not their primers, and both make 100 bp.
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("a-F", PRIMER_20);
        sequences.put("a-R", PRIMER_20);
        sequences.put("b-F", "TTTTGGGGCCCCAAAATTTT");
        sequences.put("b-R", "GGGGCCCCAAAATTTTGGGG");
        PrimerPanel duplex = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        ReportRow a = readRow("a", "read_1", 100);
        ReportRow b = readRow("b", "read_900", 100);
        Map<String, String> mergedInto = new java.util.HashMap<>();

        assertEquals(List.of(a, b), Products.readRowsOncePerReaction(List.of(a, b), duplex, mergedInto));
        assertEquals(Map.of(), mergedInto);
    }

    @Test
    void aReadProductWithItsProbeAndOneWithoutAreNeverOneRowInAReaction() {
        // a and b share their primers, their probe (one sequence under two IDs) and the reaction. The reads hold the
        // product in two versions, each on reads of its own: 3 with the probe's site, 9 without. Each version is
        // listed once, by its own reads; b's rows stand under a's of the same version. (On the reads, the version
        // without the probe was merged into the one with it, for any assay tagged mix=, and its 9 reads were
        // lost; the contigs, which differ, kept both.)
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "a-P", "b-F", "b-R", "b-P")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel duplex = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        java.util.function.BiFunction<String, Boolean, ReportRow> version = (assay, detected) -> {
            ReportRow row = readRow(assay, detected ? "read_1" : "read_2", 500);
            return detected
                    ? row.withProbe(new ReportRow.Probe(assay + "-P", 200, 223, 0, 24, 60.0))
                            .calledFrom(new ReportRow.Source.Reads(3, 12, "25%", true), "")
                    : row.withProbe(ReportRow.Probe.notDetected(assay + "-P"))
                            .calledFrom(new ReportRow.Source.Reads(9, 12, "75%"), "");
        };
        ReportRow aYes = version.apply("a", true);
        ReportRow aNo = version.apply("a", false);
        ReportRow bYes = version.apply("b", true);
        ReportRow bNo = version.apply("b", false);

        // One assay of the reaction: both its versions.
        Map<String, String> mergedInto = new java.util.HashMap<>();
        java.util.Set<String> withoutProbe = new java.util.HashSet<>();
        Map<String, List<Products.Shared>> listedUnder = new java.util.HashMap<>();
        assertEquals(List.of(aYes, aNo), Products.readRowsOncePerReaction(List.of(aYes, aNo), duplex, mergedInto,
                withoutProbe, listedUnder));
        assertEquals(Map.of(), mergedInto);
        assertEquals(java.util.Set.of(), withoutProbe);
        assertEquals(Map.of(), listedUnder);

        // Both assays: the two "yes" rows are one, and so are the two "no" rows, as before; b made both versions,
        // listed under a's rows, and its version without the probe has no row of its own.
        assertEquals(List.of(aYes, aNo), Products.readRowsOncePerReaction(List.of(aYes, aNo, bYes, bNo), duplex,
                mergedInto, withoutProbe, listedUnder));
        assertEquals(Map.of("b", "a"), mergedInto);
        assertEquals(java.util.Set.of("b"), withoutProbe);
        assertEquals(Map.of("b", List.of(new Products.Shared(bYes, aYes), new Products.Shared(bNo, aNo))),
                listedUnder);
    }

    private static ReportRow readRow(String assay, String read, int size) {
        return new ReportRow("S", assay, new ReportRow.Site(1, size, size, read, "", '+'),
                new ReportRow.Binding(assay + "-F", 0, 0, 0, 60.0), new ReportRow.Binding(assay + "-R", 0, 0, 0, 60.0),
                null, new ReportRow.Source.Reads(5, 5, "100%"));
    }

    @Test
    void aPrimerSharedByTwoAssaysOfOneReactionMakesEachMoleculeOnce() {
        // AMOS-like: abortus-F and meli-F are one primer, repeated under each assay's ID, at an inverted
        // repeat (101 on the plus strand, 900 on the minus); meli-R makes meli's designed 500 bp product.
        Sample sample = new Sample("S");
        for (String id : List.of("abortus-F", "meli-F")) {
            sample.hits().add(id, plusHit(id, "c1", 101));
            sample.hits().add(id, minusHit(id, "c1", 900));
        }
        sample.hits().add("meli-R", minusHit("meli-R", "c1", 581));
        Map<String, String> sequences = new LinkedHashMap<>();
        for (String id : List.of("abortus-F", "abortus-R", "meli-F", "meli-R")) {
            sequences.put(id, PRIMER_20);
        }
        java.util.function.Function<List<ReportRow>, List<String>> shown = rows -> rows.stream()
                .map(row -> row.assay() + " " + row.start() + "-" + row.end() + " " + row.pairing()).toList();
        AmpliconOptions options = AmpliconOptions.defaults();

        // One reaction: the 819 bp molecule once (one primer, the first assay by name), the 500 bp once
        // (meli's designed product, not again as abortus+meli).
        MixGroups amos = MixGroups.fromHeaders(Map.of("abortus-F", "mix=amos", "meli-F", "mix=amos"));
        assertEquals(List.of("abortus 101-919 ONE_PRIMER", "meli 101-600 DESIGNED"),
                shown.apply(Products.of(sample, PrimerPanel.of(sequences, ExpectedSizes.NONE, amos), options)));

        // Run apart, each assay is its own tube: each reports what its primers make.
        assertEquals(List.of("abortus 101-919 ONE_PRIMER", "meli 101-600 DESIGNED", "meli 101-919 ONE_PRIMER"),
                shown.apply(Products.of(sample, PrimerPanel.of(sequences), options)));
    }

    @Test
    void pairingNearbyHitsOnlyFindsEveryProductAllPairsFind() {
        // Since 0.15.3 a primer's hit is compared only with its partner's hits within the longest product of
        // it, not with every hit on the contig: the products must be the same, in the same order, those of
        // exactly the longest length included. Hits spread over two contigs, some 1,999 to 2,001 bp apart.
        java.util.Random random = new java.util.Random(11);
        Sample sample = new Sample("S");
        List<Site> forward = new java.util.ArrayList<>();
        List<Site> reverse = new java.util.ArrayList<>();
        for (int i = 0; i < 400; i++) {
            String contig = random.nextBoolean() ? "c1" : "c2";
            int at = 1 + random.nextInt(200_000);
            Site f = random.nextBoolean() ? plusHit("a-F", contig, at) : minusHit("a-F", contig, at);
            Site r = random.nextBoolean() ? minusHit("a-R", contig, at + 1_980 + random.nextInt(3))
                    : minusHit("a-R", contig, 1 + random.nextInt(200_000));
            forward.add(f);
            reverse.add(r);
        }
        forward.forEach(hit -> sample.hits().add("a-F", hit));
        reverse.forEach(hit -> sample.hits().add("a-R", hit));
        AmpliconOptions options = AmpliconOptions.builder().maxLength(2_000).build();
        List<String> everyPair = new java.util.ArrayList<>();
        for (Site f : forward) {
            for (Site r : reverse) {
                AmpliconCaller.call(f, r, options).ifPresent(product ->
                        everyPair.add(product.contig() + " " + product.start() + "-" + product.end()));
            }
        }

        List<String> found = Products.of(sample, PrimerPanel.of(Map.of("a-F", PRIMER_20, "a-R", PRIMER_20)), options)
                .stream().filter(row -> row.pairing() == ReportRow.Pairing.DESIGNED)
                .map(row -> row.site().contig() + " " + row.start() + "-" + row.end()).toList();

        assertEquals(everyPair, found);
        assertTrue(everyPair.stream().anyMatch(product -> {
            String[] ends = product.substring(3).split("-");
            return Integer.parseInt(ends[1]) - Integer.parseInt(ends[0]) + 1 == 2_000;
        }), "a product of exactly the longest length");
    }

    @Test
    void aSamplesProductsAreWorkedOutOnceUntilItsHitsChange() {
        Sample sample = new Sample("S");
        sample.hits().add("toxA-F_1", plusHit("toxA-F_1", "c1", 101));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 581));
        PrimerPanel primers = degenerate();
        AmpliconOptions options = AmpliconOptions.builder().maxLength(1000).build();

        List<ReportRow> first = Products.of(sample, primers, options);
        assertSame(first, Products.of(sample, primers, options));
        sample.hits().add("toxA-F_2", plusHit("toxA-F_2", "c1", 1101));
        sample.hits().add("toxA-R", minusHit("toxA-R", "c1", 1581));
        assertEquals(2, Products.of(sample, primers, options).size(), "a new product once the hits change");
    }

    @Test
    void productsOfDifferentSizesAtAContigStartKeepTheirOwnRows() {
        // Both hang off the contig start, so both locations are clamped to 1: sizes 203 and 207.
        Map<String, String> sequences = new LinkedHashMap<>();
        sequences.put("B-F_1", PRIMER_20);
        sequences.put("B-F_2", PRIMER_20 + "ACGT");
        sequences.put("B-R", PRIMER_20);
        Sample sample = new Sample("S");
        // Aligned from base 5 (of 20) and base 9 (of 24) on: 4 and 8 bases hang off the contig start.
        sample.hits().add("B-F_1", TestHits.truncatedPlusHit("B-F_1", "c1", 1, 5, 20, PRIMER_20));
        sample.hits().add("B-F_2", TestHits.truncatedPlusHit("B-F_2", "c1", 1, 9, 24, PRIMER_20 + "ACGT"));
        sample.hits().add("B-R", minusHit("B-R", "c1", 180));

        List<ReportRow> rows = Products.of(sample, PrimerPanel.of(sequences), AmpliconOptions.defaults());

        assertEquals(List.of(203, 207), rows.stream().map(ReportRow::size).sorted().toList(), rows.toString());
    }
}
