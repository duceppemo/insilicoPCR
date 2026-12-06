package ca.canada.inspection.pipeline;

import ca.canada.inspection.report.RunFiles;
import ca.canada.inspection.util.Version;

import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Consumer;

/**
 * A run's monitor that also keeps what the run says, for its {@code log.txt} (since 3.0): the record of the run,
 * then every message it gave, written by the command line and the application alike. Up to 2.x the record was
 * {@code QAlog.txt}, and only the application kept the messages, in a {@code log.txt} of its own.
 */
final class RunLog implements RunMonitor {
    /** Starts the messages, after the record: a line of the record is not looked for past it. */
    static final String MESSAGES = "Messages of the run:";

    private final RunMonitor monitor;
    /** UTF-8, as it comes: the run's lines, and what its programs print between them. */
    private final ByteArrayOutputStream said = new ByteArrayOutputStream();
    private final Consumer<String> programOutput;
    private final OutputStream console = new OutputStream() {
        // Without the carriage returns of what programs print on Windows: the log's lines end as the run's own do.
        @Override
        public void write(int b) {
            if (b != '\r') {
                synchronized (said) {
                    said.write(b);
                }
            }
        }

        @Override
        public void write(byte[] bytes, int offset, int length) {
            synchronized (said) {
                for (int i = offset; i < offset + length; i++) {
                    if (bytes[i] != '\r') {
                        said.write(bytes[i]);
                    }
                }
            }
        }
    };

    /** Whether the run's monitor runs the programs its own way ({@link RunMonitor#runProgram} overridden). */
    private final boolean standsIn;

    RunLog(RunMonitor monitor) {
        this.monitor = monitor;
        this.standsIn = standsInForPrograms(monitor);
        Consumer<String> output = monitor.programOutput();
        this.programOutput = output == null ? null : line -> {
            keep(line);
            output.accept(line);
        };
    }

    private void keep(String line) {
        byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
        synchronized (said) {
            said.write(bytes, 0, bytes.length);
        }
    }

    @Override
    public void info(String message) {
        keep(message);
        monitor.info(message);
    }

    @Override
    public void warning(String message) {
        keep(message);
        monitor.warning(message);
    }

    @Override
    public Consumer<String> programOutput() {
        return programOutput;
    }

    @Override
    public OutputStream consoleRecord() {
        return console;
    }

    @Override
    public void runProgram(Path directory, List<String> command, String program) {
        // Through the run's own monitor when it stands in for the programs (a test); with this one otherwise, so
        // that what they print is kept.
        if (standsIn) {
            monitor.runProgram(directory, command, program);
        } else {
            ExternalProgram.run(this, directory, command, program);
        }
    }

    @Override
    public ExternalProcessTracker processes() {
        return monitor.processes();
    }

    @Override
    public boolean isCancelled() {
        return monitor.isCancelled();
    }

    @Override
    public void stepDone(Step step) {
        monitor.stepDone(step);
    }

    @Override
    public void sampleProgress(int done, int total) {
        monitor.sampleProgress(done, total);
    }

    private static boolean standsInForPrograms(RunMonitor monitor) {
        try {
            return monitor.getClass().getMethod("runProgram", Path.class, List.class, String.class)
                    .getDeclaringClass() != RunMonitor.class;
        } catch (NoSuchMethodException e) {
            return false;
        }
    }

    /** What the run said so far. */
    String text() {
        synchronized (said) {
            return said.toString(StandardCharsets.UTF_8);
        }
    }

    /**
     * Adds the run's messages to {@code log}, after the record a finished run wrote there. A failure to do so is
     * said, and no more: the run is finished, and its reports are whole.
     */
    void addMessagesTo(Path log) {
        try (BufferedWriter writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8, StandardOpenOption.CREATE,
                StandardOpenOption.APPEND)) {
            writeMessages(writer, null);
        } catch (IOException | RuntimeException e) {
            // Whatever it is: the run is finished, and a failure here is not the run's.
            try {
                monitor.warning("Warning: the run's messages could not be added to " + log + ": " + e.getMessage());
            } catch (RuntimeException ignored) {
                // a monitor that fails: nothing more to say, or to say it to
            }
        }
    }

    /**
     * Writes the {@code log.txt} of a run that did not finish: what it was run on, that it wrote no report, its
     * messages, and how it ended.
     */
    void writeFailed(Path log, PipelineConfig config, Throwable failure) {
        try (BufferedWriter writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8)) {
            for (String line : List.of(PipelineDirectories.LOG_START + Version.VERSION,
                    "Date run: " + QaLogWriter.QA_DATE_FORMAT.format(LocalDateTime.now()),
                    "Input: " + config.inputsText(), "Primer File: " + config.primers(),
                    "Output Folder: " + config.output(),
                    "The run did not finish: it wrote no report (" + RunFiles.REPORT + ").")) {
                writer.write(line);
                writer.write('\n');
            }
            writeMessages(writer, failure);
        } catch (IOException | RuntimeException e) {
            try {
                monitor.warning("Warning: " + log + " could not be written: " + e.getMessage());
            } catch (RuntimeException ignored) {
                // the run's own failure is the one to report
            }
        }
    }

    private void writeMessages(BufferedWriter writer, Throwable failure) throws IOException {
        writer.write('\n');
        writer.write(MESSAGES);
        writer.write('\n');
        String text = text();
        writer.write(text);
        if (!text.isEmpty() && !text.endsWith("\n")) {
            writer.write('\n');
        }
        if (failure != null) {
            writer.write(ending(failure, monitor.isCancelled()).replace("\r", ""));
            writer.write('\n');
        }
    }

    /**
     * How a run that did not finish ended, as the console and the window say it: cancelled, failed with a message
     * for the user, or with a bug's trace.
     *
     * @param cancelled whether the run was asked to stop: an interrupted wait is then the stop itself, and a
     *                  failure of its own otherwise
     */
    static String ending(Throwable failure, boolean cancelled) {
        if (stoppedByACancel(failure, cancelled)) {
            return "Run cancelled";
        }
        if (RunFailure.isForTheUser(failure)) {
            return "Run failed\n" + String.join("\n", RunFailure.lines(failure));
        }
        StringWriter trace = new StringWriter();
        failure.printStackTrace(new PrintWriter(trace));
        // Out of memory: the advice the console and the window give, and the trace (#184).
        String advice = RunFailure.ranOutOfHeap(failure)
                ? String.join("\n", RunFailure.outOfHeapLines()) + "\n" : "";
        return "Run failed:\n" + advice + trace.toString().strip();
    }

    private static boolean stoppedByACancel(Throwable failure, boolean cancelled) {
        if (failure instanceof java.util.concurrent.CancellationException) {
            return true;
        }
        for (Throwable link = failure; cancelled && link != null; link = link.getCause()) {
            if (link instanceof java.util.concurrent.CancellationException || link instanceof InterruptedException
                    || link instanceof java.nio.channels.ClosedByInterruptException) {
                return true;
            }
        }
        return false;
    }
}
