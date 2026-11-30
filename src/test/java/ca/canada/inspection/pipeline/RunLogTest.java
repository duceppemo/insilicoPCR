package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A run keeps what it says for its log.txt, whoever shows it: the console or the window. */
class RunLogTest {

    @TempDir
    Path dir;

    /** A monitor that shows nothing, and notes what it is given. */
    private static class Shown implements RunMonitor {
        final List<String> lines = new ArrayList<>();

        @Override
        public void info(String message) {
            lines.add("info " + message);
        }

        @Override
        public void warning(String message) {
            lines.add("warning " + message);
        }
    }

    @Test
    void theRunsMessagesAreKeptAndStillShown() {
        Shown shown = new Shown();
        RunLog log = new RunLog(shown);

        log.info("Beginning Program Run");
        log.warning("Warning: something");

        assertEquals(List.of("info Beginning Program Run", "warning Warning: something"), shown.lines);
        assertEquals("Beginning Program Run\nWarning: something\n", log.text());
    }

    @Test
    void whatTheProgramsPrintOnTheConsoleIsKeptAsItComes() throws IOException {
        // The command line: the programs write to the console themselves, and a copy is kept.
        RunLog log = new RunLog(new Shown());
        assertNull(log.programOutput(), "the console's way of running programs is kept");
        assertNotNull(log.consoleRecord());

        log.info("first");
        ExternalProgram.copyToConsole(new java.io.ByteArrayInputStream("BBDuk says é\n".getBytes(StandardCharsets.UTF_8)),
                null, new java.io.PrintStream(new java.io.ByteArrayOutputStream()), log.consoleRecord());
        ExternalProgram.copyToConsole(new java.io.ByteArrayInputStream("Résultats\n".getBytes(
                StandardCharsets.ISO_8859_1)), StandardCharsets.ISO_8859_1,
                new java.io.PrintStream(new java.io.ByteArrayOutputStream()), log.consoleRecord());
        log.consoleRecord().write('!');

        assertEquals("first\nBBDuk says é\nRésultats\n!", log.text());
    }

    @Test
    void whatTheProgramsPrintInTheWindowIsKeptLineByLine() {
        List<String> window = new ArrayList<>();
        RunLog log = new RunLog(new Shown() {
            @Override
            public Consumer<String> programOutput() {
                return window::add;
            }
        });

        log.programOutput().accept("Tadpole says");

        assertEquals(List.of("Tadpole says"), window);
        assertEquals("Tadpole says\n", log.text());
    }

    @Test
    void aMonitorThatRunsTheProgramsItsOwnWayStillDoes() {
        // A test's stand-in for a program: the run must go through it, not start the program.
        List<String> ran = new ArrayList<>();
        RunLog log = new RunLog(new Shown() {
            @Override
            public void runProgram(Path directory, List<String> command, String program) {
                ran.add(program);
            }

            @Override
            public boolean isCancelled() {
                return true;
            }
        });

        log.runProgram(null, List.of("no-such-program"), "BBDuk");

        assertEquals(List.of("BBDuk"), ran);
        assertTrue(log.isCancelled(), "the rest is the run's monitor's");
        assertNull(log.processes());
        log.stepDone(RunMonitor.Step.PRIMERS);
        log.sampleProgress(1, 2);
    }

    @Test
    void aRunThatDidNotFinishLeavesItsMessagesAndHowItEnded() throws IOException {
        RunLog log = new RunLog(new Shown());
        log.info("Beginning Program Run");
        PipelineConfig config = PipelineConfig.builder(dir.resolve("in"), dir.resolve("out"), dir.resolve("p.fasta"))
                .build();

        log.writeFailed(dir.resolve("log.txt"), config, new PipelineException("No sample of in can be analysed"));

        List<String> lines = Files.readAllLines(dir.resolve("log.txt"));
        assertTrue(lines.getFirst().startsWith("In Silico PCR version: "), lines.toString());
        assertEquals(List.of("Input: " + dir.resolve("in"), "Primer File: " + dir.resolve("p.fasta"),
                "Output Folder: " + dir.resolve("out"), "The run did not finish: it wrote no report (report.tsv).", "",
                "Messages of the run:", "Beginning Program Run", "Run failed",
                "Error: No sample of in can be analysed"), lines.subList(2, lines.size()));
    }

    @Test
    void theEndOfARunIsSaidAsTheConsoleSaysIt() {
        assertEquals("Run cancelled", RunLog.ending(new java.util.concurrent.CancellationException("stopped"), false));
        // An interrupted wait is the stop itself in a run that was asked to stop, and a failure of its own
        // otherwise: the console shows its trace then, and the log said "Run cancelled".
        PipelineException interrupted = new PipelineException("a program was interrupted", new InterruptedException());
        assertEquals("Run cancelled", RunLog.ending(interrupted, true));
        assertTrue(RunLog.ending(interrupted, false).startsWith("Run failed"), RunLog.ending(interrupted, false));
        assertEquals("Run failed\nError: the primer file is empty",
                RunLog.ending(new PipelineException("the primer file is empty"), false));
        // A bug keeps its trace, for a report of it.
        String bug = RunLog.ending(new IllegalStateException("not expected"), false);
        assertTrue(bug.startsWith("Run failed:\njava.lang.IllegalStateException: not expected"), bug);
        assertTrue(bug.contains("\tat "), bug);
    }

    @Test
    void whatProgramsPrintOnWindowsIsKeptWithTheLogsOwnLineEnds() throws IOException {
        // BBTools' lines end in CR LF there, the run's own in LF: the log mixed the two.
        RunLog log = new RunLog(new Shown());
        log.consoleRecord().write("one\r\ntwo\r\n".getBytes(StandardCharsets.UTF_8));
        log.consoleRecord().write('\r');
        log.consoleRecord().write('3');
        assertEquals("one\ntwo\n3", log.text());
    }

    @Test
    void aLogThatCannotBeWrittenIsAWarningNotAFailure() throws IOException {
        // The run is finished, its reports whole: its messages not added to the log do not undo it.
        Shown shown = new Shown();
        RunLog log = new RunLog(shown);
        Path notAFolder = Files.writeString(dir.resolve("file"), "");
        PipelineConfig config = PipelineConfig.builder(dir.resolve("in"), dir.resolve("out"), dir.resolve("p.fasta"))
                .build();

        log.addMessagesTo(notAFolder.resolve("log.txt"));
        log.writeFailed(notAFolder.resolve("log.txt"), config, new PipelineException("x"));

        assertEquals(2, shown.lines.size(), shown.lines.toString());
        assertTrue(shown.lines.getFirst().startsWith("warning Warning: the run's messages could not be added to "));
        assertTrue(shown.lines.getLast().startsWith("warning Warning: " + notAFolder.resolve("log.txt")
                + " could not be written: "));
    }
}
