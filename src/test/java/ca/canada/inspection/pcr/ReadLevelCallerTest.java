package ca.canada.inspection.pcr;

import ca.canada.inspection.model.Hits;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadCall;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadLevelCallerTest {

    private static final AmpliconOptions DEFAULTS = AmpliconOptions.defaults();
    private static final PrimerPanel PRIMERS = PrimerPanel.of(Map.of(
            "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));

    private static Sample reads() {
        Sample reads = FastqDiagnosticsTest.readsSample();
        reads.hits().describe("read_1", "ERR1.5 5/1");
        reads.hits().describe("read_2", "ERR1.9 9/2");
        return reads;
    }

    @Test
    void readHoldingCompleteAmpliconWithProbeIsCalled() {
        Sample reads = reads();
        for (String read : List.of("read_1", "read_2")) {
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
        }

        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 101), PRIMERS, DEFAULTS);
        ReadCall call = evidence.products("assay").getFirst();

        assertEquals(2, call.supportingReads());
        assertEquals(Set.of(70), call.sizes());
        assertEquals("read_1", call.row().contig());
        assertEquals(Set.of("read_1", "read_2"), evidence.readsWithOligo().get("assay-F"));

        ReportRow row = ReadLevelCaller.reportRow(call);
        assertEquals(70, row.size());
        assertEquals(2, call.informativeReads());
        assertTrue(call.isReportable());
        assertTrue(row.contigDescription().startsWith(
                "FASTQ read-level call: complete amplicon in 2 of 2 informative read(s) (100%), not in the mini-assembly"),
                row.contigDescription());
        assertTrue(row.contigDescription().endsWith("representative read ERR1.5 5/1"));
        assertEquals("assay-P", row.probeId(), "probe columns are kept");
    }

    @Test
    void minorityOfInformativeReadsIsNotReportable() {
        // Two reads hold the amplicon; eight more carry the forward primer and are long
        // enough to have shown it, but do not: 2 of 10 informative reads (20%).
        Sample reads = reads();
        Map<String, Integer> lengths = new java.util.HashMap<>();
        for (int i = 1; i <= 10; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            if (i <= 2) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
                reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
            }
        }
        // A read carrying the forward primer too close to its end is not informative.
        lengths.put("read_11", 40);
        reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_11", 11));

        ReadEvidence evidence = TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS);
        ReadCall call = evidence.products("assay").getFirst();

        assertEquals(2, call.supportingReads());
        assertEquals(10, call.informativeReads());
        assertTrue(!call.isReportable());
        // Enough reads to list it, a minority of those that could hold it: the product is in the report,
        // labelled, and does not make its assay positive (it was not reported at all).
        assertTrue(call.isListed() && call.isMinority());
        ReportRow row = ReadLevelCaller.reportRows(FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS, evidence)
                .getFirst();
        assertTrue(row.minority() && row.detected() && !row.counted());
        assertEquals(new ReportRow.Source.Reads(2, 10, "20%", true), row.source());
        assertTrue(row.contigDescription().startsWith("FASTQ read-level call: complete amplicon in 2 of 10"
                + " informative read(s) (20%), a minority product (under 30% of the informative reads), not in the mini-assembly"),
                row.contigDescription());
        assertEquals(List.of("2", "10", "yes"), List.of(
                ca.canada.inspection.report.ReportColumn.READS_SUPPORTING.value(row),
                ca.canada.inspection.report.ReportColumn.READS_INFORMATIVE.value(row),
                ca.canada.inspection.report.ReportColumn.MINORITY.value(row)));

        // The same 20% support passes a lower --read-min-fraction.
        ReadCall lenient = TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS, 0.2).products("assay").getFirst();
        assertTrue(lenient.isReportable() && !lenient.isMinority());
        assertEquals("", ca.canada.inspection.report.ReportColumn.MINORITY.value(ReadLevelCaller.reportRow(lenient)));
        assertEquals("at least 2 reads or read pairs and 20% of informative reads", lenient.thresholdSummary());
        assertThrows(IllegalArgumentException.class,
                () -> TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS, 1.1));
    }

    @Test
    void matesOfOneUnmergedPairCountAsOneFragment() {
        // Both mates of one pair hold the whole amplicon: one molecule, so 1 supporting
        // fragment, below the 2-read minimum. As separate reads they would be called.
        Sample reads = reads();
        for (String read : List.of("read_1", "read_2")) {
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
        }
        Map<String, Integer> lengths = Map.of("read_1", 101, "read_2", 101);

        ReadCall paired = TestEvidence.evaluate(reads, lengths, Map.of("read_1", "read_1", "read_2", "read_1"),
                PRIMERS, DEFAULTS, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION).products("assay").getFirst();
        assertEquals(1, paired.supportingReads());
        assertEquals(1, paired.informativeReads());
        assertTrue(!paired.isReportable());

        ReadCall separate = TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS).products("assay").getFirst();
        assertEquals(2, separate.supportingReads());
        assertTrue(separate.isReportable());
    }

    @Test
    void singleSupportingReadIsNotReportable() {
        Sample reads = reads();
        reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_1", 11));
        reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_1", 61));
        reads.hits().add("assay-P", TestHits.plusHit("assay-P", "read_1", 35));

        ReadCall call = TestEvidence.evaluate(reads, Map.of("read_1", 101), PRIMERS, DEFAULTS).products("assay").getFirst();

        assertEquals(1.0, call.supportFraction());
        assertTrue(!call.isReportable(), "one read is not enough");
    }

    @Test
    void primersOnDifferentMatesAreNotPaired() {
        // Mates carry separate read IDs, so a forward hit on one mate and a reverse
        // hit on the other must not form an amplicon.
        Sample reads = reads();
        reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_1", 11));
        reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_2", 61));
        reads.hits().add("assay-P", TestHits.plusHit("assay-P", "read_1", 35));

        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 101), PRIMERS, DEFAULTS);

        assertTrue(evidence.calls().isEmpty());
    }

    @Test
    void readStartingInsideThePrimerIsNotACompleteAmplicon() {
        // The read begins at primer base 4: the 5'-truncation allowance would accept the
        // hit, but the read lacks the product's first 3 bases, so it must not be called.
        Sample reads = reads();
        reads.hits().add("assay-F", TestHits.truncatedPlusHit("assay-F", "read_1", 1, 4, 20, PRIMER_20));
        reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_1", 51));
        reads.hits().add("assay-P", TestHits.plusHit("assay-P", "read_1", 25));

        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101), PRIMERS, DEFAULTS);

        assertTrue(evidence.calls().isEmpty());
        assertEquals(null, evidence.readsWithOligo().get("assay-F"), "a clipped primer is not counted as carried");
    }

    @Test
    void ampliconWithoutRequiredProbeIsNotCalled() {
        Sample reads = reads();
        reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_1", 11));
        reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_1", 61));

        assertTrue(TestEvidence.evaluate(reads, Map.of("read_1", 101), PRIMERS, DEFAULTS).calls().isEmpty());
    }

    /** Reads read_1 to read_n, each holding the product, the first {@code withProbe} of them with the probe. */
    private static ReadEvidence productInReads(int n, int withProbe) {
        Sample reads = FastqDiagnosticsTest.readsSample();
        Map<String, Integer> lengths = new java.util.HashMap<>();
        for (int i = 1; i <= n; i++) {
            String read = "read_" + i;
            reads.hits().describe(read, "ERR1." + i);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            if (i <= withProbe) {
                reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
            }
            lengths.put(read, 101);
        }
        return TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS);
    }

    @Test
    void aProductOfTheMiniAssemblyTakesTheReadsCountsOfItsVersion() {
        // One of five reads holds the 70 bp product with an accepted site of its probe, four without. The
        // mini-assembly builds both versions, a contig each: a row detected and a row not. Each takes the reads'
        // counts of its version, and the one a fifth of the reads hold is a minority product (the sample was
        // detected, with nothing to say on how few reads).
        ReadEvidence evidence = productInReads(5, 1);
        assertEquals("4 of 5", evidence.withoutProbe().get("assay").getFirst().supportingReads() + " of "
                + evidence.withoutProbe().get("assay").getFirst().informativeReads());
        Sample assembled = new Sample("reads");
        assembled.setFileType(Sample.FileType.FASTQ);
        for (String contig : List.of("contig1", "contig2")) {
            assembled.hits().add("assay-F", TestHits.plusHit("assay-F", contig, 111));
            assembled.hits().add("assay-R", TestHits.minusHit("assay-R", contig, 161));
        }
        assembled.hits().add("assay-P", TestHits.plusHit("assay-P", "contig2", 135));
        List<ReportRow> rows = ReadLevelCaller.withReadSupport(Products.of(assembled, PRIMERS, DEFAULTS), evidence);
        assertEquals(List.of("no 4 of 5 80% false", "yes 1 of 5 20% true"), rows.stream()
                .map(row -> (row.detected() ? "yes " : "no ") + row.readSupport().supporting() + " of "
                        + row.readSupport().informative() + " " + row.readSupport().percent() + " " + row.minority())
                .toList());
        assertTrue(rows.stream().allMatch(row -> row.source() instanceof ReportRow.Source.Assembly contig
                && contig.mini()));
        assertEquals(List.of(false, false), rows.stream().map(ReportRow::counted).toList());
        assertEquals(List.of("4", "1"), rows.stream()
                .map(ca.canada.inspection.report.ReportColumn.READS_SUPPORTING::value).toList());
        assertEquals(List.of("", "yes"), rows.stream()
                .map(ca.canada.inspection.report.ReportColumn.MINORITY::value).toList());

        // A product no read holds whole (another size here) has no counts, and keeps its row as it is; so does a
        // product of an assembly given as input, which has no reads.
        Sample longer = new Sample("reads");
        longer.setFileType(Sample.FileType.FASTQ);
        longer.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        longer.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 961));
        List<ReportRow> unlabelled = Products.of(longer, PRIMERS, DEFAULTS);
        assertEquals(unlabelled, ReadLevelCaller.withReadSupport(unlabelled, evidence));
        assertEquals(null, unlabelled.getFirst().readSupport());
        Sample genome = new Sample("genome");
        genome.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        genome.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 161));
        List<ReportRow> ofGenome = Products.of(genome, PRIMERS, DEFAULTS);
        assertEquals(ofGenome, ReadLevelCaller.withReadSupport(ofGenome, evidence));
    }

    @Test
    void aProductEnoughReadsHoldWithoutItsProbeIsReportedAsNotDetected() {
        // Three reads hold the product, none with an accepted probe site: no call of the assay, as before; the
        // product is reported, not detected, on the support of the three.
        ReadEvidence evidence = productInReads(3, 0);
        assertTrue(evidence.calls().isEmpty());
        ReadCall product = evidence.undetected().get("assay").getFirst();
        assertEquals(3, product.supportingReads());
        assertEquals(3, product.informativeReads());
        assertTrue(product.isReportable());
        ReportRow row = ReadLevelCaller.reportRow(product);
        assertEquals(70, row.size());
        assertTrue(!row.detected() && "assay-P".equals(row.probeId()) && !row.probe().located());
        assertTrue(row.source() instanceof ReportRow.Source.Reads);
        assertEquals(List.of(row), ReadLevelCaller.reportRows(FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS,
                evidence));

        // One read alone is no product, with a probe or without.
        assertTrue(productInReads(1, 0).undetected().isEmpty());
        // An assay without a probe has no such product.
        assertTrue(TestEvidence.evaluate(FastqDiagnosticsTest.readsSample(), Map.of(), PCR_PRIMERS, DEFAULTS)
                .undetected().isEmpty());
    }

    @Test
    void aProductTheReadsWithItsProbeAreEnoughToCallIsDetected() {
        // Three of four reads hold it with the probe: the call is the assay's, on those three of four; the fourth
        // read (a sequencing error in the probe's site, say) makes no second product of it.
        ReadEvidence evidence = productInReads(4, 3);
        ReadCall call = evidence.products("assay").getFirst();
        assertTrue(call.isReportable() && call.row().detected());
        assertEquals("3 of 4", call.supportingReads() + " of " + call.informativeReads());
        assertTrue(evidence.undetected().isEmpty());
    }

    @Test
    void aProductTooFewReadsHoldWithItsProbeIsReportedAsNotDetectedOnTheReadsThatLackIt() {
        // One of five reads holds it with the probe: too few for a call of the assay (20%); the four that hold it
        // without the probe are enough for that product, which is reported as not detected, with a read that
        // lacks the probe, and on those four (it was counted on all five, the read with the probe among them).
        ReadEvidence evidence = productInReads(5, 1);
        ReadCall weak = evidence.products("assay").getFirst();
        assertTrue(!weak.isReportable());
        assertEquals("1 of 5", weak.supportingReads() + " of " + weak.informativeReads());
        ReadCall product = evidence.undetected().get("assay").getFirst();
        assertEquals("4 of 5", product.supportingReads() + " of " + product.informativeReads());
        assertTrue(!product.row().detected() && !product.row().contig().equals("read_1"));
        // The mini-assembly reports the product without its probe already: the reads add no row.
        Sample assembled = FastqDiagnosticsTest.readsSample();
        assembled.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        assembled.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 161));
        assertEquals(1, Products.undetected(assembled, PRIMERS, DEFAULTS).get("assay").size());
        assertTrue(ReadLevelCaller.reportRows(assembled, PRIMERS, DEFAULTS, evidence).isEmpty());
    }

    /**
     * Reads holding the 70 bp product: {@code withProbe} with an accepted site of the probe, then {@code without}
     * without one; then {@code neither}, which carry the forward primer and could have held the product.
     */
    private static ReadEvidence versions(int withProbe, int without, int neither, double minFraction) {
        Sample reads = FastqDiagnosticsTest.readsSample();
        Map<String, Integer> lengths = new java.util.HashMap<>();
        for (int i = 1; i <= withProbe + without + neither; i++) {
            String read = "read_" + i;
            reads.hits().describe(read, "ERR1." + i);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            if (i <= withProbe + without) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            }
            if (i <= withProbe) {
                reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
            }
            lengths.put(read, 101);
        }
        return TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS, minFraction);
    }

    /** A FASTQ sample whose mini-assembly holds the 70 bp product on each of {@code contigs}. */
    private static Sample assembled(List<String> contigs, List<String> withProbe) {
        Sample assembled = new Sample("reads");
        assembled.setFileType(Sample.FileType.FASTQ);
        for (String contig : contigs) {
            assembled.hits().add("assay-F", TestHits.plusHit("assay-F", contig, 111));
            assembled.hits().add("assay-R", TestHits.minusHit("assay-R", contig, 161));
        }
        withProbe.forEach(contig -> assembled.hits().add("assay-P", TestHits.plusHit("assay-P", contig, 135)));
        return assembled;
    }

    /** {@code yes 6 of 21 28.5% minority}: what a row says of its version of a product. */
    private static String version(ReportRow row) {
        return (row.detected() ? "yes " : "no ") + row.readSupport().supporting() + " of "
                + row.readSupport().informative() + " " + row.readSupport().percent()
                + (row.minority() ? " minority" : "");
    }

    @Test
    void theProductWithoutItsProbeIsCountedOnTheReadsThatHoldItWithoutTheProbeAndThoseAlone() {
        // Decided 2026-12 (M5). Six reads of 21 hold the product with its probe and one without (a sequencing
        // error in the probe's site): the version with the probe is a minority product, 6 of 21, and the version
        // without it, in one read, is not listed, as any product one read holds (it was listed "7 of 21, not
        // detected": the six reads of the other row counted again).
        ReadEvidence oneWithout = versions(6, 1, 14, 0.3);
        assertTrue(oneWithout.undetected().isEmpty());
        assertEquals("1 of 21", oneWithout.withoutProbe().get("assay").getFirst().supportingReads() + " of "
                + oneWithout.withoutProbe().get("assay").getFirst().informativeReads());
        assertEquals(List.of("yes 6 of 21 28.5% minority"), ReadLevelCaller.reportRows(
                FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS, oneWithout).stream()
                .map(ReadLevelCallerTest::version).toList());

        // Six with the probe and fifteen without: 6 of 21 and 15 of 21, which add up (it read 6 and 21 of 21).
        ReadEvidence mostWithout = versions(6, 15, 0, 0.3);
        List<ReportRow> rows = ReadLevelCaller.reportRows(FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS,
                mostWithout);
        assertEquals(List.of("yes 6 of 21 28.5% minority", "no 15 of 21 71%"),
                rows.stream().map(ReadLevelCallerTest::version).toList());
        assertTrue(rows.get(1).contigDescription().startsWith("FASTQ read-level call: complete amplicon in 15 of 21"
                + " informative read(s) (71%), not in the mini-assembly"), rows.get(1).contigDescription());
        assertTrue(Integer.parseInt(rows.get(1).contig().substring("read_".length())) > 6, "a read that lacks the"
                + " probe: " + rows.get(1).contig());
        // Two reads without the probe are enough to list that version, and it is labelled like any product.
        assertEquals(List.of("yes 6 of 21 28.5% minority", "no 2 of 21 9.5% minority"), ReadLevelCaller.reportRows(
                FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS, versions(6, 2, 13, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
    }

    @Test
    void theReadsListTheVersionsOfAProductThatTheContigsOfAMiniAssemblyList() {
        // Decided 2026-12 (M6). 17 reads of 21 hold the product with its probe, 4 without. The mini-assembly, with
        // a contig of each version, lists both; the reads listed the first alone, since the version without the
        // probe was left out wherever the other one was called. Each version is listed by its own reads.
        ReadEvidence evidence = versions(17, 4, 0, 0.3);
        List<String> both = List.of("yes 17 of 21 81%", "no 4 of 21 19% minority");
        List<ReportRow> fromReads = ReadLevelCaller.reportRows(FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS,
                evidence);
        assertEquals(both, fromReads.stream().map(ReadLevelCallerTest::version).toList());
        // The assay stays positive: its product with the probe counts, and the row beside it does not.
        assertEquals(List.of(true, false), fromReads.stream().map(ReportRow::counted).toList());
        assertTrue(fromReads.get(1).contigDescription().contains("a minority product (under 30% of the informative reads)"));

        // Two contigs, one of each version: the same two versions, with the same counts, and no row from reads.
        Sample twoContigs = assembled(List.of("contig1", "contig2"), List.of("contig1"));
        assertEquals(both, ReadLevelCaller.withReadSupport(Products.of(twoContigs, PRIMERS, DEFAULTS), evidence)
                .stream().map(ReadLevelCallerTest::version).toList());
        assertTrue(ReadLevelCaller.reportRows(twoContigs, PRIMERS, DEFAULTS, evidence).isEmpty());
        // One contig, with the probe: the version without it is the reads' to list (a contig with the probe stood
        // for both, and the reads without it had no row).
        Sample withProbe = assembled(List.of("contig1"), List.of("contig1"));
        assertEquals(List.of("no 4 of 21 19% minority"), ReadLevelCaller.reportRows(withProbe, PRIMERS, DEFAULTS,
                evidence).stream().map(ReadLevelCallerTest::version).toList());
        // One contig, without the probe: the version with it is the reads', as before.
        Sample withoutProbe = assembled(List.of("contig1"), List.of());
        assertEquals(List.of("yes 17 of 21 81%"), ReadLevelCaller.reportRows(withoutProbe, PRIMERS, DEFAULTS,
                evidence).stream().map(ReadLevelCallerTest::version).toList());

        // 8 with the probe and 13 without: both versions count for what they are, from reads as on contigs.
        ReadEvidence split = versions(8, 13, 0, 0.3);
        assertEquals(List.of("yes 8 of 21 38%", "no 13 of 21 62%"), ReadLevelCaller.reportRows(
                FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS, split).stream()
                .map(ReadLevelCallerTest::version).toList());
        assertEquals(List.of("yes 8 of 21 38%", "no 13 of 21 62%"), ReadLevelCaller.withReadSupport(
                Products.of(twoContigs, PRIMERS, DEFAULTS), split).stream().map(ReadLevelCallerTest::version).toList());
    }

    @Test
    void aVersionOfAMiniAssemblysProductThatNoReadHoldsIsAMinorityProductOfNoneOfThoseThatCould() {
        // Decided 2026-12 (M7). 39 reads hold the product without its probe and none with it; the mini-assembly
        // built a contig of each version (a tenth of the copies keep the probe's site, and no one read holds the
        // product whole with it). The contig with the probe had no counts, and made the sample positive.
        ReadEvidence evidence = versions(0, 39, 0, 0.3);
        Sample twoContigs = assembled(List.of("contig1", "contig2"), List.of("contig2"));
        List<ReportRow> rows = ReadLevelCaller.withReadSupport(Products.of(twoContigs, PRIMERS, DEFAULTS), evidence);
        assertEquals(List.of("no 39 of 39 100%", "yes 0 of 39 0% minority"),
                rows.stream().map(ReadLevelCallerTest::version).toList());
        assertEquals(List.of(false, false), rows.stream().map(ReportRow::counted).toList());
        assertEquals(List.of("0", "39", "yes"), List.of(
                ca.canada.inspection.report.ReportColumn.READS_SUPPORTING.value(rows.get(1)),
                ca.canada.inspection.report.ReportColumn.READS_INFORMATIVE.value(rows.get(1)),
                ca.canada.inspection.report.ReportColumn.MINORITY.value(rows.get(1))));
        // The other way round: every read holds the product with its probe, and a contig lacks it.
        assertEquals(List.of("no 0 of 12 0% minority", "yes 12 of 12 100%"), ReadLevelCaller.withReadSupport(
                Products.of(twoContigs, PRIMERS, DEFAULTS), versions(12, 0, 0, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
        // With --read-min-fraction 0 nothing is a minority, and the product counts.
        assertEquals(List.of("no 39 of 39 100%", "yes 0 of 39 0%"), ReadLevelCaller.withReadSupport(
                Products.of(twoContigs, PRIMERS, DEFAULTS), versions(0, 39, 0, 0.0)).stream()
                .map(ReadLevelCallerTest::version).toList());
        // A product of which the reads hold neither version (no read is long enough) stays without counts.
        ReadEvidence none = versions(0, 0, 5, 0.3);
        List<ReportRow> unlabelled = Products.of(twoContigs, PRIMERS, DEFAULTS);
        assertEquals(unlabelled, ReadLevelCaller.withReadSupport(unlabelled, none));
    }

    /** {@code call} as held at {@code size} bp. */
    private static ReadCall sized(ReadCall call, int size) {
        return new ReadCall(call.assay(), call.supportingReads(), call.informativeReads(), call.elsewhereReads(),
                call.row(), Set.of(size), call.minSupportFraction());
    }

    @Test
    void aVersionNoReadHoldsIsCountedOnlyWhenEnoughReadsHoldTheOtherToListIt() {
        // Decided 2026-12. "0 of N" needs the other version in 2 reads or more, as a product listed from reads does.
        // A pure sample whose contig has the probe's site, which no read holds whole with it (sequencing errors in
        // the probe's site), and one read that holds the product without it: the contig's product keeps its row
        // as it is, and counts (it read "0 of 2, minority", and the sample was no longer positive).
        Sample oneContig = assembled(List.of("contig2"), List.of("contig2"));
        List<ReportRow> contig = Products.of(oneContig, PRIMERS, DEFAULTS);
        ReadEvidence oneWithout = versions(0, 1, 1, 0.3);
        assertEquals(1, oneWithout.withoutProbe().get("assay").getFirst().supportingReads());
        assertEquals(2, oneWithout.withoutProbe().get("assay").getFirst().informativeReads());
        List<ReportRow> rows = ReadLevelCaller.withReadSupport(contig, oneWithout);
        assertEquals(contig, rows);
        assertTrue(rows.getFirst().counted() && rows.getFirst().readSupport() == null);
        // Two reads without it: listed from reads, and the contig's version is held by none of those that could.
        assertEquals(List.of("yes 0 of 2 0% minority"), ReadLevelCaller.withReadSupport(contig,
                versions(0, 2, 0, 0.3)).stream().map(ReadLevelCallerTest::version).toList());
        // The reads' version shorter than the contig's (within 10 bp, one product): the reads counted had room
        // for the shorter one, and not all of them for the contig's. No count (it read "0 of 16" where 5 reads
        // had the room, and the sample was no longer positive).
        ReadEvidence two = versions(0, 2, 0, 0.3);
        ReadCall held = two.withoutProbe().get("assay").getFirst();
        int size = contig.getFirst().size();
        ReadEvidence shorter = new ReadEvidence(two.readsWithOligo(), two.calls(), two.checkableLength(),
                Map.of("assay", List.of(sized(held, size - 8))), Map.of("assay", List.of(sized(held, size - 8))));
        assertEquals(contig, ReadLevelCaller.withReadSupport(contig, shorter));
        // Longer, the reads that hold it had room for the contig's too.
        ReadEvidence longer = new ReadEvidence(two.readsWithOligo(), two.calls(), two.checkableLength(),
                Map.of("assay", List.of(sized(held, size + 8))), Map.of("assay", List.of(sized(held, size + 8))));
        assertEquals(List.of("yes 0 of 2 0% minority"), ReadLevelCaller.withReadSupport(contig, longer).stream()
                .map(ReadLevelCallerTest::version).toList());
        // Likewise the other way round: one read with the probe, and a contig without it.
        Sample without = assembled(List.of("contig1"), List.of());
        List<ReportRow> withoutRow = Products.of(without, PRIMERS, DEFAULTS);
        assertEquals(withoutRow, ReadLevelCaller.withReadSupport(withoutRow, versions(1, 0, 3, 0.3)));
    }

    @Test
    void aProductOfAMiniAssemblyIsAMinorityUnderTheShareAndNotAtIt() {
        // 3 of 10 reads at a share of 0.3: at the threshold, not under it; the product counts.
        Sample contig = assembled(List.of("contig1"), List.of("contig1"));
        assertEquals(List.of("yes 3 of 10 30%"), ReadLevelCaller.withReadSupport(
                Products.of(contig, PRIMERS, DEFAULTS), versions(3, 0, 7, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
        // One read holds it: a product called from reads needs two, a contig's is listed all the same, and
        // labelled by its share (1 of 10 is under 30%; 1 of 2 is not).
        assertEquals(List.of("yes 1 of 10 10% minority"), ReadLevelCaller.withReadSupport(
                Products.of(contig, PRIMERS, DEFAULTS), versions(1, 0, 9, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
        assertEquals(List.of("yes 1 of 2 50%"), ReadLevelCaller.withReadSupport(
                Products.of(contig, PRIMERS, DEFAULTS), versions(1, 0, 1, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
        // A share that rounds to the threshold is shown under it, as a call from reads shows it (M3): 8 of 27 is
        // 29.6%, not "30%" beside "minority"; and 199 of 200 under a share of 1 is not "100%".
        assertEquals(List.of("yes 8 of 27 29.6% minority"), ReadLevelCaller.withReadSupport(
                Products.of(contig, PRIMERS, DEFAULTS), versions(8, 0, 19, 0.3)).stream()
                .map(ReadLevelCallerTest::version).toList());
        assertEquals(List.of("yes 199 of 200 99.5% minority"), ReadLevelCaller.withReadSupport(
                Products.of(contig, PRIMERS, DEFAULTS), versions(199, 0, 1, 1.0)).stream()
                .map(ReadLevelCallerTest::version).toList());
        assertEquals(new ReportRow.Source.Reads(8, 27, "29.6%", true), ReadLevelCaller.reportRows(
                FastqDiagnosticsTest.readsSample(), PRIMERS, DEFAULTS, versions(8, 0, 19, 0.3)).getFirst().source());
    }

    @Test
    void aMinoritysShareIsAlwaysShownBelowTheThresholdAsShown() {
        // One rule everywhere: the threshold to a tenth, rounded up; a minority's share to a tenth, rounded down;
        // no trailing ".0". (The threshold was rounded to a whole percent: 41 of 46 reads, 89.1%, under 0.8914,
        // read "89.1%" beside "under 89%".)
        Object[][] cases = {
                {0.8914, 41, 46, "89.2%", "89.1%"},
                {0.333, 81, 244, "33.3%", "33.1%"},
                {0.304, 302, 1000, "30.4%", "30.2%"},
                {0.574, 57, 100, "57.4%", "57%"},
                {0.231, 6, 26, "23.1%", "23%"},
                {0.3, 8, 27, "30%", "29.6%"},
                {1.0, 199, 200, "100%", "99.5%"},
        };
        for (Object[] one : cases) {
            double threshold = (double) one[0];
            ReadCall call = new ReadCall("assay", (int) one[1], (int) one[2], 0, TestRows.any(), Set.of(100),
                    threshold);
            assertTrue(call.isMinority());
            assertEquals(one[3], ReadLevelCaller.threshold(threshold));
            assertEquals(one[4], call.share());
            assertTrue(Double.parseDouble(call.share().replace("%", ""))
                    < Double.parseDouble(ReadLevelCaller.threshold(threshold).replace("%", "")), call.share());
            ReportRow row = ReadLevelCaller.reportRow(call);
            assertEquals(one[4], row.readSupport().percent());
            assertTrue(row.contigDescription().contains(one[1] + " of " + one[2] + " informative read(s) (" + one[4]
                    + "), a minority product (under " + one[3] + " of the informative reads)"), row.contigDescription());
            assertTrue(call.thresholdSummary().endsWith(" and " + one[3] + " of informative reads"));
        }
        assertEquals("22.6%", ReadLevelCaller.threshold(0.226));
        assertEquals("13.6%", ReadLevelCaller.minorityShare(6 / 44.0));
        assertEquals("25%", ReadLevelCaller.minorityShare(1 / 4.0));
        assertEquals("0%", ReadLevelCaller.minorityShare(0));
        // A share that is not a minority's stays as it was: a whole percent.
        assertEquals("90%", new ReadCall("assay", 9, 10, 0, TestRows.any(), Set.of(100), 0.3).share());
    }

    @Test
    void checkableLengthRunsFromPrimerFivePrimeEndToReadEnd() {
        Sample reads = reads();
        reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_1", 31));   // 101 - 31 + 1 = 71
        reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_2", 61));  // ends at 80

        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 150), PRIMERS, DEFAULTS);

        assertEquals(80, evidence.checkableLength().get("assay"));
    }

    // ---- reads at the product's locus versus reads carrying a primer elsewhere ----

    private static final String FLANK = "GATTACAGGCTTAACCGGTTAAGCCATGCA";       // 30 bases after the forward primer
    private static final String OTHER = "TTTTCCCCAAAAGGGGTTTTCCCCAAAAGG";       // an unrelated place in the genome
    /**
     * The product's 20 bases after {@link #FLANK} on a read are its last ({@code read} pads with C): these 20 put
     * another sequence there, where its reverse primer would be (a read of the locus that does not hold the product:
     * far more differences than sequencing errors, since 3.2).
     */
    private static final String OTHER_END = "GTGTGTGTGTGTGTGTGTGT";
    private static final PrimerPanel PCR_PRIMERS = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20));

    /** A 101-base read: 10 bases, the forward primer at 11-30, then {@code afterPrimer}, then filler. */
    private static String read(String afterPrimer) {
        String start = "A".repeat(10) + PRIMER_20 + afterPrimer;
        return start + "C".repeat(101 - start.length());
    }

    /**
     * Two reads hold a 70 bp amplicon (forward primer at 11, reverse at 61); {@code others}
     * more carry only the forward primer, followed by {@code afterPrimer}.
     */
    private static ReadCall callWithOtherReads(int others, String afterPrimer) {
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        for (int i = 1; i <= 2 + others; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            if (i <= 2) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            }
            sequences.put(read, read(i <= 2 ? FLANK : afterPrimer));
        }
        return ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, Map.of(), PCR_PRIMERS, DEFAULTS,
                ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay").getFirst();
    }

    /**
     * Two reads hold a 70 bp amplicon (forward primer at 11, reverse at 61); {@code read_3} and {@code read_4},
     * mates of one pair, carry the forward primer only, followed by {@code afterPrimer3} and {@code afterPrimer4}.
     */
    private static ReadCall callWithOnePairWithoutIt(String afterPrimer3, String afterPrimer4) {
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        Map<String, String> after = Map.of("read_1", FLANK, "read_2", FLANK, "read_3", afterPrimer3, "read_4", afterPrimer4);
        for (String read : List.of("read_1", "read_2", "read_3", "read_4")) {
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            sequences.put(read, read(after.get(read)));
        }
        for (String read : List.of("read_1", "read_2")) {
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
        }
        Map<String, String> fragments = Map.of("read_1", "read_1", "read_2", "read_2", "read_3", "read_3", "read_4", "read_3");
        return ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, fragments, PCR_PRIMERS, DEFAULTS,
                ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay").getFirst();
    }

    @Test
    void matesWithoutTheProductCountAsOneInformativeFragment() {
        // Two reads hold it; one pair, both mates at the locus, does not: 3 informative molecules, not 4.
        ReadCall call = callWithOnePairWithoutIt(FLANK + OTHER_END, FLANK + OTHER_END);

        assertEquals(2, call.supportingReads());
        assertEquals(3, call.informativeReads());
    }

    @Test
    void aPairWithOneMateAtTheLocusIsInformativeAndNotElsewhere() {
        // read_3 carries the primer at another place, its mate read_4 at the locus: the pair is one
        // informative molecule, not counted among the reads carrying the primer elsewhere too.
        ReadCall call = callWithOnePairWithoutIt(OTHER, FLANK);

        assertEquals(3, call.informativeReads());
        assertEquals(0, call.elsewhereReads());
    }

    @Test
    void aReadIsInformativeWhenItReachesTheProductsLengthFromThePrimer() {
        // The product is 70 bp from the forward primer's 5' end at 11: a read of 80 bases reaches it
        // exactly and would have shown it; one of 79 stops a base short.
        for (int length : new int[]{80, 79}) {
            Sample reads = reads();
            Map<String, Integer> lengths = new HashMap<>(Map.of("read_1", 101, "read_2", 101, "read_3", length));
            for (String read : List.of("read_1", "read_2", "read_3")) {
                reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            }
            for (String read : List.of("read_1", "read_2")) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            }

            ReadCall call = TestEvidence.evaluate(reads, lengths, PCR_PRIMERS, DEFAULTS).products("assay").getFirst();

            assertEquals(length == 80 ? 3 : 2, call.informativeReads(), "a read of " + length);
        }
    }

    @Test
    void readsCarryingThePrimerElsewhereInTheGenomeAreNotInformative() {
        // The forward primer also matches 50 other places. Those reads would never have
        // shown the product, so they must not dilute the two reads that hold it.
        ReadCall call = callWithOtherReads(50, OTHER);

        assertEquals(2, call.supportingReads());
        assertEquals(2, call.informativeReads());
        assertEquals(50, call.elsewhereReads());
        assertTrue(call.isReportable());
    }

    @Test
    void readsOfTheSameLocusWithoutTheAmpliconStayInformative() {
        // The same 50 reads at the product's own locus (same bases after the primer) but
        // without the reverse primer: the sample mostly lacks the target, as with a few
        // contaminating reads in a related organism. 2 of 52 is not a call.
        ReadCall call = callWithOtherReads(50, FLANK + OTHER_END);

        assertEquals(52, call.informativeReads());
        assertEquals(0, call.elsewhereReads());
        assertTrue(!call.isReportable());
    }

    @Test
    void aReadWithASequencingErrorInTheFarPrimersSiteHoldsTheProduct() {
        // Two reads hold the product; a third holds it but for one base where its reverse primer is, so that the
        // site is refused (since 3.2: the read is the product's, one base no other read shows).
        String error = FLANK + "C".repeat(10) + "A" + "C".repeat(9);
        ReadCall call = callWithOtherReads(1, error);
        assertEquals(3, call.supportingReads());
        assertEquals(3, call.informativeReads());
        assertEquals(1, call.withErrors());
        assertEquals("3 of 3 informative read(s) (100%), 1 of them with a sequencing error in the product",
                call.supportSummary());

        // Two reads with that base: another version of the locus, against the product.
        ReadCall version = callWithOtherReads(2, error);
        assertEquals(2, version.supportingReads());
        assertEquals(4, version.informativeReads());
        assertEquals(0, version.withErrors());
    }

    @Test
    void aProductOnTheMinusStrandTakesInAReadWithAnError() {
        // The same three reads, each reverse-complemented: the forward primer on the minus strand at 72-91, the
        // reverse primer's site on the plus strand at 22-41; the third read's error at its reverse primer's site.
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        for (int i = 1; i <= 3; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.minusHit("assay-F", read, 72));
            if (i <= 2) {
                reads.hits().add("assay-R", TestHits.plusHit("assay-R", read, 22));
            }
            sequences.put(read, Dna.reverseComplement(read(i <= 2 ? FLANK
                    : FLANK + "C".repeat(10) + "A" + "C".repeat(9))));
        }
        ReadCall call = ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, Map.of(), PCR_PRIMERS,
                DEFAULTS, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay").getFirst();
        assertEquals(3, call.supportingReads());
        assertEquals(1, call.withErrors());
    }

    @Test
    void aReadFromTheReversePrimerWithAnErrorAtTheForwardPrimersSiteHoldsTheProduct() {
        // The third read carries only the reverse primer: one base of its forward primer's site is wrong.
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        char[] primer = PRIMER_20.toCharArray();
        primer[5] = primer[5] == 'A' ? 'C' : 'A';
        for (int i = 1; i <= 3; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            if (i <= 2) {
                reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
                sequences.put(read, read(FLANK));
            } else {
                String start = "A".repeat(10) + new String(primer) + FLANK;
                sequences.put(read, start + "C".repeat(101 - start.length()));
            }
        }
        ReadCall call = ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, Map.of(), PCR_PRIMERS,
                DEFAULTS, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay").getFirst();
        assertEquals(3, call.informativeReads());
        assertEquals(3, call.supportingReads());
        assertEquals(1, call.withErrors());
    }

    @Test
    void divergedCopyOfTheLocusStaysInformative() {
        // A related organism's copy: 5 of the 30 bases after the primer differ (83% identity).
        char[] diverged = FLANK.toCharArray();
        for (int position : new int[]{2, 8, 14, 20, 26}) {
            diverged[position] = diverged[position] == 'A' ? 'C' : 'A';
        }
        assertEquals(12, callWithOtherReads(10, new String(diverged)).informativeReads());

        // One base missing after the primer shifts everything behind it: still the locus.
        assertEquals(12, callWithOtherReads(10, FLANK.substring(0, 5) + FLANK.substring(6) + "C").informativeReads());
    }

    @Test
    void aSecondCopyOfThePrimerOnAProductsReadDoesNotSetTheLocus() {
        // The two reads holding the product carry the forward primer again after it (81-100),
        // followed by the bases of the unrelated place. Only the primer that bounds the product
        // tells what follows it at the locus: the 50 reads of the other place stay elsewhere.
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        for (int i = 1; i <= 52; i++) {
            String read = "read_" + i;
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            if (i <= 2) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
                reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 81));
                String start = "A".repeat(10) + PRIMER_20 + FLANK + "C".repeat(20) + PRIMER_20 + OTHER;
                sequences.put(read, start + "C".repeat(151 - start.length()));
                lengths.put(read, 151);
            } else {
                sequences.put(read, read(OTHER));
                lengths.put(read, 101);
            }
        }
        ReadCall call = ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, Map.of(), PCR_PRIMERS,
                DEFAULTS, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay").getFirst();

        assertEquals(2, call.supportingReads());
        assertEquals(50, call.elsewhereReads());
        assertTrue(call.isReportable());
    }

    @Test
    void readsCallAnAssaysOwnProductOnlyNotOneOfOnePrimerOrOfTwoAssays() {
        // A read folding back on one primer, or reads of two assays' primers in one reaction: each became
        // a call (the A+B one at 100%: no primer of its own to count support from).
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        for (int i = 1; i <= 2; i++) {
            lengths.put("fold_" + i, 101);
            reads.hits().add("a-F", TestHits.plusHit("a-F", "fold_" + i, 11));
            reads.hits().add("a-F", TestHits.minusHit("a-F", "fold_" + i, 61));
            lengths.put("chimera_" + i, 101);
            reads.hits().add("a-F", TestHits.plusHit("a-F", "chimera_" + i, 11));
            reads.hits().add("b-R", TestHits.minusHit("b-R", "chimera_" + i, 61));
        }
        Map<String, String> sequences = new java.util.LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel mixed = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));

        ReadLevelCaller.ReadEvidence evidence = TestEvidence.evaluate(reads, lengths, mixed, DEFAULTS);

        assertEquals(List.of(), evidence.products("a"));
        assertEquals(List.of(), evidence.products("a+b"));
    }

    @Test
    void eachAssayOfAReactionIsCalledOnTheReadsOfItsOwnPrimers() {
        // a and b share their primers and a reaction: the reads hold the product of each. b's was merged under
        // a's before it was called, so b had no read call, and its reads were extended for nothing.
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        for (int i = 1; i <= 5; i++) {
            lengths.put("read_" + i, 101);
            for (String assay : List.of("a", "b")) {
                reads.hits().add(assay + "-F", TestHits.plusHit(assay + "-F", "read_" + i, 11));
                reads.hits().add(assay + "-R", TestHits.minusHit(assay + "-R", "read_" + i, 61));
            }
        }
        Map<String, String> sequences = new java.util.LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, PRIMER_20);
        }
        PrimerPanel mixed = PrimerPanel.of(sequences, ExpectedSizes.NONE,
                MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));

        ReadLevelCaller.ReadEvidence evidence = TestEvidence.evaluate(reads, lengths, mixed, DEFAULTS);

        assertEquals(1, evidence.products("a").size());
        assertEquals(1, evidence.products("b").size());
    }

    @Test
    void withoutReadSequencesEveryReadCarryingThePrimerIsInformative() {
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        for (int i = 1; i <= 12; i++) {
            lengths.put("read_" + i, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", "read_" + i, 11));
            if (i <= 2) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", "read_" + i, 61));
            }
        }
        ReadCall call = TestEvidence.evaluate(reads, lengths, PCR_PRIMERS, DEFAULTS).products("assay").getFirst();

        assertEquals(12, call.informativeReads(), "cannot be judged: counted, which only lowers the support");
        assertEquals(0, call.elsewhereReads());
    }

    @Test
    void flankIsReadInThePrimersDirection() {
        String sequence = read(FLANK);
        assertEquals(FLANK, ReadLevelCaller.flank(sequence, TestHits.plusHit("assay-F", "r", 11), 30));
        // A minus-strand primer at 61-80 extends leftward: the 30 bases before it, reverse-complemented.
        assertEquals("TGCATGGCTTAACCGGTTAAGCCTGTAATC", ReadLevelCaller.flank(sequence, TestHits.minusHit("assay-R", "r", 61), 30));
        assertNull(ReadLevelCaller.flank(sequence, TestHits.plusHit("assay-F", "r", 81), 30), "read ends first");
        assertNull(ReadLevelCaller.flank(sequence, TestHits.plusHit("assay-F", "r", 11), 9), "too few bases to judge by");
    }

    @Test
    void aShareBelowTheThresholdDoesNotReadAsReachingIt() {
        // 89 of 300 is 29.67%: "30%" next to "needs ... 30%" read as a contradiction.
        assertEquals("29.6%", ReadLevelCaller.percentBelow(89 / 300.0, 0.3));
        assertEquals("29.9%", ReadLevelCaller.percentBelow(0.2999, 0.3));
        // Any other share is a whole percent, as before.
        assertEquals("18%", ReadLevelCaller.percentBelow(3 / 17.0, 0.3));
        assertEquals("30%", ReadLevelCaller.percentBelow(0.3, 0.3));
        assertEquals("67%", ReadLevelCaller.percentBelow(2 / 3.0, 0.3));
        // A share that reaches a threshold of tenths does not read as under it: the threshold is shown to a tenth,
        // rounded up (3 of 9 against 0.333 read "33%" beside "33.3%").
        assertEquals("33.3%", ReadLevelCaller.percentBelow(3 / 9.0, 0.333));
        assertEquals("30.4%", ReadLevelCaller.percentBelow(7 / 23.0, 0.304));
        assertEquals("89.5%", ReadLevelCaller.percentBelow(17 / 19.0, 0.8914));
        assertEquals("33.4%", ReadLevelCaller.percentBelow(0.33336, 0.33335));
        assertEquals("100%", ReadLevelCaller.percentBelow(1, 1));
        assertEquals("0%", ReadLevelCaller.percentBelow(0, 0));
        // Whatever the counts and the threshold: at or over it as shown when it reaches it, under it when not.
        for (double threshold : new double[] {0, 0.05, 0.3, 0.304, 0.333, 1 / 3.0, 0.5, 0.8914, 0.999, 1}) {
            double shown = Double.parseDouble(ReadLevelCaller.threshold(threshold).replace("%", ""));
            for (int could = 1; could <= 120; could++) {
                for (int held = 0; held <= could; held++) {
                    double fraction = (double) held / could;
                    double share = Double.parseDouble(ReadLevelCaller.percentBelow(fraction, threshold).replace("%", ""));
                    assertEquals(fraction >= threshold, share >= shown, held + " of " + could + " against " + threshold);
                }
            }
        }
    }

    @Test
    void editDistanceCountsSubstitutionsAndIndels() {
        assertEquals(0, ReadLevelCaller.editDistance("ACGTACGT", "ACGTACGT", 8));
        assertEquals(1, ReadLevelCaller.editDistance("ACGTACGT", "ACGAACGT", 8));
        assertEquals(2, ReadLevelCaller.editDistance("ACGTACGT", "CGTACGTA", 8), "one base lost, one gained");
        assertEquals(0, ReadLevelCaller.editDistance("ACGTTTTT", "ACGTAAAA", 4), "only the first bases are compared");
    }

    // ---- one assay, several products ----

    @Test
    void productsOfDifferentSizesAreCalledOnTheirOwnSupport() {
        // Six reads hold the 70 bp target. Two reads from another place where both primers
        // land give a 40 bp product; eight more reads cover that place without holding it: 2 bases of the 40 differ
        // in them all (a version of that place, since 3.2: not sequencing errors).
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        Map<String, String> sequences = new HashMap<>();
        for (int i = 1; i <= 16; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            if (i <= 6) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            } else if (i <= 8) {
                reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 31));
            }
            sequences.put(read, read(i <= 6 ? FLANK : i <= 8 ? OTHER : OTHER.substring(0, 14) + "CA"
                    + OTHER.substring(16)));
        }

        List<ReadCall> products = ReadLevelCaller.evaluate(reads.getName(), reads.hits(), lengths, Map.of(), PCR_PRIMERS, DEFAULTS,
                ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION, ids -> sequences).products("assay");

        assertEquals(2, products.size());
        ReadCall offTarget = products.get(0);
        assertEquals(Set.of(40), offTarget.sizes());
        assertEquals(2, offTarget.supportingReads());
        assertEquals(10, offTarget.informativeReads());
        assertTrue(!offTarget.isReportable(), "2 of 10 reads at its own locus");
        assertEquals(40, offTarget.row().size());

        ReadCall target = products.get(1);
        assertEquals(Set.of(70), target.sizes());
        assertEquals(6, target.supportingReads());
        assertEquals(6, target.informativeReads(), "the other locus does not count against the target");
        assertTrue(target.isReportable());
        assertEquals(70, target.row().size());
    }

    @Test
    void lengthVariantsOfOneLocusAreOneProduct() {
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        int[] reverseStart = {61, 61, 62, 71};   // 70, 70, 71 and 80 bp
        for (int i = 0; i < reverseStart.length; i++) {
            String read = "read_" + (i + 1);
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, reverseStart[i]));
        }

        List<ReadCall> products = TestEvidence.evaluate(reads, lengths, PCR_PRIMERS, DEFAULTS).products("assay");

        assertEquals(1, products.size(), "70, 71 and 80 bp are within " + ProductSizes.GAP + " bp of a neighbour");
        assertEquals(Set.of(70, 71, 80), products.getFirst().sizes());
        assertEquals("70,71,80", products.getFirst().sizeSummary());
        assertTrue(products.getFirst().matches(60) && products.getFirst().matches(90));
        assertTrue(!products.getFirst().matches(59) && !products.getFirst().matches(91));
    }

    @Test
    void lengthVariantsOfOneLocusAreShownAtTheSizeMostReadsHold() {
        // Decided 2026-12 (M8). One read at 70 bp and nine at 77: one product, as before, and its row is one of
        // 77 bp, the size the sample mostly has (it was 70, that of the read that sorts first).
        Sample reads = reads();
        Map<String, Integer> lengths = new HashMap<>();
        for (int i = 1; i <= 10; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, i == 1 ? 61 : 68));
        }
        ReadCall call = TestEvidence.evaluate(reads, lengths, PCR_PRIMERS, DEFAULTS).products("assay").getFirst();
        assertEquals(Set.of(70, 77), call.sizes());
        assertEquals("10 of 10", call.supportingReads() + " of " + call.informativeReads());
        assertEquals(77, call.row().size());
        // The row is that of a read of that size: its place and its primer sites.
        assertEquals("read_10 11-87", call.row().contig() + " " + call.row().location());
        assertEquals(77, ReadLevelCaller.reportRow(call).size());

        // Two sizes held alike: the smaller, whatever the order of the reads.
        Sample tied = reads();
        for (int i = 1; i <= 4; i++) {
            tied.hits().add("assay-F", TestHits.plusHit("assay-F", "read_" + i, 11));
            tied.hits().add("assay-R", TestHits.minusHit("assay-R", "read_" + i, i <= 2 ? 68 : 61));
        }
        ReadCall even = TestEvidence.evaluate(tied, lengths, PCR_PRIMERS, DEFAULTS).products("assay").getFirst();
        assertEquals("70 read_3", even.row().size() + " " + even.row().contig());
        // The two mates of a pair are one fragment: 70 bp in one pair and 77 in two reads is 77.
        ReadCall paired = TestEvidence.evaluate(tied, lengths, Map.of("read_3", "read_3", "read_4", "read_3"),
                PCR_PRIMERS, DEFAULTS, ReadLevelCaller.DEFAULT_MIN_SUPPORT_FRACTION).products("assay").getFirst();
        assertEquals("77 read_1", paired.row().size() + " " + paired.row().contig());
    }

    /** The probe site with its first base changed: one mismatch against {@link TestHits#PRIMER_20}. */
    private static String oneMismatch() {
        return (PRIMER_20.charAt(0) == 'A' ? 'C' : 'A') + PRIMER_20.substring(1);
    }

    private static ReportRow representativeRow(String exactVariant, String otherVariant, List<String> readsOfExact) {
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F", PRIMER_20, "assay-R", PRIMER_20,
                exactVariant, PRIMER_20, otherVariant, PRIMER_20));
        Sample reads = reads();
        for (String read : List.of("read_1", "read_2")) {
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            reads.hits().add(otherVariant, TestHits.plusHit(otherVariant, read, 35, oneMismatch(), PRIMER_20));
            if (readsOfExact.contains(read)) {
                reads.hits().add(exactVariant, TestHits.plusHit(exactVariant, read, 35));
            }
        }
        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 101), primers,
                AmpliconOptions.builder().build());
        return evidence.products("assay").getFirst().row();
    }

    @Test
    void ofTheVariantsOfADegenerateProbeTheOneThatMatchesBestIsReported() {
        // Both variants hit both reads, one exactly and one with a mismatch. Whatever their
        // names and the order they are met in, the row shows the exact one.
        for (String[] names : new String[][] {{"assay-P_0", "assay-P_1"}, {"assay-P_1", "assay-P_0"}}) {
            ReportRow row = representativeRow(names[0], names[1], List.of("read_1", "read_2"));

            assertEquals(names[0], row.probeId());
            assertEquals(0, row.probeMismatches());
            assertEquals("read_1", row.contig());
        }
    }

    @Test
    void aReadWhereTheProbeMatchesExactlyIsTheRepresentative() {
        // read_1 comes first by name, but only read_2 carries the allele one variant matches exactly.
        ReportRow row = representativeRow("assay-P_1", "assay-P_0", List.of("read_2"));

        assertEquals("read_2", row.contig());
        assertEquals("assay-P_1", row.probeId());
        assertEquals(0, row.probeMismatches());
    }

    @Test
    void aRowWithoutProbeColumnsHasNoProbeMismatch() {
        Sample reads = reads();
        for (String read : List.of("read_1", "read_2")) {
            reads.hits().add("plain-F", TestHits.plusHit("plain-F", read, 11));
            reads.hits().add("plain-R", TestHits.minusHit("plain-R", read, 61));
        }
        ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 101),
                PrimerPanel.of(Map.of("plain-F", PRIMER_20, "plain-R", PRIMER_20)), DEFAULTS);
        ReportRow row = evidence.products("plain").getFirst().row();

        assertEquals("", row.probeId());
        assertEquals(0, row.probeMismatches());
        assertEquals("read_1", row.contig());
    }

    @Test
    void ofTwoPrimerVariantsThatBindAlikeTheSameOneIsAlwaysShown() {
        // Both variants of a degenerate forward primer hit the read with no mismatch (the
        // site lies in bases BLAST left out, say). The row must not depend on the order
        // the hits are met in, which changes from one run to the next.
        PrimerPanel primers = PrimerPanel.of(Map.of("deg-F_0", PRIMER_20, "deg-F_1", PRIMER_20, "deg-R", PRIMER_20));
        for (List<String> order : List.of(List.of("deg-F_0", "deg-F_1"), List.of("deg-F_1", "deg-F_0"))) {
            Sample reads = reads();
            for (String read : List.of("read_1", "read_2")) {
                for (String forward : order) {
                    reads.hits().add(forward, TestHits.plusHit(forward, read, 11));
                }
                reads.hits().add("deg-R", TestHits.minusHit("deg-R", read, 61));
            }
            ReadEvidence evidence = TestEvidence.evaluate(reads, Map.of("read_1", 101, "read_2", 101), primers,
                    DEFAULTS);
            ReportRow row = evidence.products("deg").getFirst().row();

            assertEquals("deg-F_0", row.forwardPrimer());
            assertEquals("read_1", row.contig());
        }
    }

    @Test
    void aProductCoversItsSizesGiveOrTakeALengthVariant() {
        // The one rule for calls from reads and from extended reads alike.
        assertEquals(true, ProductSizes.sameProduct(List.of(300, 310, 318), 328));
        assertEquals(true, ProductSizes.sameProduct(Set.of(300), 290));
        assertEquals(false, ProductSizes.sameProduct(List.of(300, 310, 318), 329));
        assertEquals(false, ProductSizes.sameProduct(Set.of(300), 289));
    }

    @Test
    void aPrimerEndingOnAReadsLastBaseIsContainedInIt() {
        // A read (or merged pair) ending exactly at the product's end holds the whole product.
        Hits reads = new Hits();
        reads.add("assay-R", TestHits.minusHit("assay-R", "read_1", 81)); // 81-100 of a 100-base read
        reads.add("assay-F", TestHits.plusHit("assay-F", "read_1", 81));
        Hits contained = ReadLevelCaller.withContainedHits(reads, Map.of("read_1", 100));
        assertEquals(2, contained.of(List.of("assay-F", "assay-R")).size());
        assertEquals(0, ReadLevelCaller.withContainedHits(reads, Map.of("read_1", 99)).of(List.of("assay-F")).size());
    }

    @Test
    void theReadsCarryingAnOligoAreKeptAsNumbersAndReadAsTheirIds() {
        // #184: a set of read_<n> strings per oligo, kept for every sample until the reports, held about a third of
        // the baited reads' size; as numbers it reads the same.
        java.util.Set<String> ids = new java.util.HashSet<>(java.util.List.of("read_12", "read_3", "read_100000"));
        java.util.Set<String> compact = ReadIds.of(ids);
        assertEquals(ids, compact);
        assertEquals(compact, ids);
        assertEquals(ids.hashCode(), compact.hashCode());
        assertEquals(java.util.List.of("read_3", "read_12", "read_100000"), new java.util.ArrayList<>(compact));
        assertTrue(compact.contains("read_12") && !compact.contains("read_4") && !compact.contains("read_012")
                && !compact.contains("read_") && !compact.contains(12) && !compact.contains("read_99999999999"));
        assertTrue(compact instanceof ReadIds);
        // Other IDs (another naming, a test's) are kept as they are.
        java.util.Set<String> other = ReadIds.of(java.util.Set.of("read_1", "r7"));
        assertEquals(java.util.Set.of("read_1", "r7"), other);
        assertTrue(!(other instanceof ReadIds));
        assertTrue(!(ReadIds.of(java.util.Set.of("read_01")) instanceof ReadIds), "read_01 is not read_1");
        ReadLevelCaller.ReadEvidence evidence = new ReadLevelCaller.ReadEvidence(java.util.Map.of("a-F", ids),
                java.util.Map.of(), java.util.Map.of());
        assertTrue(evidence.readsWithOligo().get("a-F") instanceof ReadIds);
        assertEquals(3, evidence.readsCarrying(java.util.List.of("a-F", "b-F")));
    }

    @Test
    void theProbesSiteIsPlacedOnTheProductAsItsForwardPrimerReadsIt() {
        // A product at 101-200 of a read; the probe's site at 131-150 of the read.
        ReportRow.Binding binding = new ReportRow.Binding("A-F", 0, 0, 0);
        ReportRow.Probe probe = new ReportRow.Probe("A-P", 131, 150, 0);
        ReportRow plus = new ReportRow("S", "A", new ReportRow.Site(101, 200, 100, "r", "", '+'), binding, binding,
                probe, ReportRow.Source.ASSEMBLY);
        assertEquals(new ReadVersions.Span(30, 50), ReadLevelCaller.probeSpan(plus));
        // A site found but refused (a product without the probe) is judged as well.
        ReportRow refused = new ReportRow("S", "A", plus.site(), binding, binding,
                new ReportRow.Probe("A-P", 131, 150, 2, 20, Double.NaN, false), ReportRow.Source.ASSEMBLY);
        assertEquals(new ReadVersions.Span(30, 50), ReadLevelCaller.probeSpan(refused));
        // On the minus strand the product reads from 200 down: the site is at 50-69 of it.
        ReportRow minus = new ReportRow("S", "A", new ReportRow.Site(101, 200, 100, "r", "", '-'), binding, binding,
                probe, ReportRow.Source.ASSEMBLY);
        assertEquals(new ReadVersions.Span(50, 70), ReadLevelCaller.probeSpan(minus));
        // No probe, or one without a site in the product: nothing to judge.
        assertNull(ReadLevelCaller.probeSpan(new ReportRow("S", "A", plus.site(), binding, binding, null,
                ReportRow.Source.ASSEMBLY)));
        assertNull(ReadLevelCaller.probeSpan(new ReportRow("S", "A", plus.site(), binding, binding,
                ReportRow.Probe.notDetected("A-P"), ReportRow.Source.ASSEMBLY)));
    }
}
