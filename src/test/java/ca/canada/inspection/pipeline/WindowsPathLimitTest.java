package ca.canada.inspection.pipeline;

import ca.canada.inspection.model.Sample;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowsPathLimitTest {

    @TempDir
    Path dir;

    private static Sample sample(String name, Sample.FileType type) {
        Sample sample = new Sample(name);
        sample.setFileType(type);
        return sample;
    }

    /** The longest of every path SampleFiles names: a file added there later is measured too. */
    private static String longestOf(SampleFiles files) throws ReflectiveOperationException {
        String longest = "";
        for (java.lang.reflect.Method method : SampleFiles.class.getDeclaredMethods()) {
            if (method.getReturnType() == Path.class && method.getParameterCount() == 0
                    && !method.getName().equals("directory")) {
                method.setAccessible(true);
                String path = ((Path) method.invoke(files)).toAbsolutePath().toString();
                if (path.length() > longest.length()) {
                    longest = path;
                }
            }
        }
        return longest;
    }

    @Test
    void theLongestFileOfARunIsMeasured() throws ReflectiveOperationException {
        // A deep output folder failed only once a program started: "CreateProcess error=267" or BLAST's
        // "File is not accessible", after the input check.
        PipelineDirectories directories = PipelineDirectories.of(dir);
        Sample reads = sample("isolate", Sample.FileType.FASTQ);
        String longest = longestOf(directories.sample("isolate"));

        assertDoesNotThrow(() -> WindowsPathLimit.check(directories, List.of(reads), longest.length() + 1));
        PipelineException error = assertThrows(PipelineException.class,
                () -> WindowsPathLimit.check(directories, List.of(reads), longest.length()));
        assertTrue(error.getMessage().contains(longest + " (" + longest.length() + " characters)"), error.getMessage());
        assertTrue(error.getMessage().contains("at least 1 characters shorter"), error.getMessage());
    }

    @Test
    void withoutASampleTheOutputFoldersOwnFilesAreMeasured() {
        // Checked before the input files are read, which can take minutes.
        PipelineDirectories directories = PipelineDirectories.of(dir);
        String database = directories.primerDatabase().toAbsolutePath().toString();

        assertDoesNotThrow(() -> WindowsPathLimit.check(directories, List.of(), database.length() + 1));
        assertThrows(PipelineException.class, () -> WindowsPathLimit.check(directories, List.of(), database.length()));
    }

    @Test
    void anAssemblyCountsItsTableOfSites() {
        PipelineDirectories directories = PipelineDirectories.of(dir);
        // A name long enough for its table to be the longest path: the primer database is counted too.
        Sample assembly = sample("an_assembly_of_some_isolate", Sample.FileType.FASTA);
        String table = directories.sample("an_assembly_of_some_isolate").sitesTable().toAbsolutePath().toString();

        assertDoesNotThrow(() -> WindowsPathLimit.check(directories, List.of(assembly), table.length() + 1));
        assertThrows(PipelineException.class,
                () -> WindowsPathLimit.check(directories, List.of(assembly), table.length()));
    }
}
