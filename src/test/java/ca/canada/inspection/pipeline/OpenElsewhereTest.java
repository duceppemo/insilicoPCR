package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.file.AccessDeniedException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpenElsewhereTest {

    @TempDir
    Path dir;

    @Test
    void aFileHeldByAnotherProgramIsSaidToBe() {
        String held = OpenElsewhere.describe(new FileSystemException("C:\\out\\s.tsv", null,
                "The process cannot access the file because it is being used by another process"));
        assertTrue(held.startsWith("it is open in another program"), held);
        assertTrue(OpenElsewhere.describe(new AccessDeniedException("s.tsv")).startsWith("it is open in another program"));
        assertEquals("Disk full", OpenElsewhere.describe(new IOException("Disk full")));
    }

    @Test
    @EnabledOnOs(OS.WINDOWS)
    void aReportOpenInExcelStopsTheSearchSayingSo() throws IOException {
        // Excel holds the file it shows without letting it be replaced.
        Path report = Files.writeString(dir.resolve("s.tsv"), "old");
        Path reads = Files.writeString(dir.resolve("q.fasta"), ">r1\nACGTACGTACGTACGTACGTACGTACGT\n");
        SiteSearch.begin(ca.canada.inspection.pcr.PrimerPanel.of(java.util.Map.of("a-F", "TTTCCTCATGCAATTCAAAACC",
                "a-R", "ATGTCCGTAATGTAGGCGAAA")), ca.canada.inspection.pcr.AmpliconOptions.defaults());
        try (RandomAccessFile held = new RandomAccessFile(report.toFile(), "rw")) {
            PipelineException error = assertThrows(PipelineException.class, () -> SitesFile.search(reads, 1, report));
            assertTrue(error.getMessage().contains("it is open in another program"), error.getMessage());
        } finally {
            SiteSearch.end();
        }
    }
}
