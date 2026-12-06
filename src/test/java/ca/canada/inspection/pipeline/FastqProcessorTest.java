package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FastqProcessorTest {

    @Test
    void onlyTheFirstBaitStoppingOnTheReadsLeavesTheSampleOut() {
        // BBDuk stopping on a sample's reads (exit 1) failed the run, every other sample with it.
        ProgramFailedException refused = new ProgramFailedException("BBDuk", 1, false, "BBDuk failed with exit code 1");
        assertTrue(FastqProcessor.refusedTheReads(true, refused));
        // Not the reads' fault: out of memory (run again alone), killed, or a later step on the program's own files.
        assertFalse(FastqProcessor.refusedTheReads(true, new ProgramFailedException("BBDuk", 1, true, "out of memory")));
        assertFalse(FastqProcessor.refusedTheReads(true, new ProgramFailedException("BBDuk", 137, false, "killed")));
        assertFalse(FastqProcessor.refusedTheReads(false, refused));
    }

    @Test
    void aTadpoleKLongerThanTheReadsIsNamedWhenItLeavesTheAssemblyEmpty(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // --tadpole-k 200 on 150-base reads: an empty mini-assembly, said by nothing but blastn's "Query is Empty".
        java.nio.file.Path reads = java.nio.file.Files.writeString(dir.resolve("r.fq"),
                "@r1\n" + "A".repeat(150) + "\n+\n" + "I".repeat(150) + "\n@r2\n" + "C".repeat(120) + "\n+\n" + "I".repeat(120) + "\n");
        java.nio.file.Path empty = java.nio.file.Files.createFile(dir.resolve("a.fasta"));
        assertEquals("Warning: --tadpole-k 200 is longer than the reads of sample s (150 bases at most): its"
                + " mini-assembly is empty, and its products are looked for in the reads only",
                FastqProcessor.longerThanTheReads(200, empty, reads, "s"));
        assertEquals(null, FastqProcessor.longerThanTheReads(150, empty, reads, "s"), "k as long as a read");
        java.nio.file.Path built = java.nio.file.Files.writeString(dir.resolve("b.fasta"), ">c\nACGT\n");
        assertEquals(null, FastqProcessor.longerThanTheReads(200, built, reads, "s"), "an assembly was built");
    }

    @Test
    void readSetsRefusedAreLeftOutNamedOrTheRunFails(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        PipelineException bbduk = new ProgramFailedException("BBDuk", 1, false, "BBDuk failed with exit code 1");
        PipelineException named = new BbtoolsCommands.UnusablePath("BBTools reads a comma in a file name");
        // One left out by BBDuk, one for its name, beside an assembly: both named, the assembly run.
        java.util.Map<String, ca.canada.inspection.model.Sample> samples = new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"), "g", sample(dir, "g")));
        PipelineContext context = TestContexts.writingTo(dir.resolve("out"), samples);
        FastqProcessor.leaveOut(context, java.util.Map.of("a", bbduk, "b", named), 2);
        assertEquals(java.util.Set.of("g"), context.samples().keySet());
        assertEquals(java.util.List.of("BBDuk cannot read the reads", "BBTools cannot be given the file"),
                context.inputIssues().stream().map(ca.canada.inspection.util.InputCheck.Issue::problem).toList());

        // Every read set BBDuk was given refused: the program's fault, the run fails naming them.
        PipelineContext both = TestContexts.writingTo(dir.resolve("out2"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"), "g", sample(dir, "g"))));
        PipelineException error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> FastqProcessor.leaveOut(both, java.util.Map.of("a", bbduk, "b", bbduk), 2));
        assertEquals("BBDuk could not read the reads of any sample (a, b)", error.getMessage());

        // The only samples left out for their names: no sample is left, which the run says.
        PipelineContext none = TestContexts.writingTo(dir.resolve("out3"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"))));
        error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> FastqProcessor.leaveOut(none, java.util.Map.of("a", named, "b", named), 2));
        assertTrue(error.getMessage().startsWith("No sample of "), error.getMessage());
    }

    @Test
    void aSampleWhoseReadLevelSearchFailedIsLeftOutOrTheRunFails(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // #184: one sample's failure no longer loses the run; when it cannot be the samples' fault, it still does.
        RuntimeException failure = new PipelineException("Could not write the primer sites of a",
                new java.io.IOException("No space left on device"));
        PipelineContext context = TestContexts.writingTo(dir.resolve("out"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"), "g", sample(dir, "g"))));
        java.nio.file.Path table = context.directories().sample("a").sitesTable();
        java.nio.file.Files.createDirectories(table.getParent());
        java.nio.file.Files.writeString(table, "sites");
        InSilicoPcrPipeline.leaveOutFailedSearches(context, java.util.Map.of("a", failure), 2);
        assertEquals(java.util.Set.of("b", "g"), context.samples().keySet());
        assertFalse(java.nio.file.Files.exists(table), "its sites are not left in the run's folder");
        ca.canada.inspection.util.InputCheck.Issue issue = context.inputIssues().getFirst();
        // A full disk is the user's to fix, said as such; a bug is the program's, to report.
        assertEquals(java.util.List.of("a", "its read-level search failed"), java.util.List.of(issue.sample(),
                issue.problem()));
        assertEquals("Could not write the primer sites of a; No space left on device (its trace is in log.txt)",
                issue.detail());
        PipelineContext bug = TestContexts.writingTo(dir.resolve("out5"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"))));
        InSilicoPcrPipeline.leaveOutFailedSearches(bug, java.util.Map.of("a", new IllegalStateException("broken")), 2);
        assertEquals("an error of insilicoPCR in its read-level search", bug.inputIssues().getFirst().problem());
        assertTrue(bug.inputIssues().getFirst().detail().endsWith("broken. Please report it, with log.txt, which holds"
                + " its trace"), bug.inputIssues().getFirst().detail());

        // Two read sets, both failed: not the samples' fault; the run fails, nothing left out.
        PipelineContext all = TestContexts.writingTo(dir.resolve("out2"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "b", sample(dir, "b"), "g", sample(dir, "g"))));
        PipelineException error = org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> InSilicoPcrPipeline.leaveOutFailedSearches(all, java.util.Map.of("a", failure, "b", failure), 2));
        assertEquals("Read-level amplicon search failed", error.getMessage());
        assertEquals(failure, error.getCause());
        assertEquals(3, all.samples().size(), "nothing left out");
        InSilicoPcrPipeline.leaveOutFailedSearches(all, java.util.Map.of(), 2);
        assertEquals(3, all.samples().size());

        // The only read set, beside an assembly: left out, the assembly reported (as for reads BBDuk refuses).
        PipelineContext one = TestContexts.writingTo(dir.resolve("out3"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"), "g", sample(dir, "g"))));
        InSilicoPcrPipeline.leaveOutFailedSearches(one, java.util.Map.of("a", failure), 1);
        assertEquals(java.util.Set.of("g"), one.samples().keySet());
        // The run's only sample: the run fails.
        PipelineContext alone = TestContexts.writingTo(dir.resolve("out4"), new java.util.HashMap<>(java.util.Map.of(
                "a", sample(dir, "a"))));
        org.junit.jupiter.api.Assertions.assertThrows(PipelineException.class,
                () -> InSilicoPcrPipeline.leaveOutFailedSearches(alone, java.util.Map.of("a", failure), 1));
    }

    private static ca.canada.inspection.model.Sample sample(java.nio.file.Path dir, String name) {
        ca.canada.inspection.model.Sample sample = new ca.canada.inspection.model.Sample(name);
        sample.addFile(dir.resolve(name + "_R1.fastq.gz"));
        return sample;
    }

    @Test
    void anUnreadableReadFileGivesNoTadpoleWarning(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir)
            throws java.io.IOException {
        // Not four lines a record: the steps after it say what is wrong with the file.
        java.nio.file.Path reads = java.nio.file.Files.writeString(dir.resolve("r.fq"), "not a fastq record\n");
        java.nio.file.Path empty = java.nio.file.Files.createFile(dir.resolve("a.fasta"));
        assertEquals(null, FastqProcessor.longerThanTheReads(200, empty, reads, "s"));
    }

    @Test
    void onlyReadSetsBbdukRefusedCanMakeTheFaultTheProgramsNotTheirNames() {
        PipelineException bbduk = new ProgramFailedException("BBDuk", 1, false, "BBDuk failed with exit code 1");
        PipelineException named = new BbtoolsCommands.UnusablePath("BBTools reads a comma in a file name");
        // Every read set BBDuk was given refused, two of them: the program's fault (a BBTools that cannot run).
        assertEquals(java.util.List.of("a", "b"), FastqProcessor.programAtFault(java.util.Map.of("b", bbduk, "a", bbduk), 2, 3));
        // Two left out for their names, none refused by BBDuk: the files' fault (it failed the run, assemblies too).
        assertEquals(java.util.List.of(), FastqProcessor.programAtFault(java.util.Map.of("a", named, "b", named), 2, 3));
        // BBDuk refused the one set it was given, beside an assembly: that sample's fault.
        assertEquals(java.util.List.of(), FastqProcessor.programAtFault(java.util.Map.of("a", named, "b", bbduk), 2, 3));
        // The run's only sample: refused by BBDuk, the program's; left out for its name, the file's.
        assertEquals(java.util.List.of("a"), FastqProcessor.programAtFault(java.util.Map.of("a", bbduk), 1, 1));
        assertEquals(java.util.List.of(), FastqProcessor.programAtFault(java.util.Map.of("a", named), 1, 1));
    }
}
