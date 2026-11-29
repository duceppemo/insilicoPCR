package ca.canada.inspection.pipeline;

import ca.canada.inspection.finder.Site;
import ca.canada.inspection.finder.SiteFinder;
import ca.canada.inspection.model.BlastResult;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.BlastHitParser;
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
        System.clearProperty(SiteSearch.PROPERTY);
        SiteSearch.end();
    }

    @Test
    void aSiteIsWrittenAsBlastWroteAHitAlignedFromEndToEnd() {
        SiteFinder.Oligo oligo = new SiteFinder.Oligo("toxA-F", PRIMER, true, 1);
        PrimerPanel panel = PrimerPanel.of(Map.of("toxA-F", PRIMER));
        String reverse = "GGTTTTGAATTGCATGAGGAAA";

        BlastResult plus = BlastHitParser.hit(SiteSearch.line("contig_1", oligo, new Site(0, true, 101, 122, 1, 22,
                PRIMER, PRIMER, 22, 0, 0, 63)), panel).orElseThrow();
        assertEquals("contig_1", plus.queryID());
        assertEquals("toxA-F", plus.subjectID());
        assertTrue(plus.isPlusStrand());
        assertEquals(101, plus.qstart());
        assertEquals(122, plus.qend());
        assertEquals(0, plus.fivePrimeUncovered() + plus.threePrimeUncovered());
        assertEquals(0, plus.threePrimePenalty(5));
        assertEquals(101, plus.fivePrimeTerminus());

        // The minus strand: the subject numbered backwards, the alignment as the sequence reads.
        BlastResult minus = BlastHitParser.hit(SiteSearch.line("contig_1", oligo, new Site(0, false, 101, 122, 1, 22,
                reverse, reverse, 22, 0, 0, 63)), panel).orElseThrow();
        assertFalse(minus.isPlusStrand());
        assertEquals(22, minus.sstart());
        assertEquals(1, minus.send());
        assertEquals(122, minus.fivePrimeTerminus());
        assertEquals(0, minus.threePrimePenalty(5));

        // A mismatch on the 3' base is in the alignment, and the 3' rule counts it there: 3, and 1 for a C.
        String ended = PRIMER.substring(0, 21) + "A";
        BlastResult mismatched = BlastHitParser.hit(SiteSearch.line("contig_1", oligo, new Site(0, true, 101, 122, 1,
                22, ended, PRIMER, 21, 1, 0, 60)), panel).orElseThrow();
        assertEquals(4, mismatched.threePrimePenalty(5));

        // A site cut by the sequence's start: its first 4 bases are not in the alignment.
        BlastResult cut = BlastHitParser.hit(SiteSearch.line("contig_1", oligo, new Site(0, true, 1, 18, 5, 22,
                PRIMER.substring(4), PRIMER.substring(4), 18, 0, 0, 51)), panel).orElseThrow();
        assertEquals(4, cut.fivePrimeUncovered());
        assertEquals(-3, cut.fivePrimeTerminus());
    }

    @Test
    void aRunSearchesWithTheFinderUnlessBlastIsAskedFor() {
        PrimerPanel panel = PrimerPanel.of(Map.of("toxA-F", PRIMER, "toxA-R", "ATGTCCGTAATGTAGGCGAAA"));
        assertTrue(SiteSearch.begin(panel, AmpliconOptions.defaults()));
        assertTrue(SiteSearch.active() != null);
        System.setProperty(SiteSearch.PROPERTY, "Builtin");
        assertTrue(SiteSearch.begin(panel, AmpliconOptions.defaults()));
        // An empty value is no value: a variable set to nothing in a job script.
        System.setProperty(SiteSearch.PROPERTY, " ");
        assertTrue(SiteSearch.begin(panel, AmpliconOptions.defaults()));
        System.setProperty(SiteSearch.PROPERTY, " Blast ");
        assertFalse(SiteSearch.begin(panel, AmpliconOptions.defaults()));
        assertNull(SiteSearch.active());
        // A name that is neither search stops the run: a mistyped "blast" would run the other one.
        System.setProperty(SiteSearch.PROPERTY, "blsat");
        PipelineException refused = assertThrows(PipelineException.class,
                () -> SiteSearch.begin(panel, AmpliconOptions.defaults()));
        assertTrue(refused.getMessage().contains("\"blsat\"") && refused.getMessage().contains(SiteSearch.VARIABLE),
                refused.getMessage());
    }

    @Test
    void aSitesTmIsThatOfTheOligoWhereTheFinderAlignedItUnlessBlastSearches() {
        PipelineConfig config = PipelineConfig.builder(directory, directory.resolve("out"),
                directory.resolve("primers.fasta")).build();
        assertFalse(config.ampliconOptions().placedSites());
        PipelineConfig finder = SiteSearch.settings(config);
        assertTrue(finder.ampliconOptions().placedSites());
        // Nothing else of the run changes, and the annealing temperatures of the assays keep it.
        assertEquals(config.ampliconOptions(), finder.ampliconOptions().withPlacedSites(false));
        assertTrue(finder.ampliconOptions().withTmGate(config.ampliconOptions().tmGate()).placedSites());
        // With BLAST, as in 2.x: the Tm calculation looks for its own alignment under the site.
        System.setProperty(SiteSearch.PROPERTY, SiteSearch.BLAST);
        assertFalse(SiteSearch.settings(config).ampliconOptions().placedSites());
    }

    @Test
    void theLogSaysHowManySamplesAreSearchedAtOnceWhenTheMemorySetsIt() {
        assertEquals("Search for primer sites: 12 samples at a time, each with 2 threads (within 24 GB)",
                BlastRunner.atOnceLine(true, 12, 2, 24));
        assertEquals("Search for primer sites: 1 sample at a time, each with 1 thread (within 2 GB)",
                BlastRunner.atOnceLine(true, 1, 1, 2));
        assertEquals("BLAST: 12 searches at a time, each with 2 threads (about 2 GB each, within 24 GB)",
                BlastRunner.atOnceLine(false, 12, 2, 24));
        assertEquals("BLAST: 1 search at a time, each with 1 thread (about 2 GB each, within 2 GB)",
                BlastRunner.atOnceLine(false, 1, 1, 2));
    }

    @Test
    void theRunsSettingsSayWhichSearchFoundItsSites() {
        PipelineConfig config = PipelineConfig.builder(directory, directory.resolve("out"),
                directory.resolve("primers.fasta")).build();
        List<String> own = RunSettings.lines(SiteSearch.settings(config), false);
        assertTrue(own.contains(SiteSearch.line()), own.toString());
        // The e-value is BLAST's: a run that does not search with it does not list it.
        assertTrue(own.stream().noneMatch(line -> line.contains("e-value")), own.toString());
        System.setProperty(SiteSearch.PROPERTY, SiteSearch.BLAST);
        List<String> blast = RunSettings.lines(SiteSearch.settings(config), false);
        assertTrue(blast.contains("  " + SiteSearch.SETTING + ": " + SiteSearch.WITH_BLAST), blast.toString());
        assertTrue(blast.stream().anyMatch(line -> line.contains("BLAST e-value (-e)")), blast.toString());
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
        assertEquals(BlastTsv.HEADER, table.getFirst());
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
            assumeTrue(Files.size(layout.blastnExecutable()) > 100_000, "blastn is a Git LFS pointer");
        } catch (IOException e) {
            assumeTrue(false, e.getMessage());
        }
    }
}
