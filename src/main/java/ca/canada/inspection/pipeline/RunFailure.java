package ca.canada.inspection.pipeline;


import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * How a failed run is reported, on the command line and in the application.
 *
 * <p>A failure the user can act on (a primer file that cannot be read, two different
 * sizes declared for one assay, an unreadable input) is reported as its message. So is
 * an external tool (BLAST+, BBTools) that failed: the tool has printed its own message,
 * and the command line and exit code say more than a stack trace of this program. A
 * failure that points at the program itself keeps its stack trace, which is what a bug
 * report needs.</p>
 *
 * <p>Which is which is said by the exception type, one per layer: the run's steps raise a
 * {@link PipelineException} for a failure the user can act on, and the packages below them
 * ({@code pcr}, {@code report}, {@code util}) an {@link UncheckedIOException} for a file
 * that cannot be read or written. Anything else, {@link IllegalArgumentException}
 * included, is a bug: a value the user gave is checked before the run starts, and the
 * steps that read the user's files turn what they reject into a {@code PipelineException}.</p>
 */
public final class RunFailure {

    private RunFailure() {
    }

    /**
     * Whether {@code error} and everything that caused it are failures raised on purpose
     * with a message for the user: pipeline errors, failed external commands and file errors.
     */
    public static boolean isForTheUser(Throwable error) {
        for (Throwable link = error; link != null; link = link.getCause()) {
            // A file name the locale cannot encode (LANG=C) is the user's to fix, as a missing file is.
            boolean expected = link instanceof PipelineException
                    || link instanceof IOException
                    || link instanceof UncheckedIOException
                    || link instanceof java.nio.file.InvalidPathException;
            if (!expected) {
                return false;
            }
        }
        return true;
    }

    /**
     * Whether {@code error}, or something that caused it, is this program running out of its heap (#184): an
     * {@link OutOfMemoryError} about the Java heap, not about threads, direct buffers or the class space.
     */
    public static boolean ranOutOfHeap(Throwable error) {
        for (Throwable link = error; link != null; link = link.getCause()) {
            if (link instanceof OutOfMemoryError memory) {
                String message = memory.getMessage();
                return message == null || message.contains("Java heap space") || message.contains("GC overhead")
                        || message.contains("Requested array size");
            }
        }
        return false;
    }

    /**
     * What to print when the run ran out of its heap ({@link #ranOutOfHeap}): how much it had, and how to give it
     * more ({@code JDK_JAVA_OPTIONS}, which the Java launcher reads, whatever launcher starts it) or ask less.
     */
    public static List<String> outOfHeapLines(long maxHeapBytes) {
        long gib = Math.max(1, Math.round(maxHeapBytes / (1024.0 * 1024 * 1024)));
        return List.of(
                "Error: insilicoPCR ran out of memory: its heap holds at most " + gib + " GB (by default, Java gives a"
                        + " program a quarter of the computer's memory).",
                "  Give it more with the environment variable JDK_JAVA_OPTIONS, for example",
                "    JDK_JAVA_OPTIONS=-Xmx" + Math.max(2 * gib, 8) + "g run-insilicoPCR.sh ...",
                "  (on Windows: set JDK_JAVA_OPTIONS=-Xmx" + Math.max(2 * gib, 8) + "g, then the command), or run"
                        + " fewer samples at once: fewer threads (-t), or the samples in several runs.");
    }

    /**
     * The lines to print for a failure that {@link #isForTheUser}: its message, then the
     * message of each cause that says something the lines before it do not.
     */
    public static List<String> lines(Throwable error) {
        List<String> lines = new ArrayList<>();
        for (Throwable link = error; link != null; link = link.getCause()) {
            String message = message(link);
            if (lines.stream().anyMatch(line -> line.contains(message))) {
                continue;
            }
            lines.add((lines.isEmpty() ? "Error: " : "  Cause: ") + message);
        }
        return lines;
    }

    /**
     * What {@code error} says. A file the system refused (no permission, a read-only disk) says
     * only its path in its message; the reason is given apart, or by the exception's kind.
     */
    private static String message(Throwable error) {
        if (error instanceof java.nio.file.FileSystemException refused && refused.getFile() != null) {
            String reason = refused.getReason() != null ? refused.getReason()
                    : switch (refused) {
                        case java.nio.file.AccessDeniedException denied -> "permission denied";
                        case java.nio.file.NoSuchFileException missing -> "no such file or folder";
                        case java.nio.file.FileAlreadyExistsException exists -> "already exists";
                        case java.nio.file.NotDirectoryException notFolder -> "not a folder";
                        default -> refused.getClass().getSimpleName();
                    };
            return refused.getFile() + ": " + reason
                    + (refused.getOtherFile() == null ? "" : " (" + refused.getOtherFile() + ")");
        }
        return error.getMessage() == null ? error.getClass().getSimpleName() : error.getMessage().strip();
    }
}
