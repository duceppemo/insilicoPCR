package ca.canada.inspection.pipeline;

import ca.canada.inspection.util.FastqRecords;
import ca.canada.inspection.util.SequenceFileUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The baited reads of a FASTQ sample as FASTA ({@link SampleFiles#baitedReadsFasta}): written by the
 * read-level search, from the reads it searches, and read back by it and by the read extension; for
 * unpaired reads, written first, the same, by {@link BaitAnchors}, whose search of them the read-level
 * search keeps. The one place its format is written: each read named {@code read_<n>}, on
 * one sequence line.
 */
final class BaitedReads {

    /** The reads written, with their lengths and descriptions, and which of them are mates of one pair. */
    record ReadSet(Map<String, Integer> lengths, Map<String, String> descriptions, Map<String, String> fragments) {
    }

    /**
     * What {@link #write} wrote: how many reads, how many characters (its bytes, for the ASCII headers of sequencers
     * and archives), and the first read of the interleaved mates (the
     * last file of paired input), -1 for none. Enough to reserve the memory of their search before anything per read
     * is held ({@link HeapGate}, #184), and to read the {@link ReadSet} back from the file ({@link #readSet}).
     */
    record Written(int records, long bytes, int firstMate) {
    }

    /** One read of the file: its original header and its sequence. */
    record ReadRecord(String description, String sequence) {
    }

    private BaitedReads() {
    }

    /**
     * Writes FASTQ records as FASTA named {@code read_<n>}: SRA-style mates share a
     * name, and reads with the same BLAST query ID would be treated as one sequence.
     * The original header is kept as the description. For paired input the second
     * file holds BBMerge's unmerged mates, interleaved; consecutive records there are
     * one pair and share a fragment, so a read-level call counts the pair once.
     * Nothing per read is held: {@link #readSet} reads them back.
     */
    static Written write(List<Path> fastqFiles, boolean pairedUnmergedLast, Path fasta) {
        int[] index = {0};
        long[] bytes = {0};
        int firstMate = -1;
        try (BufferedWriter writer = Files.newBufferedWriter(fasta, StandardCharsets.UTF_8)) {
            for (int file = 0; file < fastqFiles.size(); file++) {
                if (pairedUnmergedLast && file == fastqFiles.size() - 1) {
                    firstMate = index[0];
                }
                FastqRecords.forEach(fastqFiles.get(file), record -> {
                    String line = ">read_" + index[0]++ + " " + record.header();
                    try {
                        writer.write(line);
                        writer.write('\n');
                        writer.write(record.sequence());
                        writer.write('\n');
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                    bytes[0] += line.length() + record.sequence().length() + 2;
                });
            }
        } catch (IOException | UncheckedIOException e) {
            throw new PipelineException("Could not write baited reads FASTA: " + fasta + " ("
                    + (e.getMessage() == null ? e : e.getMessage()) + ")", e);
        }
        return new Written(index[0], bytes[0], firstMate);
    }

    /**
     * The reads {@link #write} wrote to {@code fasta}, with their lengths and descriptions, and which of them are
     * mates of one pair: as it gave them up to 3.1.1, read back from the file, so that they are held only once
     * the memory of their search is reserved.
     */
    static ReadSet readSet(Path fasta, Written written) {
        Map<String, Integer> lengths = new HashMap<>(Math.max(16, written.records() * 4 / 3 + 1));
        Map<String, String> descriptions = new HashMap<>(Math.max(16, written.records() * 4 / 3 + 1));
        Map<String, String> fragments = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(fasta, StandardCharsets.UTF_8)) {
            String header;
            int index = 0;
            String mate = null;
            while ((header = reader.readLine()) != null) {
                String sequence = reader.readLine();
                int space = header.indexOf(' ');
                if (!header.startsWith(">") || sequence == null || space < 0) {
                    throw new PipelineException("Malformed baited reads FASTA: " + fasta + " near: " + header);
                }
                String id = header.substring(1, space);
                lengths.put(id, sequence.length());
                descriptions.put(id, header.substring(space + 1));
                if (written.firstMate() >= 0 && index >= written.firstMate()) {
                    if (mate == null) {
                        mate = id;
                    } else {
                        fragments.put(id, mate);
                        fragments.put(mate, mate);
                        mate = null;
                    }
                }
                index++;
            }
        } catch (IOException e) {
            throw new PipelineException("Could not read baited reads FASTA: " + fasta, e);
        }
        return new ReadSet(lengths, descriptions, fragments);
    }

    /**
     * The given reads, by read ID. Read on demand, for the few reads that carry a primer,
     * rather than kept in memory for every baited read.
     */
    static Map<String, ReadRecord> records(Path fasta, Set<String> readIds) {
        Map<String, ReadRecord> records = new HashMap<>();
        try (BufferedReader reader = Files.newBufferedReader(fasta, StandardCharsets.UTF_8)) {
            String header;
            while ((header = reader.readLine()) != null && records.size() < readIds.size()) {
                String sequence = reader.readLine();
                if (!header.startsWith(">") || sequence == null) {
                    throw new PipelineException("Malformed baited reads FASTA: " + fasta + " near: " + header);
                }
                String id = SequenceFileUtils.fastaId(header);
                if (readIds.contains(id)) {
                    records.put(id, new ReadRecord(SequenceFileUtils.fastaDescription(header), sequence));
                }
            }
        } catch (IOException e) {
            throw new PipelineException("Could not read baited reads FASTA: " + fasta, e);
        }
        return records;
    }

    /** The sequences of the given reads, by read ID. */
    static Map<String, String> sequences(Path fasta, Set<String> readIds) {
        Map<String, String> sequences = new HashMap<>();
        records(fasta, readIds).forEach((id, record) -> sequences.put(id, record.sequence()));
        return sequences;
    }
}
