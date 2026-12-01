package ca.canada.inspection.util;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.zip.GZIPInputStream;
import java.util.zip.ZipException;

/**
 * Reads a FASTQ file from its first byte to its last and says whether every record is
 * well formed.
 *
 * <p>A record is four lines: a header starting with {@code @}, the bases, a separator
 * starting with {@code +}, and as many quality characters as there are bases. The whole
 * file is read, compressed or not, because the faults that matter are often at the end:
 * a download or a copy that stopped early leaves a gzip stream or a record cut short,
 * and the first reads look fine.</p>
 */
public final class FastqCheck {

    /** What is wrong with a file, or {@link #NONE}. */
    public enum Fault {
        NONE,
        /** No record at all: an empty file, an empty gzip stream, or blank lines only. */
        EMPTY,
        /** The file cannot be read to its end: not gzip, or a gzip stream that is damaged or cut short. */
        UNREADABLE,
        /** The first line does not start with {@code @}: not a FASTQ file. */
        NOT_FASTQ,
        /** A record is not four lines of the expected kind. */
        MALFORMED,
        /** The file ends inside a record. */
        TRUNCATED
    }

    /**
     * @param fault   what is wrong, or {@link Fault#NONE}
     * @param records complete records read (all of them when there is no fault)
     * @param detail  where and what, for the user; empty when there is no fault
     * @param longReads of the complete records read, those of more than {@link #LONG_READ} bases; of a file with
     *                  a fault, the records before it (the quick check tells long reads by them: {@link InputCheck})
     * @param longest   the bases of the longest of the complete records read
     */
    public record Result(Fault fault, long records, String detail, long longReads, int longest) {
        /** A result without what the reads' lengths are: a fault met before any record was read. */
        public Result(Fault fault, long records, String detail) {
            this(fault, records, detail, 0, 0);
        }

        public boolean valid() {
            return fault == Fault.NONE;
        }
    }

    /**
     * A read longer than this many bases is a long read: Illumina, MGI, Element and Ion Torrent reads stay under
     * about 600 bases, also when the two reads of a pair were merged beforehand; Nanopore and PacBio reads run to
     * thousands.
     */
    public static final int LONG_READ = 1000;

    private static final boolean[] BASE = new boolean[256];
    private static final boolean[] QUALITY = new boolean[256];
    /** Every byte but the line ends: header and separator lines are not looked into. */
    private static final boolean[] ANY = new boolean[256];

    static {
        // The letters BBDuk, the first program to read the reads, takes: the IUPAC codes, U and X. Any
        // other (J, Z, '.', '-', '*') stopped it, and the run with it, after the check had let the file by.
        for (char c : "ACGTUNRYKMSWBDHVX".toCharArray()) {
            BASE[c] = true;
            BASE[Character.toLowerCase(c)] = true;
        }
        for (int c = '!'; c <= '~'; c++) {
            QUALITY[c] = true;
        }
        java.util.Arrays.fill(ANY, true);
        ANY['\n'] = false;
        ANY['\r'] = false;
    }

    private FastqCheck() {
    }

    /** Checks every record of {@code file}, read through gzip when its name ends with {@code .gz}. */
    public static Result check(Path file) {
        return check(file, Long.MAX_VALUE);
    }

