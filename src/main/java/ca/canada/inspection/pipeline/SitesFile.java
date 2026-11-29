package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Hits;
import ca.canada.inspection.pcr.AmpliconOptions;
import ca.canada.inspection.pcr.PrimerPanel;
import ca.canada.inspection.pcr.SiteTable;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * The file of a run's primer and probe sites ({@link SiteTable}): the search that writes it, and the file it is
 * kept as (the sites the rules accept, under a header).
 */
final class SitesFile {
    static final String HEADER = SiteTable.HEADER;

    /**
     * Searches the reads of {@code query} (baited, merged or extended) for the run's primers and probes, writing
     * their sites to {@code out}. Contigs are searched by {@link SiteSearchRunner}, which knows their circles.
     */
    static void search(Path query, int threads, Path out) {
        SiteSearch.ofRun().search(query, java.util.Map.of(), threads, out, true);
    }

    private SitesFile() {
    }

    /**
     * Rewrites {@code path}, the table the search wrote, as the sites the rules accept ({@link SiteTable#read}),
     * under the header, and adds them to {@code into}, in one pass.
     *
     * @param keepCutByEnd whether a primer site cut by a sequence end is kept: on contigs, for the warning of a
     *                     product split across two of them; not on reads, each of which ends somewhere
     */
    static void keepAccepted(Path path, PrimerPanel primers, AmpliconOptions options, Hits into,
                             boolean keepCutByEnd) {
        Objects.requireNonNull(path, "path");
        // Written beside it with the folder's usual permissions, then moved over it: a temporary file
        // (Files.createTempFile) is readable by its owner only, and so was the file it became, to
        // colleagues sharing the output folder.
        Path temp = ca.canada.inspection.util.OutputFiles.partOf(path);
        try {
            Path parent = path.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try {
                // Read as the searched FASTA is (leniently): an ID's byte that is not UTF-8 reads the same in both.
                try (java.io.BufferedWriter out = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                    out.write(HEADER);
                    out.write('\n');
                    if (Files.exists(path)) {
                        try (java.io.BufferedReader in = new java.io.BufferedReader(new java.io.InputStreamReader(
                                Files.newInputStream(path), StandardCharsets.UTF_8))) {
                            SiteTable.read(in, into, primers, options, line -> {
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

    /** {@link #keepAccepted(Path, PrimerPanel, AmpliconOptions, Hits, boolean)} of reads. */
    static void keepAccepted(Path path, PrimerPanel primers, AmpliconOptions options, Hits into) {
        keepAccepted(path, primers, options, into, false);
    }
}
