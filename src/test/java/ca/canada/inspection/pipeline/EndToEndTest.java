package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.FastqDiagnostics;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.ReadExtensionCaller;
import ca.canada.inspection.pipeline.RunMonitor.Step;
import ca.canada.inspection.util.InputCheck;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Whole runs on the five-isolate example (docs/examples/five-isolates) with the BLAST+ and
 * BBTools of the checkout, as the command line and the application run them. Skipped
 * when the tools are not there (a checkout without Git LFS); exclude with
 * {@code -Dsurefire.excludedGroups=end-to-end} for a quick build.
 */
@Tag("end-to-end")
class EndToEndTest {

    private static final Path EXAMPLE = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
    private static final Path PRIMERS = EXAMPLE.resolve("primers.fasta");

    @TempDir
    Path directory;

    /** A test that starts a run's search by hand (readContext) leaves none behind. */
    @AfterEach
    void noSearchLeftBehind() {
        SiteSearch.end();
    }

    @BeforeAll
    static void requireTools() {
        AppPaths.RuntimeLayout layout;
        try {
            layout = AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "BBTools is not in runtime/: " + e.getMessage());
            return;
        }
        // Without Git LFS the tools are small pointer files.
        assumeTrue(sizeOf(layout.bbmapDirectory().resolve("bbtools.jar")) > 100_000, "bbtools.jar is a Git LFS pointer");
    }

    @Test
    void theAssembliesGiveTheReportOfTheExample() throws IOException {
        Path genomes = Files.createDirectory(directory.resolve("genomes"));
        try (Stream<Path> files = Files.list(EXAMPLE.resolve("genomes"))) {
            for (Path file : files.toList()) {
                String name = file.getFileName().toString();
                // Two of the five gzipped, to cover both ways an assembly is read.
                if (name.equals("isolate_02.fasta") || name.equals("isolate_04.fasta")) {
                    gzip(file, genomes.resolve(name + ".gz"));
                } else {
                    Files.copy(file, genomes.resolve(name));
                }
            }
        }
        Path output = directory.resolve("results");

        RunResult result = pipeline(config(genomes, output)).run();

        assertEquals(lines(EXAMPLE.resolve("report.tsv")), lines(report(output)));
        assertEquals(report(output), result.report());
        assertEquals(output.resolve("report.html"), result.html());
        assertEquals(List.of("isolate_01", "isolate_02", "isolate_03", "isolate_04", "isolate_05"), result.samples());
        assertEquals(result.samples(), PreviousRun.open(output).samples());
        assertTrue(Files.size(output.resolve("report.html")) > 0);
        assertTrue(Files.readString(output.resolve("log.txt")).contains("isolate_05.fasta"));
        assertTrue(String.join("\n", record(output)).matches("(?s).*\\n  Tools: BBTools \\d+\\.\\d+, Java \\d.*"),
                "the programs' versions in log.txt");
        assertFalse(Files.readString(output.resolve("log.txt")).contains("Primers at contig ends"));
        // One log (3.0): the record of the run, then every message it gave, to its last.
        List<String> log = lines(output.resolve("log.txt"));
        assertTrue(log.indexOf("Consolidated report: report.tsv") >= 0
                && log.indexOf("Messages of the run:") > log.indexOf("Sample analysed: isolate_05")
                && log.indexOf("Beginning Program Run") == log.indexOf("Messages of the run:") + 1, log.toString());
        assertTrue(log.getLast().matches("Done in \\d+ seconds"), log.getLast());
        // One run, one folder: its files under fixed names, and no working file left.
        try (java.util.stream.Stream<Path> files = Files.list(output)) {
            assertEquals(List.of(".insilicoPCR.lock", "log.txt", "no_product.tsv", "report.html", "report.tsv",
                    "results.json", "run.json", "samples.tsv", "sites"), files.map(file -> file.getFileName().toString()).sorted().toList());
        }
        // LF on every system (on Windows, report.tsv and QAlog.txt ended their lines in CRLF, the other files in LF).
        for (Path written : List.of(report(output), output.resolve("log.txt"),
                output.resolve("sites").resolve("isolate_01.tsv"))) {
            assertFalse(Files.readString(written).contains("\r"), written + ": LF line ends");
        }
        try (Stream<Path> files = Files.walk(output)) {
            assertEquals(List.of(), files.filter(file -> file.getFileName().toString().startsWith("blast_query_"))
                    .toList(), "decompressed BLAST queries left in the results");
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aProductTheThreePrimeRuleAloneRefusesIsListedAsAThreePrimeMismatch() throws IOException {
        // Since 3.1: toxA's product of isolate_01, its forward primer's base 4 from the 3' end changed (an A/T
        // mismatch, a 3' penalty of 1), on a contig of random bases: the site melts high enough, the 3' rule
        // refuses it, the flag line (3, the default of 3.1.0) keeps it.
        StringBuilder isolate = new StringBuilder();
        for (String line : lines(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"))) {
            if (!line.startsWith(">")) {
                isolate.append(line.strip());
            }
        }
        StringBuilder stretch = new StringBuilder(isolate.substring(3900, 4412)); // toxA-F at its base 101
        int changed = 100 + 18; // toxA-F (22 bases): its base 19, 3 bases from the 3' end
        assertEquals('A', stretch.charAt(changed));
        stretch.setCharAt(changed, 'C');
        java.util.Random random = new java.util.Random(11);
        StringBuilder contig = new StringBuilder();
        while (contig.length() < 2_000) {
            contig.append("ACGT".charAt(random.nextInt(4)));
        }
        contig.append(stretch);
        while (contig.length() < 4_000) {
            contig.append("ACGT".charAt(random.nextInt(4)));
        }
        Path genomes = Files.createDirectory(directory.resolve("flagged"));
        Files.writeString(genomes.resolve("isolate.fasta"), ">ctg1\n" + contig + "\n");

        Path output = directory.resolve("flagged_out");
        // The call is asked for: off by default since 3.1.1.
        pipeline(PipelineConfig.builder(genomes, output, PRIMERS).threads(2).ampliconOptions(
                ca.canada.inspection.pcr.AmpliconOptions.builder().threePrimeFlagPenalty(3).build()).build()).run();

        assertEquals(List.of("isolate toxA 312 target 1"),
                cells(report(output), "Sample", "Assay", "AmpliconSize", "SizeCheck", "ThreePrimePenalty"));
        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        Map<String, Object> call = ((List<Map<String, Object>>) results.get("calls")).stream()
                .filter(one -> "toxA".equals(one.get("Assay"))).findFirst().orElseThrow();
        assertEquals(List.of("three-prime", "withheld"), List.of(call.get("Call"), call.get("Group")));
        assertEquals(null, call.get("Positive"));
        assertEquals(1L, ((List<Map<String, Object>>) results.get("products")).getFirst().get("ThreePrimePenalty"));
        // Not counted among the sample's products that count; no reason in no_product.tsv: it is in the report.
        assertEquals(List.of("0"), cells(output.resolve("samples.tsv"), "Detected"));
        assertEquals(List.of(), cells(output.resolve("no_product.tsv"), "Assay").stream()
                .filter("toxA"::equals).toList());
        assertTrue(Files.readString(output.resolve("report.html")).contains("chip three_prime"));
        assertTrue(Files.readString(output.resolve("log.txt")).contains("3' flag line (--3p-flag-penalty): 3"));

        // Without a flag line, as up to 3.0: no product, and the reason gives the site's Tm.
        Path off = directory.resolve("flagged_off");
        pipeline(PipelineConfig.builder(genomes, off, PRIMERS).threads(2).ampliconOptions(ca.canada.inspection.pcr.AmpliconOptions.builder()
                .threePrimeFlagPenalty(0).build()).build()).run();
        assertEquals(List.of(), cells(report(off), "Assay"));
        List<String> reason = cells(off.resolve("no_product.tsv"), "Assay", "Oligo", "Reason").stream()
                .filter(row -> row.startsWith("toxA ")).toList();
        assertEquals(1, reason.size(), reason.toString());
        assertTrue(reason.getFirst().startsWith("toxA toxA-F no site is accepted; the best fails the 3' rule, with a"
                + " 3' penalty of 1, more than 0 (--3p-penalty)") && reason.getFirst().endsWith(
                ", so the 3' rule alone refuses it"), reason.getFirst());

        // An assay that declares 3p=strict: no product either.
        Path strictPrimers = Files.writeString(directory.resolve("strict.fasta"), Files.readString(PRIMERS)
                .replace(">toxA-F size=312", ">toxA-F size=312 3p=strict"));
        Path strict = directory.resolve("flagged_strict");
        pipeline(PipelineConfig.builder(genomes, strict, strictPrimers).threads(2).ampliconOptions(
                ca.canada.inspection.pcr.AmpliconOptions.builder().threePrimeFlagPenalty(3).build()).build()).run();
        assertEquals(List.of(), cells(report(strict), "Assay"));
        assertTrue(cells(strict.resolve("no_product.tsv"), "Assay", "Reason").stream().anyMatch(row ->
                row.startsWith("toxA ") && row.contains("and its assay declares 3p=strict")),
                cells(strict.resolve("no_product.tsv"), "Assay", "Reason").toString());
    }

    @Test
    void aChromosomeLongSequenceIsSearchedWholeAndItsProductsKeepTheirPlace() throws IOException {
        // Up to 2.x a sequence over 1 Mb was given to BLAST in overlapping pieces, its hits put back on it. Here
        // the toxA product of isolate_01 (4001-4312 there) lies across the millionth base, where a piece ended.
        StringBuilder isolate = new StringBuilder();
        for (String line : lines(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"))) {
            if (!line.startsWith(">")) {
                isolate.append(line.strip());
            }
        }
        java.util.Random random = new java.util.Random(7);
        StringBuilder chromosome = new StringBuilder();
        int site = 1_000_000 - 400; // 0-based start of the copied stretch
        while (chromosome.length() < site) {
            chromosome.append("ACGT".charAt(random.nextInt(4)));
        }
        chromosome.append(isolate, 3900, 4412); // bases 3901-4412 of isolate_01
        while (chromosome.length() < 1_500_000) {
            chromosome.append("ACGT".charAt(random.nextInt(4)));
        }
        Path genomes = Files.createDirectory(directory.resolve("chromosome"));
        StringBuilder fasta = new StringBuilder(">chr1 a sequence longer than a piece\n");
        for (int i = 0; i < chromosome.length(); i += 80) {
            fasta.append(chromosome, i, Math.min(chromosome.length(), i + 80)).append('\n');
        }
        Files.writeString(genomes.resolve("big.fasta"), fasta);
        Path output = directory.resolve("chromosome-results");

        pipeline(config(genomes, output)).run();

        // Where it is on the sequence: 101 bases into the stretch copied from 3901.
        int start = site + (4001 - 3901) + 1;
        String expected = "big\ttoxA\t" + start + "-" + (start + 311) + "\t312\tchr1";
        assertTrue(lines(report(output)).stream().anyMatch(row -> row.startsWith(expected)),
                expected + " in " + lines(report(output)));
        try (Stream<Path> files = Files.walk(output)) {
            assertEquals(List.of(), files.filter(file -> file.getFileName().toString().startsWith("blast_query_"))
                    .toList(), "the copy in pieces left in the results");
        }
    }

    @Test
    void aPrimerSiteCutByTheStartOfAPieceGetsTheVerdictItGetsInAShortContig() throws IOException {
        // toxA-F starts at 999,000 of a long sequence, a base before the second piece (999,001 on): that piece
        // holds it cut, and BLAST trims its first 5 bases there, past a mismatch at its base 5. Kept, the cut copy
        // passed as a site of no mismatch, with 5 unaligned 5' bases; the same site in a short contig has one.
        StringBuilder isolate = new StringBuilder();
        for (String line : lines(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"))) {
            if (!line.startsWith(">")) {
                isolate.append(line.strip());
            }
        }
        StringBuilder stretch = new StringBuilder(isolate.substring(3900, 4412)); // toxA-F at its base 101
        int mismatch = 100 + 4; // toxA-F's base 5
        stretch.setCharAt(mismatch, stretch.charAt(mismatch) == 'A' ? 'C' : 'A');
        java.util.Random random = new java.util.Random(5);
        java.util.function.IntFunction<String> randomBases = length -> {
            StringBuilder bases = new StringBuilder();
            while (bases.length() < length) {
                bases.append("ACGT".charAt(random.nextInt(4)));
            }
            return bases.toString();
        };
        String chromosome = randomBases.apply(999_000 - 1 - 100) + stretch + randomBases.apply(600_000);
        Path genomes = Files.createDirectory(directory.resolve("cut"));
        Files.writeString(genomes.resolve("big.fasta"), ">chr1\n" + chromosome + "\n");
        Files.writeString(genomes.resolve("small.fasta"), ">ctg1\n" + randomBases.apply(2_000) + stretch
                + randomBases.apply(2_000) + "\n");
        Path output = directory.resolve("cut-results");

        // At 50 °C, so that the site with its mismatch is accepted wherever it lies: what is checked is that both
        // copies get the same verdict.
        pipeline(PipelineConfig.builder(genomes, output, PRIMERS).threads(2).ampliconOptions(
                ca.canada.inspection.pcr.AmpliconOptions.builder().tmGate(ca.canada.inspection.pcr.TmGate.at(50))
                        .build()).build()).run();

        // Gene, size, primers, mismatches and 5' unaligned bases: the same for both.
        List<String> rows = lines(report(output));
        java.util.function.Function<String, List<String>> verdicts = sample -> rows.stream()
                .filter(row -> row.startsWith(sample + "\t"))
                .map(row -> {
                    String[] cells = row.split("\t", -1);
                    return String.join(" ", cells[1], cells[3], cells[6], cells[7], cells[8], cells[9], cells[10],
                            cells[11], cells[17], cells[18]);
                }).sorted().toList();
        List<String> small = verdicts.apply("small");
        assertTrue(small.stream().anyMatch(verdict -> verdict.startsWith("toxA ")), small.toString());
        assertEquals(small, verdicts.apply("big"));
    }

    @Test
    void aProductAcrossABreakInTheAssemblyIsWarnedAbout() throws IOException {
        // isolate_01 gives toxA at 4001-4312 of its one contig; cut the contig at 4150.
        List<String> lines = lines(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"));
        String sequence = String.join("", lines.subList(1, lines.size()));
        Path genomes = Files.createDirectory(directory.resolve("broken"));
        Files.writeString(genomes.resolve("isolate_01.fasta"), ">part_a\n" + sequence.substring(0, 4150) + "\n>part_b\n"
                + sequence.substring(4150) + "\n");
        Recorder monitor = new Recorder();
        Path output = directory.resolve("broken-results");

        pipeline(config(genomes, output), monitor).run();

        assertEquals(List.of("isolate_01 stxQ 118 target"), products(report(output)));
        List<String> warnings = monitor.warnings.stream().filter(line -> line.contains("contig")).toList();
        assertEquals(1, warnings.size(), monitor.warnings.toString());
        // Nothing is lost at the cut, so the smallest product across it is the real one.
        assertTrue(warnings.getFirst().startsWith("Warning: sample isolate_01, assay toxA: no product, but the"
                + " primers bind near the ends of two contigs:"), warnings.getFirst());
        assertTrue(warnings.getFirst().contains("Joined, they would give a product of at least 312 bp"),
                warnings.getFirst());
        assertTrue(Files.readString(output.resolve("log.txt"))
                .contains("Primers at contig ends: sample isolate_01, assay toxA:"));
        String html = Files.readString(output.resolve("report.html"));
        assertTrue(html.contains("Primers at contig ends (FASTA input)"));
        assertTrue(html.contains("no product, primers at contig ends"));
    }

    @Test
    void readsGiveTheProductsOfTheirIsolateAndTheWindowGetsEveryLine() throws IOException {
        Recorder monitor = new Recorder();
        Path output = directory.resolve("reads-results");

        pipeline(config(EXAMPLE.resolve("reads"), output), monitor).run();

        assertEquals(List.of("isolate_01 stxQ 118 target", "isolate_01 toxA 312 target"), products(report(output)));
        // Called on the reads' mini-assembly, which the report tells from an assembly given as input.
        List<String> header = List.of(lines(report(output)).getFirst().split("\t", -1));
        assertEquals(List.of("mini-assembly", "mini-assembly"), lines(report(output)).stream().skip(1)
                .map(line -> line.split("\t", -1)[header.indexOf("Source")]).toList());
        // As the application shows them: no program wrote to the console, every step was reported.
        assertEquals(Arrays.asList(Step.values()), monitor.steps);
        assertTrue(monitor.programLines.stream().anyMatch(line -> line.contains("BBDuk")), "no BBDuk output");
        assertTrue(monitor.programLines.stream().anyMatch(line -> line.contains("Tadpole")), "no Tadpole output");
        assertTrue(monitor.messages.contains("Completed read-level amplicon search"), monitor.messages.toString());
        assertTrue(monitor.messages.stream().anyMatch(line -> line.startsWith("Done in ")));
        assertFalse(monitor.sampleProgress.isEmpty());
        assertTrue(String.join("\n", record(output)).contains("  Tadpole assembly (FASTQ, --tadpole-...): k="));
        assertTrue(monitor.messages.contains("  Search for primer sites: the program's own"),
                "the run's log lists its settings");
    }

    @Test
    void samplesProcessedAtOnceShareTheThreads() throws IOException {
        Path reads = twoSamples("first", "second");
        Recorder monitor = new Recorder();
        Path output = directory.resolve("two-samples-results");

        pipeline(config(reads, output), monitor).run();

        // Two threads: both samples at once with one thread each, or, on a small heap, one after the other.
        ChildJavaMemory.Share share = ChildJavaMemory.share(ChildJavaMemory.budgetGiB(), 2, 2);
        assertTrue(monitor.messages.stream().anyMatch(line -> line.startsWith("BBTools: ")
                && line.endsWith(share.threads() + " threads and -Xmx" + share.memoryGiB() + "g")), monitor.messages.toString());
        List<String> commands = monitor.programLines.stream().filter(line -> line.startsWith("Executing ")).toList();
        assertFalse(commands.isEmpty());
        for (String command : commands) {
            assertTrue(command.matches(".*\\bthreads=" + share.threads() + "[,\\]].*"), command);
        }
        assertEquals(List.of("first stxQ 118 target", "first toxA 312 target",
                "second stxQ 118 target", "second toxA 312 target"), products(report(output)));
    }

    @ParameterizedTest
    @EnumSource(OutOfMemory.class)
    void aSampleThatRunsOutOfMemoryIsRunAgainAloneWithAllTheMemory(OutOfMemory how) throws IOException {
        Recorder monitor = new Recorder();
        Path output = directory.resolve("out-of-memory-results");
        // 8 GiB and 2 threads: the two samples get 4 GiB and 1 thread each, alone 8 GiB and 2 threads.
        PipelineContext context = readContext(twoSamples("big", "small"), output, 8, monitor, how);

        FastqProcessor.process(context);

        assertEquals(List.of("Warning: Tadpole ran out of memory on sample big with -Xmx4g; it will be run again"
                + " after the other samples, alone, with -Xmx8g"), monitor.warnings);
        assertTrue(monitor.messages.contains(
                "Running the samples that ran out of memory again, one at a time, with 2 threads and -Xmx8g: big"),
                monitor.messages.toString());
        assertTrue(monitor.messages.contains("Completed sample big"), monitor.messages.toString());
        // Run again from the assembly on: no baiting twice (the first bait, its substitution pass, the second bait and
        // the anchors' trimming, a sample).
        assertEquals(8, executed(monitor, "jgi.BBDuk").size());
        // The assembly: its k-mers loaded on the sample's threads, its contigs built on one (buildthreads=1).
        assertEquals(List.of("threads=1", "threads=2"), executed(monitor, "assemble.Tadpole"));
        // Only "small" is left to merge at once: it runs alone, with everything, and so does "big" after it.
        assertEquals(List.of("threads=2", "threads=2"), executed(monitor, "jgi.BBMerge"));
        assertTrue(monitor.messages.contains("BBTools: one sample at a time, with 2 threads and -Xmx8g"),
                monitor.messages.toString());
        for (String sample : List.of("big", "small")) {
            Path assembly = context.directories().sample(sample).assembly();
            assertTrue(Files.size(assembly) > 0, assembly.toString());
        }
    }

    @Test
    void aSampleRunAgainAloneWhoseReadsBbdukRefusesIsLeftOut() throws IOException {
        // Out of memory in the first bait, then its reads refused when run again alone: the run failed, where
        // reads refused in the first pass leave the sample out.
        Recorder monitor = new Recorder();
        PipelineContext context = readContext(twoSamples("big", "small"), directory.resolve("refused-again"), 8,
                monitor, """
                  *-Xmx4g*jgi.BBDuk*big_R1*)
                    %s ;;
                  *-Xmx8g*jgi.BBDuk*big_R1*)
                    echo 'Exception: the file is not FASTQ (stand-in)' >&2; exit 1 ;;
                """.formatted(OutOfMemory.JAVA_RUNTIME.script));

        FastqProcessor.process(context);

        assertFalse(context.samples().containsKey("big"), context.samples().keySet().toString());
        assertTrue(context.samples().containsKey("small"));
        assertTrue(context.inputIssues().stream().anyMatch(issue -> issue.sample().equals("big")),
                context.inputIssues().toString());
        assertTrue(Files.size(context.directories().sample("small").assembly()) > 0);
    }

    @ParameterizedTest
    @EnumSource(OutOfMemory.class)
    void aSampleThatRunsOutOfMemoryAloneFailsTheRunWithAHint(OutOfMemory how) throws IOException {
        Recorder monitor = new Recorder();
        // 4 GiB: one sample at a time already, with all of it.
        PipelineContext context = readContext(twoSamples("big", "small"), directory.resolve("results"), 4, monitor,
                how);

        PipelineException error = assertThrows(PipelineException.class, () -> FastqProcessor.process(context));

        assertTrue(RunFailure.isForTheUser(error));
        assertTrue(RunFailure.lines(error).stream().anyMatch(line -> line.contains(
                "Tadpole ran out of memory on sample big with -Xmx4g, all it had. Give the BBTools programs more with"
                        + " --memory")), RunFailure.lines(error).toString());
        assertTrue(monitor.warnings.isEmpty(), monitor.warnings.toString());
    }

    @Test
    void readsAreExtendedForAnAssayWithoutAProductOfItsDeclaredSize() throws IOException {
        // toxA gives 312 bp; declaring 500 bp makes the target mode extend its reads.
        Path primers = Files.writeString(directory.resolve("primers.fasta"),
                Files.readString(PRIMERS).replace(">toxA-F size=312", ">toxA-F size=500"));
        Path output = directory.resolve("extension-results");
        PipelineConfig config = PipelineConfig.builder(EXAMPLE.resolve("reads"), output, primers).threads(2)
                .readMinFraction(0.3).readExtension(ReadExtensionCaller.Mode.TARGET).inputCheck(InputCheck.Depth.QUICK)
                .keepWork(true).build();
        Recorder monitor = new Recorder();

        pipeline(config, monitor).run();

        Path sampleDir = output.resolve("work").resolve("isolate_01");
        assertTrue(Files.size(new SampleFiles(sampleDir, "isolate_01").extendedReads()) > 0, "no extended reads");
        assertTrue(Files.isRegularFile(new SampleFiles(sampleDir, "isolate_01").extendedReadsHits()));
        assertTrue(monitor.messages.contains("Completed read extension"), monitor.messages.toString());
        assertTrue(monitor.programLines.stream().anyMatch(line -> line.contains("extend")), "Tadpole did not extend");
        // The 312 bp product is still reported, as a product of another size than the one declared.
        assertTrue(products(report(output)).stream().anyMatch(row -> row.startsWith("isolate_01 toxA 312 ")),
                products(report(output)).toString());
        assertTrue(String.join("\n", record(output)).contains("  Read extension (FASTQ, --read-extension): target"));
        assertCalledAssaysAreReported(output);
    }

    /**
     * The FASTQ diagnostics and the report decide separately whether an assay was called from the
     * reads: the two must agree, or the diagnostics would say "called" for an assay with no row.
     */
    private static void assertCalledAssaysAreReported(Path output) throws IOException {
        Path diagnostics = output.resolve("fastq_diagnostics.tsv");
        List<String> reported = products(report(output)).stream()
                .map(row -> String.join(" ", List.of(row.split(" ")).subList(0, 2))).toList();
        List<String> rows = lines(diagnostics);
        List<String> header = List.of(rows.getFirst().split("\t", -1));
        for (String row : rows.subList(1, rows.size())) {
            String[] cells = row.split("\t", -1);
            if (FastqDiagnostics.Status.valueOf(cells[header.indexOf("Status")]).isCalled()) {
                String pair = cells[header.indexOf("Sample")] + " " + cells[header.indexOf("Assay")];
                assertTrue(reported.contains(pair), pair + " is called in the diagnostics but has no row: " + reported);
            }
        }
    }

    @Test
    void aProductLongerThanTheBaitedReadsReachIsClosedInRounds() throws IOException {
        // A 2,500 bp product in 40x reads of 2 x 150 bases (fragments of 350): the baited reads run out about a
        // fragment from each primer, and the read extension, through them only, never closed it (before
        // 0.15.3, nothing over 1.5 to 2 kb). Rounds bait more reads from the ends of the extended reads.
        java.util.Random random = new java.util.Random(13);
        StringBuilder genome = new StringBuilder();
        while (genome.length() < 12_000) {
            genome.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        genome.replace(5_000, 5_020, forward);
        genome.replace(7_480, 7_500, reverseComplement(reverse)); // the product: 5,001 to 7,500
        Path input = Files.createDirectory(directory.resolve("long-reads"));
        simulatePairs(genome, 40, random, input, "long");
        Path primers = Files.writeString(directory.resolve("long-primers.fasta"), ">long-F\n" + forward + "\n>long-R\n"
                + reverse + "\n");
        Path output = directory.resolve("long-results");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of("long long 2500 "), products(report(output)), () -> {
            try {
                return Files.readString(output.resolve("fastq_diagnostics.tsv"));
            } catch (IOException e) {
                return e.toString();
            }
        });
    }

    /**
     * Error-free pairs of 2 x 150 bases from fragments of 350 of {@code genome}, at {@code coverage}, on both
     * strands, as {@code name_R1.fastq.gz} and {@code name_R2.fastq.gz} in {@code folder}.
     */
    private static void simulatePairs(CharSequence genome, int coverage, java.util.Random random, Path folder,
                                      String name) throws IOException {
        simulatePairs(genome, coverage, random, folder, name, "p");
    }

    /** As {@link #simulatePairs(CharSequence, int, java.util.Random, Path, String)}, the reads named {@code prefix} and a number. */
    private static void simulatePairs(CharSequence genome, int coverage, java.util.Random random, Path folder,
                                      String name, String prefix) throws IOException {
        StringBuilder first = new StringBuilder();
        StringBuilder second = new StringBuilder();
        String quality = "I".repeat(150);
        for (int pair = 0; pair < coverage * genome.length() / 300; pair++) {
            int start = random.nextInt(genome.length() - 350);
            String fragment = genome.subSequence(start, start + 350).toString();
            String one = random.nextBoolean() ? reverseComplement(fragment) : fragment;
            first.append('@').append(prefix).append(pair).append("/1\n").append(one, 0, 150).append("\n+\n").append(quality).append('\n');
            second.append('@').append(prefix).append(pair).append("/2\n").append(reverseComplement(one).substring(0, 150))
                    .append("\n+\n").append(quality).append('\n');
        }
        gzip(first.toString().getBytes(StandardCharsets.UTF_8), folder.resolve(name + "_R1.fastq.gz"));
        gzip(second.toString().getBytes(StandardCharsets.UTF_8), folder.resolve(name + "_R2.fastq.gz"));
    }

    @Test
    void bothAllelesOfALocusOfTwoProductSizesAreCalledFromReads() throws IOException {
        // Two alleles, 3,000 and 2,900 bp (a deletion of 100 inside the product), 30x each: at the branch, the reads
        // extended from the forward primer took one allele and those from the reverse primer the other, and with 2
        // needed from each side neither allele was called, a plain negative (before 0.15.3).
        java.util.Random random = new java.util.Random(23);
        StringBuilder genome = new StringBuilder();
        while (genome.length() < 9_000) {
            genome.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        genome.replace(3_000, 3_020, forward);
        genome.replace(5_980, 6_000, reverseComplement(reverse)); // 3,001 to 6,000
        StringBuilder other = new StringBuilder(genome).delete(4_400, 4_500);
        Path input = Files.createDirectory(directory.resolve("allele-reads"));
        simulatePairs(genome, 30, random, input, "a");
        simulatePairs(other, 30, random, input, "b");
        // One sample of the two: its files joined.
        for (String mate : List.of("_R1.fastq.gz", "_R2.fastq.gz")) {
            byte[] both = concat(Files.readAllBytes(input.resolve("a" + mate)), Files.readAllBytes(input.resolve("b" + mate)));
            Files.write(input.resolve("het" + mate), both);
            Files.delete(input.resolve("a" + mate));
            Files.delete(input.resolve("b" + mate));
        }
        Path primers = Files.writeString(directory.resolve("allele-primers.fasta"), ">het-F\n" + forward + "\n>het-R\n"
                + reverse + "\n");
        Path output = directory.resolve("allele-results");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of("het het 2900 ", "het het 3000 "), products(report(output)), () -> {
            try {
                return Files.readString(output.resolve("fastq_diagnostics.tsv"));
            } catch (IOException e) {
                return e.toString();
            }
        });
    }

    @Test
    @SuppressWarnings("unchecked")
    void aMixedSampleListsEachVersionOfItsProductByItsOwnReadsFromContigsAsFromReads() throws IOException {
        // Reads of two genomes that hold the same 100 bp product of a probe assay, mixed 9 to 1 (180x and 20x): in
        // nine copies of ten the probe's site has five other bases, and the probe melts too low. The version with
        // the probe is a minority product, on counts the run takes from the reads; the version without it is the
        // one most reads hold, and the assay keeps the probe's reason (decided 2026-12, M1, M5 and M6).
        java.util.Random random = new java.util.Random(71);
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        String probe = "TGGCAATCCGATTACGGACTTGCA";
        String changed = "TGGCTATCGGATAACGCACTAGCA";
        StringBuilder whole = new StringBuilder();
        while (whole.length() < 3_000) {
            whole.append("ACGT".charAt(random.nextInt(4)));
        }
        whole.replace(1_000, 1_020, forward);
        whole.replace(1_040, 1_064, probe);
        whole.replace(1_080, 1_100, reverseComplement(reverse)); // the product: 1,001 to 1,100
        StringBuilder without = new StringBuilder(whole).replace(1_040, 1_064, changed);
        Path input = Files.createDirectory(directory.resolve("mixed-reads"));
        simulatePairs(without, 180, random, input, "a", "changed");
        simulatePairs(whole, 20, random, input, "b", "whole");
        for (String mate : List.of("_R1.fastq.gz", "_R2.fastq.gz")) {
            Files.write(input.resolve("mix" + mate), concat(Files.readAllBytes(input.resolve("a" + mate)),
                    Files.readAllBytes(input.resolve("b" + mate))));
            Files.delete(input.resolve("a" + mate));
            Files.delete(input.resolve("b" + mate));
        }
        Path primers = Files.writeString(directory.resolve("mixed-primers.fasta"), ">q-F\n" + forward + "\n>q-R\n"
                + reverse + "\n>q-P\n" + probe + "\n");
        String[] columns = {"Assay", "AmpliconSize", "ProbeDetected", "ReadsSupporting", "ReadsInformative",
                "Minority"};

        // On the contigs of the mini-assembly, then with no contig kept (a coverage none reaches): from reads.
        // Without the read extension, which is not what is looked at: an assay with no product that counts has
        // its reads extended, in rounds, for a longer product.
        Path onContigs = directory.resolve("mixed-contigs");
        pipeline(PipelineConfig.builder(input, onContigs, primers).threads(2)
                .readExtension(ReadExtensionCaller.Mode.OFF).build()).run();
        Path fromReads = directory.resolve("mixed-from-reads");
        pipeline(PipelineConfig.builder(input, fromReads, primers).threads(2)
                .readExtension(ReadExtensionCaller.Mode.OFF).tadpole(new TadpoleOptions(
                TadpoleOptions.DEFAULT_K, TadpoleOptions.DEFAULT_MIN_COUNT_SEED, 100_000,
                TadpoleOptions.DEFAULT_MIN_CONTIG)).build()).run();

        List<String> rows = cells(report(fromReads), columns).stream().sorted().toList();
        assertEquals(List.of("reads", "reads"), cells(report(fromReads), "Source"));
        assertEquals(2, rows.size(), rows.toString());
        String[] no = rows.get(0).split(" ", -1);
        String[] yes = rows.get(1).split(" ", -1);
        assertEquals(List.of("q 100 no", "q 100 yes"), List.of(String.join(" ", no[0], no[1], no[2]),
                String.join(" ", yes[0], yes[1], yes[2])));
        int lacking = Integer.parseInt(no[3]);
        int holding = Integer.parseInt(yes[3]);
        int informative = Integer.parseInt(yes[4]);
        // Each version on its own reads: they add up to the reads that could hold the product, at most, and the
        // one with the probe, in a tenth of the copies, is under the 30% a call needs.
        assertEquals(no[4], yes[4], "one locus, the same reads could hold either version");
        assertTrue(holding >= 2 && lacking > holding && lacking + holding <= informative, rows.toString());
        assertTrue(holding < 0.3 * informative && lacking >= 0.3 * informative, rows.toString());
        assertEquals(List.of("", "yes"), List.of(no[5], yes[5]), rows.toString());
        // The same versions, with the same counts, whichever way the products were found: the contigs' rows are
        // the mini-assembly's (this held too had the mini-assembly built no contig, both runs then from reads).
        assertEquals(rows, cells(report(onContigs), columns).stream().sorted().toList());
        assertEquals(List.of("mini-assembly", "mini-assembly"), cells(report(onContigs), "Source"));
        for (Path output : List.of(onContigs, fromReads)) {
            // Not detected, with the probe's reason, though a minority of the reads hold the product with it.
            assertEquals(List.of("mix q q-P"), cells(output.resolve("no_product.tsv"), "Sample", "Assay", "Oligo"));
            // Its own reason for the product without it, with its best site there: its accepted sites are in the
            // version with it, not "elsewhere" (on contigs, the reason said so, without a site).
            List<String> reason = cells(output.resolve("no_product.tsv"), "Reason", "BestSite");
            assertTrue(reason.getFirst().contains("the best melts at") && !reason.getFirst().contains("elsewhere")
                    && !reason.getFirst().endsWith(" "), reason.toString());
            Map<String, Object> call = ((List<Map<String, Object>>) ca.canada.inspection.util.Json.parseObject(
                    Files.readString(output.resolve("results.json"))).get("calls")).getFirst();
            assertEquals(List.of("minority", "withheld"), List.of(call.get("Call"), call.get("Group")));
            assertEquals(null, call.get("Positive"));
            assertTrue(String.valueOf(call.get("Note")).startsWith("Minority product: held by under 30%"
                    + " (--read-min-fraction) of the reads that could hold it."), String.valueOf(call.get("Note")));
        }
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] both = java.util.Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, both, first.length, second.length);
        return both;
    }

    /** A 14 kb genome with a 2,500 bp product at 5,001-7,500, its primers {@code forward} and {@code reverse}. */
    private static StringBuilder genomeWithLongProduct(java.util.Random random, String forward, String reverse) {
        StringBuilder genome = new StringBuilder();
        while (genome.length() < 14_000) {
            genome.append("ACGT".charAt(random.nextInt(4)));
        }
        genome.replace(5_000, 5_020, forward);
        genome.replace(7_480, 7_500, reverseComplement(reverse));
        return genome;
    }

    private void assertLongProductCalled(String name, CharSequence genome, String forward, String reverse,
                                         java.util.Random random) throws IOException {
        Path input = Files.createDirectory(directory.resolve(name + "-reads"));
        simulatePairs(genome, 40, random, input, name);
        Path primers = Files.writeString(directory.resolve(name + "-primers.fasta"), ">long-F\n" + forward
                + "\n>long-R\n" + reverse + "\n");
        Path output = directory.resolve(name + "-results");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of(name + " long 2500 "), products(report(output)), () -> {
            try {
                return Files.readString(output.resolve("fastq_diagnostics.tsv"));
            } catch (IOException e) {
                return e.toString();
            }
        });
    }

    /** The cells of {@code columns} of each row of {@code report}, joined by blanks, in the report's order. */
    private static List<String> cells(Path report, String... columns) throws IOException {
        List<String> rows = lines(report);
        List<String> header = List.of(rows.getFirst().split("\t", -1));
        return rows.stream().skip(1).map(row -> row.split("\t", -1)).map(row -> java.util.Arrays.stream(columns)
                .map(column -> row[header.indexOf(column)]).collect(java.util.stream.Collectors.joining(" "))).toList();
    }

    @Test
    void aDegeneratePrimerIsOneOligoOfTheReportAndEachOfItsSequencesIsSearched() throws IOException {
        // The forward primer's 10th base is R (A or G): one genome holds its site with A, the other with G.
        java.util.Random random = new java.util.Random(43);
        String forward = "GATCGGAAGRGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        Path input = Files.createDirectory(directory.resolve("degenerate-in"));
        for (char base : "AG".toCharArray()) {
            StringBuilder genome = new StringBuilder();
            while (genome.length() < 1_000) {
                genome.append("ACGT".charAt(random.nextInt(4)));
            }
            genome.replace(100, 120, forward.replace('R', base));
            genome.replace(380, 400, reverseComplement(reverse));
            Files.writeString(input.resolve("with" + base + ".fasta"), ">c1\n" + genome + "\n");
        }
        Path primers = Files.writeString(directory.resolve("degenerate-primers.fasta"), ">deg-F\n" + forward
                + "\n>deg-R\n" + reverse + "\n");
        Path output = directory.resolve("degenerate-out");
        Recorder monitor = new Recorder();

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).keepWork(true).build(), monitor).run();

        // The report names the oligo as the primer file does, whichever of its sequences is found.
        assertEquals(List.of("withA deg deg-F deg-R 300 0", "withG deg deg-F deg-R 300 0"),
                cells(report(output), "Sample", "Assay", "ForwardPrimer", "ReversePrimer", "AmpliconSize",
                        "ForwardMismatches"));
        // The table of a sample's sites names each sequence found: the first is that with A, the second with G
        // (the other one may be accepted there too, with its mismatch: the report gives the one that binds best).
        for (String[] sample : new String[][]{{"withA", "deg-F_0"}, {"withG", "deg-F_1"}}) {
            List<String> named = lines(output.resolve("sites").resolve(sample[0] + ".tsv")).stream().skip(1).map(line -> line.split("\t")[1]).toList();
            assertTrue(named.contains(sample[1]) && named.contains("deg-R"), named.toString());
            assertTrue(List.of("deg-F_0", "deg-F_1", "deg-R").containsAll(named), named.toString());
        }
        // The log, log.txt and the HTML report say how many sequences it stands for.
        assertTrue(monitor.messages.stream().anyMatch(line -> line.matches(
                "  deg-F \\d+\\.\\d to \\d+\\.\\d °C \\(2 sequences\\)")), monitor.messages.toString());
        assertTrue(record(output).stream().anyMatch(line -> line.contains("deg-F")
                && line.contains("(2 sequences)")));
        assertTrue(Files.readString(output.resolve("report.html"))
                .contains("deg-F: 2 sequences"));
        assertEquals(List.of(">deg-F_0", forward.replace('R', 'A'), ">deg-F_1", forward.replace('R', 'G'), ">deg-R",
                reverse), lines(output.resolve("work").resolve("primers.fasta")));
    }

    @Test
    void aProductWhoseProbeDoesNotBindIsReportedAsNotDetected() throws IOException {
        // Two genomes with the same product of a probe assay: in one the probe's site is whole, in the other five
        // of its bases differ and it melts too low. Up to 2.x the second had no row.
        java.util.Random random = new java.util.Random(47);
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        String probe = "TGGCAATCCGATTACGGACTTGCA";
        String changed = "TGGCTATCGGATAACGCACTAGCA";
        Path input = Files.createDirectory(directory.resolve("probe-in"));
        for (String[] genomeOf : new String[][]{{"whole", probe}, {"changed", changed}}) {
            StringBuilder genome = new StringBuilder();
            while (genome.length() < 1_000) {
                genome.append("ACGT".charAt(random.nextInt(4)));
            }
            genome.replace(100, 120, forward);
            genome.replace(200, 224, genomeOf[1]);
            genome.replace(380, 400, reverseComplement(reverse));
            Files.writeString(input.resolve(genomeOf[0] + ".fasta"), ">c1\n" + genome + "\n");
        }
        Path primers = Files.writeString(directory.resolve("probe-primers.fasta"), ">q-F\n" + forward + "\n>q-R\n"
                + reverse + "\n>q-P\n" + probe + "\n");
        Path output = directory.resolve("probe-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        // Both products, the second with the probe's best site in it, which the rules reject.
        assertEquals(List.of("changed q 101-400 300 q-P 201-224 5 no", "whole q 101-400 300 q-P 201-224 0 yes"),
                cells(report(output), "Sample", "Assay", "GenomeLocation", "AmpliconSize", "Probe", "ProbeLocation",
                        "ProbeMismatches", "ProbeDetected"));
        List<String> probeTm = cells(report(output), "Sample", "ProbeTm");
        assertTrue(Double.parseDouble(probeTm.getFirst().split(" ")[1]) < 55, probeTm.toString());
        // The assay is not detected there: it is among the assays without a product, with the probe's reason.
        assertEquals(List.of("changed q q-P"), cells(output
                .resolve("no_product.tsv"), "Sample", "Assay", "Oligo"));
        String html = Files.readString(output.resolve("report.html"));
        assertTrue(html.contains("Not detected: a product was found, but its probe has no accepted site in it."));
        assertTrue(html.contains("q-P (not detected)"));
    }

    @Test
    void aProductAcrossTheOriginOfACircularSequenceIsReported() throws IOException {
        // A 3,000-bp plasmid marked circular=true: forward at 2,901-2,920, reverse at 81-100, a probe across the
        // origin (2,991-3,000 then 1-10). Written from its origin, the product was in two pieces and not reported;
        // the same sequence unmarked is linear, and has none.
        java.util.Random random = new java.util.Random(41);
        StringBuilder plasmid = new StringBuilder();
        while (plasmid.length() < 3_000) {
            plasmid.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        String probe = "TGGCAATCCGATTACGGACT";
        plasmid.replace(2_900, 2_920, forward);
        plasmid.replace(80, 100, reverseComplement(reverse));
        plasmid.replace(2_990, 3_000, probe.substring(0, 10));
        plasmid.replace(0, 10, probe.substring(10));
        Path input = Files.createDirectory(directory.resolve("circle-in"));
        Files.writeString(input.resolve("plasmid.fasta"), ">pA length=3000 circular=true\n" + plasmid + "\n");
        Files.writeString(input.resolve("linear.fasta"), ">pA length=3000\n" + plasmid + "\n");
        Path primers = Files.writeString(directory.resolve("circle-primers.fasta"), ">circ-F\n" + forward
                + "\n>circ-R\n" + reverse + "\n>circ-P\n" + probe + "\n");
        Path output = directory.resolve("circle-out");

        // The probe's site, cut in two halves of 10 bases by the origin, is found whole, on the circle.
        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of("plasmid circ 2901-100 200 circ-P 2991-10 20"), cells(report(output), "Sample", "Assay",
                "GenomeLocation", "AmpliconSize", "Probe", "ProbeLocation", "ProbeSize"));
    }

    @Test
    void aProbeWhoseTrimmedEndLiesBeforeTheOriginStartsAtTheCirclesEnd() throws IOException {
        // A 26-base probe at 2,998-3,000 then 1-23, a mismatch at its 3rd base: BLAST aligns its bases 4 to 26, and
        // the 3 before them, past the origin backwards, gave ProbeLocation -2-23.
        java.util.Random random = new java.util.Random(47);
        StringBuilder plasmid = new StringBuilder();
        while (plasmid.length() < 3_000) {
            plasmid.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        String probe = "TGGCAATCCGATTACGGACTAGCTTC";
        plasmid.replace(2_900, 2_920, forward);
        plasmid.replace(80, 100, reverseComplement(reverse));
        String site = probe.substring(0, 2) + (probe.charAt(2) == 'G' ? 'C' : 'G') + probe.substring(3);
        plasmid.replace(2_997, 3_000, site.substring(0, 3));
        plasmid.replace(0, 23, site.substring(3));
        Path input = Files.createDirectory(directory.resolve("probe-origin-in"));
        Files.writeString(input.resolve("plasmid.fasta"), ">pX circular=true\n" + plasmid + "\n");
        Path primers = Files.writeString(directory.resolve("probe-origin-primers.fasta"), ">a-F\n" + forward
                + "\n>a-R\n" + reverse + "\n>a-P\n" + probe + "\n");
        Path output = directory.resolve("probe-origin-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of("plasmid a 2901-100 200 a-P 2998-23 26"), cells(report(output), "Sample", "Assay",
                "GenomeLocation", "AmpliconSize", "Probe", "ProbeLocation", "ProbeSize"));
    }

    @Test
    void aFolderThatHoldsARunIsRefusedUnlessForced() throws IOException {
        // One run, one folder (3.0): up to 2.x a second run wrote report(1).tsv beside the first one's report.
        Path output = directory.resolve("held");
        pipeline(config(EXAMPLE.resolve("genomes"), output), new Recorder()).run();
        List<String> first = lines(output.resolve("report.tsv"));
        assertFalse(Files.exists(output.resolve("work")), "the working files are removed when the run ends");
        Path notes = Files.writeString(output.resolve("notes.txt"), "the user's own");

        OutputFolderHoldsARun refused = assertThrows(OutputFolderHoldsARun.class,
                () -> pipeline(config(EXAMPLE.resolve("genomes"), output), new Recorder()).run());

        assertEquals("The output folder " + output + " already holds a run (log.txt, no_product.tsv, report.html,"
                + " report.tsv, results.json, run.json, samples.tsv, sites): each run has a folder of its own. Choose another output folder, or give"
                + " --force to replace that run's files.", refused.getMessage());
        assertTrue(RunFailure.isForTheUser(refused));
        assertEquals(first, lines(output.resolve("report.tsv")), "the run it holds is untouched");
        assertTrue(lines(output.resolve("log.txt")).contains("Consolidated report: report.tsv"), "and its log");
        assertFalse(Files.exists(output.resolve("work")));

        // Forced, with an input whose every file is faulty: found before the earlier run's files go, and nothing
        // of this run is written in the folder, its log neither.
        Path faulty = Files.createDirectory(directory.resolve("faulty"));
        Files.writeString(faulty.resolve("empty.fasta"), "");
        List<String> logBefore = lines(output.resolve("log.txt"));
        PipelineException noSample = assertThrows(PipelineException.class, () -> pipeline(PipelineConfig.builder(faulty,
                output, PRIMERS).threads(2).force(true).build(), new Recorder()).run());
        assertTrue(noSample.getMessage().contains("every sample is left out"), noSample.getMessage());
        assertEquals(first, lines(output.resolve("report.tsv")), "a run that fails on its input replaces nothing");
        assertEquals(logBefore, lines(output.resolve("log.txt")));
        assertFalse(Files.exists(output.resolve("work")));

        // Forced: that run's files go, the new run's are written, and nothing else in the folder is touched.
        Files.writeString(output.resolve("fastq_diagnostics.tsv"), "of the earlier run: this one has no reads");
        Files.writeString(output.resolve("sites").resolve("gone.tsv"), "a sample this run does not have");
        Recorder monitor = new Recorder();
        Path one = Files.createDirectory(directory.resolve("one"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"), one.resolve("isolate_01.fasta"));
        pipeline(PipelineConfig.builder(one, output, PRIMERS).threads(2).force(true).build(), monitor).run();

        assertTrue(monitor.messages.contains("--force: the files of the run the output folder held are removed"
                + " (fastq_diagnostics.tsv, log.txt, no_product.tsv, report.html, report.tsv, results.json, run.json,"
                + " samples.tsv, sites)"),
                monitor.messages.toString());
        assertFalse(Files.exists(output.resolve("fastq_diagnostics.tsv")));
        try (java.util.stream.Stream<Path> tables = Files.list(output.resolve("sites"))) {
            assertEquals(List.of("isolate_01.tsv"), tables.map(table -> table.getFileName().toString()).toList());
        }
        assertEquals("the user's own", Files.readString(notes));
        assertEquals(List.of("isolate_01"), PreviousRun.open(output).samples());
    }

    @Test
    @SuppressWarnings("unchecked")
    void theResultsAsOneDocumentHoldTheTablesOfTheReportsTypedAndTheCalls() throws IOException {
        // results.json (3.0): what a program reads. A sample left out, a sample without a product, and one with two.
        Path input = Files.createDirectory(directory.resolve("json-in"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"), input.resolve("isolate_01.fasta"));
        // A file whose name holds what joins a sample's files in the TSV cell: in the document, one name.
        Files.writeString(input.resolve("blank; 2.fasta"), ">c1\n" + "ACGT".repeat(300) + "\n");
        Files.writeString(input.resolve("empty.fasta"), "");
        Path output = directory.resolve("json-out");

        pipeline(config(input, output), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        assertEquals(List.of("schema", "run", "samples", "calls", "products", "no_product", "fastq_diagnostics"),
                List.copyOf(results.keySet()));
        assertEquals("insilicoPCR/results/1", results.get("schema"));
        Map<String, Object> run = (Map<String, Object>) results.get("run");
        assertEquals(ca.canada.inspection.util.Version.VERSION, run.get("version"));
        assertTrue(String.valueOf(run.get("date")).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"),
                "UTC, to the second: " + run.get("date"));
        assertEquals(run.get("date"), ca.canada.inspection.util.Json.parseObject(Files.readString(
                output.resolve("run.json"))).get("date"), "one time for the two documents");
        assertEquals("2", ((Map<String, Object>) run.get("settings")).get("Threads (-t)"));

        // Each list is its TSV file: the same rows, the fields named as the columns are, the values typed.
        for (String[] pair : new String[][]{{"products", "report.tsv"}, {"samples", "samples.tsv"},
                {"no_product", "no_product.tsv"}}) {
            List<String> tsv = lines(output.resolve(pair[1]));
            List<Map<String, Object>> list = (List<Map<String, Object>>) results.get(pair[0]);
            assertEquals(tsv.size() - 1, list.size(), pair[0]);
            for (Map<String, Object> row : list) {
                assertEquals(List.of(tsv.getFirst().split("\t")), List.copyOf(row.keySet()), pair[0]);
            }
        }
        List<Map<String, Object>> products = (List<Map<String, Object>>) results.get("products");
        Map<String, Object> stxQ = products.stream().filter(row -> row.get("Assay").equals("stxQ")).findFirst().orElseThrow();
        assertEquals(118L, stxQ.get("AmpliconSize"));
        assertEquals(new java.math.BigDecimal("59.6"), stxQ.get("ForwardTm"));
        assertEquals(true, stxQ.get("ProbeDetected"));
        assertEquals(false, stxQ.get("Minority"));
        assertEquals("target", stxQ.get("SizeCheck"));
        assertEquals(null, stxQ.get("ReadsSupporting"));
        assertEquals(null, stxQ.get("ContigDescription"));
        Map<String, Object> toxA = products.stream().filter(row -> row.get("Assay").equals("toxA")).findFirst().orElseThrow();
        assertEquals(null, toxA.get("ProbeDetected"), "an assay without a probe: the question does not arise");

        List<Map<String, Object>> samples = (List<Map<String, Object>>) results.get("samples");
        assertEquals(List.of("blank; 2", "empty", "isolate_01"), samples.stream().map(row -> row.get("Sample")).toList());
        assertEquals(List.of("blank; 2.fasta"), samples.getFirst().get("Files"));
        assertTrue(lines(output.resolve("samples.tsv")).get(1).contains("\tblank; 2.fasta\t"));
        assertEquals(0L, samples.getFirst().get("Products"));
        assertEquals("not-analysed", samples.get(1).get("Status"));
        assertEquals(null, samples.get(1).get("Products"));
        assertEquals(2L, samples.get(2).get("Detected"));

        // The calls: a row for each sample and assay of the primer file, as the page's grid shows them, sorted by
        // sample then assay, the sample left out among them; in no TSV file.
        List<Map<String, Object>> calls = (List<Map<String, Object>>) results.get("calls");
        assertEquals(List.of("blank; 2 stxQ none negative false 0 []", "blank; 2 toxA none negative false 0 []",
                "empty stxQ not-analysed not-analysed null null null", "empty toxA not-analysed not-analysed null null null",
                "isolate_01 stxQ target positive true 1 [118]", "isolate_01 toxA target positive true 1 [312]"),
                calls.stream().map(call -> call.get("Sample") + " " + call.get("Assay") + " " + call.get("Call") + " "
                        + call.get("Group") + " " + call.get("Positive") + " " + call.get("Products") + " "
                        + call.get("Sizes")).toList());
        assertEquals(List.of("Sample", "Assay", "Call", "Group", "Positive", "Products", "Sizes", "Note"),
                List.copyOf(calls.getFirst().keySet()));
        assertEquals(List.of(), results.get("fastq_diagnostics"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theManifestNamesWhatTheRunWasMadeOnAndTheFilesItWrote() throws IOException {
        Path output = directory.resolve("manifest-out");
        Path genomes = EXAMPLE.resolve("genomes");

        pipeline(config(genomes, output), new Recorder()).run();

        Map<String, Object> manifest = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("run.json")));
        assertEquals(List.of("schema", "version", "date", "command", "settings", "tools", "primers", "inputs",
                "samples", "outputs"), List.copyOf(manifest.keySet()));
        assertEquals("insilicoPCR/run/1", manifest.get("schema"));
        assertEquals(null, manifest.get("command"), "a run that was not started from the command line");
        assertTrue(String.valueOf(manifest.get("tools")).matches("BBTools \\d.*Java \\d.*"), manifest.get("tools").toString());
        // The primer file by what it holds; an input file by its path, size and time of last change.
        Map<String, Object> primers = (Map<String, Object>) manifest.get("primers");
        assertEquals(PRIMERS.toString(), primers.get("path"));
        assertEquals(Files.size(PRIMERS), primers.get("size"));
        assertEquals(List.of("path", "size", "modified", "sha256"), List.copyOf(primers.keySet()));
        assertEquals(sha256(PRIMERS), primers.get("sha256"));
        assertTrue(String.valueOf(manifest.get("date")).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"));
        assertEquals(List.of(genomes.toString()), manifest.get("inputs"));
        List<Map<String, Object>> samples = (List<Map<String, Object>>) manifest.get("samples");
        assertEquals(5, samples.size());
        Map<String, Object> file = ((List<Map<String, Object>>) samples.getFirst().get("files")).getFirst();
        assertEquals(List.of("name", "status", "files"), List.copyOf(samples.getFirst().keySet()));
        assertEquals(List.of("isolate_01", "analysed"), List.of(samples.getFirst().get("name"), samples.getFirst().get("status")));
        assertEquals(List.of("path", "size", "modified"), List.copyOf(file.keySet()));
        assertEquals(genomes.resolve("isolate_01.fasta").toString(), file.get("path"));
        assertEquals(Files.size(genomes.resolve("isolate_01.fasta")), file.get("size"));
        assertTrue(String.valueOf(file.get("modified")).matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z"),
                String.valueOf(file.get("modified")));
        // Every file it wrote, with what it holds: a copy of the folder can be checked against it.
        List<Map<String, Object>> outputs = (List<Map<String, Object>>) manifest.get("outputs");
        assertEquals(List.of("report.tsv", "samples.tsv", "no_product.tsv", "report.html", "results.json",
                "sites/isolate_01.tsv", "sites/isolate_02.tsv", "sites/isolate_03.tsv", "sites/isolate_04.tsv",
                "sites/isolate_05.tsv", "log.txt"), outputs.stream().map(entry -> entry.get("path")).toList());
        for (Map<String, Object> written : outputs.subList(0, outputs.size() - 1)) {
            Path path = output.resolve((String) written.get("path"));
            assertEquals(Files.size(path), written.get("size"), path.toString());
            assertEquals(sha256(path), written.get("sha256"), path.toString());
        }
        assertEquals(null, outputs.getLast().get("sha256"), "the log is added to as the run ends");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theCallsAreTheGridsForTheAssaysOfThePrimerFile() throws IOException {
        // A probe that binds nowhere (its product is listed, not detected), and the two assays in one reaction
        // (mix=): their primers also pair with each other, and such a product is no assay of the primer file.
        Path primers = Files.writeString(directory.resolve("calls-primers.fasta"), Files.readString(PRIMERS)
                .replace(">toxA-F size=312", ">toxA-F size=312 mix=duplex").replace(">stxQ-F size=118",
                        ">stxQ-F size=118 mix=duplex").replace("TCAGGACCTAACCTGAGGTAAACC", "GTACGTCAGTCATGCATGACGTAC"));
        Path output = directory.resolve("calls-out");

        pipeline(PipelineConfig.builder(EXAMPLE.resolve("genomes"), output, primers).threads(2).build(), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        List<Map<String, Object>> products = (List<Map<String, Object>>) results.get("products");
        List<Map<String, Object>> calls = (List<Map<String, Object>>) results.get("calls");
        assertTrue(products.stream().anyMatch(row -> "two-assays".equals(row.get("Pairing"))
                && String.valueOf(row.get("Assay")).contains("+")), "a product of two assays is among the products");
        // A row for each sample and assay of the primer file, and no other: the page's column for the products
        // of two assays (stxQ+toxA) is no assay, and read as one it made a sample positive for it.
        assertEquals(10, calls.size());
        assertEquals(java.util.Set.of("stxQ", "toxA"), calls.stream().map(call -> call.get("Assay"))
                .collect(java.util.stream.Collectors.toSet()));
        // Not detected: the size of the product is shown, as on the page ("\u2298 118"); neither true nor false
        // would be the wrong answer here, it is a negative of the assay.
        Map<String, Object> stxQ = calls.stream().filter(call -> call.get("Sample").equals("isolate_01")
                && call.get("Assay").equals("stxQ")).findFirst().orElseThrow();
        assertEquals(List.of("not-detected", "negative", false, 1L, List.of(118L)), List.of(stxQ.get("Call"),
                stxQ.get("Group"), stxQ.get("Positive"), stxQ.get("Products"), stxQ.get("Sizes")));
        assertTrue(String.valueOf(stxQ.get("Note")).startsWith("Not detected: "), String.valueOf(stxQ.get("Note")));
        assertTrue(Files.readString(output.resolve("report.html")).contains("\u2298 118"));
        // Sorted by sample, then assay.
        assertEquals(calls.stream().map(call -> call.get("Sample") + " " + call.get("Assay")).sorted().toList(),
                calls.stream().map(call -> call.get("Sample") + " " + call.get("Assay")).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void severalInputsAreOneRunAndASampleIsTheFilesOfOneNameInOneFolder() throws IOException {
        // Two folders and a file (since 3.0): the samples of all of them. A name that two folders hold is left
        // out, as two files of one name in a folder are: nothing says the two are one sample.
        Path genomes = EXAMPLE.resolve("genomes");
        Path first = Files.createDirectory(directory.resolve("runA"));
        Path second = Files.createDirectory(directory.resolve("runB"));
        Path alone = Files.createDirectory(directory.resolve("elsewhere")).resolve("isolate_04.fasta");
        Files.copy(genomes.resolve("isolate_01.fasta"), first.resolve("isolate_01.fasta"));
        Files.copy(genomes.resolve("isolate_02.fasta"), first.resolve("twice.fasta"));
        Files.copy(genomes.resolve("isolate_03.fasta"), second.resolve("isolate_03.fasta"));
        Files.copy(genomes.resolve("isolate_02.fasta"), second.resolve("twice.fasta"));
        Files.copy(genomes.resolve("isolate_04.fasta"), alone);
        Path output = directory.resolve("several-out");
        Recorder monitor = new Recorder();

        RunResult result = pipeline(PipelineConfig.builder(List.of(first, second, alone), output, PRIMERS).threads(2)
                .build(), monitor).run();

        assertEquals(List.of("twice"), result.notAnalysed());
        assertEquals(List.of("isolate_01", "isolate_03", "isolate_04"),
                products(report(output)).stream().map(line -> line.split(" ")[0]).distinct().toList());
        String twoFolders = first.resolve("twice.fasta") + " and " + second.resolve("twice.fasta")
                + ": files of two folders have the same sample name";
        assertTrue(monitor.warnings.stream().anyMatch(line -> line.startsWith("Warning: " + twoFolders)),
                monitor.warnings.toString());
        // The manifest lists the inputs as given, and each sample's files where they are.
        Map<String, Object> manifest = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("run.json")));
        assertEquals(List.of(first.toString(), second.toString(), alone.toString()), manifest.get("inputs"));
        Map<String, List<String>> files = new java.util.TreeMap<>();
        for (Map<String, Object> sample : (List<Map<String, Object>>) manifest.get("samples")) {
            files.put(sample.get("name") + " " + sample.get("status"), ((List<Map<String, Object>>) sample.get("files"))
                    .stream().map(file -> String.valueOf(file.get("path"))).toList());
        }
        assertEquals(Map.of("isolate_01 analysed", List.of(first.resolve("isolate_01.fasta").toString()),
                "isolate_03 analysed", List.of(second.resolve("isolate_03.fasta").toString()),
                "isolate_04 analysed", List.of(alone.toString()),
                "twice not-analysed", List.of(first.resolve("twice.fasta").toString(),
                        second.resolve("twice.fasta").toString())), files);
        // The run's settings name them all, for people.
        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        assertEquals(first + ", " + second + ", " + alone,
                ((Map<String, Object>) ((Map<String, Object>) results.get("run")).get("settings")).get("Input"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void anAssayWhoseProductIsListedUnderAnotherOfItsReactionIsNoNegative() throws IOException {
        // Three assays of one reaction with the same primers: the product is listed once, under the first. The
        // others read "none", Positive false, on the page and in the calls, beside a reason saying "its product is
        // reported under": they amplified, and are now judged on that product.
        String forward = "TTTCCTCATGCAATTCAAAACC";
        String reverse = "ATGTCCGTAATGTAGGCGAAA";
        Path primers = Files.writeString(directory.resolve("shared-primers.fasta"), ">aa-F size=312 mix=r\n" + forward
                + "\n>aa-R\n" + reverse + "\n>bb-F mix=r\n" + forward + "\n>bb-R\n" + reverse
                + "\n>cc-F size=500 mix=r\n" + forward + "\n>cc-R\n" + reverse + "\n");
        Path input = Files.createDirectory(directory.resolve("shared-in"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_01.fasta"), input.resolve("isolate_01.fasta"));
        Path output = directory.resolve("shared-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build(), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        List<Map<String, Object>> calls = (List<Map<String, Object>>) results.get("calls");
        // Each by its own declared size: the first at its target, one that declares none amplified, one that
        // declares another size with a product of an unexpected size (copied from the first, all read "target").
        assertEquals(List.of("aa target positive true 1 [312]", "bb amplified positive true 1 [312]",
                "cc unexpected other-size null 1 [312]"),
                calls.stream().map(call -> call.get("Assay") + " " + call.get("Call") + " " + call.get("Group") + " "
                        + call.get("Positive") + " " + call.get("Products") + " " + call.get("Sizes")).toList());
        assertEquals(java.util.Arrays.asList(null, "Reported under aa.", "Reported under aa."),
                calls.stream().map(call -> call.get("Note")).toList());
        // The product is listed once, and the reason says where: both as before.
        assertEquals(List.of("aa"), ((List<Map<String, Object>>) results.get("products")).stream()
                .map(row -> row.get("Assay")).toList());
        assertTrue(lines(output.resolve("no_product.tsv")).get(1).contains("\tbb\t\tits product is reported under aa:"));
        // On the page: the same cells, and a click on one lists the amplicon where it is, under aa.
        String page = Files.readString(output.resolve("report.html"));
        assertTrue(page.contains("data-s=\"isolate_01\" data-a=\"bb\" aria-label=\"isolate_01 · bb: Amplified")
                && page.contains("data-s=\"isolate_01\" data-a=\"cc\" aria-label=\"isolate_01 · cc: Unexpected size"),
                "the page's cells");
        assertTrue(page.contains("<tr data-s=\"isolate_01\" data-a=\"aa\" data-also=\"[&quot;bb&quot;, &quot;cc&quot;]\">"),
                "the row says which other assays make it too");
        assertTrue(page.contains(">also bb, cc</span>") && page.contains("&quot;Reported under&quot;: assays of one"
                + " reaction (mix=) whose primers make the same product have it listed once"), "the tag, and why, once");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aProductOfOnePrimerAloneSharedByTwoAssaysIsTheSameForBoth() throws IOException {
        // The two assays have the same forward primer, which makes a product alone: listed once, under the first.
        // The second read "none", a negative, for a product its own primer makes.
        String forward = "TTTCCTCATGCAATTCAAAACC";
        Path input = Files.createDirectory(directory.resolve("shared-alone-in"));
        Files.writeString(input.resolve("inv.fasta"), ">c1\n" + invertedRepeat(forward, 300) + "\n");
        Path primers = Files.writeString(directory.resolve("shared-alone-primers.fasta"), ">aa-F size=300 mix=r\n"
                + forward + "\n>aa-R\nGATCCCAAATTCCGCCTTAT\n>bb-F mix=r\n" + forward + "\n>bb-R\nGGGGTTTTAAAACCCCGGGGAA\n");
        Path output = directory.resolve("shared-alone-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build(), new Recorder()).run();

        List<Map<String, Object>> calls = (List<Map<String, Object>>) ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json"))).get("calls");
        assertEquals(List.of("aa one-primer null [300]", "bb one-primer null [300]"), calls.stream().map(call ->
                call.get("Assay") + " " + call.get("Call") + " " + call.get("Positive") + " " + call.get("Sizes")).toList());
        assertTrue(String.valueOf(calls.get(1).get("Note")).startsWith("Reported under aa. One primer alone: "),
                String.valueOf(calls.get(1).get("Note")));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aSharedProductOfOnePrimerAloneIsJudgedByEachAssaysOwnProbeAndAClickKeepsAnAssaysOwnProduct()
            throws IOException {
        // Three assays of one reaction with the same forward primer, which makes a product alone (300 bases),
        // listed once: under aa, whose probe detects it. bb's probe has no site in it: not detected, whatever
        // aa's probe does (it read "One primer alone"). cc has a reverse primer that works: its own product
        // decides its cell, the shared one is one more, and a click lists both (it listed aa's rows only).
        String forward = "TTTCCTCATGCAATTCAAAACC";
        String contig = invertedRepeat(forward, 300);
        Path input = Files.createDirectory(directory.resolve("probes-in"));
        Files.writeString(input.resolve("inv.fasta"), ">c1\n" + contig + "\n");
        Path primers = Files.writeString(directory.resolve("probes-primers.fasta"), ">aa-F mix=r\n" + forward
                + "\n>aa-R\nGATCCCAAATTCCGCCTTAT\n>aa-P\n" + contig.substring(200, 230)
                + "\n>bb-F mix=r\n" + forward + "\n>bb-R\nGATCCCAAATTCCGCCTTAT\n>bb-P\nGGGGTTTTAAAACCCCGGGGAATTCCGGAA"
                + "\n>cc-F size=500 mix=r\n" + forward + "\n>cc-R\n" + reverseComplement(contig.substring(574, 600)) + "\n");
        Path output = directory.resolve("probes-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build(), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        assertEquals(List.of("aa 300 one-primer", "cc 500 designed"), ((List<Map<String, Object>>) results.get("products"))
                .stream().map(row -> row.get("Assay") + " " + row.get("AmpliconSize") + " " + row.get("Pairing")).toList());
        List<Map<String, Object>> calls = (List<Map<String, Object>>) results.get("calls");
        assertEquals(List.of("aa one-primer other-size null 1 [300]", "bb not-detected negative false 1 [300]",
                "cc target positive true 2 [500]"),
                calls.stream().map(call -> call.get("Assay") + " " + call.get("Call") + " " + call.get("Group") + " "
                        + call.get("Positive") + " " + call.get("Products") + " " + call.get("Sizes")).toList());
        assertTrue(String.valueOf(calls.get(1).get("Note")).startsWith("Reported under aa. Not detected: "),
                String.valueOf(calls.get(1).get("Note")));
        assertEquals("1 more product is reported under aa.", calls.get(2).get("Note"));
        // As the reasons say of bb, in the same run.
        assertTrue(lines(output.resolve("no_product.tsv")).stream().anyMatch(line -> line.startsWith("inv\tbb\tbb-P\t")));
        String page = Files.readString(output.resolve("report.html"));
        assertTrue(page.contains("<tr data-s=\"inv\" data-a=\"aa\" data-also=\"[&quot;bb&quot;, &quot;cc&quot;]\">")
                && page.contains("<tr data-s=\"inv\" data-a=\"cc\">")
                && page.contains("data-s=\"inv\" data-a=\"cc\" aria-label=\"inv · cc: Target size"), "rows and cell");
    }

    @Test
    @SuppressWarnings("unchecked")
    void aSharedProductOfReadsIsFoundAgainAmongTheRowsOfTheReport() throws IOException {
        // From reads the rows of the report are made anew, with the reads that hold them: the row listed for the
        // molecule two assays share is still found, and the second assay is no negative.
        Path input = Files.createDirectory(directory.resolve("shared-reads-in"));
        for (String mate : List.of("_R1.fastq.gz", "_R2.fastq.gz")) {
            Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01" + mate), input.resolve("isolate_01" + mate));
        }
        Path primers = Files.writeString(directory.resolve("shared-reads-primers.fasta"), ">aa-F size=312 mix=r\n"
                + "TTTCCTCATGCAATTCAAAACC\n>aa-R\nATGTCCGTAATGTAGGCGAAA\n>bb-F mix=r\nTTTCCTCATGCAATTCAAAACC\n>bb-R\n"
                + "ATGTCCGTAATGTAGGCGAAA\n");
        Path output = directory.resolve("shared-reads-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build(), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        assertEquals(List.of("aa mini-assembly"), ((List<Map<String, Object>>) results.get("products")).stream()
                .map(row -> row.get("Assay") + " " + row.get("Source")).toList());
        assertEquals(List.of("aa target true [312]", "bb amplified true [312]"),
                ((List<Map<String, Object>>) results.get("calls")).stream().map(call -> call.get("Assay") + " "
                        + call.get("Call") + " " + call.get("Positive") + " " + call.get("Sizes")).toList());
    }

    @Test
    @SuppressWarnings("unchecked")
    void aPrimerThatMakesAloneAnotherAssaysDesignedProductIsOnePrimerAloneInTheReactionToo() throws IOException {
        // bb's forward primer is the start of both primers of aa: alone, it makes the molecule that is aa's
        // designed product, listed as aa's. In the reaction bb read "No product", a negative; run on its own,
        // "One primer alone".
        String start = "TTTCCTCATGCAATTCAAAACC";
        java.util.Random random = new java.util.Random(11);
        StringBuilder contig = new StringBuilder();
        while (contig.length() < 1_500) {
            contig.append("ACGT".charAt(random.nextInt(4)));
        }
        contig.replace(100, 126, start + "GATC");
        contig.replace(474, 500, reverseComplement(start + "CAGT"));
        Path input = Files.createDirectory(directory.resolve("prefix-in"));
        Files.writeString(input.resolve("g.fasta"), ">c1\n" + contig + "\n");
        String assays = ">aa-F%1$s\n" + start + "GATC\n>aa-R\n" + start + "CAGT\n>bb-F%1$s\n" + start
                + "\n>bb-R\nGGGGTTTTAAAACCCCGGGGAA\n";
        Path mixed = Files.writeString(directory.resolve("prefix-mixed.fasta"), String.format(assays, " mix=r"));
        Path apart = Files.writeString(directory.resolve("prefix-apart.fasta"), String.format(assays, ""));

        pipeline(PipelineConfig.builder(input, directory.resolve("prefix-mixed"), mixed).threads(2).build(),
                new Recorder()).run();
        pipeline(PipelineConfig.builder(input, directory.resolve("prefix-apart"), apart).threads(2).build(),
                new Recorder()).run();

        java.util.function.Function<String, List<String>> calls = folder -> {
            try {
                return ((List<Map<String, Object>>) ca.canada.inspection.util.Json.parseObject(Files.readString(
                        directory.resolve(folder).resolve("results.json"))).get("calls")).stream().map(call ->
                        call.get("Assay") + " " + call.get("Call") + " " + call.get("Positive") + " " + call.get("Sizes")
                                + " " + String.valueOf(call.get("Note")).startsWith("Reported under aa.")).toList();
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        };
        assertEquals(List.of("aa amplified true [400] false", "bb one-primer null [400] false"), calls.apply("prefix-apart"));
        assertEquals(List.of("aa amplified true [400] false", "bb one-primer null [400] true"), calls.apply("prefix-mixed"));
        // Listed once in the reaction, as aa's designed product, and the row says it is bb's too.
        assertEquals(List.of("g aa 400"), products(report(directory.resolve("prefix-mixed"))).stream()
                .map(line -> line.replaceAll(" [a-z]*$", "")).toList());
        assertTrue(Files.readString(directory.resolve("prefix-mixed").resolve("report.html")).contains(
                "<tr data-s=\"g\" data-a=\"aa\" data-also=\"[&quot;bb&quot;]\">"), "the row of the page");
    }

    /** A contig holding {@code primer} and, {@code size} bases from its start, its reverse complement. */
    private static String invertedRepeat(String primer, int size) {
        java.util.Random random = new java.util.Random(7);
        StringBuilder contig = new StringBuilder();
        while (contig.length() < 1_500) {
            contig.append("ACGT".charAt(random.nextInt(4)));
        }
        contig.replace(100, 100 + primer.length(), primer);
        contig.replace(100 + size - primer.length(), 100 + size, reverseComplement(primer));
        return contig.toString();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aProductOfOnePrimerAloneIsListedAndIsNoPositive() throws IOException {
        // The forward primer and its reverse complement 300 bases apart (its site repeated inverted): a product
        // of the declared size that one primer makes alone. It read "target", Positive true, while no_product.tsv
        // said the assay's pair gave no product.
        String forward = "TTTCCTCATGCAATTCAAAACC";
        java.util.Random random = new java.util.Random(7);
        StringBuilder contig = new StringBuilder();
        while (contig.length() < 1_500) {
            contig.append("ACGT".charAt(random.nextInt(4)));
        }
        contig.replace(100, 100 + forward.length(), forward);
        contig.replace(400 - forward.length(), 400, reverseComplement(forward));
        Path input = Files.createDirectory(directory.resolve("inverted-in"));
        Files.writeString(input.resolve("inv.fasta"), ">c1\n" + contig + "\n");
        Path primers = Files.writeString(directory.resolve("inverted-primers.fasta"), ">T-F size=300\n" + forward
                + "\n>T-R\nGATCCCAAATTCCGCCTTAT\n");
        Path output = directory.resolve("inverted-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build(), new Recorder()).run();

        Map<String, Object> results = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("results.json")));
        Map<String, Object> product = ((List<Map<String, Object>>) results.get("products")).getFirst();
        assertEquals(List.of(300L, "one-primer", "target"), List.of(product.get("AmpliconSize"), product.get("Pairing"),
                product.get("SizeCheck")), "the product is in the report, as every product is");
        Map<String, Object> call = ((List<Map<String, Object>>) results.get("calls")).getFirst();
        assertEquals(java.util.Arrays.asList("one-primer", "other-size", null, 1L, List.of(300L)),
                java.util.Arrays.asList(call.get("Call"), call.get("Group"), call.get("Positive"), call.get("Products"),
                        call.get("Sizes")));
        assertTrue(String.valueOf(call.get("Note")).startsWith("One primer alone: "), String.valueOf(call.get("Note")));
        // A product, and not one that counts for its assay.
        Map<String, Object> sample = ((List<Map<String, Object>>) results.get("samples")).getFirst();
        assertEquals(List.of(1L, 0L), List.of(sample.get("Products"), sample.get("Detected")));
        assertTrue(lines(output.resolve("no_product.tsv")).get(1).contains(
                "the report has a product of one of its primers alone"));
        String page = Files.readString(output.resolve("report.html"));
        assertTrue(page.contains("class=\"chip one_primer\"") && page.contains(">only a product of one primer alone<"),
                "the page's cell and its count");
        // In the amplicon table its size check is a plain word: not the tick and the green of a positive.
        assertTrue(page.contains("<span class=\"chip size_only\" title=\"What its size is for the assay, and no more:")
                && page.contains(">target</span>") && !page.contains("\u2713 target</span>"), "the size check of its row");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theManifestGivesThePrimerFileAsTheRunReadIt() throws IOException {
        // Hashed at the run's end, a primer file moved meanwhile failed the run at its last step, its reports
        // removed; one edited meanwhile was given with the checksum of what the run did not read.
        Path primers = Files.copy(PRIMERS, directory.resolve("moved-primers.fasta"));
        String read = sha256(primers);
        Path output = directory.resolve("moved-out");
        Recorder monitor = new Recorder() {
            @Override
            public void stepDone(Step step) {
                super.stepDone(step);
                if (step == Step.PRIMERS) {
                    try {
                        Files.delete(primers);
                    } catch (IOException e) {
                        throw new java.io.UncheckedIOException(e);
                    }
                }
            }
        };

        pipeline(PipelineConfig.builder(EXAMPLE.resolve("genomes"), output, primers).threads(2).build(), monitor).run();

        Map<String, Object> manifest = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("run.json")));
        assertEquals(read, ((Map<String, Object>) manifest.get("primers")).get("sha256"));
        assertEquals(lines(EXAMPLE.resolve("report.tsv")), lines(output.resolve("report.tsv")));
    }

    private static String sha256(Path file) throws IOException {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                    .digest(Files.readAllBytes(file)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void aRunRefusedForFilesThatAreSomeonesOwnLeavesTheNextRunRefusedToo() throws IOException {
        // The lock file a refused run left was the mark of a run's folder: the same command given again, with
        // --force, removed the sample sheet the first had rightly left alone.
        Path project = Files.createDirectory(directory.resolve("project"));
        Path sheet = Files.writeString(project.resolve("samples.tsv"), "my sample sheet");
        Path notes = Files.writeString(project.resolve("log.txt"), "my notes");
        PipelineConfig forced = PipelineConfig.builder(EXAMPLE.resolve("genomes"), project, PRIMERS).threads(2)
                .force(true).build();

        for (PipelineConfig attempt : List.of(forced, config(EXAMPLE.resolve("genomes"), project), forced)) {
            OutputFolderHoldsARun refused = assertThrows(OutputFolderHoldsARun.class,
                    () -> pipeline(attempt, new Recorder()).run());
            assertTrue(refused.getMessage().contains("holds files under names a run writes (log.txt, samples.tsv),"
                    + " and is not the folder of a run"), refused.getMessage());
            assertEquals("my sample sheet", Files.readString(sheet));
            assertEquals("my notes", Files.readString(notes));
        }
        // A run refused writes nothing: not its lock file either.
        try (java.util.stream.Stream<Path> files = Files.list(project)) {
            assertEquals(List.of("log.txt", "samples.tsv"), files.map(file -> file.getFileName().toString()).sorted()
                    .toList());
        }
    }

    @Test
    void aReadSampleNamedAsAWorkingFileOfTheRunIsLeftOutAndTheOthersAreRun() throws IOException {
        // primers.fasta_R1.fastq.gz is the sample "primers.fasta", whose folder of working files would be the
        // primers the bait reads: the baiting failed, every sample with it.
        Path input = Files.createDirectory(directory.resolve("taken"));
        for (String mate : List.of("_R1.fastq.gz", "_R2.fastq.gz")) {
            Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01" + mate), input.resolve("isolate_01" + mate));
            Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01" + mate), input.resolve("primers.fasta" + mate));
        }
        Recorder monitor = new Recorder();
        Path output = directory.resolve("taken-results");

        RunResult result = pipeline(config(input, output), monitor).run();

        assertEquals(List.of("isolate_01"), result.samples());
        assertEquals(List.of("primers.fasta"), result.notAnalysed());
        assertTrue(monitor.warnings.stream().anyMatch(line -> line.contains("the sample name is one a run gives its"
                + " own working files")), monitor.warnings.toString());
        assertTrue(Files.readString(output.resolve("samples.tsv")).contains("primers.fasta\tnot-analysed"));
    }

    @Test
    void aRunThatFailedWithItsWorkingFilesKeptIsReplacedOnlyWhenAsked() throws IOException {
        // Kept for looking into the failure (--keep-work): they are a run's files, and the next run says so.
        Path output = directory.resolve("kept-failed");
        Path report = output.resolve("report.tsv");
        Recorder stopped = new Recorder() {
            @Override
            public boolean isCancelled() {
                return Files.exists(report);
            }
        };
        assertThrows(CancellationException.class, () -> pipeline(PipelineConfig.builder(EXAMPLE.resolve("genomes"),
                output, PRIMERS).threads(2).keepWork(true).build(), stopped).run());
        assertTrue(Files.isRegularFile(output.resolve("work").resolve("primers.fasta")));
        assertTrue(Files.isRegularFile(output.resolve("sites").resolve("isolate_01.tsv")));
        assertEquals("Run cancelled", lines(output.resolve("log.txt")).getLast());

        OutputFolderHoldsARun refused = assertThrows(OutputFolderHoldsARun.class,
                () -> pipeline(config(EXAMPLE.resolve("genomes"), output), new Recorder()).run());
        assertTrue(refused.getMessage().contains("already holds a run (sites, work)"), refused.getMessage());
        pipeline(PipelineConfig.builder(EXAMPLE.resolve("genomes"), output, PRIMERS).threads(2).force(true).build(),
                new Recorder()).run();
        assertEquals(lines(EXAMPLE.resolve("report.tsv")), lines(report));
        assertFalse(Files.exists(output.resolve("work")));
    }

    @Test
    void whatFailsAfterTheRecordIsWrittenDoesNotUndoTheRun() throws IOException {
        // A monitor that fails on the run's last step: the reports were whole, the log rewritten as that of a run
        // that "wrote no report", its tables of sites removed, and the folder no longer reopened.
        Path output = directory.resolve("after-the-record");
        Recorder monitor = new Recorder() {
            @Override
            public void stepDone(Step step) {
                super.stepDone(step);
                if (step == Step.REPORTS) {
                    throw new IllegalStateException("the window is gone (stand-in)");
                }
            }
        };

        assertThrows(IllegalStateException.class, () -> pipeline(config(EXAMPLE.resolve("genomes"), output), monitor).run());

        assertEquals(lines(EXAMPLE.resolve("report.tsv")), lines(output.resolve("report.tsv")));
        assertTrue(Files.isRegularFile(output.resolve("sites").resolve("isolate_01.tsv")));
        List<String> log = lines(output.resolve("log.txt"));
        assertTrue(log.contains("Consolidated report: report.tsv") && log.contains("Messages of the run:")
                && log.contains("Beginning Program Run"), log.toString());
        assertEquals(5, PreviousRun.open(output).samples().size());
        assertFalse(Files.exists(output.resolve("work")));
    }

    @Test
    void aFolderOfARunOf2xOrAWorkFolderThatIsNotARunsIsRefusedEvenForced() throws IOException {
        Path old = Files.createDirectories(directory.resolve("old").resolve("consolidated_report")).getParent();
        PipelineConfig forced = PipelineConfig.builder(EXAMPLE.resolve("genomes"), old, PRIMERS).threads(2).force(true)
                .build();

        OutputFolderHoldsARun before3 = assertThrows(OutputFolderHoldsARun.class,
                () -> pipeline(forced, new Recorder()).run());

        assertTrue(before3.getMessage().contains("holds a run of insilicoPCR 2.x or earlier (consolidated_report)"),
                before3.getMessage());
        assertFalse(Files.exists(old.resolve("log.txt")), "nothing is written in a folder refused");

        // A folder named work that is someone else's (a workflow manager's): never removed.
        Path launch = Files.createDirectories(directory.resolve("launch").resolve("work").resolve("3f")).getParent()
                .getParent();
        Path theirs = Files.writeString(launch.resolve("work").resolve("3f").resolve("task.fastq.gz"), "theirs");
        OutputFolderHoldsARun notOurs = assertThrows(OutputFolderHoldsARun.class, () -> pipeline(PipelineConfig.builder(
                EXAMPLE.resolve("genomes"), launch, PRIMERS).threads(2).force(true).build(), new Recorder()).run());
        assertTrue(notOurs.getMessage().contains("holds work, which is not a run's"), notOurs.getMessage());
        assertEquals("theirs", Files.readString(theirs));
    }

    @Test
    void anAssemblyBrokenInsideAPrimerSiteIsNamedAsOneThatMaySpanTheBreak() throws IOException {
        // The forward primer at 1,001-1,020, the assembly breaking after 1,018: its last 2 bases are on the next
        // contig. Rejected (2 mismatches at its 3' end), the hit was never seen by the split check, and the
        // assay was negative without a word.
        java.util.Random random = new java.util.Random(59);
        StringBuilder genome = new StringBuilder();
        while (genome.length() < 3_000) {
            genome.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        genome.replace(1_000, 1_020, forward);
        genome.replace(1_480, 1_500, reverseComplement(reverse));
        Path input = Files.createDirectory(directory.resolve("cut-in"));
        Files.writeString(input.resolve("broken.fasta"), ">c1\n" + genome.substring(0, 1_018) + "\n>c2\n"
                + genome.substring(1_018) + "\n");
        Path primers = Files.writeString(directory.resolve("cut-primers.fasta"), ">cut-F\n" + forward + "\n>cut-R\n"
                + reverse + "\n");
        Path output = directory.resolve("cut-out");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        assertEquals(List.of(), products(report(output)));
        String qaLog = Files.readString(output.resolve("log.txt"));
        assertTrue(qaLog.contains("Primers at contig ends") && qaLog.contains("assay cut")
                && qaLog.contains("its 3' end past the contig's end"), qaLog);
    }

    @Test
    void theMiniAssemblyGivesTheSameContigsOnOneThreadAsOnSixteen() throws IOException {
        // Its k-mers loaded on every thread, its contigs built on one: built on several, the contigs differed between
        // runs of the same reads (a circle written from another point, contigs numbered otherwise).
        java.util.Random random = new java.util.Random(53);
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        Path input = Files.createDirectory(directory.resolve("threads-reads"));
        StringBuilder all = new StringBuilder();
        for (int length : new int[]{1_200, 1_800, 2_500}) {
            StringBuilder circle = new StringBuilder();
            while (circle.length() < length) {
                circle.append("ACGT".charAt(random.nextInt(4)));
            }
            circle.replace(100, 120, forward);
            circle.replace(500, 520, reverseComplement(reverse));
            all.append(circle).append(circle, 0, 400).append("N".repeat(400));
        }
        simulatePairs(all, 40, random, input, "mix");
        Path primers = Files.writeString(directory.resolve("threads-primers.fasta"), ">c-F\n" + forward + "\n>c-R\n"
                + reverse + "\n");
        List<byte[]> assemblies = new java.util.ArrayList<>();
        for (int threads : new int[]{1, 16}) {
            Path output = directory.resolve("threads-" + threads);
            pipeline(PipelineConfig.builder(input, output, primers).threads(threads).keepWork(true).build()).run();
            assemblies.add(Files.readAllBytes(output.resolve("work").resolve("mix").resolve("mix_assembly.fasta")));
        }

        assertTrue(assemblies.getFirst().length > 1_000, "contigs were made");
        assertTrue(java.util.Arrays.equals(assemblies.get(0), assemblies.get(1)), "the same contigs, byte for byte");
    }

    @Test
    void theMiniAssemblysCircleIsSearchedAcrossItsOrigin() throws IOException {
        // Reads of a 1,500-bp circle (baited whole), its 1,300-bp product across the origin (forward at 1,101, reverse
        // ending at 900): the assembly writes the circle from a point of its own, within the product here, with its
        // first 26 bases again at its end (1,526 bases, not called a self-loop), and the product was in pieces on it,
        // found on extended reads only (and whole or not, from run to run, on several threads).
        java.util.Random random = new java.util.Random(51);
        StringBuilder circle = new StringBuilder();
        while (circle.length() < 1_500) {
            circle.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "TGCAGTCCATGAGCTACGGA"; // not an adapter: the anchors are trimmed of those
        String reverse = "CTTGCCAGTAGCGTCATACG";
        circle.replace(1_100, 1_120, forward);
        circle.replace(880, 900, reverseComplement(reverse));
        Path input = Files.createDirectory(directory.resolve("loop-reads"));
        simulatePairs(circle + circle.substring(0, 400), 40, random, input, "loop"); // fragments across the origin
        Path primers = Files.writeString(directory.resolve("loop-primers.fasta"), ">mt-F\n" + forward + "\n>mt-R\n"
                + reverse + "\n");
        Path output = directory.resolve("loop-results");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        List<String> rows = cells(report(output), "Sample", "Assay", "AmpliconSize", "Contig", "GenomeLocation");
        assertEquals(1, rows.size(), rows::toString);
        assertTrue(rows.getFirst().startsWith("loop mt 1300 contig_"), rows::toString);
        // Round the contig's origin: it starts after it ends.
        String[] location = rows.getFirst().substring(rows.getFirst().lastIndexOf(' ') + 1).split("-");
        assertTrue(Integer.parseInt(location[0]) > Integer.parseInt(location[1]), rows::toString);
    }

    @Test
    void aTandemRepeatOutsideTheProductDoesNotStopTheExtension() throws IOException {
        // (AG)100 200 to 400 bases before the forward primer: the forward seeds' reads, extended both ways, loop in
        // it on the side away from the product. Their outer ends were taken for the product's: the assay left the
        // rounds at once, inconclusive, and the 2,500 bp product was not found.
        java.util.Random random = new java.util.Random(29);
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        StringBuilder genome = genomeWithLongProduct(random, forward, reverse);
        genome.replace(4_600, 4_800, "AG".repeat(100));
        assertLongProductCalled("outrep", genome, forward, reverse, random);
    }

    @Test
    void aWrongTurnClosedFromOneSideDoesNotStopTheSearchForTheProduct() throws IOException {
        // Elsewhere, a copy of the 200 bases after the forward primer, followed by the reverse primer's site: reads
        // extended from the reverse primer there run into the copy and close a short product that does not exist.
        // It settled the assay at once, the read pairs then rejecting it, and the real 2,500 bp was not looked for.
        java.util.Random random = new java.util.Random(31);
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        StringBuilder genome = genomeWithLongProduct(random, forward, reverse);
        String copy = genome.substring(5_020, 5_220);
        genome.replace(11_000, 11_220, copy + reverseComplement(reverse));
        assertLongProductCalled("wrongturn", genome, forward, reverse, random);
    }

    @Test
    void readsExtendedIntoATandemRepeatAreInconclusiveNotNegative() throws IOException {
        // A 600 bp product with (CAG)30 in its middle: the extension, which follows the better-supported branch,
        // loops in the repeat to the end of its reach, and the assay was a plain negative, NOT_CLOSED_BY_EXTENSION.
        // Beside it, a 2,500 bp product that takes several rounds: the repeat's assay, out of the rounds at once,
        // must keep its outcome while the other goes on (it lost it, and read as NOT_IN_READS).
        java.util.Random random = new java.util.Random(17);
        StringBuilder genome = new StringBuilder();
        while (genome.length() < 14_000) {
            genome.append("ACGT".charAt(random.nextInt(4)));
        }
        String forward = "GATCGGAAGAGCACACGTCT";
        String reverse = "CTTGCCAGTAGCGTCATACG";
        genome.replace(3_000, 3_020, forward);
        genome.replace(3_255, 3_345, "CAG".repeat(30));
        genome.replace(3_580, 3_600, reverseComplement(reverse)); // the product: 3,001 to 3,600
        String longForward = "TGACCTAGGCAATCGGTTCA";
        String longReverse = "AGGTCATTGCCGATAGCTTC";
        genome.replace(7_000, 7_020, longForward);
        genome.replace(9_480, 9_500, reverseComplement(longReverse)); // 7,001 to 9,500
        Path input = Files.createDirectory(directory.resolve("repeat-reads"));
        simulatePairs(genome, 40, random, input, "rep");
        Path primers = Files.writeString(directory.resolve("repeat-primers.fasta"), ">rep-F\n" + forward + "\n>rep-R\n"
                + reverse + "\n>long-F\n" + longForward + "\n>long-R\n" + longReverse + "\n");
        Path output = directory.resolve("repeat-results");

        pipeline(PipelineConfig.builder(input, output, primers).threads(2).build()).run();

        List<String> diagnostics = lines(output.resolve("fastq_diagnostics.tsv"));
        assertTrue(diagnostics.stream().anyMatch(row -> row.startsWith("rep\trep\tEXTENSION_IN_TANDEM_REPEAT\t")
                && row.contains("tandem repeat of a 3-base unit")), diagnostics.toString());
        assertEquals(List.of("rep long 2500 "), products(report(output)));
    }

    private static String reverseComplement(CharSequence bases) {
        StringBuilder complement = new StringBuilder(bases.length());
        for (int i = bases.length() - 1; i >= 0; i--) {
            complement.append(switch (bases.charAt(i)) {
                case 'A' -> 'T';
                case 'C' -> 'G';
                case 'G' -> 'C';
                default -> 'A';
            });
        }
        return complement.toString();
    }

    @Test
    void faultyFilesAreNamedAndLeftOutAndTheOthersAreRun() throws IOException {
        Path input = Files.createDirectory(directory.resolve("broken"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_03.fasta"), input.resolve("isolate_03.fasta"));
        Files.writeString(input.resolve("headers.fasta"), ">only_a_header\n");
        // An aligned FASTA whose first sequence line is all gaps: blastn refused it; the program's own search
        // reads it as it reads any other, its gaps left out.
        Files.writeString(input.resolve("gapped.fasta"), ">c1\n" + "-".repeat(60) + "\nACGTACGTACGTACGT\n");
        gzip(new byte[0], input.resolve("nolibrary_R1.fastq.gz"));
        gzip(new byte[0], input.resolve("nolibrary_R2.fastq.gz"));
        // A download that stopped early.
        byte[] reads = Files.readAllBytes(EXAMPLE.resolve("reads").resolve("isolate_01_R1.fastq.gz"));
        Files.write(input.resolve("cutshort_R1.fastq.gz"), Arrays.copyOf(reads, 5000));
        Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R2.fastq.gz"), input.resolve("cutshort_R2.fastq.gz"));
        Recorder monitor = new Recorder();
        Path output = directory.resolve("broken-results");

        pipeline(config(input, output), monitor).run();

        for (String expected : List.of("Warning: headers.fasta: the file holds no sequence",
                "Warning: nolibrary_R1.fastq.gz: the file holds no read",
                "Warning: nolibrary_R2.fastq.gz: the file holds no read",
                "Warning: cutshort_R1.fastq.gz: the file cannot be read (the gzip stream ends early")) {
            assertTrue(monitor.warnings.stream().anyMatch(line -> line.startsWith(expected)),
                    "no warning starting with: " + expected + " in " + monitor.warnings);
        }
        assertEquals(List.of("isolate_03 toxA 312 target"), products(report(output)));
        assertTrue(monitor.warnings.stream().noneMatch(line -> line.contains("gapped.fasta")),
                monitor.warnings.toString());
        assertEquals(3, lines(output.resolve("log.txt")).stream()
                .filter(line -> line.startsWith("Sample not analysed: ")).count());
        // Not "faulty" of every sample left out: names that clash, and long reads, are said apart.
        assertTrue(lines(output.resolve("log.txt")).contains("Input not analysed: nothing was run on these samples"
                + " (a faulty file, files whose names clash, make no sample name or cannot be used as they are, or"
                + " long reads), or the program failed on them (an error of insilicoPCR, to report with this log):"
                + " each line says which."));
        assertTrue(Files.readString(output.resolve("report.html"))
                .contains("cutshort_R1.fastq.gz"), "named in the HTML report's Input not analysed");
    }

    @Test
    void theWorkingFilesOfReadsAreRemovedWhenTheRunEndsAndItsLogKeepsWhatItsProgramsPrinted() throws IOException {
        // Up to 2.x they stayed in detailed_report/<sample>/, tens to hundreds of megabytes a sample.
        Path input = Files.createDirectory(directory.resolve("one-pair"));
        for (String mate : List.of("isolate_01_R1.fastq.gz", "isolate_01_R2.fastq.gz")) {
            Files.copy(EXAMPLE.resolve("reads").resolve(mate), input.resolve(mate));
        }
        Recorder monitor = new Recorder();
        Path output = directory.resolve("one-pair-results");

        pipeline(config(input, output), monitor).run();

        assertFalse(Files.exists(output.resolve("work")), "the working files are removed");
        assertTrue(Files.size(output.resolve("sites").resolve("isolate_01.tsv")) > 0, "the table of sites is a result");
        assertTrue(Files.isRegularFile(output.resolve("fastq_diagnostics.tsv")));
        assertFalse(monitor.programLines.isEmpty());
        assertTrue(lines(output.resolve("log.txt")).containsAll(monitor.programLines.stream()
                .flatMap(String::lines).toList()), "what BBTools printed is in the log, as the window showed it");
    }

    @Test
    void theReadsOfAnUnpairedSampleAreSearchedOnce() throws IOException {
        // Unpaired, the first bait's reads are both what the anchors are found in and what the read-level search
        // searches: up to 0.15 they were searched twice, the same reads for the same primers.
        Path input = Files.createDirectory(directory.resolve("unpaired"));
        Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R1.fastq.gz"), input.resolve("isolate_01.fastq.gz"));
        Recorder monitor = new Recorder();
        Path output = directory.resolve("unpaired-results");

        pipeline(PipelineConfig.builder(input, output, PRIMERS).threads(2).keepWork(true).build(), monitor).run();

        assertTrue(monitor.messages.contains("Completed read-level amplicon search"), monitor.messages.toString());
        Path sampleDir = output.resolve("work").resolve("isolate_01");
        SampleFiles files = new SampleFiles(sampleDir, "isolate_01");
        assertTrue(Files.size(files.baitedReadsFasta()) > 0);
        // The anchors' search wrote the reads and their sites where the read-level search reads them: no query
        // and no table of its own beside them, as a paired sample has.
        assertTrue(Files.exists(files.baitedReadsHits()), "the reads' sites");
        assertFalse(Files.exists(files.baitAnchorsQuery()) || Files.exists(files.baitAnchorsHits()),
                "the reads were written and searched a second time for the anchors");
        assertTrue(products(report(output)).stream().anyMatch(row -> row.startsWith("isolate_01 toxA 312 ")),
                products(report(output)).toString());
    }

    @Test
    void readsBbtoolsCannotBeGivenLeaveTheirSampleOutAndTheOthersAreRun() throws IOException {
        // BBTools reads a path from its last '=': a read set named run=2 failed the whole run, the assembly
        // beside it too. As for an assembly blastn refuses, only its sample is left out.
        Path input = Files.createDirectory(directory.resolve("equals"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_03.fasta"), input.resolve("isolate_03.fasta"));
        Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R1.fastq.gz"), input.resolve("run=2_R1.fastq.gz"));
        Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R2.fastq.gz"), input.resolve("run=2_R2.fastq.gz"));
        Recorder monitor = new Recorder();
        Path output = directory.resolve("equals-results");

        pipeline(config(input, output), monitor).run();

        assertTrue(monitor.warnings.stream().anyMatch(line -> line.startsWith("Warning: run=2_R1.fastq.gz")
                && line.contains("BBTools cannot be given the file") && line.contains("equals sign")), monitor.warnings.toString());
        assertEquals(List.of("isolate_03 toxA 312 target"), products(report(output)));
        assertEquals(1, lines(output.resolve("log.txt")).stream()
                .filter(line -> line.startsWith("Sample not analysed: ")).count());
    }

    @Test
    void readSetsLeftOutForTheirNamesAreTheFilesFaultAndTheAssembliesBesideThemAreRun() throws IOException {
        // Two read sets BBTools cannot be given for their names (a comma, an equals sign) were counted as BBDuk failing
        // on every read set, a fault of the program's: the run failed, the assembly beside them with it.
        Path input = Files.createDirectory(directory.resolve("all-refused"));
        Files.copy(EXAMPLE.resolve("genomes").resolve("isolate_03.fasta"), input.resolve("isolate_03.fasta"));
        for (String name : List.of("a=1", "b,2")) {
            Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R1.fastq.gz"), input.resolve(name + "_R1.fastq.gz"));
            Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_R2.fastq.gz"), input.resolve(name + "_R2.fastq.gz"));
        }
        Recorder monitor = new Recorder();
        Path output = directory.resolve("all-refused-results");

        pipeline(config(input, output), monitor).run();

        assertEquals(List.of("isolate_03 toxA 312 target"), products(report(output)));
        assertEquals(2, monitor.warnings.stream().filter(line -> line.contains("BBTools cannot be given the file"))
                .count(), monitor.warnings.toString());
    }

    @Test
    void aPrimerFileWithAnIncompleteAssayStopsTheRunBeforeTheInputIsRead() throws IOException {
        Path primers = Files.writeString(directory.resolve("primers.fasta"), ">toxA-F\nACGTACGTACGTACGTACGT\n");
        Recorder monitor = new Recorder();
        PipelineConfig config = PipelineConfig.builder(EXAMPLE.resolve("reads"), directory.resolve("results"), primers)
                .threads(2).build();

        PipelineException error = assertThrows(PipelineException.class,
                () -> pipeline(config, monitor).run());

        assertTrue(error.getMessage().contains("toxA-R is missing"), error.getMessage());
        // Refused with the paths' checks, before any step, and before the output folder is made (since 0.15.4).
        assertEquals(List.of(), monitor.steps);
        assertTrue(monitor.messages.stream().noneMatch(line -> line.startsWith("Checking the input files")),
                monitor.messages.toString());
        assertFalse(Files.exists(directory.resolve("results")), "no output folder left behind");
    }

    @Test
    void aCancelledRunStopsBeforeTheNextProgramAndWritesNoReport() throws IOException {
        Recorder monitor = new Recorder() {
            @Override
            public boolean isCancelled() {
                return steps.contains(Step.INPUT_CHECK);
            }
        };
        Path output = directory.resolve("cancelled");

        // Stopped as the input check ends: no later step starts, and no report is written. Its log has its
        // messages and how it ended, and no record of a finished run; its working files are removed.
        assertThrows(CancellationException.class,
                () -> pipeline(config(EXAMPLE.resolve("genomes"), output), monitor).run());
        assertFalse(Files.exists(output.resolve("report.tsv")));
        List<String> log = lines(output.resolve("log.txt"));
        assertTrue(log.contains("The run did not finish: it wrote no report (report.tsv).") && log.contains(
                "Messages of the run:") && log.contains("Beginning Program Run"), log.toString());
        assertEquals("Run cancelled", log.getLast());
        assertTrue(log.stream().noneMatch(line -> line.startsWith("Consolidated report: ")), log.toString());
        assertFalse(Files.exists(output.resolve("work")), "the working files go, however the run ends");
        assertFalse(Files.exists(output.resolve("sites")));
        assertThrows(PipelineException.class, () -> PreviousRun.open(output));
        // Nothing of a run is held: the next run into the folder needs no --force, and replaces the log.
        pipeline(config(EXAMPLE.resolve("genomes"), output), new Recorder()).run();
        assertTrue(lines(output.resolve("log.txt")).contains("Consolidated report: report.tsv"));
        assertFalse(lines(output.resolve("log.txt")).contains("Run cancelled"));
        assertEquals(List.of(Step.DEPENDENCIES, Step.PRIMERS, Step.INPUT_CHECK), monitor.steps);
    }

    @Test
    void aRunStoppedWhileWritingItsReportsLeavesNone() throws IOException {
        // Stopped once report.tsv is written: it stayed, unnamed by any QAlog, though the window says a
        // stopped run writes no report.
        Path output = directory.resolve("stopped-in-reports");
        Path report = output.resolve("report.tsv");
        Recorder monitor = new Recorder() {
            @Override
            public boolean isCancelled() {
                return Files.exists(report);
            }
        };

        assertThrows(CancellationException.class,
                () -> pipeline(config(EXAMPLE.resolve("genomes"), output), monitor).run());
        assertFalse(Files.exists(report));
        assertFalse(Files.exists(output.resolve("report.html")));
        // No table of sites either: alone, they would be taken for a run's results.
        assertFalse(Files.exists(output.resolve("sites")));
        assertEquals("Run cancelled", lines(output.resolve("log.txt")).getLast());
    }

    @Test
    void aRunWhoseReportsCannotBeWrittenLeavesNone() throws IOException {
        // A file that cannot be written once report.tsv is (a full disk): report.tsv stayed, unnamed by any
        // QAlog, and the next run numbered its report after it.
        Path output = directory.resolve("failed-in-reports");
        Path report = output.resolve("report.tsv");
        Recorder monitor = new Recorder() {
            @Override
            public void info(String message) {
                super.info(message);
                if (message.startsWith("Report written to")) {
                    throw new java.io.UncheckedIOException(new IOException("No space left on device (stand-in)"));
                }
            }
        };

        assertThrows(java.io.UncheckedIOException.class,
                () -> pipeline(config(EXAMPLE.resolve("genomes"), output), monitor).run());
        assertFalse(Files.exists(report));
        // Its log ends as the console does: that it failed, and why.
        List<String> log = lines(output.resolve("log.txt"));
        assertTrue(log.contains("Run failed") && log.stream().anyMatch(line -> line.contains(
                "No space left on device (stand-in)")), log.toString());
        assertTrue(log.stream().noneMatch(line -> line.startsWith("Consolidated report: ")), log.toString());
    }

    /** Copies of the example reads under the given sample names. */
    private Path twoSamples(String first, String second) throws IOException {
        Path reads = Files.createDirectory(directory.resolve(first + "-" + second));
        for (String sample : List.of(first, second)) {
            for (String mate : List.of("R1", "R2")) {
                Files.copy(EXAMPLE.resolve("reads").resolve("isolate_01_" + mate + ".fastq.gz"),
                        reads.resolve(sample + "_" + mate + ".fastq.gz"));
            }
        }
        return reads;
    }

    /** How a BBTools child stops for lack of memory. */
    enum OutOfMemory {
        /** The Java runtime, with {@code -XX:+ExitOnOutOfMemoryError}: exit code 3. */
        JAVA_RUNTIME("echo 'Exception in thread \"main\" java.lang.OutOfMemoryError: Java heap space (stand-in)'"
                + " >&2; exit " + BbtoolsCommands.OUT_OF_MEMORY_EXIT),
        /** BBTools itself, when a k-mer table sized from the heap is full: its message, exit code 1. */
        BBTOOLS("echo 'java.lang.OutOfMemoryError' >&2; echo >&2; echo '" + BbtoolsCommands.OUT_OF_MEMORY_LINE
                + "' >&2; echo 'Try increasing the -Xmx flag (stand-in).' >&2; exit 1");

        final String script;

        OutOfMemory(String script) {
            this.script = script;
        }
    }

    /**
     * What the FASTQ stage needs, with a {@code java} that stands in for running out of
     * memory: Tadpole on sample {@code big} with a 4 GiB heap stops as {@code how} says.
     */
    private PipelineContext readContext(Path reads, Path output, int budgetGiB, RunMonitor monitor, OutOfMemory how)
            throws IOException {
        return readContext(reads, output, budgetGiB, monitor, """
                  *-Xmx4g*assemble.Tadpole*big_doubleTargetMatches*)
                    %s ;;
                """.formatted(how.script));
    }

    /** As above, the stand-in java running {@code cases} (of a shell {@code case} on its arguments) first. */
    private PipelineContext readContext(Path reads, Path output, int budgetGiB, RunMonitor monitor, String cases)
            throws IOException {
        assumeTrue(!AppPaths.isWindows(), "the stand-in java is a shell script");
        AppPaths.RuntimeLayout real = AppPaths.discover();
        Path java = directory.resolve("java");
        Files.writeString(java, """
                #!/bin/sh
                case "$*" in
                %sesac
                exec '%s' "$@"
                """.formatted(cases, real.javaExecutable()));
        assertTrue(java.toFile().setExecutable(true));
        AppPaths.RuntimeLayout layout = new AppPaths.RuntimeLayout(real.appRoot(), real.bbmapDirectory(), java);
        PipelineConfig config = config(reads, output);
        PipelineDirectories directories = PipelineDirectories.create(output);
        PrimerPanel primers = PrimerService.loadAndPrepare(config, directories, warning -> { });
        PipelineContext context = new PipelineContext(config, new RuntimeDependencies(layout), directories,
                InputCheck.scan(reads, InputCheck.Depth.QUICK, 2).samples(), primers, budgetGiB, new java.util.ArrayList<>(), monitor);
        // The baiting searches its first catch for the primers: the run's search begins first, as in a run.
        SiteSearch.begin(primers, config.ampliconOptions());
        return context;
    }

    /** The {@code threads=} of each run of a BBTools program, sorted; Tadpole logs itself as Tadpole1 or 2. */
    private static List<String> executed(Recorder monitor, String program) {
        return monitor.programLines.stream()
                .filter(line -> line.matches("Executing " + program.replace(".", "\\.") + "\\d? .*"))
                .map(line -> line.replaceFirst(".*\\b(threads=\\d+).*", "$1"))
                .sorted()
                .toList();
    }

    /** A run reporting to the console, its programs untracked: the front ends track theirs. */
    private static InSilicoPcrPipeline pipeline(PipelineConfig config) {
        return new InSilicoPcrPipeline(config, RunMonitor.CONSOLE);
    }

    private static InSilicoPcrPipeline pipeline(PipelineConfig config, RunMonitor monitor) {
        return new InSilicoPcrPipeline(config, monitor);
    }

    private static PipelineConfig config(Path input, Path output) {
        return PipelineConfig.builder(input, output, PRIMERS).threads(2).build();
    }

    /** The record at the head of a run's log: its lines before the run's messages, which repeat some of them. */
    private static List<String> record(Path output) throws IOException {
        List<String> log = lines(output.resolve("log.txt"));
        int messages = log.indexOf("Messages of the run:");
        assertTrue(messages > 0, "no record in " + log);
        return log.subList(0, messages);
    }

    private static Path report(Path output) {
        return output.resolve("report.tsv");
    }

    /** Sample, gene, size and size check of each product; contig names depend on the assembly. */
    private static List<String> products(Path report) throws IOException {
        List<String> rows = lines(report);
        List<String> header = List.of(rows.getFirst().split("\t", -1));
        int sample = header.indexOf("Sample");
        int gene = header.indexOf("Assay");
        int size = header.indexOf("AmpliconSize");
        int check = header.indexOf("SizeCheck");
        return rows.stream().skip(1).map(row -> row.split("\t", -1))
                .map(cells -> cells[sample] + " " + cells[gene] + " " + cells[size] + " " + (check < 0 ? "" : cells[check]))
                .sorted().toList();
    }

    private static List<String> lines(Path file) throws IOException {
        return Files.readAllLines(file, StandardCharsets.UTF_8).stream().map(line -> line.replace("\r", "")).toList();
    }

    private static void gzip(Path source, Path target) throws IOException {
        try (InputStream in = Files.newInputStream(source);
             OutputStream out = new GZIPOutputStream(Files.newOutputStream(target))) {
            in.transferTo(out);
        }
    }

    private static void gzip(byte[] content, Path target) throws IOException {
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(target))) {
            out.write(content);
        }
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0;
        }
    }

    /** What the application's window would show. */
    private static class Recorder implements RunMonitor {
        final List<String> messages = Collections.synchronizedList(new ArrayList<>());
        final List<String> warnings = Collections.synchronizedList(new ArrayList<>());
        final List<String> programLines = Collections.synchronizedList(new ArrayList<>());
        final List<Step> steps = Collections.synchronizedList(new ArrayList<>());
        final List<Integer> sampleProgress = Collections.synchronizedList(new ArrayList<>());
        private final ExternalProcessTracker tracker = new ExternalProcessTracker();

        @Override
        public void info(String message) {
            messages.add(message);
        }

        @Override
        public void warning(String message) {
            warnings.add(message);
        }

        @Override
        public Consumer<String> programOutput() {
            return programLines::add;
        }

        @Override
        public ExternalProcessTracker processes() {
            return tracker;
        }

        @Override
        public void stepDone(Step step) {
            steps.add(step);
        }

        @Override
        public void sampleProgress(int done, int total) {
            sampleProgress.add(done);
        }
    }
}