    /**
     * Checks the first {@code maxRecords} records of {@code file} only. A file that is
     * damaged or cut short further on passes: this is the quick check, for runs that
     * must not read their input twice.
     */
    public static Result check(Path file, long maxRecords) {
        String name = file.getFileName().toString();
        boolean gzipped = name.toLowerCase(Locale.ROOT).endsWith(".gz");
        if (gzipped && !name.endsWith(".gz")) {
            // BBTools reads a gzipped file by its lower-case .gz only: it read X.FASTQ.GZ as text, and stopped
            // on the compressed bytes, the run with it.
            return new Result(Fault.UNREADABLE, 0, "BBTools reads a gzipped file only by a lower-case .gz: rename it "
                    + name.substring(0, name.length() - 3) + ".gz");
        }
        Scan scan = new Scan(maxRecords);
        try {
            if (Files.size(file) == 0) {
                return new Result(Fault.EMPTY, 0, "the file is empty");
            }
        } catch (IOException e) {
            return new Result(Fault.UNREADABLE, 0, "cannot be read: " + SequenceFileUtils.why(e));
        }
        // The stream is read as it comes, with no buffer between: a buffered stream asks a gzip stream for more
        // until its caller's block is full, and when the stream stops early the bytes it had already taken are
        // lost with the error (a cut file of 114 whole reads was "incomplete after 0 complete reads", and the
        // count of long reads "before a fault" was short by as much).
        try (InputStream raw = Files.newInputStream(file);
             InputStream in = gzipped ? new GZIPInputStream(raw, 1 << 16) : raw) {
            byte[] block = new byte[1 << 16];
            // Past a byte order mark (a file saved by a Windows editor): BBTools reads such a file too.
            int read = in.readNBytes(block, 0, SequenceFileUtils.BYTE_ORDER_MARK_LENGTH);
            if (SequenceFileUtils.isByteOrderMark(block, read)) {
                read = 0;
            }
            do {
                if (Thread.currentThread().isInterrupted()) {
                    // The run was cancelled; the verdict will not be used.
                    return scan.stopped(Fault.UNREADABLE, "the check was interrupted");
                }
                String problem = scan.accept(block, read);
                if (problem != null) {
                    return scan.fault(problem);
                }
                if (scan.records >= maxRecords) {
                    return new Result(Fault.NONE, scan.records, "", scan.longReads, scan.longest);
                }
            } while ((read = in.read(block)) >= 0);
        } catch (EOFException e) {
            // GZIPInputStream: the compressed stream stops before its end marker.
            return scan.stopped(Fault.UNREADABLE,
                    "the gzip stream ends early, after " + reads(scan.records) + ": the file is incomplete");
        } catch (ZipException e) {
            return scan.stopped(Fault.UNREADABLE, scan.records == 0 && scan.line == 1 && !scan.lineOpen
                    ? "not a gzip file (" + e.getMessage() + ")"
                    : "the gzip stream is damaged after " + reads(scan.records) + " (" + e.getMessage() + ")");
        } catch (IOException e) {
            return scan.stopped(Fault.UNREADABLE, "cannot be read: " + SequenceFileUtils.why(e));
        }
        return scan.end();
    }

    private static String reads(long count) {
        return String.format(Locale.ROOT, "%,d complete read%s", count, count == 1 ? "" : "s");
    }

    /** The state between blocks: which line of which record is being read. */
    private static final class Scan {
        private final long limit;
        long records;
        /** The records of more than {@link #LONG_READ} bases, and the bases of the longest. */
        long longReads;
        int longest;
        /** 1-based number of the line being read. */
        long line = 1;
        /** 0 header, 1 bases, 2 separator, 3 qualities. */
        int part;
        /** Characters of the current line so far. */
        long length;
        long bases;
        /** Whether the current line has any character, a carriage return included. */
        boolean lineOpen;
        /** Blank lines where a header was expected; fine at the end of the file only. */
        long blankLines;
        boolean sawAnyLine;

        Scan(long limit) {
            this.limit = limit;
        }

        /** @return the problem met in this block, or {@code null} */
        String accept(byte[] block, int count) {
            int i = 0;
            while (i < count && records < limit) {
                int b = block[i] & 0xFF;
                if (b == '\n') {
                    String problem = endLine();
                    if (problem != null) {
                        return problem;
                    }
                    line++;
                    length = 0;
                    lineOpen = false;
                    i++;
                    continue;
                }
                lineOpen = true;
                if (b == '\r') {
                    i++;
                    continue;
                }
                if (length == 0) {
                    String problem = firstCharacter(b);
                    if (problem != null) {
                        return problem;
                    }
                    length = 1;
                    i++;
                }
                // The rest of the line, or of the block: nearly every byte of the file goes through here.
                boolean[] allowed = part == 1 ? BASE : part == 3 ? QUALITY : ANY;
                int from = i;
                while (i < count && allowed[block[i] & 0xFF]) {
                    i++;
                }
                length += i - from;
                if (i < count) {
                    int stopped = block[i] & 0xFF;
                    if (stopped != '\n' && stopped != '\r') {
                        return part == 1
                                ? "the sequence line holds a character that is not a base (" + printable(stopped) + ")"
                                : "the quality line holds a character that is not a quality score ("
                                + printable(stopped) + ")";
                    }
                }
            }
            return null;
        }

