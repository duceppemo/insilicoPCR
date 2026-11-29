package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PrimerPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** The program's own search for primer sites in place of blastn: the table it writes, and whole runs with it. */
class SiteSearchTest {

    private static final String PRIMER = "TTTCCTCATGCAATTCAAAACC";
    private static final Path EXAMPLE = Path.of("docs", "examples", "five-isolates").toAbsolutePath();

    @TempDir
    Path directory;

    @AfterEach
    void noRunGoingOn() {
        // No search is left behind for the tests that follow: as before any run.
        SiteSearch.end();
    }

    @Test
    void aRunsSearchBeginsWithItAndEndsWithIt() {
        PrimerPanel panel = PrimerPanel.of(Map.of("toxA-F", PRIMER, "toxA-R", "ATGTCCGTAATGTAGGCGAAA"));
        assertNull(SiteSearch.active());
        // Nothing is searched for the primers of a run that is not going on.
        assertThrows(IllegalStateException.class, SiteSearch::ofRun);
        SiteSearch.begin(panel, AmpliconOptions.defaults());
        assertTrue(SiteSearch.active() != null && SiteSearch.ofRun() == SiteSearch.active());
        SiteSearch.end();
        assertNull(SiteSearch.active());
    }

    @Test
    void theLogSaysHowManySamplesAreSearchedAtOnceWhenTheMemorySetsIt() {
        assertEquals("Search for primer sites: 12 samples at a time, each with 2 threads (within 24 GB)",
                SiteSearchRunner.atOnceLine(12, 2, 24));
        assertEquals("Search for primer sites: 1 sample at a time, each with 1 thread (within 2 GB)",
                SiteSearchRunner.atOnceLine(1, 1, 2));
    }

    @Test
    void theRunsSettingsSayHowItsSitesWereFound() {
        PipelineConfig config = PipelineConfig.builder(directory, directory.resolve("out"),
                directory.resolve("primers.fasta")).build();
        List<String> settings = RunSettings.lines(config, false);
        assertTrue(settings.contains(SiteSearch.line()), settings.toString());
        // BLAST's e-value went with it.
        assertTrue(settings.stream().noneMatch(line -> line.contains("e-value")), settings.toString());
    }

    @Test
    @Tag("end-to-end")
    void theAssembliesOfTheExampleGiveItsReportWithoutBlastn() throws IOException {
        requireTools();
        Path output = directory.resolve("results");
        List<String> programs = new java.util.concurrent.CopyOnWriteArrayList<>();
        RunMonitor monitor = new RunMonitor() {
            @Override
            public void info(String message) {
                programs.add(message);
            }

            @Override
            public void runProgram(Path workingDirectory, List<String> command, String name) {
                programs.add("program: " + name);
                RunMonitor.CONSOLE.runProgram(workingDirectory, command, name);
            }
        };

        new InSilicoPcrPipeline(PipelineConfig.builder(EXAMPLE.resolve("genomes"), output,
                EXAMPLE.resolve("primers.fasta")).threads(2).build(), monitor).run();

        assertEquals(lines(EXAMPLE.resolve("report.tsv")), lines(output.resolve("consolidated_report")
                .resolve("report.tsv")));
        assertTrue(programs.contains(SiteSearch.line()), programs.toString());
        assertFalse(programs.contains("program: blastn") || programs.contains("program: makeblastdb"),
                "BLAST was run: " + programs);
        assertTrue(programs.stream().noneMatch(line -> line.startsWith("BLAST:") || line.contains("BLAST+")),
                "BLAST is named among the run's programs: " + programs);
        assertNull(SiteSearch.active(), "the run's search ends with it");
        List<String> qa = lines(output.resolve("QAlog.txt"));
        assertTrue(qa.contains(SiteSearch.line()), "QAlog.txt says which search made it");
        assertTrue(qa.stream().noneMatch(line -> line.startsWith("  Tools:") && line.contains("BLAST")), qa.toString());
        // The sample's table of sites, under blastn's header.
        List<String> table = lines(output.resolve("detailed_report").resolve("isolate_01").resolve("isolate_01.tsv"));
        assertEquals(SitesFile.HEADER, table.getFirst());
        assertTrue(table.size() > 1);
    }

    @Test
    @Tag("end-to-end")
    void theReadsOfTheExampleGiveTheProductsOfTheirIsolateWithoutBlastn() throws IOException {
        requireTools();
        Path output = directory.resolve("results-reads");

        new InSilicoPcrPipeline(PipelineConfig.builder(EXAMPLE.resolve("reads"), output,
                EXAMPLE.resolve("primers.fasta")).threads(2).build(), RunMonitor.CONSOLE).run();

        List<String> expected = products(EXAMPLE.resolve("report.tsv")).stream()
                .filter(product -> product.startsWith("isolate_01 ")).toList();
        assertFalse(expected.isEmpty());
        assertEquals(expected, products(output.resolve("consolidated_report").resolve("report.tsv")));
    }

    /** Sample, assay and size of each product. */
    private static List<String> products(Path report) throws IOException {
        List<String> rows = lines(report);
        List<String> header = List.of(rows.getFirst().split("\t", -1));
        return rows.stream().skip(1).map(row -> row.split("\t", -1)).map(cells -> cells[header.indexOf("Sample")] + " "
                + cells[header.indexOf("Assay")] + " " + cells[header.indexOf("AmpliconSize")]).sorted().toList();
    }

    private static List<String> lines(Path file) throws IOException {
        try (Stream<String> lines = Files.lines(file, StandardCharsets.UTF_8)) {
            return lines.map(line -> line.replace("\r", "")).toList();
        }
    }

    /** As the other whole runs: skipped without the bundled tools (the reads still go through BBTools). */
    private static void requireTools() {
        AppPaths.RuntimeLayout layout;
        try {
            layout = AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "BLAST+ and BBTools are not in runtime/: " + e.getMessage());
            return;
        }
        try {
            assumeTrue(Files.size(layout.bbmapDirectory().resolve("bbtools.jar")) > 100_000, "bbtools.jar is a Git LFS pointer");
        } catch (IOException e) {
            assumeTrue(false, e.getMessage());
        }
    }
}
