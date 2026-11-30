package ca.canada.inspection.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A file of a run is named in its manifest from the run's folder, the same on every system. */
class ManifestTest {

    @Test
    void aFileOfTheRunIsNamedFromItsFolderWithSlashes() {
        Path output = Path.of("results").toAbsolutePath();
        assertEquals("report.tsv", Manifest.relative(output, output.resolve("report.tsv")));
        assertEquals("sites/isolate_01.tsv", Manifest.relative(output, output.resolve("sites").resolve("isolate_01.tsv")));
        assertEquals("sites/a.tsv", Manifest.relative(Path.of("results"), Path.of("results", "x", "..", "sites", "a.tsv")));
        // One that is not in the folder: in full.
        Path elsewhere = Path.of("elsewhere", "gel.png").toAbsolutePath();
        assertEquals(elsewhere.toString(), Manifest.relative(output, elsewhere));
    }

    @Test
    @DisabledOnOs(OS.WINDOWS)
    void aBackslashInASamplesNameIsNotASeparator() {
        // On Linux a\\b.fasta is the sample "a\\b": its table was given as sites/a/b.tsv, a file that is nowhere.
        Path output = Path.of("results").toAbsolutePath();
        assertEquals("sites/a\\b.tsv", Manifest.relative(output, output.resolve("sites").resolve("a\\b.tsv")));
    }
}
