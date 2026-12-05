package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.FastqDiagnostics;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics.Status;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastqDiagnosticsStageTest {

    @Test
    void everyStatusHasItsLinesInTheLog() {
        // The two logs name each status by hand: a status added to FastqDiagnostics and not here was left out of
        // QAlog.txt, which then said that no negative assay had its oligos in the reads.
        for (Status status : Status.values()) {
            Finding finding = new Finding("S", "a", status, FastqDiagnostics.Assembly.NOT_ASSEMBLED,
                    new FastqDiagnostics.ReadsWithOligo(1, 1, 0), 150, "detail", "");
            List<String> lines = new FastqDiagnosticsStage.Result(Path.of("diagnostics.tsv"), List.of(finding), List.of())
                    .qaLogLines();

            assertTrue(lines.size() >= 2, status + ": " + lines);
            assertFalse(lines.stream().anyMatch(line -> line.contains("no negative assay had its oligos")),
                    status + ": " + lines);
        }
    }

    @Test
    void anAssayWhoseMiniAssemblyHoldsAThreePrimeMismatchIsNoNegative() {
        // Since 3.1: whatever the reads say, its product is in the report, neither positive nor negative.
        Finding finding = new Finding("S", "a", Status.PARTIAL_BAIT, FastqDiagnostics.Assembly.THREE_PRIME_PRODUCT,
                new FastqDiagnostics.ReadsWithOligo(1, 0, 0), 150, "detail", "contig(s): c1, 3' penalty 2");
        FastqDiagnosticsStage.Result result = new FastqDiagnosticsStage.Result(Path.of("diagnostics.tsv"),
                List.of(finding), List.of());
        assertTrue(result.withStatus(Status.PARTIAL_BAIT).isEmpty());
        assertTrue(result.threePrimeOnContigs().contains(finding));
        List<String> qa = result.qaLogLines();
        assertFalse(qa.stream().anyMatch(line -> line.contains("negative assay")), qa.toString());
        assertTrue(qa.contains(FastqDiagnosticsStage.Result.threePrimeHeading(1)), qa.toString());
        assertTrue(qa.stream().anyMatch(line -> line.startsWith("  sample S, assay a")), qa.toString());
        List<String> log = result.logLines();
        assertTrue(log.stream().anyMatch(line -> line.startsWith("FASTQ mode: 1 assay(s) have, on the"
                + " mini-assembly, only a product the 3' rule alone refuses")), log.toString());

        // A product called from the reads, or withheld, keeps its own group: it is no negative either way.
        for (Status status : List.of(Status.CALLED_BY_EXTENSION, Status.WEAK_READ_SUPPORT)) {
            Finding called = new Finding("S", "a", status, FastqDiagnostics.Assembly.THREE_PRIME_PRODUCT,
                    new FastqDiagnostics.ReadsWithOligo(5, 5, 0), 150, "detail", "contig(s): c1, 3' penalty 2");
            FastqDiagnosticsStage.Result kept = new FastqDiagnosticsStage.Result(Path.of("diagnostics.tsv"),
                    List.of(called), List.of());
            assertTrue(kept.threePrimeOnContigs().isEmpty(), status.toString());
            assertTrue(kept.withStatus(status).contains(called), status.toString());
        }
    }
}
