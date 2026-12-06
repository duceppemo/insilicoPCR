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
                // Not "Requested array size exceeds VM limit": an array too long for any heap, which more cannot help.
                String message = memory.getMessage();
                return message == null || message.contains("Java heap space") || message.contains("GC overhead");
            }
        }
        return false;
    }

    /**
     * Whether {@code error} is, or was caused by, an {@link Error} (out of memory, a stack overflow): a failure of the
     * program's state, not of one sample, after which a run is not to go on as if one sample had failed.
     */
    public static boolean causedByError(Throwable error) {
        for (Throwable link = error; link != null; link = link.getCause()) {
            if (link instanceof Error) {
                return true;
            }
        }
        return false;
    }

    /** {@link #outOfHeapLines(long, long, boolean)} for this program: its heap, the computer's memory, its options. */
    public static List<String> outOfHeapLines() {
        long memory = 0;
        if (java.lang.management.ManagementFactory.getOperatingSystemMXBean()
                instanceof com.sun.management.OperatingSystemMXBean system) {
            memory = system.getTotalMemorySize(); // a container's limit, where there is one
        }
        boolean given = java.lang.management.ManagementFactory.getRuntimeMXBean().getInputArguments().stream()
                .anyMatch(argument -> argument.startsWith("-Xmx") || argument.startsWith("-XX:MaxHeapSize"));
        return outOfHeapLines(Runtime.getRuntime().maxMemory(), memory, given);
    }

    /**
     * What to print when the run ran out of its heap ({@link #ranOutOfHeap}): how much it had, and how to give it
     * more ({@code JDK_JAVA_OPTIONS}, which the Java launcher reads, whatever launcher starts it), up to three
     * quarters of the computer's memory (the rest is for BBTools' programs and the system), or ask less.
     *
     * @param memoryBytes the computer's memory, 0 when not known
     * @param heapGiven   whether the heap was set ({@code -Xmx}), rather than Java's default
     */
    static List<String> outOfHeapLines(long maxHeapBytes, long memoryBytes, boolean heapGiven) {
        double gib = maxHeapBytes / (1024.0 * 1024 * 1024);
        double memory = memoryBytes / (1024.0 * 1024 * 1024);
        long most = memoryBytes > 0 ? (long) Math.floor(memory * 0.75) : Long.MAX_VALUE;
        long suggested = Math.min(Math.max(Math.round(2 * gib), 8), most);
        List<String> lines = new ArrayList<>();
        lines.add("Error: insilicoPCR ran out of memory: its heap holds at most " + gigabytes(gib)
                + (memoryBytes > 0 ? ", of the computer's " + gigabytes(memory) : "")
                + (heapGiven ? "." : " (by default, Java gives a program a quarter of the computer's memory)."));
        if (suggested > Math.ceil(gib)) {
            lines.add("  Give it more with the environment variable JDK_JAVA_OPTIONS (not _JAVA_OPTIONS, which would"
                    + " give it to BBTools' programs too), for example");
            lines.add("    JDK_JAVA_OPTIONS=-Xmx" + suggested + "g run-insilicoPCR.sh ...");
            lines.add("  (in a Windows command prompt: set JDK_JAVA_OPTIONS=-Xmx" + suggested + "g; in PowerShell:"
                    + " $env:JDK_JAVA_OPTIONS=\"-Xmx" + suggested + "g\"; then the command), or run fewer samples at"
                    + " once: fewer threads (-t), or the samples in several runs.");
        } else {
            lines.add("  It has about as much as this computer can give: run fewer samples at once (fewer threads, -t,"
                    + " or the samples in several runs), or run on a computer with more memory.");
        }
        return lines;
    }

    /** {@code 1.5 GB} under 10 GB, {@code 30 GB} above. */
    private static String gigabytes(double gib) {
        return (gib < 10 ? String.format(java.util.Locale.ROOT, "%.1f", gib) : String.valueOf(Math.round(gib)))
                + " GB";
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
