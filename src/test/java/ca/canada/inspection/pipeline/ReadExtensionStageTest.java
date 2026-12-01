package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.PrimerId;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.model.Sample;
import ca.canada.inspection.util.SequenceFileUtils;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.FastqDiagnostics.Assembly;
import ca.canada.inspection.pcr.FastqDiagnostics.Finding;
import ca.canada.inspection.pcr.FastqDiagnostics.ReadsWithOligo;
import ca.canada.inspection.pcr.FastqDiagnostics.Status;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pcr.ReportRow;
import ca.canada.inspection.pcr.TestRows;
import ca.canada.inspection.pcr.ReadExtensionCaller.Outcome;
import ca.canada.inspection.pcr.ReadExtensionCaller.Seed;
import ca.canada.inspection.pcr.ReadLevelCaller.ReadEvidence;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReadExtensionStageTest {

    private static final String PRIMER = "ACGTACGTACGTACGTACGT";
    private static final PrimerPanel PRIMERS = PrimerPanel.of(Map.of("long-F", PRIMER, "long-R", PRIMER));

    @TempDir
    Path dir;

    @Test
    void seedsAreWrittenUnderTheirOwnIdsOncePerAssayTheyServe() throws IOException {
        Path reads = Files.writeString(dir.resolve("reads.fasta"),
                ">read_0 a/1\nAAAA\n>read_1 a/2\nCCCC\n>read_2 b/1\nGGGG\n");
        // read_1 carries a primer of two assays: one copy each, judged for its own assay.
        List<Seed> seeds = List.of(new Seed("extended_read_0", "read_1", "long", PrimerId.Role.FORWARD),
                new Seed("extended_read_1", "read_2", "long", PrimerId.Role.REVERSE),
                new Seed("extended_read_2", "read_1", "other", PrimerId.Role.REVERSE));
        Path seedsFile = dir.resolve("seeds.fasta");

        Map<String, BaitedReads.ReadRecord> used = ReadExtensionStage.writeSeeds(seeds, reads, seedsFile);

        assertEquals(List.of(">extended_read_0 long-F read_1", "CCCC", ">extended_read_1 long-R read_2", "GGGG",
                ">extended_read_2 other-R read_1", "CCCC"), Files.readAllLines(seedsFile));
        assertEquals(Set.of("read_1", "read_2"), used.keySet());
        assertEquals("a/2", used.get("read_1").description());
        assertThrows(PipelineException.class, () -> ReadExtensionStage.writeSeeds(
                List.of(new Seed("extended_read_0", "read_9", "long", PrimerId.Role.FORWARD)), reads, seedsFile));
    }

    @Test
    void productOnExtendedReadsIsCalledFromTheBlastTable() throws IOException {
        // Four extended reads of 1300 bases; each holds the forward primer at 101-120 and the
        // reverse primer at 1155-1174: a 1074 bp product, from two seeds of each primer.
        StringBuilder fasta = new StringBuilder();
        StringBuilder hits = new StringBuilder(SitesFile.HEADER + "\n");
        for (int i = 0; i < 4; i++) {
            // Tadpole wraps its output: lengths must be read over several lines.
            fasta.append(">extended_read_").append(i).append('\n')
                    .append("A".repeat(700)).append('\n').append("A".repeat(600)).append('\n');
            hits.append(hit("extended_read_" + i, "long-F", 101, 120, 1, 20));
            hits.append(hit("extended_read_" + i, "long-R", 1155, 1174, 20, 1));
        }
        Path extended = Files.writeString(dir.resolve("S_extendedReads.fasta"), fasta.toString());
        Path hitsFile = Files.writeString(dir.resolve("S_extendedReads.blast.txt"), hits.toString());
        List<Seed> seeds = List.of(new Seed("extended_read_0", "read_5", "long", PrimerId.Role.FORWARD),
                new Seed("extended_read_1", "read_6", "long", PrimerId.Role.FORWARD),
                new Seed("extended_read_2", "read_7", "long", PrimerId.Role.REVERSE),
                new Seed("extended_read_3", "read_8", "long", PrimerId.Role.REVERSE));
        AmpliconOptions options = AmpliconOptions.defaults();

        Map<String, Integer> lengths = SequenceFileUtils.sequenceLengths(extended);
        var extendedHits = ReadExtensionStage.extendedHits(hitsFile, lengths, PRIMERS, options);
        Outcome outcome = ReadExtensionCaller.evaluate("S", extendedHits, lengths, seeds, PRIMERS, options, 5000).get("long");

        assertEquals(1300, lengths.get("extended_read_0"));
        assertEquals(1074, outcome.closed().getFirst().size());
        assertEquals("2 of 2 forward-seeded and 2 of 2 reverse-seeded reads", outcome.closed().getFirst().supportSummary());
    }

    @Test
    void candidateProductsAreCutFromTheirExtendedReadsAndCheckedAgainstTheReadPairs() throws IOException {
        // One extended read of 700 bases holding a product at 101-600; Tadpole wraps its output.
        java.util.Random random = new java.util.Random(11);
        StringBuilder bases = new StringBuilder();
        for (int i = 0; i < 700; i++) {
            bases.append("ACGT".charAt(random.nextInt(4)));
        }
        String extendedRead = bases.toString();
        Path extended = Files.writeString(dir.resolve("S_extendedReads.fasta"), ">other\nACGT\n>extended_read_3 x\n"
                + extendedRead.substring(0, 350) + "\n" + extendedRead.substring(350) + "\n");
        ReadExtensionCaller.Product product = new ReadExtensionCaller.Product("long", 500, Set.of(500), 2, 2, 2, 2,
                TestRows.row("S", "long", 101, 600, "extended_read_3", ""));

        List<String> sequences = ReadExtensionStage.candidateSequences(List.of(product), extended);
        assertEquals(List.of(extendedRead.substring(100, 600)), sequences);

        // Interleaved pairs of 100-base reads from fragments of 300 bases, every 4 bases of the read.
        StringBuilder fastq = new StringBuilder();
        for (int start = 0; start + 300 <= 700; start += 4) {
            String forward = extendedRead.substring(start, start + 100);
            String reverse = new StringBuilder(extendedRead.substring(start + 200, start + 300)).reverse().toString()
                    .replace('A', 't').replace('T', 'a').replace('C', 'g').replace('G', 'c').toUpperCase();
            fastq.append("@p").append(start).append("/1\n").append(forward).append("\n+\n").append("I".repeat(100))
                    .append("\n@p").append(start).append("/2\n").append(reverse).append("\n+\n")
                    .append("I".repeat(100)).append("\n");
        }
        Path reads = Files.writeString(dir.resolve("S_extensionCandidateReads.fastq"), fastq.toString());

        var verdict = ReadExtensionStage.tally(sequences, reads, true, null).verdict(0);
        assertEquals(ca.canada.inspection.pcr.PairSupport.Kind.SUPPORTED, verdict.kind(), verdict.summary());
        assertTrue(verdict.paired());

        // The same file read as unpaired reads: each read is its own fragment, and the windows are shorter.
        var single = ReadExtensionStage.tally(sequences, reads, false, null).verdict(0);
        assertTrue(!single.paired() && single.window() <= 100, single.summary());
    }

    @Test
    void rowsCalledByExtensionFollowTheReadLevelRowsOfASample() {
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        ReportRow row = TestRows.row("S", "long", 101, 1174, "extended_read_0", "FASTQ read-extension call");
        ReadExtensionStage.Result extension = new ReadExtensionStage.Result(Map.of(), Map.of("S", List.of(row)),
                List.of());

        Map<String, List<ReportRow>> rows = ReportGenerator.extraRows(
                TestContexts.writingTo(java.nio.file.Path.of("unused"), Map.of("S", sample)),
                Map.of("S", new ReadEvidence(Map.of(), Map.of(), Map.of())), extension);

        assertEquals(Map.of("S", List.of(row)), rows);
        assertTrue(ReadExtensionStage.Result.NONE.of("S").isEmpty());
    }

    @Test
    void aProductOfTheReadsThatTwoAssaysShareIsListedOnceAndStandsForTheOther() {
        // Two assays of one reaction with the same primers: the reads hold the one molecule, listed under the
        // first. The row kept is what the report's grid decides the second assay's cell from.
        String primer = "ACGTTGCAAGCTTGCATGCA";
        Map<String, String> sequences = new java.util.LinkedHashMap<>();
        for (String id : List.of("a-F", "a-R", "b-F", "b-R")) {
            sequences.put(id, primer);
        }
        ca.canada.inspection.pcr.PrimerPanel shared = ca.canada.inspection.pcr.PrimerPanel.of(sequences,
                ca.canada.inspection.pcr.ExpectedSizes.NONE,
                ca.canada.inspection.pcr.MixGroups.fromHeaders(Map.of("a-F", "mix=one", "b-F", "mix=one")));
        java.util.function.Function<String, ReportRow> found = assay -> new ReportRow("S", assay,
                new ReportRow.Site(1, 100, 100, "extended_read_" + assay, "", '+'),
                new ReportRow.Binding(assay + "-F", 0, 0, 0, 60.0, primer),
                new ReportRow.Binding(assay + "-R", 0, 0, 0, 60.0, primer), null,
                new ReportRow.Source.Reads(5, 5, "100%"));
        ReportRow a = found.apply("a");
        ReportRow b = found.apply("b");
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        ReadExtensionStage.Result extension = new ReadExtensionStage.Result(Map.of(), Map.of("S", List.of(a, b)),
                List.of());
        Map<String, Map<String, String>> reportedUnder = new java.util.HashMap<>();
        Map<String, Map<String, List<ca.canada.inspection.pcr.Products.Shared>>> listedUnder = new java.util.HashMap<>();

        Map<String, List<ReportRow>> rows = ReportGenerator.extraRows(
                TestContexts.writingTo(java.nio.file.Path.of("unused"), Map.of("S", sample), shared),
                Map.of("S", new ReadEvidence(Map.of(), Map.of(), Map.of())), extension, reportedUnder,
                new java.util.HashMap<>(), listedUnder);

        assertEquals(Map.of("S", List.of(a)), rows);
        assertEquals(Map.of("S", Map.of("b", "a")), reportedUnder);
        assertEquals(Map.of("S", Map.of("b", List.of(new ca.canada.inspection.pcr.Products.Shared(b, a)))), listedUnder);
    }

    @Test
    void logAndQaLinesReportTheExtension() {
        Finding called = new Finding("S", "long", Status.CALLED_BY_EXTENSION, Assembly.SPLIT_ACROSS_CONTIGS,
                new ReadsWithOligo(6134, 5424, 0), 579, "reads extended through the reads baited in rounds hold a product of"
                + " 1074 bp (142 of 150 forward-seeded and 145 of 150 reverse-seeded reads)", "");
        Finding notClosed = new Finding("T", "long", Status.NOT_CLOSED_BY_EXTENSION, Assembly.NOT_ASSEMBLED,
                new ReadsWithOligo(19, 7, 0), 144, "gave no product held by at least 2 extended reads seeded from one primer", "");
        Finding wrongTurn = new Finding("V", "long", Status.EXTENSION_NOT_SUPPORTED_BY_PAIRS, Assembly.NOT_ASSEMBLED,
                new ReadsWithOligo(52, 46, 0), 480, "extended reads hold a product of 727 bp (44 of 52 forward-seeded"
                + " and 37 of 46 reverse-seeded reads), not reported: the 300-base window at 191-490 is held by 1 read"
                + " pair, against 14 for the median window", "");
        Finding repeat = new Finding("W", "long", Status.EXTENSION_THROUGH_UNRESOLVED_REPEAT, Assembly.NOT_ASSEMBLED,
                new ReadsWithOligo(50, 50, 0), 480, "not reported: bases 228-827 are a repeat", "");
        FastqDiagnosticsStage.Result result = new FastqDiagnosticsStage.Result(Path.of("fastq_diagnostics.tsv"),
                List.of(called, wrongTurn, repeat, notClosed),
                List.of("read extension could not be run for sample U (boom)"));

        List<String> log = result.logLines();
        assertTrue(log.getFirst().startsWith("Note: sample S, assay long: product in no contig and in no read,"
                + " called by extending reads (reads extended through the reads baited in rounds hold a product of 1074 bp"),
                log.getFirst());
        assertTrue(log.contains("Note: 1 FASTQ-mode negative(s) have both primers in the reads, but neither a read nor"
                + " the extended reads hold a complete amplicon; see fastq_diagnostics.tsv"), log.toString());
        assertTrue(log.contains("Warning: read extension could not be run for sample U (boom)"));
        assertTrue(log.stream().anyMatch(line -> line.startsWith("Warning: sample V, assay long: extended reads join"
                + " the primers, but read pairs do not support the product; not reported (extended reads hold a"
                + " product of 727 bp")), log.toString());
        assertTrue(log.stream().anyMatch(line -> line.startsWith("Warning: sample W, assay long: extended reads join"
                + " the primers through a repeat longer than the read pairs can bridge; not reported")),
                log.toString());

        List<String> on = result.qaLogLines();
        assertTrue(on.stream().anyMatch(line -> line.startsWith("FASTQ mode: 1 assay(s) have a product in no contig"
                + " and in no read, called by extending reads (rows marked 'FASTQ read-extension call'")), on.toString());
        assertTrue(on.stream().anyMatch(line -> line.startsWith("FASTQ mode: 1 negative assay(s) have both primers in"
                + " the reads, but neither a read nor the extended reads hold a complete amplicon")), on.toString());

        assertTrue(on.stream().anyMatch(line -> line.startsWith("FASTQ mode WARNING: 2 assay(s) have a product that"
                + " extended reads hold but read pairs do not confirm; NOT reported")), on.toString());
    }

    /** One BLAST TSV line: a perfect full-length primer hit at positions {@code qstart-qend}. */
    private static String hit(String read, String primerId, int qstart, int qend, int sstart, int send) {
        return String.join("\t", read, primerId, "20", "0", "0", "0.001", "40.1", "20", "20",
                String.valueOf(qstart), String.valueOf(qend), PRIMER, String.valueOf(sstart), String.valueOf(send),
                PRIMER) + "\n";
    }

    @Test
    void anExtensionThatRunsOutOfMemoryIsANoteAndTheRunGoesOn() throws IOException {
        // Tadpole stood in for: it stops for lack of memory, as with -XX:+ExitOnOutOfMemoryError.
        List<String> started = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                started.add(program);
                throw new ProgramFailedException(program, BbtoolsCommands.OUT_OF_MEMORY_EXIT, false, program + " failed");
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGT\n>read_1 a/2\nTTTT\n");
        // Both primers in the reads, no product yet: the assay is extended.
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0"), "long-R", Set.of("read_1")),
                Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), PRIMERS,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        assertEquals(List.of("Tadpole"), started);
        assertEquals(List.of("read extension could not be run for sample S ("
                + BbtoolsCommands.outOfMemoryMessage("Tadpole", "", 4) + ")"), result.notes());
        assertTrue(result.rows().isEmpty());
    }

    @Test
    void aRoundBaitsAgainFromTheEndsThatGrewOnly() throws IOException {
        // An end that did not grow, baited again, brings back the reads it brought before: rounds went on
        // re-reading the sample for nothing, and the same reads entered the pool again.
        List<ca.canada.inspection.pcr.ReadExtensionCaller.Seed> open = List.of(
                new ca.canada.inspection.pcr.ReadExtensionCaller.Seed("s1", "read_0", "long", ca.canada.inspection.pcr.PrimerId.Role.FORWARD),
                new ca.canada.inspection.pcr.ReadExtensionCaller.Seed("s2", "read_1", "long", ca.canada.inspection.pcr.PrimerId.Role.REVERSE));
        Map<String, String> seeds = Map.of("s1", "GATTACA", "s2", "CCCCGGG");
        Map<String, String> before = Map.of("s1", "AA" + "GATTACA" + "TT", "s2", "A" + "CCCCGGG" + "T");
        Map<String, String> after = Map.of("s1", "AAAA" + "GATTACA" + "TT", "s2", "A" + "CCCCGGG" + "T");
        Path ends = dir.resolve("ends.fasta");

        Map<String, int[]> first = ReadExtensionStage.sides(open, seeds, before);
        Map<String, int[]> second = ReadExtensionStage.sides(open, seeds, after);

        assertTrue(ReadExtensionStage.writeGrownEnds(second, first, Map.of(), after, ends));
        assertEquals(List.of(">s1_start", "AAAAGATTACATT"), Files.readAllLines(ends));
        assertTrue(!ReadExtensionStage.writeGrownEnds(second, second, Map.of(), after, ends), "nothing grew");
    }

    @Test
    void onlyTheEndTheProductLiesTowardsIsBaitedFrom() throws IOException {
        // s1's primer reads towards the end of its read, s2's towards its start; s3's primer was not found on it.
        // Both ends of each grew: the end behind a primer baits reads no product holds.
        List<Seed> open = List.of(new Seed("s1", "read_0", "long", PrimerId.Role.FORWARD),
                new Seed("s2", "read_1", "long", PrimerId.Role.REVERSE),
                new Seed("s3", "read_2", "long", PrimerId.Role.REVERSE));
        Map<String, String> seeds = Map.of("s1", "GATTACA", "s2", "CCCCGGG", "s3", "TTTAAAT");
        Map<String, String> after = Map.of("s1", "AA" + "GATTACA" + "TT", "s2", "AA" + "CCCCGGG" + "TT",
                "s3", "AA" + "TTTAAAT" + "TT");
        Path ends = dir.resolve("ends.fasta");

        assertTrue(ReadExtensionStage.writeGrownEnds(ReadExtensionStage.sides(open, seeds, after), Map.of(),
                Map.of("s1", true, "s2", false), after, ends));
        assertEquals(List.of(">s1_end", "AAGATTACATT", ">s2_start", "AACCCCGGGTT", ">s3_start", "AATTTAAATTT",
                ">s3_end", "AATTTAAATTT"), Files.readAllLines(ends));
    }

    @Test
    void aSeedGrowsWhenItsReadGrewTowardsTheProductShortOfTheReach() {
        int[] was = {10, 10};
        assertTrue(ReadExtensionStage.grewTowardsProduct(new int[]{10, 30}, was, true, 5000));
        assertTrue(!ReadExtensionStage.grewTowardsProduct(new int[]{30, 10}, was, true, 5000), "grew behind the primer");
        assertTrue(ReadExtensionStage.grewTowardsProduct(new int[]{30, 10}, was, false, 5000));
        assertTrue(!ReadExtensionStage.grewTowardsProduct(new int[]{10, 5000}, was, true, 5000), "reached the reach");
        assertTrue(ReadExtensionStage.grewTowardsProduct(new int[]{30, 10}, was, null, 5000), "primer not found: any side");
        assertTrue(!ReadExtensionStage.grewTowardsProduct(new int[]{10, 10}, was, null, 5000));
        assertTrue(ReadExtensionStage.grewTowardsProduct(new int[]{-1, -1}, was, true, 5000), "seed not found");
    }

    /** A product of {@code size} bp that 10 forward-seeded and 4 reverse-seeded reads hold, the read pairs agreeing. */
    private static ReadExtensionCaller.Product closedAt(int size, ReportRow row) {
        return new ReadExtensionCaller.Product("long", size, Set.of(size), 10, 150, 4, 150, row,
                new ca.canada.inspection.pcr.PairSupport.Verdict(ca.canada.inspection.pcr.PairSupport.Kind.SUPPORTED,
                        true, 300, 9, 191, 14, 0, 0, 0, 0, 40));
    }

    @Test
    void anAssayIsNotSettledOnAProductTheSampleShowsAlready() {
        // Target mode, longA declaring 3,214 bp: the reads hold its 354 bp version (in 10% of the copies). Round 1's
        // extended reads close the 354 bp product again, which is not added: the assay must take more rounds
        // towards the target (it settled on it, and the 3,214 bp product was never reported).
        ReadExtensionCaller.Product shortOne = closedAt(354, TestRows.any());
        Outcome known354 = new Outcome("long", 150, 150, 5000, List.of(shortOne), Set.of(354));
        assertTrue(known354.added().isEmpty());
        assertTrue(!ExtensionRounds.settlesOn(known354, known354), "a product shown already settles nothing");
        // Within a length variant of the known product, likewise.
        Outcome known352 = new Outcome("long", 150, 150, 5000, List.of(shortOne), Set.of(352));
        assertTrue(!ExtensionRounds.settlesOn(known352, known352));

        // The target closed beside it settles the assay; so does any product the sample did not show (the default
        // mode, whose assays show none: as before).
        Outcome withTarget = new Outcome("long", 150, 150, 5000, List.of(shortOne,
                closedAt(3214, TestRows.any())), Set.of(354));
        assertTrue(ExtensionRounds.settlesOn(withTarget, withTarget));
        Outcome unknown = new Outcome("long", 150, 150, 5000, List.of(shortOne));
        assertTrue(ExtensionRounds.settlesOn(unknown, unknown));
        assertTrue(!ExtensionRounds.settlesOn(null, unknown), "nothing closed");

        // A new product without its probe settles too, unless some extended read holds it with the probe.
        ReadExtensionCaller.Product withoutProbe = closedAt(354, TestRows.any()
                .withProbe(ReportRow.Probe.notDetected("long-P")));
        Outcome undetected = new Outcome("long", 150, 150, 5000, List.of(withoutProbe));
        assertTrue(ExtensionRounds.settlesOn(undetected, undetected));
        Outcome alsoWithProbe = new Outcome("long", 150, 150, 5000, List.of(withoutProbe,
                new ReadExtensionCaller.Product("long", 354, Set.of(354), 1, 150, 0, 150, TestRows.any())));
        assertTrue(!ExtensionRounds.settlesOn(undetected, alsoWithProbe));

        // A product the sample already shows WITHOUT its probe, closed again without it. For an assay extended for
        // the size it declares, it settles nothing either (a 300 bp product without the probe settled the assay
        // in round 1, and the declared 3,000 bp product, with its probe, was never looked for). Any other assay
        // extended beside such a product settles on it as before: left open, it took every round there is.
        Outcome shownWithoutProbe = new Outcome("long", 150, 150, 5000, List.of(withoutProbe), Set.of(), null,
                Set.of(354));
        assertTrue(shownWithoutProbe.added().isEmpty());
        assertTrue(!ExtensionRounds.settlesOn(shownWithoutProbe, shownWithoutProbe, true));
        assertTrue(ExtensionRounds.settlesOn(shownWithoutProbe, shownWithoutProbe, false));
        assertTrue(ExtensionRounds.settlesOn(shownWithoutProbe, shownWithoutProbe));
        // The same product closed with its probe is a new one, and the declared size beside it settles too.
        Outcome nowWithProbe = new Outcome("long", 150, 150, 5000, List.of(shortOne), Set.of(), null, Set.of(354));
        assertTrue(ExtensionRounds.settlesOn(nowWithProbe, nowWithProbe, true));
        Outcome targetBeside = new Outcome("long", 150, 150, 5000, List.of(withoutProbe,
                closedAt(3214, TestRows.any())), Set.of(), null, Set.of(354));
        assertTrue(ExtensionRounds.settlesOn(targetBeside, targetBeside, true));
    }

    @Test
    void anAssayWhoseReadsGrowOnlyBehindTheirPrimersTakesNoMoreRounds() throws IOException {
        // Two assays; each seed's primer reads towards its read's end (plus strand). Each round Tadpole grows the
        // reads of "long" 40 bases more at their start only (behind the primers), those of "grow" at their end
        // (towards the product). BBDuk brings a new pair every time. "long" retires after round 2 and takes no
        // more rounds; "grow" takes them all, to the last.
        PrimerPanel primers = PrimerPanel.of(Map.of("long-F", PRIMER, "long-R", PRIMER, "grow-F", PRIMER,
                "grow-R", PRIMER));
        int[] tadpoleRuns = {0};
        int[] pairs = {0};
        Map<String, String> oligoOf = new java.util.HashMap<>();
        Path[] seedFile = new Path[1];
        // What Tadpole adds, read by read: random bases (a run of one base is a tandem repeat, which settles).
        java.util.Random random = new java.util.Random(7);
        StringBuilder flank = new StringBuilder();
        for (int i = 0; i < 2 * 40 * ReadExtensionStage.MAX_ROUNDS; i++) {
            flank.append("ACGT".charAt(random.nextInt(4)));
        }
        String before = flank.substring(0, 40 * ReadExtensionStage.MAX_ROUNDS);
        String after = flank.substring(40 * ReadExtensionStage.MAX_ROUNDS);
        List<List<String>> roundSeeds = new java.util.ArrayList<>();
        List<String> endsBaited = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                try {
                    switch (program) {
                        case "Tadpole" -> {
                            int round = ++tadpoleRuns[0];
                            StringBuilder out = new StringBuilder();
                            List<String> seeds = Files.readAllLines(directory.resolve(argument(command, "in")));
                            List<String> oligos = new java.util.ArrayList<>();
                            List<String> named = Files.readAllLines(seedFile[0]);
                            for (int i = 0; i + 1 < seeds.size(); i += 2) {
                                String id = seeds.get(i).substring(1).split("\\s")[0];
                                String oligo = oligoOf.computeIfAbsent(id, key -> seedOligo(named, key));
                                oligos.add(oligo);
                                int left = oligo.startsWith("long") ? 40 * round : 40;
                                int right = oligo.startsWith("grow") ? 40 * round : 40;
                                out.append('>').append(id).append('\n')
                                        .append(before.substring(before.length() - left)).append(seeds.get(i + 1))
                                        .append(after, 0, right).append('\n');
                            }
                            roundSeeds.add(oligos);
                            Files.writeString(directory.resolve(argument(command, "out")), out);
                        }
                        case "BBDuk" -> {
                            Path ref = directory.resolve(argument(command, "ref"));
                            if (ref.getFileName().toString().endsWith("_extensionEnds.fasta")) {
                                Files.readAllLines(ref).stream().filter(line -> line.startsWith(">"))
                                        .forEach(line -> endsBaited.add(tadpoleRuns[0] + ":" + oligoOf.get(
                                                line.substring(1).replaceFirst("_(start|end)$", ""))
                                                + line.substring(line.lastIndexOf('_'))));
                            }
                            try (var gz = new java.util.zip.GZIPOutputStream(Files.newOutputStream(
                                    directory.resolve(argument(command, "outm"))))) {
                                if (!local(command)) {
                                    int n = ++pairs[0];
                                    gz.write(("@new" + n + "/1\nACGT\n+\nIIII\n@new" + n + "/2\nACGT\n+\nIIII\n")
                                            .getBytes());
                                }
                            }
                        }
                        default -> { // the search: each read's own primer, on its plus strand
                            StringBuilder table = new StringBuilder();
                            for (String line : Files.readAllLines(argument(command, "-query"))) {
                                if (line.startsWith(">")) {
                                    String id = line.substring(1).split("\\s")[0];
                                    table.append(hit(id, oligoOf.get(id), 1, 20, 1, 20));
                                }
                            }
                            Files.writeString(argument(command, "-out"), table);
                        }
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        seedFile[0] = files.extensionSeeds();
        sample.addFile(Files.writeString(dir.resolve("S.fastq"), "@r\nACGT\n+\nIIII\n"));
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGTACGT\n>read_1 a/2\nTTTTGGGG\n"
                + ">read_2 b/1\nAAAACCCC\n>read_3 b/2\nGGGGAAAA\n");
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0"), "long-R", Set.of("read_1"),
                "grow-F", Set.of("read_2"), "grow-R", Set.of("read_3")), Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), primers,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        assertEquals(ReadExtensionStage.MAX_ROUNDS, tadpoleRuns[0], "grow takes every round");
        assertEquals(List.of("grow-F", "grow-R", "long-F", "long-R"), roundSeeds.get(1).stream().sorted().toList());
        assertEquals(List.of("grow-F", "grow-R"), roundSeeds.get(2).stream().sorted().toList(), "long retired");
        // Only the ends past the primers are baited from: long's in round 1 only, grow's every round.
        assertEquals(List.of("1:grow-F_end", "1:grow-R_end", "1:long-F_end", "1:long-R_end"),
                endsBaited.stream().filter(end -> end.startsWith("1:")).sorted().toList());
        assertTrue(endsBaited.stream().noneMatch(end -> end.endsWith("_start")), endsBaited.toString());
        assertTrue(endsBaited.stream().filter(end -> !end.startsWith("1:")).allMatch(end -> end.contains("grow")),
                endsBaited.toString());
        Outcome outcome = result.outcomes().get("S").get("long");
        assertTrue(outcome != null && outcome.closed().isEmpty(), result.outcomes().toString());
        // long keeps its extended reads as of round 2, when it retired.
        String round2 = before.substring(before.length() - 80) + "ACGTACGT" + after.substring(0, 40);
        assertTrue(String.join("", Files.readAllLines(files.extendedReads())).contains(round2));
        assertTrue(Files.notExists(files.extensionLocalRef()), "the local pool's reference is removed");
    }

    /** The oligo of seed {@code id}, from the header {@code >id <oligo> <read>} of the extension's seed file. */
    private static String seedOligo(List<String> seeds, String id) {
        return seeds.stream().filter(line -> line.startsWith(">" + id + " ")).findFirst()
                .map(line -> line.split("\\s")[1]).orElseThrow();
    }

    /** The value of {@code name=} among a BBTools command's arguments, or of the argument after {@code name}. */
    /**
     * The read-level settings of a run whose search for primer sites {@code monitor} stands in for, as it does
     * for the programs: a "search" given {@code -query} (the FASTA searched) and {@code -out} (its table).
     */
    private ReadLevelStage.Settings searchedBy(RunMonitor monitor) {
        SiteSearch.standIn((query, out) -> monitor.runProgram(dir, List.of("-query", query.toString(), "-out",
                out.toString()), "search"));
        return new ReadLevelStage.Settings(1, 0.3, monitor, 4);
    }

    @org.junit.jupiter.api.AfterEach
    void noSearchLeftBehind() {
        SiteSearch.end();
    }

    private static Path argument(List<String> command, String name) {
        for (int i = 0; i < command.size(); i++) {
            if (command.get(i).startsWith(name + "=")) {
                return Path.of(command.get(i).substring(name.length() + 1));
            }
            if (command.get(i).equals(name) && i + 1 < command.size()) {
                return Path.of(command.get(i + 1));
            }
        }
        throw new AssertionError(name + " not in " + command);
    }

    /** Whether a BBDuk command baits the local pool (round 1's extended reads, from the baited reads). */
    private static boolean local(List<String> command) {
        return argument(command, "ref").getFileName().toString().endsWith("_extensionLocalRef.fasta");
    }

    /**
     * BBDuk stood in for: one new pair from the sample's reads; from the baited reads (empty in these tests), for
     * the local pool, none.
     */
    private static void bait(Path directory, List<String> command) throws IOException {
        try (var gz = new java.util.zip.GZIPOutputStream(Files.newOutputStream(
                directory.resolve(argument(command, "outm"))))) {
            if (!local(command)) {
                gz.write("@new/1\nACGT\n+\nIIII\n@new/2\nACGT\n+\nIIII\n".getBytes());
            }
        }
    }

    @Test
    void aRoundThatFailsKeepsWhatTheRoundsBeforeItFound() throws IOException {
        // Tadpole, the search for primer sites and BBDuk stood in for. Round 1 extends both seeds by 40 bases each way, with no product;
        // the round's bait brings one new pair; Tadpole fails in round 2. The run goes on, the sample's
        // extension with what round 1 found, and a note says where it stopped (it lost every round before).
        int[] tadpoleRuns = {0};
        List<String> started = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                started.add(program);
                try {
                    switch (program) {
                        case "Tadpole" -> {
                            if (++tadpoleRuns[0] == 2) {
                                throw new ProgramFailedException(program, 1, false, "Tadpole failed with exit code 1");
                            }
                            StringBuilder out = new StringBuilder();
                            List<String> seeds = Files.readAllLines(directory.resolve(argument(command, "in")));
                            for (int i = 0; i + 1 < seeds.size(); i += 2) {
                                out.append(seeds.get(i)).append('\n').append("C".repeat(40)).append(seeds.get(i + 1))
                                        .append("G".repeat(40)).append('\n');
                            }
                            Files.writeString(directory.resolve(argument(command, "out")), out);
                        }
                        case "BBDuk" -> bait(directory, command);
                        default -> Files.writeString(argument(command, "-out"), ""); // the search: no hit
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        sample.addFile(Files.writeString(dir.resolve("S.fastq"), "@r\nACGT\n+\nIIII\n"));
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGTACGT\n>read_1 a/2\nTTTTGGGG\n");
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0"), "long-R", Set.of("read_1")),
                Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), PRIMERS,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        // BBDuk: the round's bait, then the local pool (round 1's extended reads, from the baited reads).
        assertEquals(List.of("Tadpole", "search", "BBDuk", "BBDuk", "Tadpole"), started);
        assertEquals(List.of("read extension of sample S stopped at round 2 (Tadpole failed with exit code 1); the"
                + " products of the rounds before are kept"), result.notes());
        assertTrue(result.outcomes().get("S").containsKey("long"), result.outcomes().toString());
        // The pair the round baited is kept, once, and the extended reads of round 1 with it.
        assertEquals(2, Files.readAllLines(files.extendedReads()).stream().filter(line -> line.startsWith(">")).count());
    }

    @Test
    void aRoundWhoseBaitingFailsKeepsWhatTheRoundsSoFarFound() throws IOException {
        // Round 1 extends both seeds, with no product; baiting the sample's reads from the grown ends (BBDuk) then
        // fails. It failed the whole sample: the run goes on, with round 1's extension, and a note says so.
        List<String> started = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                started.add(program);
                try {
                    switch (program) {
                        case "Tadpole" -> {
                            StringBuilder out = new StringBuilder();
                            List<String> seeds = Files.readAllLines(directory.resolve(argument(command, "in")));
                            for (int i = 0; i + 1 < seeds.size(); i += 2) {
                                out.append(seeds.get(i)).append('\n').append("C".repeat(40)).append(seeds.get(i + 1))
                                        .append("G".repeat(40)).append('\n');
                            }
                            Files.writeString(directory.resolve(argument(command, "out")), out);
                        }
                        case "BBDuk" -> throw new ProgramFailedException(program, 1, false, "BBDuk failed with exit code 1");
                        default -> Files.writeString(argument(command, "-out"), ""); // the search: no hit
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        sample.addFile(Files.writeString(dir.resolve("S.fastq"), "@r\nACGT\n+\nIIII\n"));
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGTACGT\n>read_1 a/2\nTTTTGGGG\n");
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0"), "long-R", Set.of("read_1")),
                Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), PRIMERS,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        assertEquals(List.of("Tadpole", "search", "BBDuk"), started);
        assertEquals(List.of("read extension of sample S stopped after round 1 (BBDuk failed with exit code 1); the"
                + " products of the rounds so far are kept"), result.notes());
        assertTrue(result.outcomes().get("S").containsKey("long"), result.outcomes().toString());
        assertEquals(2, Files.readAllLines(files.extendedReads()).stream().filter(line -> line.startsWith(">")).count());
    }

    @Test
    void aRoundWhoseReadPairCheckFailsKeepsWhatTheRoundsBeforeItFound() throws IOException {
        // Round 1 extends both seeds with no product and baits a new pair; round 2 closes a 1,074-bp product, and
        // checking it against the read pairs (BBDuk) fails. It lost the sample's whole extension, round 1's too.
        int[] tadpoleRuns = {0};
        int[] bbdukRuns = {0};
        List<String> started = new java.util.ArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                started.add(program);
                try {
                    switch (program) {
                        case "Tadpole" -> {
                            boolean closing = ++tadpoleRuns[0] == 2;
                            StringBuilder out = new StringBuilder();
                            List<String> seeds = Files.readAllLines(directory.resolve(argument(command, "in")));
                            for (int i = 0; i + 1 < seeds.size(); i += 2) {
                                out.append(seeds.get(i)).append('\n').append(closing ? "A".repeat(1300)
                                        : "C".repeat(40) + seeds.get(i + 1) + "G".repeat(40)).append('\n');
                            }
                            Files.writeString(directory.resolve(argument(command, "out")), out);
                        }
                        case "BBDuk" -> {
                            if (!local(command) && ++bbdukRuns[0] == 2) {
                                throw new ProgramFailedException(program, 1, false, "BBDuk failed with exit code 1");
                            }
                            bait(directory, command);
                        }
                        default -> { // the search: in round 2, both primers on each extended read
                            StringBuilder table = new StringBuilder();
                            if (tadpoleRuns[0] == 2) {
                                for (String line : Files.readAllLines(argument(command, "-query"))) {
                                    if (line.startsWith(">")) {
                                        String id = line.substring(1).split("\\s")[0];
                                        table.append(hit(id, "long-F", 101, 120, 1, 20))
                                                .append(hit(id, "long-R", 1155, 1174, 20, 1));
                                    }
                                }
                            }
                            Files.writeString(argument(command, "-out"), table);
                        }
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        sample.addFile(Files.writeString(dir.resolve("S.fastq"), "@r\nACGT\n+\nIIII\n"));
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGTACGT\n>read_1 a/2\nTTTTGGGG\n"
                + ">read_2 b/1\nACGTACGA\n>read_3 b/2\nTTTTGGGC\n");
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0", "read_2"),
                "long-R", Set.of("read_1", "read_3")), Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), PRIMERS,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        assertEquals(List.of("Tadpole", "search", "BBDuk", "BBDuk", "Tadpole", "search", "BBDuk"), started);
        assertEquals(List.of("read extension of sample S stopped at round 2 (BBDuk failed with exit code 1); the"
                + " products of the rounds before are kept"), result.notes());
        // Round 1's outcome (open, no product), not round 2's unchecked product.
        assertTrue(result.outcomes().get("S").get("long").closed().isEmpty(), result.outcomes().toString());
    }

    @Test
    void eachRoundReadsTheSamplesFilesOnceAndTheLastCheckTakesTheReadsOfItsRound() throws IOException {
        // Two seeds a primer, each extended to 600 bases either side, both primers on each: a 1,074-bp product the
        // read pairs reject (BBDuk brings back one unrelated pair). Round 1: one pass over the sample's files baits
        // for the candidate and the grown ends together, each one's reads then taken from it; then the local pool.
        // Round 2: no end grew, so the check makes its own pass, and the assay retires with that check's verdict:
        // no check after the rounds (it read the same reads again).
        List<String> started = new java.util.ArrayList<>();
        List<String> sources = new java.util.ArrayList<>();
        boolean[] unionHoldsBoth = {false};
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                started.add(program);
                try {
                    switch (program) {
                        case "Tadpole" -> {
                            StringBuilder out = new StringBuilder();
                            List<String> seeds = Files.readAllLines(directory.resolve(argument(command, "in")));
                            for (int i = 0; i + 1 < seeds.size(); i += 2) {
                                out.append(seeds.get(i)).append('\n').append("A".repeat(600)).append(seeds.get(i + 1))
                                        .append("A".repeat(600)).append('\n');
                            }
                            Files.writeString(directory.resolve(argument(command, "out")), out);
                        }
                        case "BBDuk" -> {
                            Path ref = directory.resolve(argument(command, "ref"));
                            Path in = command.stream().anyMatch(a -> a.startsWith("in1=")) ? argument(command, "in1")
                                    : argument(command, "in");
                            sources.add(ref.getFileName().toString().replaceFirst("^S_", "") + " from "
                                    + in.getFileName().toString().replaceFirst("^S_", ""));
                            if (ref.getFileName().toString().endsWith("UnionRef.fasta")) {
                                String union = Files.readString(ref);
                                unionHoldsBoth[0] = union.contains(">long_1074bp_on_") && union.contains("_start\n");
                            }
                            bait(directory, command);
                        }
                        default -> { // the search: both primers on each extended read, every round
                            StringBuilder table = new StringBuilder();
                            for (String line : Files.readAllLines(argument(command, "-query"))) {
                                if (line.startsWith(">")) {
                                    String id = line.substring(1).split("\\s")[0];
                                    table.append(hit(id, "long-F", 101, 120, 1, 20))
                                            .append(hit(id, "long-R", 1155, 1174, 20, 1));
                                }
                            }
                            Files.writeString(argument(command, "-out"), table);
                        }
                    }
                } catch (IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }

            @Override
            public void info(String message) {
            }
        };
        Sample sample = new Sample("S");
        sample.setFileType(Sample.FileType.FASTQ);
        PipelineDirectories directories = PipelineDirectories.of(dir);
        SampleFiles files = directories.sample("S");
        Files.createDirectories(files.directory());
        sample.addFile(Files.writeString(dir.resolve("S.fastq"), "@r\nACGT\n+\nIIII\n"));
        Files.writeString(files.doubleTargetMatches(), "");
        Files.writeString(files.baitedReadsFasta(), ">read_0 a/1\nACGTACGT\n>read_1 a/2\nTTTTGGGG\n"
                + ">read_2 b/1\nACGTACGA\n>read_3 b/2\nTTTTGGGC\n");
        ReadEvidence evidence = new ReadEvidence(Map.of("long-F", Set.of("read_0", "read_2"),
                "long-R", Set.of("read_1", "read_3")), Map.of(), Map.of());
        ReadExtensionStage.Settings settings = new ReadExtensionStage.Settings(
                searchedBy(monitor),
                new BbtoolsCommands("java", Path.of("bbtools.jar"), 4, 1), ReadExtensionCaller.Mode.UNREPORTED);

        ReadExtensionStage.Result result = ReadExtensionStage.run(settings, directories, Map.of("S", sample), PRIMERS,
                AmpliconOptions.defaults(), Map.of("S", evidence));

        assertEquals(List.of(
                "extensionUnionRef.fasta from S.fastq", // round 1: one pass, candidate and ends
                "extensionCandidates.fasta from extensionUnionReads.fastq.gz",
                "extensionEnds.fasta from extensionUnionReads.fastq.gz",
                "extensionLocalRef.fasta from doubleTargetMatches.fastq.gz", // the local pool, once
                "extensionCandidates.fasta from S.fastq"), sources); // round 2: no end grew, the check's own pass
        assertTrue(unionHoldsBoth[0], "the pass baits for the candidate and the ends");
        assertEquals(List.of("Tadpole", "search", "BBDuk", "BBDuk", "BBDuk", "BBDuk", "Tadpole", "search", "BBDuk"),
                started);
        assertTrue(result.outcomes().get("S").get("long").called().isEmpty(), "rejected by the read pairs");
        assertTrue(Files.notExists(files.extensionUnionReads()) && Files.notExists(files.extensionUnionRef()),
                "the pass's files are removed");
    }

    @Test
    void aPoolFileThatEndsInsideAReadIsAnError() throws IOException {
        Path cut = Files.writeString(dir.resolve("cut.fq"), "@r1\nACGT\n+\n");
        java.io.UncheckedIOException error = assertThrows(java.io.UncheckedIOException.class, () -> ReadPool.of(cut));
        assertTrue(error.getMessage().startsWith("Unable to read " + cut), error.getMessage());
        assertEquals(ReadPool.key("@pair/1 x"), ReadPool.key("pair/2"), "the mates of a pair are one name");
    }
}
