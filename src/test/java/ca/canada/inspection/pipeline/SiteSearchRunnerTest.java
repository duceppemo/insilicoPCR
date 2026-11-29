package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import ca.canada.inspection.pcr.PrimerPanel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The step that searches every sample for the primers: what it searches, how many at once, and what stops it. */
class SiteSearchRunnerTest {

    private static final String FORWARD = "TTTCCTCATGCAATTCAAAACC";
    private static final String REVERSE = "ATGTCCGTAATGTAGGCGAAA";
    /** The forward primer, 60 bases, and the reverse primer's site on the other strand. */
    private static final String CONTIG = "GATTACA" + FORWARD + "ACGTTGCAGGCATCAGCTAGCTAGGATCGATCGGCTAGCATCGATCGATCGGGCTAGCTA"
            + "TTTCGCCTACATTACGGACAT" + "TGTAATC";

    @TempDir
    Path dir;

    private final List<String> messages = new ArrayList<>();

    @AfterEach
    void noSearchLeftBehind() {
        SiteSearch.end();
    }

    /** A run of {@code threads} threads on assemblies named {@code names}, each one contig holding the product. */
    private PipelineContext context(int threads, int budgetGiB, String... names) throws IOException {
        Path output = Files.createDirectories(dir.resolve("out"));
        Map<String, Sample> samples = new LinkedHashMap<>();
        for (String name : names) {
            Sample sample = new Sample(name);
            sample.setFileType(Sample.FileType.FASTA);
            sample.addFile(Files.writeString(dir.resolve(name + ".fasta"), ">c1\n" + CONTIG + "\n"));
            samples.put(name, sample);
        }
        PipelineContext base = TestContexts.writingTo(output, samples);
        PipelineConfig config = SiteSearch.settings(PipelineConfig.builder(dir.resolve("input"), output,
                output.resolve("primers.fasta")).threads(threads).build());
        PrimerPanel primers = PrimerPanel.of(Map.of("toxA-F", FORWARD, "toxA-R", REVERSE));
        SiteSearch.begin(primers, config.ampliconOptions());
        return new PipelineContext(config, base.dependencies(), base.directories(), samples, primers, budgetGiB,
                new ArrayList<>(), new RunMonitor() {
                    @Override
                    public void info(String message) {
                        messages.add(message);
                    }

                    @Override
                    public void warning(String message) {
                        messages.add(message);
                    }
                });
    }

    @Test
    void everySampleIsSearchedAndItsAcceptedSitesKept() throws IOException {
        PipelineContext context = context(2, 8, "a", "b");

        SiteSearchRunner.run(context);

        for (String name : List.of("a", "b")) {
            List<String> table = Files.readAllLines(context.directories().sample(name).blastReport());
            assertEquals(BlastTsv.HEADER, table.getFirst());
            assertEquals(2, table.size() - 1, "the two primers' sites: " + table);
            assertEquals(java.util.Set.of("toxA-F", "toxA-R"), context.samples().get(name).hits().byOligo().keySet());
        }
        // Both at once, a thread each: the memory does not limit them, and nothing is said.
        assertEquals(List.of(), messages);
    }

    @Test
    void theLogSaysWhenTheMemoryLimitsTheSamplesSearchedAtOnce() throws IOException {
        PipelineContext context = context(2, 1, "a", "b");

        SiteSearchRunner.run(context);

        assertEquals(List.of("Search for primer sites: 1 sample at a time, each with 2 threads (within 1 GB)"),
                messages);
        assertTrue(Files.exists(context.directories().sample("b").blastReport()));
    }

    @Test
    void aSampleThatIsNotOneFastaFileOrCannotBeReadStopsTheSearch() throws IOException {
        PipelineContext two = context(1, 8, "a");
        two.samples().get("a").addFile(Files.writeString(dir.resolve("a2.fasta"), ">c2\nACGT\n"));
        PipelineException notOne = assertThrows(PipelineException.class, () -> SiteSearchRunner.run(two));
        assertTrue(String.valueOf(notOne.getCause()).contains("is not one FASTA file"), String.valueOf(notOne.getCause()));

        PipelineContext gone = context(1, 8, "c");
        Files.delete(dir.resolve("c.fasta"));
        PipelineException unread = assertThrows(PipelineException.class, () -> SiteSearchRunner.run(gone));
        assertTrue(String.valueOf(unread.getCause()).contains("before it is searched for the primers"),
                String.valueOf(unread.getCause()));
    }

    @Test
    void aSearchStoodInForThatCannotWriteItsTableFailsAsAnInputOutputError() {
        SiteSearch.standIn((fasta, out) -> {
            throw new IOException("no room");
        });
        java.io.UncheckedIOException error = assertThrows(java.io.UncheckedIOException.class,
                () -> BlastTsv.search(dir.resolve("q.fasta"), 1, dir.resolve("q.tsv")));
        assertEquals("no room", error.getCause().getMessage());
    }

    @Test
    void aTableThatCannotBeRewrittenSaysWhichOne() throws IOException {
        // Its folder is a file: nothing can be written beside the table.
        Path file = Files.writeString(dir.resolve("not-a-folder"), "x");
        Path table = file.resolve("s.tsv");
        PipelineException error = assertThrows(PipelineException.class, () -> BlastTsv.keepAccepted(table,
                List.of(), PrimerPanel.of(Map.of()), ca.canada.inspection.pcr.AmpliconOptions.defaults(),
                new ca.canada.inspection.model.Hits()));
        assertEquals("Could not write the primer sites of " + table, error.getMessage());
    }
}