        private String firstCharacter(int b) {
            switch (part) {
                case 0:
                    if (blankLines > 0) {
                        return "blank line before this line";
                    }
                    if (b != '@') {
                        return "the header line does not start with @";
                    }
                    break;
                case 1:
                    if (!BASE[b]) {
                        return "the sequence line holds a character that is not a base (" + printable(b) + ")";
                    }
                    break;
                case 2:
                    if (b != '+') {
                        return "the third line of the record does not start with +";
                    }
                    break;
                default:
                    if (!QUALITY[b]) {
                        return "the quality line holds a character that is not a quality score (" + printable(b) + ")";
                    }
            }
            return null;
        }

        private String endLine() {
            sawAnyLine = true;
            switch (part) {
                case 0:
                    if (length == 0) {
                        blankLines++;
                        return null;
                    }
                    part = 1;
                    return null;
                case 1:
                    bases = length;
                    part = 2;
                    return null;
                case 2:
                    if (length == 0) {
                        return "the third line of the record is empty, a line starting with + is expected";
                    }
                    part = 3;
                    return null;
                default:
                    if (length != bases) {
                        return "the quality line has " + length + " characters for " + bases + " bases";
                    }
                    records++;
                    if (bases > LONG_READ) {
                        longReads++;
                    }
                    longest = (int) Math.min(Integer.MAX_VALUE, Math.max(longest, bases));
                    part = 0;
                    return null;
            }
        }

        /**
         * The result of a file with a fault: the records read whole before it, with their lengths. (The lengths
         * were left out: the quick check, which says nothing of a fault past the first read, read the file a
         * second time to tell long reads.)
         */
        Result stopped(Fault fault, String detail) {
            return new Result(fault, records, detail, longReads, longest);
        }

        Result fault(String problem) {
            boolean firstLine = records == 0 && line == 1;
            Fault fault = firstLine && part == 0 ? Fault.NOT_FASTQ : Fault.MALFORMED;
            return stopped(fault, String.format(Locale.ROOT, "read %,d (line %,d): %s", records + 1, line, problem));
        }

        /** The verdict once the last byte was read. */
        Result end() {
            if (lineOpen && part == 3 && length < bases) {
                // The last line stops short of its read's length, without a line end: cut off.
                return stopped(Fault.TRUNCATED, String.format(Locale.ROOT,
                        "it ends inside read %,d, after %s", records + 1, reads(records)));
            }
            if (lineOpen) {
                // Last line without a line end.
                String problem = endLine();
                if (problem != null) {
                    return fault(problem);
                }
            } else if (part == 3 && bases == 0) {
                // A read without bases as the last record: its empty quality line is the end of the file.
                records++;
                part = 0;
            }
            if (part != 0) {
                return stopped(Fault.TRUNCATED, String.format(Locale.ROOT,
                        "it ends inside read %,d, after %s", records + 1, reads(records)));
            }
            if (records == 0) {
                return new Result(Fault.EMPTY, 0, sawAnyLine || lineOpen ? "the file holds blank lines only" : "the file is empty");
            }
            return new Result(Fault.NONE, records, "", longReads, longest);
        }

        private static String printable(int b) {
            return b >= 33 && b <= 126 ? "'" + (char) b + "'" : String.format(Locale.ROOT, "byte 0x%02X", b);
        }
    }
}
