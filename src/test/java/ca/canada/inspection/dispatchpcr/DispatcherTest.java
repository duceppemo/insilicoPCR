package ca.canada.inspection.dispatchpcr;

import ca.canada.inspection.pipeline.AppPaths;
import ca.canada.inspection.util.Version;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class DispatcherTest {

    @TempDir
    Path directory;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();
    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    private int run(String... args) {
        return Dispatcher.run(args, new PrintStream(out, true, StandardCharsets.UTF_8),
                new PrintStream(err, true, StandardCharsets.UTF_8));
    }

    private String out() {
        return out.toString(StandardCharsets.UTF_8);
    }

    private String err() {
        return err.toString(StandardCharsets.UTF_8);
    }

    @Test
    void versionIsPrinted() {
        assertEquals(0, run("--version"));
        assertEquals("insilicoPCR " + Version.VERSION, out().strip());
    }

    @Test
    void helpListsTheOptions() {
        assertEquals(0, run("-h"));
        assertTrue(out().startsWith("usage: java -jar insilicoPCR.jar -i <input ...> -o <output> -p <primers>"), out());
        assertTrue(out().contains("--input-check <full|quick>"), out());
    }

    @Test
    void aCommandThatCannotBeUsedExitsTwoBeforeAnythingStarts() throws IOException {
        // -v -v exited 0 (an option given twice exits 2), and an output folder that is a file exited 1, as a failed run.
        assertEquals(2, run("-v", "-v"));
        Path primers = Files.writeString(directory.resolve("p.fasta"), ">a-F\nACGTACGTAC\n>a-R\nTTGGCCAATT\n");
        Path input = Files.writeString(directory.resolve("g.fasta"), ">c\nACGTACGTACGT\n");
        Path aFile = Files.writeString(directory.resolve("taken"), "");
        assertEquals(2, run("-i", input.toString(), "-o", aFile.toString(), "-p", primers.toString()));
        assertTrue(err().contains("Error: The output folder is a file: "), err());
    }

    @Test
    void anUnknownOptionIsAWrongCommandLine() {
        assertEquals(2, run("--no-such-option"));
        assertTrue(err().contains("Unrecognized option: --no-such-option"), err());
        // The message and where to look, on standard error; nothing on standard output (the help buried it there).
        assertTrue(err().startsWith("Error: ") && err().contains("Run insilicoPCR --help for the options."), err());
        assertEquals("", out());
    }

    @Test
    void aWrongValueIsAWrongCommandLine() throws IOException {
        Path primers = Files.writeString(directory.resolve("primers.fasta"), ">a-F\nACGT\n");

        assertEquals(2, run("-i", directory.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString(), "-t", "none"));
        assertFalse(err().isBlank());
    }

    @Test
    @Tag("end-to-end")
    void theCommandLineRunsThePipeline() throws IOException {
        // The five-isolate example: assemblies, which a run searches itself, with no program of runtime/.
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
            return;
        }
        Path example = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
        Path output = directory.resolve("results");

        assertEquals(0, run("-i", example.resolve("genomes").toString(), "-o", output.toString(),
                "-p", example.resolve("primers.fasta").toString(), "-t", "2"), err());

        assertEquals(Files.readString(example.resolve("report.tsv")).replace("\r", ""),
                Files.readString(output.resolve("report.tsv")).replace("\r", ""));
        // The manifest keeps the command line as it was given.
        java.util.Map<String, Object> manifest = ca.canada.inspection.util.Json.parseObject(
                Files.readString(output.resolve("run.json")));
        assertEquals(java.util.List.of("-i", example.resolve("genomes").toString(), "-o", output.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2"), manifest.get("command"));

        // One run, one folder (3.0): a second run into it is refused, with nothing written, and --force replaces it.
        String before = Files.readString(output.resolve("log.txt"));
        err.reset();
        // Exit code 2: nothing was started, as for an output folder that is a file.
        assertEquals(2, run("-i", example.resolve("genomes").toString(), "-o", output.toString(),
                "-p", example.resolve("primers.fasta").toString(), "-t", "2"), err());
        assertTrue(err().contains("already holds a run (log.txt, no_product.tsv, report.html, report.tsv, results.json,"
                + " run.json, samples.tsv, sites):"
                + " each run has a folder of its own. Choose another output folder, or give --force to replace that"
                + " run's files."), err());
        assertEquals(before, Files.readString(output.resolve("log.txt")));
        assertEquals(0, run("-i", example.resolve("genomes").toString(), "-o", output.toString(),
                "-p", example.resolve("primers.fasta").toString(), "-t", "2", "--force"), err());
        String after = Files.readString(output.resolve("log.txt"));
        assertTrue(after.contains("--force: the files of the run the output folder held are removed (log.txt,"
                + " no_product.tsv, report.html, report.tsv, results.json, run.json, samples.tsv, sites)"), after);
    }

    @Test
    @Tag("end-to-end")
    void aCommandLineRunOnReadsKeepsWhatItsProgramsPrintInItsLogAndItsWorkingFilesWhenAsked() throws IOException {
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
            return;
        }
        Path example = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
        Path input = Files.createDirectories(directory.resolve("reads"));
        for (String mate : java.util.List.of("isolate_01_R1.fastq.gz", "isolate_01_R2.fastq.gz")) {
            Files.copy(example.resolve("reads").resolve(mate), input.resolve(mate));
        }
        Path output = directory.resolve("reads-results");

        assertEquals(0, run("-i", input.toString(), "-o", output.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2", "--keep-work"), err());

        // The programs write to the console themselves (standard error); the log keeps a copy, after the record.
        String log = Files.readString(output.resolve("log.txt"));
        assertTrue(log.indexOf("jgi.BBDuk") > log.indexOf("Messages of the run:") && log.contains("Done in "), log);
        assertTrue(Files.isRegularFile(output.resolve("work").resolve("isolate_01").resolve("isolate_01_assembly.fasta")));
        assertTrue(Files.isRegularFile(output.resolve("work").resolve("primers.fasta")));
        // Kept, they are a run's files: the folder holds a run, working files and all.
        assertEquals(2, run("-i", input.toString(), "-o", output.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2"), err());
        assertTrue(err().contains("already holds a run (fastq_diagnostics.tsv, log.txt, no_product.tsv, report.html,"
                + " report.tsv, results.json, run.json, samples.tsv, sites, work)"), err());
    }

    @Test
    @Tag("end-to-end")
    void aRunThatLeavesSamplesOutExitsThreeWithItsReportsWritten() throws IOException {
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
            return;
        }
        Path example = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
        Path input = Files.createDirectories(directory.resolve("input"));
        Files.copy(example.resolve("genomes").resolve("isolate_01.fasta"), input.resolve("isolate_01.fasta"));
        Files.writeString(input.resolve("empty.fasta"), "");
        Path output = directory.resolve("partial");

        // The reports are written, for the sample analysed; the run is not a complete one, and says so by its
        // exit code (it was 0: a script took such a run for a complete one).
        assertEquals(3, run("-i", input.toString(), "-o", output.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2"), err());
        assertTrue(err().contains("1 sample was not analysed (empty): the reports hold the 1 sample analysed. Exit"
                + " code 3; give --allow-partial for 0."), err());
        assertTrue(Files.readString(output.resolve("samples.tsv"))
                .contains("empty\tnot-analysed"));
        assertTrue(Files.readAllLines(output.resolve("report.tsv")).size() > 1);

        // Asked for, a run with samples left out is a run done.
        err.reset();
        Path allowed = directory.resolve("allowed");
        assertEquals(0, run("-i", input.toString(), "-o", allowed.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2", "--allow-partial"), err());
        assertTrue(!err().contains("Exit code 3"), err());
        // The samples left out are counted and named on the last line all the same.
        assertTrue(err().stripTrailing().endsWith("1 sample was not analysed (empty): the reports hold the 1 sample"
                + " analysed (--allow-partial: exit code 0)."), err());
        // The option changes the exit code and nothing else: the same reports, in full, the sample left out in them.
        for (String table : java.util.List.of("report.tsv", "samples.tsv", "no_product.tsv")) {
            assertEquals(Files.readString(output.resolve(table)), Files.readString(allowed.resolve(table)), table);
        }
        for (String file : java.util.List.of("report.html", "results.json", "run.json", "log.txt")) {
            assertTrue(Files.size(allowed.resolve(file)) > 0, file);
        }
        assertTrue(Files.readString(allowed.resolve("results.json")).contains("not-analysed"));
        assertTrue(Files.readString(allowed.resolve("log.txt")).contains("Warning: empty.fasta: the file holds no"
                + " sequence (the file is empty). Sample empty is not analysed."));
    }

    @Test
    @Tag("end-to-end")
    void aSampleOfLongReadsIsLeftOutOfARunThatExitsThree() throws IOException {
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
            return;
        }
        Path example = Path.of("docs", "examples", "five-isolates").toAbsolutePath();
        Path input = Files.createDirectories(directory.resolve("input"));
        Files.copy(example.resolve("genomes").resolve("isolate_01.fasta"), input.resolve("isolate_01.fasta"));
        // A Nanopore library: reads of 3,000 bases. Not a faulty file, and not a negative.
        StringBuilder nanopore = new StringBuilder();
        for (int i = 0; i < 50; i++) {
            nanopore.append("@n").append(i).append('\n').append("ACGT".repeat(750)).append("\n+\n")
                    .append("I".repeat(3000)).append('\n');
        }
        Files.writeString(input.resolve("nanopore.fastq"), nanopore);
        Path output = directory.resolve("long");

        assertEquals(3, run("-i", input.toString(), "-o", output.toString(), "-p",
                example.resolve("primers.fasta").toString(), "-t", "2"), err());

        String reason = ca.canada.inspection.util.InputCheck.LONG_READS;
        // The run's own messages go to the console; its log keeps them.
        String log = Files.readString(output.resolve("log.txt"));
        assertTrue(log.contains("Warning: nanopore.fastq: " + reason + " (50 of 50 reads are longer than 1,000 bases,"
                + " the longest 3,000). Sample nanopore is not analysed."), log);
        assertTrue(err().strip().endsWith("1 sample was not analysed (nanopore): the reports hold the 1 sample"
                + " analysed. Exit code 3; give --allow-partial for 0."), err());
        String samples = Files.readString(output.resolve("samples.tsv"));
        assertTrue(samples.contains("nanopore\tnot-analysed") && samples.contains(reason), samples);
        assertTrue(samples.contains("isolate_01\tanalysed"), samples);
        // The other sample's products are reported, and the sample of long reads has none: no row, no negative.
        java.util.List<String> report = Files.readAllLines(output.resolve("report.tsv"));
        assertTrue(report.size() > 1 && report.stream().skip(1).allMatch(row -> row.startsWith("isolate_01\t")),
                report.toString());
        assertFalse(Files.readString(output.resolve("no_product.tsv")).contains("nanopore"));
        assertTrue(Files.readString(output.resolve("results.json")).contains(reason));
        assertTrue(Files.readString(output.resolve("report.html")).contains("<span class=\"l\">sample not analysed</span>"));

        // Alone, there is no sample to analyse: a failed run, and the message does not call the file faulty.
        err.reset();
        assertEquals(1, run("-i", input.resolve("nanopore.fastq").toString(), "-o", directory.resolve("alone").toString(),
                "-p", example.resolve("primers.fasta").toString(), "-t", "2"), err());
        assertTrue(err().contains("Error: No sample of " + input.resolve("nanopore.fastq") + " can be analysed: every"
                + " sample is left out (each is named in a warning above)"), err());
        assertFalse(err().contains("faulty"), err());
    }

    @Test
    void aRunThatFailsForAReasonTheUserCanFixIsItsMessage() throws IOException {
        // A primer ID without -F/-R/-P; when the tools are missing, that is the message instead.
        Files.writeString(directory.resolve("isolate.fasta"), ">contig\nACGTACGTACGTACGTACGTACGT\n");
        Path primers = Files.writeString(directory.resolve("primers.fasta"), ">noSuffix\nACGTACGTACGTACGTAC\n");

        assertEquals(1, run("-i", directory.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString(), "-t", "1"));
        assertTrue(err().startsWith("Error: "), err());
        assertFalse(err().contains("\tat "), "a stack trace: " + err());
    }

    @Test
    void argumentsLeftOverAreAWrongCommandLine() throws IOException {
        // A word that follows another option's value is no input: a path with a space, not quoted, say.
        Path primers = Files.writeString(directory.resolve("primers.fasta"), ">a-F\nACGT\n>a-R\nACGT\n");
        Path first = Files.writeString(directory.resolve("a_R1.fastq"), "@r\nACGT\n+\nIIII\n");

        assertEquals(2, run("-i", first.toString(), "-o", directory.resolve("out").toString(), "stray",
                "-p", primers.toString()));
        assertTrue(err().startsWith("Error: Unexpected argument(s): stray. Give the files and folders to analyse"
                + " right after -i"), err());
    }

    @Test
    void severalInputsFollowTheOneOption() throws IOException {
        // -i reads/*.fastq.gz, expanded by the shell: each file is an input (the first one alone was run, then
        // the others were refused as left over). Each must be there, and -i is given once.
        Path primers = Files.writeString(directory.resolve("primers.fasta"), ">a-F\nACGT\n>a-R\nACGT\n");
        Path first = Files.writeString(directory.resolve("a_R1.fastq"), "@r\nACGT\n+\nIIII\n");
        Path missing = directory.resolve("a_R2.fastq");

        assertEquals(2, run("-i", first.toString(), missing.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString()));
        assertTrue(err().startsWith("Error: Input does not exist: " + missing), err());
        assertEquals(2, run("-i", first.toString(), "-i", first.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString()));
        assertTrue(err().contains("--input is given 2 times: give it once, with every file and folder to analyse"
                + " after it"), err());
        assertEquals(2, run("-i", first.toString(), first.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString()));
        assertTrue(err().contains("Error: The input " + first + " is given twice"), err());
        assertEquals(2, run("-i", directory.toString(), first.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString()));
        assertTrue(err().contains("Error: The input file " + first + " is in the folder " + directory
                + ", which is given too"), err());
    }

    @Test
    void anInputWithoutASequenceFileIsAFailedRun() throws IOException {
        // A mistyped -i must not end as a run that worked: a workflow manager reads exit code 0.
        toolsOrSkip();
        Path input = Files.createDirectories(directory.resolve("empty"));
        Files.writeString(input.resolve("notes.txt"), "not a sequence");
        Path primers = Files.writeString(directory.resolve("primers.fasta"),
                ">a-F\nACGTACGTACGTACGTAC\n>a-R\nACGTACGTACGTACGTAC\n");

        assertEquals(1, run("-i", input.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString(), "-t", "1"));
        // The message itself: "Missing" (the tools not found) let this pass whatever the input check said.
        assertTrue(err().contains("No FASTA or FASTQ file in " + input + ": nothing to analyse"), err());
    }

    /** Skips a test of what the run says of its input: it is checked once the tools are found. */
    private static void toolsOrSkip() {
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
        }
    }

    @Test
    void anInputWhoseFilesAreAllInSubfoldersSaysSo() throws IOException {
        toolsOrSkip();
        Path input = Files.createDirectories(directory.resolve("run").resolve("S1"));
        Files.writeString(input.resolve("S1.fasta"), ">c1\nACGTACGTACGTACGTACGT\n");
        Path primers = Files.writeString(directory.resolve("primers.fasta"),
                ">a-F\nACGTACGTACGTACGTAC\n>a-R\nACGTACGTACGTACGTAC\n");

        assertEquals(1, run("-i", input.getParent().toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString(), "-t", "1"));
        assertTrue(err().contains("No FASTA or FASTQ file directly in " + input.getParent() + ": its subfolders S1"
                + " hold some, but subfolders are not read"), err());
    }

    @Test
    void anInputWhoseEveryFileIsFaultyIsAFailedRun() throws IOException {
        // The input is checked once the tools are found: without them the run fails for that, and this test
        // passed on "Missing" in the message, asserting nothing of what it is named for.
        try {
            AppPaths.discover();
        } catch (RuntimeException e) {
            assumeTrue(false, "the tools are not in runtime/: " + e.getMessage());
            return;
        }
        // One job per sample, given one cut-short file: empty reports and exit code 0 read as a result.
        Path input = Files.createDirectories(directory.resolve("faulty"));
        Files.writeString(input.resolve("headers.fasta"), ">c1\n>c2\n");
        Path primers = Files.writeString(directory.resolve("primers.fasta"),
                ">a-F\nACGTACGTACGTACGTAC\n>a-R\nACGTACGTACGTACGTAC\n");

        assertEquals(1, run("-i", input.toString(), "-o", directory.resolve("out").toString(),
                "-p", primers.toString(), "-t", "1"), err());
        assertEquals("Error: No sample of " + input + " can be analysed: every sample is left out (each is named in a"
                + " warning above)", err().strip());
        // The warning that names the file is the run's own message, on the console; its log keeps it.
        Path out = directory.resolve("out");
        assertTrue(Files.readString(out.resolve("log.txt")).contains("Warning: headers.fasta: the file holds no"
                + " sequence (header lines only). Sample headers is not analysed."));
        assertFalse(Files.exists(out.resolve("report.tsv")), "no report");
    }

    @Test
    void aKilledCommandLineRunIsCancelledNotFailed() {
        // After the shutdown hook stopped them, each program ended "with exit code 137" read as a failure:
        // "Error: Tadpole failed ..." in a workflow manager's log, and the read extension went on to the report.
        var monitor = Dispatcher.consoleMonitor();
        assertFalse(monitor.isCancelled());
        monitor.processes().destroyAll(); // what the shutdown hook does
        assertTrue(monitor.isCancelled());
    }

    @Test
    @org.junit.jupiter.api.condition.EnabledOnOs({org.junit.jupiter.api.condition.OS.LINUX,
            org.junit.jupiter.api.condition.OS.WINDOWS})
    void aCommandLineRunKilledStopsItsPrograms() throws Exception {
        // kill <pid>, a workflow manager stopping its job: BBTools went on running and writing. On Windows,
        // destroy() is Task Manager's End task (TerminateProcess): no shutdown hook runs, and blastn,
        // which prints nothing while it searches, ran on to its end.
        String javaCommand = ProcessHandle.current().info().command().orElse("java");
        Process run = new ProcessBuilder(javaCommand, "-cp", System.getProperty("java.class.path"),
                KilledRun.class.getName()).redirectErrorStream(true).start();
        ProcessHandle program = null;
        for (int i = 0; i < 100 && program == null; i++) {
            Thread.sleep(100);
            String sleeper = KilledRun.SLEEP.getFirst();
            program = run.toHandle().descendants().filter(child -> child.info().command().orElse("")
                            .toLowerCase(java.util.Locale.ROOT).matches(".*[\\\\/]?" + sleeper + "(\\.exe)?"))
                    .findFirst().orElse(null);
        }
        assertTrue(program != null, "the program never started");
        // The program shows as a child as soon as it starts, a moment before the run registers it and,
        // on Windows, puts it in its job: a kill in between left it running (once in CI). A run is killed
        // while its program runs, not in that moment.
        Thread.sleep(1000);

        run.destroy(); // SIGTERM; on Windows, TerminateProcess
        assertTrue(run.waitFor(10, java.util.concurrent.TimeUnit.SECONDS));
        ProcessHandle started = program;
        for (int i = 0; i < 50 && started.isAlive(); i++) {
            Thread.sleep(100);
        }
        assertFalse(started.isAlive(), "the program was left running");
    }
}
