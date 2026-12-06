package ca.canada.inspection.pcr;

import ca.canada.inspection.model.NearMiss;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.FastqDiagnostics.Assembly;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics.ReadsWithOligo;
import ca.canada.inspection.pcr.FastqDiagnostics.Status;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadCall;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;
import ca.canada.inspection.report.FastqDiagnosticsReport;
import ca.canada.inspection.util.SequenceFileUtils;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static ca.canada.inspection.pcr.TestHits.PRIMER_20;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastqDiagnosticsTest {

    private static final AmpliconOptions DEFAULTS = AmpliconOptions.defaults();
    /** With the flag line of 3.1.0 (3): off by default since 3.1.1, asked for by the call's tests. */
    private static final AmpliconOptions FLAGGING = AmpliconOptions.builder().threePrimeFlagPenalty(3).build();
    private static final PrimerPanel PRIMERS = PrimerPanel.of(Map.of(
            "assay-F", PRIMER_20, "assay-R", PRIMER_20, "assay-P", PRIMER_20));
    private static final Map<String, Long> ALL_IN_READS = Map.of("assay-F", 50L, "assay-R", 54L, "assay-P", 64L);

    @TempDir
    Path tempDir;

    private static Sample fastqSample() {
        Sample sample = new Sample("reads");
        sample.setFileType(Sample.FileType.FASTQ);
        return sample;
    }

    /**
     * Evidence with oligos in reads (that many distinct reads per oligo, no read shared
     * between oligos), no read-level call, reads able to hold amplicons up to 240 bp.
     */
    private static ReadEvidence noReadCall(Map<String, Long> readsPerOligo) {
        Map<String, Set<String>> ids = new HashMap<>();
        readsPerOligo.forEach((oligo, count) -> ids.put(oligo,
                IntStream.range(0, count.intValue()).mapToObj(i -> oligo + "#" + i).collect(Collectors.toSet())));
        return new ReadEvidence(ids, Map.of(), Map.of("assay", 240));
    }

    private static List<Finding> assess(Sample sample, ReadEvidence evidence, Map<String, Integer> lengths) {
        return FastqDiagnostics.assess(sample, PRIMERS, DEFAULTS, evidence, lengths);
    }

    @Test
    void assayReportedOnTheAssemblyIsNotListed() {
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 281));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));

        assertTrue(assess(sample, noReadCall(ALL_IN_READS), Map.of()).isEmpty());
    }

    @Test
    void aMiniAssemblyWhoseOnlyProductIsAThreePrimeMismatchSaysSo() {
        // Since 3.1: the contig's forward site is flagged (its last base); the product is in the report as a 3'
        // mismatch. It read NO_VALID_PAIR ("both primers share a contig but form no product") beside it.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101, PRIMER_20.substring(0, 19) + "A",
                PRIMER_20));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 281));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));

        Finding finding = FastqDiagnostics.assess(sample, PRIMERS, FLAGGING, noReadCall(ALL_IN_READS), Map.of())
                .getFirst();
        assertEquals(Assembly.THREE_PRIME_PRODUCT, finding.assembly());
        assertEquals("contig(s): contig_0, 3' penalty 3 (a 3' mismatch in the report)", finding.assemblyDetail());
    }

    @Test
    void assayWithoutOligosInReadsIsAnOrdinaryNegative() {
        assertTrue(assess(fastqSample(), noReadCall(Map.of()), Map.of()).isEmpty());
    }

    private static ReadEvidence readsWithAmplicon(int count) {
        Sample reads = readsSample();
        Map<String, Integer> lengths = new java.util.HashMap<>();
        for (int i = 1; i <= count; i++) {
            String read = "read_" + i;
            lengths.put(read, 101);
            reads.hits().add("assay-F", TestHits.plusHit("assay-F", read, 11));
            reads.hits().add("assay-R", TestHits.minusHit("assay-R", read, 61));
            reads.hits().add("assay-P", TestHits.plusHit("assay-P", read, 35));
        }
        return TestEvidence.evaluate(reads, lengths, PRIMERS, DEFAULTS);
    }

    @Test
    void readLevelCallIsCalledFromReads() {
        Finding finding = assess(fastqSample(), readsWithAmplicon(2), Map.of()).getFirst();

        assertEquals(Status.CALLED_FROM_READS, finding.status());
        assertEquals(Assembly.NOT_ASSEMBLED, finding.assembly());
        assertEquals(new ReadsWithOligo(2, 2, 2), finding.readsWithOligo());
        assertTrue(finding.readDetail().contains("2 of 2 informative read(s) (100%), size(s) 70 bp"),
                finding.readDetail());
    }

    @Test
    void readLevelCallBelowSupportThresholdIsWeak() {
        Finding finding = assess(fastqSample(), readsWithAmplicon(1), Map.of()).getFirst();

        assertEquals(Status.WEAK_READ_SUPPORT, finding.status());
        assertTrue(finding.readDetail().contains("needs at least 2 reads"), finding.readDetail());
    }

    @Test
    void productTheAssemblyReportsAtAnotherSizeOnlyIsStillCalledFromReads() {
        // The assembly holds the assay only where both primers land elsewhere (181 bp);
        // the reads hold the 70 bp product. Both belong in the report.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 262));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));
        ReadEvidence evidence = readsWithAmplicon(3);

        Finding finding = assess(sample, evidence, Map.of()).getFirst();

        assertEquals(Status.CALLED_FROM_READS, finding.status());
        assertEquals(Assembly.OTHER_PRODUCT_ONLY, finding.assembly());
        assertEquals("reports 181 bp only", finding.assemblyDetail());
        assertTrue(finding.readDetail().startsWith("complete amplicon in 3 of 3 informative read(s) (100%), size(s) 70 bp"),
                finding.readDetail());
        assertEquals(1, ReadLevelCaller.missingFromAssembly(evidence.products("assay"), Set.of(181)).size());
    }

    @Test
    void productTheAssemblyAlreadyReportsIsNotRepeated() {
        // 72 bp on a contig, 70 bp in reads: one product, give or take a length variant.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 153));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 125));
        ReadEvidence evidence = readsWithAmplicon(3);

        assertTrue(assess(sample, evidence, Map.of()).isEmpty());
        assertTrue(ReadLevelCaller.missingFromAssembly(evidence.products("assay"), Set.of(72)).isEmpty());
    }

    @Test
    void productTheAssemblyReportsWithLessPairedPrimerSitesIsCalledFromReadsToo() {
        // The contig starts inside the forward primer: its 3 first bases lie before the contig,
        // which --5p-truncation lets through, so the contig gives the 70 bp product with 3 primer
        // bases unpaired. The reads hold it with every primer base paired: their call is reported
        // too, not hidden behind the contig's (a 61 bp contig did that to a 72 bp PCN product).
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.truncatedPlusHit("assay-F", "contig_0", 1, 4, 20, PRIMER_20));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 22));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 48));
        ReadEvidence evidence = readsWithAmplicon(3);
        ReportRow assembled = Products.of(sample, PRIMERS, DEFAULTS).getFirst();
        assertEquals(70, assembled.size());
        assertEquals(3, assembled.forwardUnpaired());

        Finding finding = assess(sample, evidence, Map.of()).getFirst();

        assertEquals(Status.CALLED_FROM_READS, finding.status());
        assertEquals(Assembly.LESS_PAIRED_SITES, finding.assembly());
        assertEquals("reports 70 bp, with primer sites that pair less well than the reads'", finding.assemblyDetail());
        List<ReportRow> rows = ReadLevelCaller.reportRows(sample, PRIMERS, DEFAULTS, evidence);
        assertEquals(1, rows.size());
        assertEquals(0, rows.getFirst().forwardUnpaired());
        assertTrue(rows.getFirst().contigDescription()
                .contains("in the mini-assembly only with primer sites that pair less well"),
                rows.getFirst().contigDescription());
    }

    @Test
    void weakProductIsNotAddedToAnAssayTheAssemblyReports() {
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 262));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));

        assertTrue(assess(sample, readsWithAmplicon(1), Map.of()).isEmpty(), "one read is not a call");
    }

    @Test
    void detailListsEachProductAndTheReadsCarryingAPrimerElsewhere() {
        ReadCall weak = new ReadCall("assay", 16, 63, 554, TestRows.any(), Set.of(100), 0.3);
        ReadEvidence evidence = new ReadEvidence(Map.of("assay-F", Set.of("read_1"), "assay-R", Set.of("read_2")),
                Map.of("assay", List.of(weak)), Map.of("assay", 240));

        Finding finding = assess(fastqSample(), evidence, Map.of()).getFirst();

        // Enough reads to list the product, a minority of those that could hold it: reported, labelled (it was
        // not reported, "seen in too few reads").
        assertEquals(Status.MINORITY_PRODUCT, finding.status());
        assertEquals("complete amplicon in 16 of 63 informative read(s) (25.3%), size(s) 100 bp, a minority product:"
                + " a read-level call needs at least 2 reads or read pairs and 30% of informative reads;"
                + " 554 more read(s) carry a primer elsewhere in the genome; the reads were not extended for"
                + " it: a longer product was not looked for (to look for one, declare its size with size= and"
                + " give --read-extension target)", finding.readDetail());
        // The default mode extends no assay whose product a read holds, a minority or not: said, with the way to
        // look for the size an assay declares. Not said where the reads were extended, nor where they hold the
        // declared size.
        assertTrue(FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, evidence, Map.of(),
                Map.of("assay", extensionOutcome())).getFirst().readDetail().endsWith("elsewhere in the genome"));
        assertEquals("; the reads were not extended for it: a longer product was not looked for"
                + " (--read-extension target looks for the declared size)", FastqDiagnostics.notExtended("assay",
                List.of(weak), ExpectedSizes.fromHeaders(Map.of("assay-F", "size=1074"))));
        assertEquals("", FastqDiagnostics.notExtended("assay", List.of(weak),
                ExpectedSizes.fromHeaders(Map.of("assay-F", "size=100"))));
        // One read is not enough to list a product, whatever its share.
        ReadCall one = new ReadCall("assay", 1, 2, 0, TestRows.any(), Set.of(100), 0.3);
        Finding single = assess(fastqSample(), new ReadEvidence(evidence.readsWithOligo(),
                Map.of("assay", List.of(one)), evidence.checkableLength()), Map.of()).getFirst();
        assertEquals(Status.WEAK_READ_SUPPORT, single.status());
        assertEquals("complete amplicon in 1 of 2 informative read(s) (50%), size(s) 100 bp;"
                + " a read-level call needs at least 2 reads or read pairs and 30% of informative reads; the reads"
                + " were not extended for it: a longer product was not looked for (to look for one, declare"
                + " its size with size= and give --read-extension target)", single.readDetail());

        // The same product in most reads without its probe: it is in the report, not detected. What too few reads
        // hold is the product with its probe, and the detail says which is which.
        ReadCall withoutProbe = new ReadCall("assay", 47, 63, 554,
                TestRows.any().withProbe(ReportRow.Probe.notDetected("assay-P")), Set.of(100), 0.3);
        Finding both = assess(fastqSample(), new ReadEvidence(evidence.readsWithOligo(), evidence.calls(),
                evidence.checkableLength(), Map.of("assay", List.of(withoutProbe))), Map.of()).getFirst();
        assertEquals(Status.MINORITY_PRODUCT, both.status());
        assertTrue(both.readDetail().startsWith("with its probe, complete amplicon in 16 of 63 informative read(s)"),
                both.readDetail());
        assertTrue(both.readDetail().endsWith("; reads hold a product of 100 bp (47 of 63 informative read(s) (75%)),"
                + " without an accepted site of its probe: not detected; the reads were not extended for it: a"
                + " longer product was not looked for (to look for one, declare its size with size= and give"
                + " --read-extension target)"), both.readDetail());

        // The other way round (M6): most reads hold the product with its probe, which is called, and a few hold
        // it without. Those few are listed, a minority product, and do not make the assay "not detected": the
        // status stays the call's, and the detail says which version is which.
        ReadCall called = new ReadCall("assay", 17, 21, 0, TestRows.any(), Set.of(100), 0.3);
        ReadCall fewWithout = new ReadCall("assay", 4, 21, 0,
                TestRows.any().withProbe(ReportRow.Probe.notDetected("assay-P")), Set.of(100), 0.3);
        Finding positive = assess(fastqSample(), new ReadEvidence(evidence.readsWithOligo(),
                Map.of("assay", List.of(called)), evidence.checkableLength(), Map.of("assay", List.of(fewWithout))),
                Map.of()).getFirst();
        assertEquals(Status.CALLED_FROM_READS, positive.status());
        assertEquals("with its probe, complete amplicon in 17 of 21 informative read(s) (81%), size(s) 100 bp; reads"
                + " hold a product of 100 bp (4 of 21 informative read(s) (19%)), a minority product, without an"
                + " accepted site of its probe: not detected", positive.readDetail());

        // A reportable product comes first; a weak one is listed after it.
        ReadCall strong = new ReadCall("assay", 1553, 1799, 0, TestRows.any(), Set.of(258, 266, 267), 0.3);
        ReadCall offTarget = new ReadCall("assay", 3, 3924, 0, TestRows.any(), Set.of(119), 0.3);
        evidence = new ReadEvidence(Map.of("assay-F", Set.of("read_1"), "assay-R", Set.of("read_2")),
                Map.of("assay", List.of(offTarget, strong)), Map.of("assay", 240));

        finding = assess(fastqSample(), evidence, Map.of()).getFirst();

        assertEquals(Status.CALLED_FROM_READS, finding.status());
        assertEquals("complete amplicon in 1553 of 1799 informative read(s) (86%), size(s) 258,266,267 bp;"
                + " also complete amplicon in 3 of 3924 informative read(s) (0%), size(s) 119 bp, a minority product",
                finding.readDetail());
    }

    @Test
    void primersInReadsWithoutCompleteAmpliconAreNotInReads() {
        Finding finding = assess(fastqSample(), noReadCall(ALL_IN_READS), Map.of()).getFirst();

        assertEquals(Status.NOT_IN_READS, finding.status());
        assertEquals(Assembly.NOT_ASSEMBLED, finding.assembly());
        assertEquals(240, finding.checkableLength());
        assertTrue(finding.readDetail().contains("up to 240 bp"), finding.readDetail());
        assertTrue(finding.assemblyDetail().contains("assay-F and assay-R"), finding.assemblyDetail());
    }

    private static final PairSupport.Verdict PAIRS_SUPPORT_IT = new PairSupport.Verdict(PairSupport.Kind.SUPPORTED,
            true, 300, 9, 191, 14, 0, 0, 0, 0, 40);

    /** What extending reads for {@code assay} showed: products as {size, forward-closing, reverse-closing}. */
    private static ReadExtensionCaller.Outcome extensionOutcome(int[]... products) {
        List<ReadExtensionCaller.Product> list = new java.util.ArrayList<>();
        for (int[] product : products) {
            list.add(new ReadExtensionCaller.Product("assay", product[0], Set.of(product[0]), product[1], 150,
                    product[2], 150, TestRows.any(), PAIRS_SUPPORT_IT));
        }
        return new ReadExtensionCaller.Outcome("assay", 150, 150, 2000, list);
    }

    @Test
    void productClosedByExtendedReadsIsCalledByExtension() {
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", extensionOutcome(new int[]{1074, 142, 145}, new int[]{1303, 0, 1}))).getFirst();

        assertEquals(Status.CALLED_BY_EXTENSION, finding.status());
        assertEquals(Assembly.NOT_ASSEMBLED, finding.assembly());
        assertEquals("no complete amplicon in the reads, which could hold amplicons up to 240 bp; reads extended"
                + " through the reads baited in rounds hold a product of 1074 bp (142 of 150 forward-seeded and 145 of 150"
                + " reverse-seeded reads); too few to report: 1303 bp in 0 of 150 forward-seeded and 1 of 150"
                + " reverse-seeded reads", finding.readDetail());
        assertTrue(finding.message().contains("called by extending reads"), finding.message());
    }

    @Test
    void aProductTheSampleHoldsWithoutItsProbeIsSaidNotDetectedNotAbsent() {
        ReportRow withoutProbe = TestRows.any().withProbe(ReportRow.Probe.notDetected("assay-P"));

        // The extended reads hold it, closed and confirmed by the read pairs: up to 2.x "neither a read nor the
        // extended reads hold a complete amplicon". The product is reported, not detected; the assay is not called.
        ReadExtensionCaller.Outcome extended = new ReadExtensionCaller.Outcome("assay", 150, 150, 2000,
                List.of(new ReadExtensionCaller.Product("assay", 1074, Set.of(1074), 142, 150, 145, 150, withoutProbe,
                        PAIRS_SUPPORT_IT)));
        Finding byExtension = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of(), Map.of("assay", extended)).getFirst();
        assertEquals(Status.PRODUCT_NOT_DETECTED, byExtension.status());
        assertTrue(!byExtension.status().isCalled() && !byExtension.status().isWithheld());
        assertEquals("reads extended through the reads baited in rounds hold a product of 1074 bp (142 of 150"
                + " forward-seeded and 145 of 150 reverse-seeded reads), without an accepted site of its probe:"
                + " not detected", byExtension.readDetail());

        // The reads hold it: up to 2.x "no read holds a complete amplicon".
        ReadEvidence reads = new ReadEvidence(noReadCall(ALL_IN_READS).readsWithOligo(), Map.of(),
                Map.of("assay", 240), Map.of("assay", List.of(new ReadLevelCaller.ReadCall("assay", 5, 5, 0,
                withoutProbe, Set.of(131), 0.3))));
        Finding inReads = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, reads, Map.of()).getFirst();
        assertEquals(Status.PRODUCT_NOT_DETECTED, inReads.status());
        assertEquals("reads hold a product of 131 bp (5 of 5 informative read(s) (100%)), without an accepted site of"
                + " its probe: not detected", inReads.readDetail());

        // The mini-assembly holds it.
        Sample assembled = fastqSample();
        assembled.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        assembled.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 161));
        Finding inAssembly = FastqDiagnostics.assess(assembled, PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of("contig1", 400)).getFirst();
        assertEquals(Status.PRODUCT_NOT_DETECTED, inAssembly.status());
        assertEquals("the mini-assembly holds a product of 70 bp, without an accepted site of its probe: not detected", inAssembly.readDetail());

        // The HTML report's cell is "no product" for the assay; its note says a product was found.
        assertEquals(AssayVerdict.Kind.NONE, AssayVerdict.of("assay", 0, Set.of(),
                ca.canada.inspection.pcr.ExpectedSizes.NONE, byExtension, null).kind());
    }

    @Test
    void aProductWithoutItsProbeNeitherWithholdsACallNorAnswersWhatTheReadsCouldNotShow() {
        ReportRow withoutProbe = TestRows.any().withProbe(ReportRow.Probe.notDetected("assay-P"));

        // Closed by the extended reads without the probe, and not confirmed by the read pairs: no call of the
        // assay was withheld (it read "not confirmed by read pairs", an inconclusive cell).
        ReadExtensionCaller.Outcome unconfirmed = new ReadExtensionCaller.Outcome("assay", 150, 150, 2000,
                List.of(new ReadExtensionCaller.Product("assay", 1074, Set.of(1074), 142, 150, 145, 150, withoutProbe,
                        new PairSupport.Verdict(PairSupport.Kind.UNSUPPORTED_WINDOW, true, 300, 1, 191, 14, 0, 0, 0,
                                0, 30))));
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of(), Map.of("assay", unconfirmed)).getFirst();
        // The reads have not settled the assay: an extension the pairs do not confirm may be a wrong turn. As
        // with its probe, "not confirmed by read pairs"; its detail says the product lacks the probe.
        assertTrue(finding.status().isWithheld(), finding.status().toString());
        assertEquals(Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, finding.status());
        // It has no row, and its detail says so and why: not the words of a product reported without its probe.
        assertTrue(finding.readDetail().contains("extended reads hold a product of 1074 bp (142 of 150 forward-seeded"
                + " and 145 of 150 reverse-seeded reads), without an accepted site of its probe, not reported: "),
                finding.readDetail());
        assertTrue(!finding.readDetail().contains("reads extended through the reads baited in rounds hold"),
                finding.readDetail());

        // The assay declares a product of 1,500 bp, longer than a read can hold: not checkable from the reads. The
        // mini-assembly holds another product, of 70 bp, without the probe: that does not make the 1,500 bp one
        // absent. The status stands, and says of the other product too.
        PrimerPanel sized = PrimerPanel.of(PRIMERS.sequences(), ExpectedSizes.fromHeaders(Map.of("assay-F",
                "size=1500")));
        Sample assembled = fastqSample();
        assembled.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        assembled.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 161));
        Finding unchecked = FastqDiagnostics.assess(assembled, sized, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of("contig1", 400)).getFirst();
        assertEquals(Status.NOT_IN_READS, unchecked.status());
        assertTrue(unchecked.readDetail().endsWith("the mini-assembly holds a product of 70 bp, without an accepted"
                + " site of its probe: not detected"), unchecked.readDetail());
        assertEquals(AssayVerdict.Kind.UNCHECKED, AssayVerdict.of("assay", 0, Set.of(), sized.expectedSizes(),
                unchecked, null).kind());
        // The product without its probe is the declared one (70 bp): it is found, and the status says so, not that
        // the reads could not have shown it.
        Sample whole = fastqSample();
        whole.hits().add("assay-F", TestHits.plusHit("assay-F", "contig1", 111));
        whole.hits().add("assay-R", TestHits.minusHit("assay-R", "contig1", 1591));
        Finding found = FastqDiagnostics.assess(whole, sized, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of("contig1", 2000)).getFirst();
        assertEquals(Status.PRODUCT_NOT_DETECTED, found.status());
        assertEquals("the mini-assembly holds a product of 1500 bp, without an accepted site of its probe: not"
                + " detected", found.readDetail());
        // The mini-assembly reports it: its column says so, not that no two primer sites pair.
        assertEquals(FastqDiagnostics.Assembly.PRODUCT_WITHOUT_PROBE, found.assembly());
        assertEquals("contig(s): contig1", found.assemblyDetail());
        // Without a declared size the same sample is a plain negative, and the status says the product is there.
        assertEquals(Status.PRODUCT_NOT_DETECTED, FastqDiagnostics.assess(assembled, PRIMERS, DEFAULTS,
                noReadCall(ALL_IN_READS), Map.of("contig1", 400)).getFirst().status());
    }

    @Test
    void primersTheExtensionDidNotJoinAreNotClosedByExtension() {
        Finding none = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", extensionOutcome())).getFirst();

        assertEquals(Status.NOT_CLOSED_BY_EXTENSION, none.status());
        assertEquals("no complete amplicon in the reads, which could hold amplicons up to 240 bp; extending 150"
                + " forward-seeded and 150 reverse-seeded read(s) through the reads baited in rounds, by up to 2000 bases each"
                + " way, gave no product held by at least 2 extended reads seeded from one primer",
                none.readDetail());

        // Held by one extended read of each side: still a negative, and the detail says what was seen.
        Finding oneEach = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of(), Map.of("assay", extensionOutcome(new int[]{447, 1, 1}))).getFirst();
        assertEquals(Status.NOT_CLOSED_BY_EXTENSION, oneEach.status());
        assertTrue(oneEach.readDetail().endsWith("; too few to report: 447 bp in 1 of 150 forward-seeded and 1 of 150"
                + " reverse-seeded reads"), oneEach.readDetail());
        // Two from the reverse side alone close it (since 0.15.3): called, the read pairs confirming it.
        Finding oneSided = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS),
                Map.of(), Map.of("assay", extensionOutcome(new int[]{447, 0, 2}))).getFirst();
        assertEquals(Status.CALLED_BY_EXTENSION, oneSided.status());
    }

    @Test
    void productAddedByExtensionToAnAssayTheAssemblyReportsElsewhereIsListed() {
        // Target mode: the assembly reports 181 bp; the extended reads add a 1074 bp product.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 262));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));
        ReadExtensionCaller.Product found = new ReadExtensionCaller.Product("assay", 1074, Set.of(1074), 12, 150,
                9, 150, TestRows.any(), PAIRS_SUPPORT_IT);
        ReadExtensionCaller.Product again = new ReadExtensionCaller.Product("assay", 183, Set.of(183), 40, 150,
                38, 150, TestRows.any(), PAIRS_SUPPORT_IT);

        Finding finding = FastqDiagnostics.assess(sample, PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 150, 150, 2000, List.of(again, found),
                        Set.of(181)))).getFirst();

        assertEquals(Status.CALLED_BY_EXTENSION, finding.status());
        assertEquals(Assembly.OTHER_PRODUCT_ONLY, finding.assembly());
        assertEquals("reports 181 bp only", finding.assemblyDetail());
        assertEquals("reads extended through the reads baited in rounds hold a product of 1074 bp (12 of 150 forward-seeded and"
                + " 9 of 150 reverse-seeded reads)", finding.readDetail());

        // Nothing new from the extension: the assay is reported already, and nothing needs explaining.
        assertTrue(FastqDiagnostics.assess(sample, PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 150, 150, 2000, List.of(again),
                        Set.of(181)))).isEmpty());
    }

    @Test
    void weakReadsAndAProductTheExtensionAddsAreCalledByExtension() {
        // One read holds the 70 bp product (too few to call), and the extended reads add one of 1074 bp,
        // which the report gets: the assay is called, by the extension, not "weak read support".
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, readsWithAmplicon(1), Map.of(),
                Map.of("assay", extensionOutcome(new int[]{1074, 142, 145}))).getFirst();

        assertEquals(Status.CALLED_BY_EXTENSION, finding.status());
        assertTrue(finding.readDetail().startsWith("reads extended through the reads baited in rounds hold a product of 1074 bp"),
                finding.readDetail());
    }

    @Test
    void aProductTheAssemblyLacksThatTheReadPairsDoNotSupportIsWithheld() {
        // The assembly reports 181 bp; the extended reads hold 727 bp, which no read pair spans one window
        // of: the finding says why it is not reported, beside the size the assembly reports.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 262));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));
        ReadExtensionCaller.Product wrongTurn = new ReadExtensionCaller.Product("assay", 727, Set.of(727), 44, 52,
                37, 46, TestRows.any(), new PairSupport.Verdict(PairSupport.Kind.UNSUPPORTED_WINDOW, true, 300, 1, 191, 14,
                0, 0, 0, 0, 30));

        Finding finding = FastqDiagnostics.assess(sample, PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 52, 46, 2000, List.of(wrongTurn),
                        Set.of(181)))).getFirst();

        assertEquals(Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, finding.status());
        assertEquals(Assembly.OTHER_PRODUCT_ONLY, finding.assembly());
        assertEquals("reports 181 bp only", finding.assemblyDetail());
    }

    @Test
    void aProductOfOnePrimerAloneInTheReportIsNamedBesideTheFinding() {
        // The mini-assembly holds assay-F on both strands, facing: the report has an assay row, a product of
        // the forward primer alone, while the finding said no read carries the reverse primer, and no more.
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        sample.hits().add("assay-F", TestHits.minusHit("assay-F", "contig_0", 581));
        sample.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 300));

        Finding finding = FastqDiagnostics.assess(sample, PRIMERS, DEFAULTS, noReadCall(Map.of("assay-F", 20L)),
                Map.of("contig_0", 2000), Map.of()).getFirst();

        assertEquals(Status.PARTIAL_BAIT, finding.status());
        assertTrue(finding.assemblyDetail().endsWith("; the report's 500 bp product is of one primer alone (not the"
                + " designed pair)"), finding.assemblyDetail());
    }

    @Test
    void productTheReadPairsDoNotSupportIsWithheldWithTheReason() {
        // A wrong turn through a repeat: closed from both sides, but no read pair spans one window.
        ReadExtensionCaller.Product wrongTurn = new ReadExtensionCaller.Product("assay", 727, Set.of(727), 44, 52,
                37, 46, TestRows.any(), new PairSupport.Verdict(PairSupport.Kind.UNSUPPORTED_WINDOW, true, 300, 1, 191, 14,
                0, 0, 0, 0, 30));
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 52, 46, 2000, List.of(wrongTurn)))).getFirst();

        assertEquals(Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, finding.status());
        assertEquals("no complete amplicon in the reads, which could hold amplicons up to 240 bp; extended reads hold"
                + " a product of 727 bp (44 of 52 forward-seeded and 37 of 46 reverse-seeded reads), not reported:"
                + " the 300-base window at 191-490 is held by 1 read pair, against 14 for the median window",
                finding.readDetail());
        assertTrue(finding.message().contains("read pairs do not support the product; not reported"));

        // Too few pairs to tell is the same status, with its own reason.
        ReadExtensionCaller.Product thin = wrongTurn.withSupport(new PairSupport.Verdict(
                PairSupport.Kind.TOO_FEW_PAIRS, true, 100, 0, 0, 2, 0, 0, 0, 0, 5));
        Finding tooFew = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 52, 46, 2000, List.of(thin)))).getFirst();
        assertEquals(Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, tooFew.status());
        assertTrue(tooFew.readDetail().endsWith("not reported: too few read pairs to verify it: the median 100-base"
                + " window is held by 2, 10 needed"), tooFew.readDetail());
    }

    @Test
    void productThroughARepeatLongerThanTheReadPairsIsWithheldAsUnresolved() {
        ReadExtensionCaller.Product through = new ReadExtensionCaller.Product("assay", 1047, Set.of(1047), 40, 50,
                38, 50, TestRows.any(), new PairSupport.Verdict(PairSupport.Kind.UNRESOLVED_REPEAT, true, 250, 5, 310, 10,
                228, 827, 16, 10, 50));
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("assay", new ReadExtensionCaller.Outcome("assay", 50, 50, 2000, List.of(through)))).getFirst();

        assertEquals(Status.EXTENSION_THROUGH_UNRESOLVED_REPEAT, finding.status());
        assertTrue(finding.readDetail().endsWith("extended reads hold a product of 1047 bp (40 of 50 forward-seeded and"
                + " 38 of 50 reverse-seeded reads), not reported: bases 228-827 are a repeat with another copy in the"
                + " sample (16 reads of that copy enter the product there and 10 leave it), longer than the 250-base"
                + " window the read pairs can verify: a real product and a wrong turn look the same there"),
                finding.readDetail());
    }

    @Test
    void withoutAnExtensionOutcomeTheStatusAndWordingAreUnchanged() {
        // The extension was off, or ran for other assays only.
        Finding finding = FastqDiagnostics.assess(fastqSample(), PRIMERS, DEFAULTS, noReadCall(ALL_IN_READS), Map.of(),
                Map.of("other", extensionOutcome(new int[]{1074, 5, 5}))).getFirst();

        assertEquals(Status.NOT_IN_READS, finding.status());
        assertEquals("no complete amplicon in the reads; reads carrying the primers could hold amplicons up to 240 bp,"
                + " so longer amplicons cannot be ruled out", finding.readDetail());
    }

    @Test
    void primersOnDifferentContigsAreSplitWithDistanceToContigEnd() {
        // Mirrors ERR2938678 in #7: forward primer 19 bp from the end of contig_6,
        // reverse primer 14 bp into contig_60.
        String contig6 = "contig_6,len=1534,cov=26.3";
        String contig60 = "contig_60,len=439,cov=53.2";
        Sample sample = fastqSample();
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", contig6, 1496));    // ends at 1515
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", contig60, 15));    // starts at 15

        Finding finding = assess(sample, noReadCall(ALL_IN_READS), Map.of(contig6, 1534, contig60, 439)).getFirst();

        assertEquals(Assembly.SPLIT_ACROSS_CONTIGS, finding.assembly());
        assertTrue(finding.assemblyDetail().contains(
                "assay-F contig_6:1496-1515(+), 19 bp to contig end (contig 1534 bp)"), finding.assemblyDetail());
        assertTrue(finding.assemblyDetail().contains(
                "assay-R contig_60:15-34(-), 14 bp to contig end (contig 439 bp)"), finding.assemblyDetail());
    }

    @Test
    void aHitOnACircleHasNoContigEndToMeasure() {
        // A self-loop of 1,500 bases (1,502 written): the forward site across its origin, at 1,491-1,510, read
        // "-8 bp to contig end"; the reverse primer on another contig.
        String loop = "contig_3,len=1502,class=long/medium/self-loop";
        String other = "contig_60,len=439,cov=53.2";
        Sample sample = fastqSample();
        sample.hits().circular(loop, 1500);
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", loop, 1491));
        sample.hits().add("assay-R", TestHits.minusHit("assay-R", other, 15));

        Finding finding = assess(sample, noReadCall(ALL_IN_READS), Map.of(loop, 1502, other, 439)).getFirst();

        assertTrue(finding.assemblyDetail().contains("assay-F contig_3:1491-10(+), on a circle of 1500 bp"),
                finding.assemblyDetail());
        assertTrue(finding.assemblyDetail().contains("assay-R contig_60:15-34(-), 14 bp to contig end"),
                finding.assemblyDetail());
    }

    @Test
    void primersOnOneContigWithoutValidAmpliconAreNoValidPair() {
        Sample sample = fastqSample();
        // Same strand: cannot amplify.
        sample.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0,len=900", 101));
        sample.hits().add("assay-R", TestHits.plusHit("assay-R", "contig_0,len=900", 400));

        Finding finding = assess(sample, noReadCall(ALL_IN_READS), Map.of()).getFirst();

        assertEquals(Assembly.NO_VALID_PAIR, finding.assembly());
        assertTrue(finding.assemblyDetail().contains("contig_0"));
    }

    @Test
    void onlyOnePrimerInReadsIsPartialBait() {
        Finding finding = assess(fastqSample(), noReadCall(Map.of("assay-F", 12L)), Map.of()).getFirst();

        assertEquals(Status.PARTIAL_BAIT, finding.status());
        assertTrue(finding.readDetail().contains("reverse"));

        // Only the probe in the reads: both primers are missing, not the forward one only.
        Finding probeOnly = assess(fastqSample(), noReadCall(Map.of("assay-P", 2L)), Map.of()).getFirst();
        assertEquals("no read carries a site of the forward or the reverse primer that the rules accept, only of the"
                + " probe", probeOnly.readDetail());
        Finding forwardOnly = assess(fastqSample(), noReadCall(Map.of("assay-F", 2L, "assay-P", 2L)), Map.of()).getFirst();
        assertEquals(Status.PARTIAL_BAIT, forwardOnly.status());
        assertEquals("no read carries a site of the reverse primer that the rules accept", forwardOnly.readDetail());
    }

    @Test
    void partialBaitPointsAtASiteTheRulesReject() {
        // The reverse primer is in the reads, but its site melts too low: the mini-assembly holds it, rejected.
        Sample sample = fastqSample();
        sample.hits().nearMiss("assay-R", NearMiss.of(TestHits.plusHit("assay-R", "contig_0,len=900", 400), 54.5, 0));

        Finding finding = assess(sample, noReadCall(Map.of("assay-F", 12L)), Map.of()).getFirst();

        assertEquals(Status.PARTIAL_BAIT, finding.status());
        assertEquals("no read carries a site of the reverse primer that the rules accept; the mini-assembly holds a"
                + " site the rules reject (the no-product report gives it and why)", finding.readDetail());
    }

    @Test
    void onlyARejectedSiteThatLooksLikeTheOligosIsNamed() {
        // A chance BLAST match of a few bases is not a site of the oligo: the hint named one in every PARTIAL_BAIT.
        String fiveOff = "TTTTT" + PRIMER_20.substring(5);
        String oneOff = PRIMER_20.substring(0, 18) + (PRIMER_20.charAt(18) == 'A' ? 'C' : 'A') + PRIMER_20.charAt(19);
        Map<String, NearMiss> misses = Map.of(
                "a-F", NearMiss.of(TestHits.plusHit("a-F", "c", 100), 47.0, 0, 55),   // 8 °C below 55: named
                "b-F", NearMiss.of(TestHits.plusHit("b-F", "c", 100), 30.0, 0, 55),   // far below: a chance match
                "c-F", NearMiss.failingThreePrimeRule(TestHits.plusHit("c-F", "c", 100, oneOff, PRIMER_20), 4, 55), // 3' SNP
                "d-F", NearMiss.failingThreePrimeRule(TestHits.plusHit("d-F", "c", 100, fiveOff, PRIMER_20), 6, 55));
        assertEquals(java.util.Set.of("a-F", "c-F"), FastqDiagnostics.likelySites(misses));
    }

    @Test
    void expandedDegenerateOligosCountEachReadOnce() {
        // read_2 matches both expansions of the degenerate forward primer: it is one read.
        PrimerPanel primers = PrimerPanel.of(Map.of("assay-F_0", PRIMER_20, "assay-F_1", PRIMER_20, "assay-R", PRIMER_20));
        ReadEvidence evidence = new ReadEvidence(Map.of(
                "assay-F_0", Set.of("read_1", "read_2"),
                "assay-F_1", Set.of("read_2", "read_3"),
                "assay-R", Set.of("read_4")), Map.of(), Map.of("assay", 240));
        List<Finding> findings = FastqDiagnostics.assess(fastqSample(), primers, DEFAULTS, evidence, Map.of());

        assertEquals(new ReadsWithOligo(3, 1, 0), findings.getFirst().readsWithOligo());
    }

    @Test
    void readsContigLengths() throws IOException {
        Path fasta = Files.writeString(tempDir.resolve("asm.fasta"),
                ">contig_0,len=12,cov=3.0\nACGTACGT\nACGT\n>contig_1 desc\nAC\n");
        assertEquals(Map.of("contig_0,len=12,cov=3.0", 12, "contig_1", 2), SequenceFileUtils.sequenceLengths(fasta));
    }

    @Test
    void writesHeaderEvenWithoutFindings() throws IOException {
        Path file = tempDir.resolve("diag.tsv");
        FastqDiagnosticsReport.write(file, List.of());
        assertEquals(List.of(FastqDiagnosticsReport.HEADER), Files.readAllLines(file));
    }

    static Sample readsSample() {
        Sample reads = new Sample("reads");
        return reads;
    }

    @Test
    void findingsAreWrittenOneRowEachWithoutTabsInTheirDetails() throws IOException {
        Path file = tempDir.resolve("fastq_diagnostics.tsv");
        Finding finding = new Finding("S1", "its", Status.NOT_IN_READS, Assembly.SPLIT_ACROSS_CONTIGS,
                new ReadsWithOligo(5, 4, 0), 300, "no read\tholds both", "contig_1\tcontig_2");

        FastqDiagnosticsReport.write(file, List.of(finding));

        assertEquals(List.of(FastqDiagnosticsReport.HEADER,
                        "S1\tits\tNOT_IN_READS\tSPLIT_ACROSS_CONTIGS\t5\t4\t0\t300\tno read holds both\tcontig_1 contig_2"),
                Files.readAllLines(file));
    }

    @Test
    void aDiagnosticsFileThatCannotBeWrittenSaysWhich() {
        Path file = tempDir.resolve("missing").resolve("fastq_diagnostics.tsv");

        java.io.UncheckedIOException error = org.junit.jupiter.api.Assertions.assertThrows(java.io.UncheckedIOException.class,
                () -> FastqDiagnosticsReport.write(file, List.of()));

        assertEquals("Unable to write FASTQ diagnostics: " + file, error.getMessage());
    }

    @Test
    void anAssayIsCalledFromReadsExactlyWhenTheReportGetsItsRows() {
        // The diagnostics and the report rows are decided apart (assess, ReadLevelCaller.reportRows):
        // "called from reads" with no row, or a row with no such finding, would contradict each other.
        Sample otherSize = fastqSample();
        otherSize.hits().add("assay-F", TestHits.plusHit("assay-F", "contig_0", 101));
        otherSize.hits().add("assay-R", TestHits.minusHit("assay-R", "contig_0", 262));
        otherSize.hits().add("assay-P", TestHits.plusHit("assay-P", "contig_0", 200));
        for (Sample sample : List.of(fastqSample(), otherSize)) {
            for (int reads = 1; reads <= 3; reads++) {
                ReadEvidence evidence = readsWithAmplicon(reads);
                boolean called = assess(sample, evidence, Map.of()).stream()
                        .anyMatch(finding -> finding.status() == Status.CALLED_FROM_READS);
                boolean rows = !ReadLevelCaller.reportRows(sample, PRIMERS, DEFAULTS, evidence).isEmpty();
                assertEquals(called, rows, reads + " read(s)");
            }
        }
    }
}
