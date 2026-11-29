package ca.canada.inspection.pipeline;

import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.BlastField;
import ca.canada.inspection.model.Hits;
import ca.canada.inspection.pcr.BlastHits;
import ca.canada.inspection.pcr.PrimerPanel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The table of a run's primer and probe sites: the search that writes it, and the table it is kept as (the sites
 * the rules accept, under a header). Its columns are those blastn wrote up to 2.x ({@link BlastField}), which the
 * program's own search fills since 3.0.
 */
final class BlastTsv {
    static final String HEADER = BlastField.HEADER;

    /**
     * Searches the reads of {@code query} (baited, merged or extended) for the run's primers and probes, writing
     * their sites to {@code out} in this TSV. Contigs are searched by {@link SiteSearchRunner}, which knows their
     * circles.
     */
    static void search(Path query, int threads, Path out) {
        SiteSearch.ofRun().search(query, java.util.Map.of(), threads, out, true);
    }

    private BlastTsv() {
    }

    /**
     * Rewrites {@code path}, the table the search wrote, as the sites the rules accept ({@link BlastHitParser}),
     * under the header, and adds them to {@code into}, in one pass.
     *
     * @param searched     the FASTA files searched, in which the bases of a site cut by a sequence end are read
     * @param keepCutByEnd whether a primer site cut by a sequence end is kept: on contigs, for the warning of a
     *                     product split across two of them; not on reads, each of which ends somewhere
     * @return the sequences of cut sites not found in {@code searched} ({@link BlastHits#missingWarning})
     */
    static Set<String> keepAccepted(Path path, List<Path> searched, PrimerPanel primers, AmpliconOptions options,
                                    Hits into, boolean keepCutByEnd) {
        Objects.requireNonNull(path, "path");
        // Written beside it with the folder's usual permissions, then moved over it: a temporary file
        // (Files.createTempFile) is readable by its owner only, and so was the hit file it became, to
        // colleagues sharing the output folder.
        Path temp = ca.canada.inspection.util.OutputFiles.partOf(path);
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try {
                Set<String> missing = Set.of();
                // Read as the searched FASTA is (leniently): an ID's byte that is not UTF-8 reads the same in both.
                try (java.io.BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                    out.write(HEADER);
                    out.write('\n');
                    if (Files.exists(path)) {
                        try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                                Files.newInputStream(path), StandardCharsets.UTF_8))) {
                            missing = BlastHits.read(in, searched, into, primers, options,
                                    java.util.function.UnaryOperator.identity(), line -> {
                                try {
                                    out.write(line);
                                    out.write('\n');
                                } catch (IOException e) {
                                    throw new WriteFailed(e);
                                }
                            }, keepCutByEnd);
                        }
                    }
                } catch (WriteFailed e) {
                    throw e.cause;
                }
                ca.canada.inspection.util.OutputFiles.moveOver(temp, path);
                return missing;
            } catch (IOException | RuntimeException e) {
                Files.deleteIfExists(temp);
                throw e;
            }
        } catch (IOException e) {
            throw new PipelineException("Could not write the primer sites of " + path, e);
        }
    }

    /** A line of the filtered table that could not be written: the table's failure, not the search's. */
    private static final class WriteFailed extends RuntimeException {
        private final IOException cause;

        WriteFailed(IOException cause) {
            super(cause);
            this.cause = cause;
        }
    }

    /** {@link #keepAccepted(Path, List, PrimerPanel, AmpliconOptions, Hits, boolean)} of reads. */
    static Set<String> keepAccepted(Path path, List<Path> searched, PrimerPanel primers, AmpliconOptions options,
                                    Hits into) {
        return keepAccepted(path, searched, primers, options, into, false);
    }
}
